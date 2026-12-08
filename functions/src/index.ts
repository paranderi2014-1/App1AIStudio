import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { logger } from "firebase-functions";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { createHash } from "crypto";

initializeApp();

const DATABASE_ID = "ai-studio-android-lexiapyc-29b8f587-ff93-459d-aaf1-4715a17017bd";
const REGION = "us-central1";
const db = getFirestore(DATABASE_ID);
const messaging = getMessaging();

interface ScheduledAlertDoc {
  userId: string;
  dedupKey: string;
  category: "VENCIMIENTO" | "AUDIENCIA" | "TAREA" | "ALERTA";
  title: string;
  body: string;
  resourceId: string;
  scheduledAtIso: string;
  scheduledEpochMs: number;
  status: "PROGRAMADA" | "ENVIADA" | "CANCELADA" | "ERROR";
  sentCount: number;
}

interface MessagingDeviceDoc {
  userId: string;
  deviceId: string;
  fcmToken: string;
  platform: string;
  notificationsEnabled: boolean;
}

function buildServerDedupKey(category: string, resourceId: string, scheduledAtIso: string, offsetTag: string): string {
  const raw = `${category}|${resourceId.trim()}|${scheduledAtIso.trim()}|${offsetTag.trim()}`;
  const hash = createHash("sha256").update(raw).digest("hex").slice(0, 16);
  const safeCat = category.toLowerCase();
  const safeTag = offsetTag.replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 16) || "evt";
  return `notif_${safeCat}_${safeTag}_${hash}`;
}

function parseParaguayIsoDateParts(raw: string): { year: number; month: number; day: number } | null {
  const isoMatch = /^(\d{4})-(\d{2})-(\d{2})/.exec(raw.trim());
  if (isoMatch) {
    return {
      year: Number(isoMatch[1]),
      month: Number(isoMatch[2]),
      day: Number(isoMatch[3]),
    };
  }
  const pyMatch = /^(\d{2})\/(\d{2})\/(\d{4})/.exec(raw.trim());
  if (pyMatch) {
    return {
      year: Number(pyMatch[3]),
      month: Number(pyMatch[2]),
      day: Number(pyMatch[1]),
    };
  }
  return null;
}

function toAsuncionEpochMs(year: number, month: number, day: number, hour: number, minute: number): number {
  // Paraguay (America/Asuncion) permanece en UTC-3
  const utcDate = Date.UTC(year, month - 1, day, hour + 3, minute, 0, 0);
  return utcDate;
}

function formatTwo(n: number): string {
  return String(n).padStart(2, "0");
}

/**
 * Despacha periódicamente alertas programadas vencidas sin duplicar envíos gracias a
 * recibos transaccionales en `sentNotificationReceipts/{userId}_{dedupKey}`.
 */
export const dispatchScheduledLegalAlerts = onSchedule(
  {
    region: REGION,
    schedule: "every 5 minutes",
    timeZone: "America/Asuncion",
    retryCount: 2,
  },
  async () => {
    const nowMs = Date.now();
    const dueSnap = await db
      .collectionGroup("scheduledNotifications")
      .where("status", "==", "PROGRAMADA")
      .where("scheduledEpochMs", "<=", nowMs)
      .limit(100)
      .get();

    if (dueSnap.empty) {
      return;
    }

    for (const alertDoc of dueSnap.docs) {
      const alert = alertDoc.data() as ScheduledAlertDoc;
      const userId = alert.userId;
      const dedupKey = alert.dedupKey || alertDoc.id;
      if (!userId || !dedupKey) continue;

      const receiptRef = db.collection("sentNotificationReceipts").doc(`${userId}_${dedupKey}`);
      const acquiredLock = await db.runTransaction(async (tx) => {
        const receiptSnap = await tx.get(receiptRef);
        const currentAlertSnap = await tx.get(alertDoc.ref);
        const currentStatus = currentAlertSnap.get("status");
        if (receiptSnap.exists || currentStatus !== "PROGRAMADA") {
          return false;
        }
        tx.set(receiptRef, {
          userId,
          dedupKey,
          alertPath: alertDoc.ref.path,
          claimedAt: FieldValue.serverTimestamp(),
        });
        return true;
      });

      if (!acquiredLock) {
        continue;
      }

      const devicesSnap = await db
        .collection("users")
        .doc(userId)
        .collection("devices")
        .where("notificationsEnabled", "==", true)
        .get();

      const validDevices = devicesSnap.docs
        .map((d) => ({ ref: d.ref, data: d.data() as MessagingDeviceDoc }))
        .filter((d) => typeof d.data.fcmToken === "string" && d.data.fcmToken.length > 10);

      if (validDevices.length === 0) {
        await alertDoc.ref.update({
          status: "ERROR",
          updatedAt: FieldValue.serverTimestamp(),
        });
        continue;
      }

      const tokens = validDevices.map((d) => d.data.fcmToken);
      const isUrgent = alert.category === "VENCIMIENTO" || alert.category === "AUDIENCIA";
      const channelId = isUrgent ? "cg_deadlines_high" : "cg_tasks_alerts";

      const response = await messaging.sendEachForMulticast({
        tokens,
        notification: {
          title: alert.title,
          body: alert.body,
        },
        data: {
          eventId: dedupKey,
          category: alert.category,
          title: alert.title,
          body: alert.body,
          resourceId: alert.resourceId || "",
          targetTab: "OPERATIONS",
        },
        android: {
          priority: isUrgent ? "high" : "normal",
          notification: {
            channelId,
            clickAction: "OPEN_CORPORATE_GOLD_OPERATIONS",
          },
        },
      });

      // Depurar tokens inválidos o desinstalados
      const cleanupOps: Promise<unknown>[] = [];
      response.responses.forEach((res, idx) => {
        if (!res.success) {
          const code = res.error?.code;
          if (
            code === "messaging/registration-token-not-registered" ||
            code === "messaging/invalid-registration-token"
          ) {
            cleanupOps.push(
              validDevices[idx].ref.update({
                notificationsEnabled: false,
                updatedAt: FieldValue.serverTimestamp(),
              })
            );
          }
        }
      });
      await Promise.all(cleanupOps);

      await alertDoc.ref.update({
        status: response.successCount > 0 ? "ENVIADA" : "ERROR",
        sentCount: FieldValue.increment(response.successCount > 0 ? 1 : 0),
        updatedAt: FieldValue.serverTimestamp(),
      });

      logger.info("Processed Corporate Gold alert", {
        userId,
        dedupKey,
        successCount: response.successCount,
        failureCount: response.failureCount,
      });
    }
  }
);

