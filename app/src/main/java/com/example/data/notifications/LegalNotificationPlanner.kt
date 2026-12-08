package com.example.data.notifications

import com.example.data.legal.DocumentSecurityUtils
import com.example.data.legal.SimpleDate
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

enum class LegalAlertCategory(val label: String) {
    VENCIMIENTO("Vencimiento procesal"),
    AUDIENCIA("Audiencia"),
    TAREA("Tarea jurídica"),
    ALERTA("Alerta prioritaria");

    companion object {
        fun safeFrom(raw: String): LegalAlertCategory =
            entries.firstOrNull { it.name == raw.uppercase(Locale.ROOT) } ?: ALERTA
    }
}

data class PlannedNotificationSpec(
    val dedupKey: String,
    val category: LegalAlertCategory,
    val title: String,
    val body: String,
    val resourceId: String,
    val scheduledAtIso: String,
    val scheduledEpochMs: Long
)

object LegalNotificationPlanner {

    private val ASUNCION_TZ: TimeZone = TimeZone.getTimeZone("America/Asuncion")

    fun isMapsApiKeyConfigured(rawKey: String?): Boolean {
        val cleaned = rawKey?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        val upper = cleaned.uppercase(Locale.ROOT)
        if (upper == "MY_MAPS_API_KEY" ||
            upper == "YOUR_MAPS_API_KEY" ||
            upper == "MAPS_API_KEY" ||
            upper == "NULL" ||
            upper == "PLACEHOLDER"
        ) {
            return false
        }
        return cleaned.length >= 16 && !cleaned.contains(" ")
    }

    /**
     * Construye una clave determinística segura para Firestore IDs (solo [a-zA-Z0-9_-])
     * evitando programar o entregar duplicados para el mismo evento y ventana horaria.
     */
    fun buildDedupKey(
        category: LegalAlertCategory,
        resourceId: String,
        scheduledDateTimeIso: String,
        offsetTag: String
    ): String {
        val raw = "${category.name}|${resourceId.trim()}|${scheduledDateTimeIso.trim()}|${offsetTag.trim()}"
        val hash = DocumentSecurityUtils.computeSha256Hex(raw).take(16)
        val safeCat = category.name.lowercase(Locale.ROOT)
        val safeTag = offsetTag.replace(Regex("[^a-zA-Z0-9_-]"), "").take(16).ifEmpty { "evt" }
        return "notif_${safeCat}_${safeTag}_$hash"
    }

    fun parseScheduledIsoToEpoch(isoDateTime: String, timeZone: TimeZone = ASUNCION_TZ): Long? {
        val trimmed = isoDateTime.trim()
        val datePart = trimmed.take(10)
        val date = SimpleDate.parseIsoOrPy(datePart) ?: return null

        val timeRegex = Regex("T(\\d{2}):(\\d{2})")
        val match = timeRegex.find(trimmed)
        val hour = match?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
        val minute = match?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0

        val cal = GregorianCalendar(timeZone).apply {
            clear()
            set(Calendar.YEAR, date.year)
            set(Calendar.MONTH, date.month - 1)
            set(Calendar.DAY_OF_MONTH, date.day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun buildDeadlineReminderSpecs(
        resourceId: String,
        titulo: String,
        fuero: String,
        fechaVencimientoRaw: String,
        fechaGraciaRaw: String
    ): List<PlannedNotificationSpec> {
        val targetDate = SimpleDate.parseIsoOrPy(fechaVencimientoRaw) ?: return emptyList()
        val twoDaysBefore = targetDate.plusDays(-2)
        val graceLabel = if (fechaGraciaRaw.isNotBlank()) " · Gracia 09:00: $fechaGraciaRaw" else ""

        val specs = mutableListOf<PlannedNotificationSpec>()

        val preIso = "${twoDaysBefore.formatIso()}T08:00"
        parseScheduledIsoToEpoch(preIso)?.let { epoch ->
            specs.add(
                PlannedNotificationSpec(
                    dedupKey = buildDedupKey(LegalAlertCategory.VENCIMIENTO, resourceId, preIso, "48h"),
                    category = LegalAlertCategory.VENCIMIENTO,
                    title = "Vencimiento en 48 hs: ${titulo.take(80)}",
                    body = "Fuero $fuero · Vence el ${targetDate.formatPy()}$graceLabel",
                    resourceId = resourceId,
                    scheduledAtIso = preIso,
                    scheduledEpochMs = epoch
                )
            )
        }

        val dayOfIso = "${targetDate.formatIso()}T07:30"
        parseScheduledIsoToEpoch(dayOfIso)?.let { epoch ->
            specs.add(
                PlannedNotificationSpec(
                    dedupKey = buildDedupKey(LegalAlertCategory.VENCIMIENTO, resourceId, dayOfIso, "hoy"),
                    category = LegalAlertCategory.VENCIMIENTO,
                    title = "HOY vence plazo: ${titulo.take(80)}",
                    body = "Fuero $fuero · Vencimiento ${targetDate.formatPy()}$graceLabel",
                    resourceId = resourceId,
                    scheduledAtIso = dayOfIso,
                    scheduledEpochMs = epoch
                )
            )
        }

        return specs
    }
}
