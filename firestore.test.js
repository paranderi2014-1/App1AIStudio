const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_py_123";
const BOB_UID = "bob_py_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any Corporate Gold collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("cases").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("deadlines").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("auditLogs").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cases").doc("case_1").set({
      userId: ALICE_UID,
      caratula: "Prueba sin sesión",
      expedienteNro: "100/2026",
      fuero: "Civil y Comercial",
      juzgado: "1° Turno",
      circunscripcion: "Capital",
      estado: "ACTIVO",
      riesgoNivel: "MEDIO",
      involucraNinez: false,
      resumen: "Resumen",
      siguientePaso: "Contestar",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can manage conversations with expanded Corporate Gold modes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_cg_1");

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Estrategia de Nulidad Contractual",
      fuero: "Civil y Comercial",
      mode: "RESPUESTA_FUNDAMENTADA",
      lastPreview: "Art. 357 Código Civil...",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    convRef.update({
      mode: "INVESTIGACION_PROFUNDA",
      messageCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    convRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create and update private cases and procedural deadlines; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const caseRef = aliceDb.collection("users").doc(ALICE_UID).collection("cases").doc("case_01");
  await assertSucceeds(
    caseRef.set({
      userId: ALICE_UID,
      caratula: "A.B. c/ C.D. s/ Indemnización de Daños",
      expedienteNro: "452/2026",
      fuero: "Civil y Comercial",
      juzgado: "Juzgado de 1a Instancia 3er Turno",
      circunscripcion: "1ª Circunscripción — Capital",
      estado: "ACTIVO",
      riesgoNivel: "ALTO",
      involucraNinez: false,
      resumen: "Demanda ordinaria en etapa probatoria.",
      siguientePaso: "Ofrecer prueba pericial contable.",
      createdAt: now,
      updatedAt: now,
    })
  );

  const deadlineRef = aliceDb.collection("users").doc(ALICE_UID).collection("deadlines").doc("dl_01");
  await assertSucceeds(
    deadlineRef.set({
      userId: ALICE_UID,
      caseId: "case_01",
      titulo: "Contestación de demanda ordinaria",
      fuero: "Civil y Comercial",
      tipoPlazo: "18 días hábiles (Art. 222 CPC)",
      fechaNotificacion: "2026-12-08",
      fechaVencimiento: "2027-02-04",
      fechaGracia: "2027-02-05 09:00 hs (Art. 150 CPC)",
      fundamentoLegal: "CPC Arts. 147, 150 y COJ Arts. 362-363",
      estado: "PENDIENTE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read/write/delete must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cases").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cases").doc("case_01").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("deadlines").doc("dl_01").delete());
});

test("Corpus validation records enforce publication gate fields and audit logs are update-immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const reviewRef = aliceDb.collection("users").doc(ALICE_UID).collection("corpusReviews").doc("rev_01");
  await assertSucceeds(
    reviewRef.set({
      userId: ALICE_UID,
      documentId: "ley_1680_01",
      documentTitle: "Código de la Niñez y la Adolescencia (Ley 1680/01)",
      estadoNormativo: "vigente_con_modificaciones",
      estadoEditorial: "publicado",
      revisorNombre: "Abg. Alicia Pérez",
      sha256: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      fuenteUrl: "https://www.bacn.gov.py/leyes-paraguayas",
      observaciones: "Cotejado Art. 29 conforme Ley 6083/2018.",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Missing sha256 (<16 chars) rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("corpusReviews").doc("rev_bad").set({
      userId: ALICE_UID,
      documentId: "ley_x",
      documentTitle: "Norma sin huella",
      estadoNormativo: "vigente",
      estadoEditorial: "publicado",
      revisorNombre: "Revisor",
      sha256: "123",
      fuenteUrl: "https://www.bacn.gov.py/",
      observaciones: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Audit logs: create succeeds, update is strictly forbidden
  const auditRef = aliceDb.collection("users").doc(ALICE_UID).collection("auditLogs").doc("log_01");
  await assertSucceeds(
    auditRef.set({
      userId: ALICE_UID,
      accion: "OCR_ANALISIS_EXPEDIENTE",
      modulo: "Analizador",
      detalle: "Análisis de documento con anonimización activa",
      recursoId: "doc_123",
      estado: "OK",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    auditRef.update({
      detalle: "Intento de alterar registro de auditoría",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can register FCM device and schedule deduplicated notifications; cross-user and spoofing denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const devRef = aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("and_device_01");
  await assertSucceeds(
    devRef.set({
      userId: ALICE_UID,
      deviceId: "and_device_01",
      fcmToken: "fcm_token_sample_xyz_123456",
      platform: "ANDROID",
      appVersion: "1.0",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update token keeping immutable userId/deviceId/createdAt
  await assertSucceeds(
    devRef.update({
      fcmToken: "fcm_token_rotated_987654",
      notificationsEnabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read on device denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());

  // Scheduled notification with deterministic dedupKey
  const notifId = "notif_vencimiento_48h_abc12345";
  const notifRef = aliceDb.collection("users").doc(ALICE_UID).collection("scheduledNotifications").doc(notifId);
  await assertSucceeds(
    notifRef.set({
      userId: ALICE_UID,
      dedupKey: notifId,
      category: "VENCIMIENTO",
      title: "Vencimiento en 48 hs: Contestación",
      body: "Fuero Civil CPC · Gracia 09:00",
      resourceId: "dl_01",
      scheduledAtIso: "2027-02-02T08:00",
      scheduledEpochMs: 1801555200000,
      status: "PROGRAMADA",
      sentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Client cannot spoof sentCount on update
  await assertFails(
    notifRef.update({
      sentCount: 1,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Owner can cancel notification
  await assertSucceeds(
    notifRef.update({
      status: "CANCELADA",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scheduledNotifications").doc("notif_bad").set({
      userId: ALICE_UID,
      dedupKey: "notif_bad",
      category: "ALERTA",
      title: "Alerta ajena",
      body: "No permitido",
      resourceId: "x",
      scheduledAtIso: "2027-02-02T08:00",
      scheduledEpochMs: 1801555200000,
      status: "PROGRAMADA",
      sentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