/**
 * Sincroniza recordatorios automáticos (48h antes y día del vencimiento) cuando
 * se crea o actualiza un plazo procesal en Firestore.
 */
export const syncDeadlineReminders = onDocumentWritten(
  {
    region: REGION,
    database: DATABASE_ID,
    document: "users/{userId}/deadlines/{deadlineId}",
  },
  async (event) => {
    const userId = event.params.userId;
    const deadlineId = event.params.deadlineId;
    const afterData = event.data?.after.data();
    const notificationsCol = db.collection("users").doc(userId).collection("scheduledNotifications");

    if (!afterData || afterData.estado === "CUMPLIDO") {
      const pending = await notificationsCol
        .where("resourceId", "==", deadlineId)
        .where("status", "==", "PROGRAMADA")
        .get();
      await Promise.all(
        pending.docs.map((doc) =>
          doc.ref.update({
            status: "CANCELADA",
            updatedAt: FieldValue.serverTimestamp(),
          })
        )
      );
      return;
    }

    const parts = parseParaguayIsoDateParts(String(afterData.fechaVencimiento || ""));
    if (!parts) return;

    const targetDate = new Date(Date.UTC(parts.year, parts.month - 1, parts.day));
    const preDate = new Date(targetDate.getTime() - 2 * 24 * 60 * 60 * 1000);
    const preIso = `${preDate.getUTCFullYear()}-${formatTwo(preDate.getUTCMonth() + 1)}-${formatTwo(preDate.getUTCDate())}T08:00`;
    const dayOfIso = `${parts.year}-${formatTwo(parts.month)}-${formatTwo(parts.day)}T07:30`;

    const graceLabel = afterData.fechaGracia ? ` · Gracia 09:00: ${afterData.fechaGracia}` : "";
    const candidates = [
      {
        tag: "48h",
        iso: preIso,
        epochMs: toAsuncionEpochMs(
          preDate.getUTCFullYear(),
          preDate.getUTCMonth() + 1,
          preDate.getUTCDate(),
          8,
          0
        ),
        title: `Vencimiento en 48 hs: ${String(afterData.titulo || "Plazo").slice(0, 80)}`,
      },
      {
        tag: "hoy",
        iso: dayOfIso,
        epochMs: toAsuncionEpochMs(parts.year, parts.month, parts.day, 7, 30),
        title: `HOY vence plazo: ${String(afterData.titulo || "Plazo").slice(0, 80)}`,
      },
    ];

    for (const item of candidates) {
      if (item.epochMs <= Date.now()) continue;
      const dedupKey = buildServerDedupKey("VENCIMIENTO", deadlineId, item.iso, item.tag);
      const docRef = notificationsCol.doc(dedupKey);
      const existing = await docRef.get();
      if (existing.exists) continue;
      await docRef.set({
        userId,
        dedupKey,
        category: "VENCIMIENTO",
        title: item.title,
        body: `Fuero ${afterData.fuero || "General"} · Vence ${afterData.fechaVencimiento}${graceLabel}`,
        resourceId: deadlineId,
        scheduledAtIso: item.iso,
        scheduledEpochMs: item.epochMs,
        status: "PROGRAMADA",
        sentCount: 0,
        createdAt: Timestamp.now(),
        updatedAt: Timestamp.now(),
      });
    }
  }
);

/**
 * Envío bajo demanda verificado con Firebase Auth + App Check para validar FCM en dispositivo físico.
 */
export const sendTestLegalAlert = onCall(
  {
    region: REGION,
    enforceAppCheck: true,
  },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) {
      throw new HttpsError("unauthenticated", "Se requiere autenticación con Google.");
    }

    const devicesSnap = await db
      .collection("users")
      .doc(uid)
      .collection("devices")
      .where("notificationsEnabled", "==", true)
      .get();

    const tokens = devicesSnap.docs
      .map((d) => String(d.get("fcmToken") || ""))
      .filter((t) => t.length > 10);

    if (tokens.length === 0) {
      throw new HttpsError("failed-precondition", "No hay dispositivos Android con token FCM activo.");
    }

    const eventId = `test_${uid.slice(0, 8)}_${Date.now()}`;
    const result = await messaging.sendEachForMulticast({
      tokens,
      notification: {
        title: "Corporate Gold · Prueba FCM",
        body: "Canal seguro de vencimientos procesales y audiencias operativo.",
      },
      data: {
        eventId,
        category: "ALERTA",
        title: "Corporate Gold · Prueba FCM",
        body: "Canal seguro de vencimientos procesales y audiencias operativo.",
        resourceId: "self_test",
        targetTab: "OPERATIONS",
      },
      android: {
        priority: "high",
        notification: {
          channelId: "cg_deadlines_high",
        },
      },
    });

    return {
      sent: result.successCount,
      failed: result.failureCount,
      eventId,
    };
  }
);
