package com.example.data.legal

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import kotlin.math.ceil

data class SimpleDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<SimpleDate> {

    override fun compareTo(other: SimpleDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun formatIso(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun formatPy(): String = String.format(Locale.US, "%02d/%02d/%04d", day, month, year)

    fun plusDays(days: Int): SimpleDate {
        val cal = toCalendar()
        cal.add(Calendar.DAY_OF_MONTH, days)
        return fromCalendar(cal)
    }

    fun dayOfWeek(): Int = toCalendar().get(Calendar.DAY_OF_WEEK) // Calendar.SUNDAY..Calendar.SATURDAY

    fun isWeekend(): Boolean {
        val dow = dayOfWeek()
        return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
    }

    private fun toCalendar(): GregorianCalendar =
        GregorianCalendar(year, month - 1, day, 12, 0, 0).apply { isLenient = false }

    companion object {
        fun parseIsoOrPy(input: String): SimpleDate? {
            val clean = input.trim()
            val isoMatch = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").matchEntire(clean)
            if (isoMatch != null) {
                return validateAndBuild(
                    isoMatch.groupValues[1].toInt(),
                    isoMatch.groupValues[2].toInt(),
                    isoMatch.groupValues[3].toInt()
                )
            }
            val pyMatch = Regex("^(\\d{2})/(\\d{2})/(\\d{4})$").matchEntire(clean)
            if (pyMatch != null) {
                return validateAndBuild(
                    pyMatch.groupValues[3].toInt(),
                    pyMatch.groupValues[2].toInt(),
                    pyMatch.groupValues[1].toInt()
                )
            }
            return null
        }

        fun today(): SimpleDate = fromCalendar(GregorianCalendar())

        private fun validateAndBuild(year: Int, month: Int, day: Int): SimpleDate? {
            if (year !in 1950..2100 || month !in 1..12 || day !in 1..31) return null
            return try {
                val cal = GregorianCalendar(year, month - 1, day, 12, 0, 0).apply { isLenient = false }
                cal.get(Calendar.YEAR)
                SimpleDate(year, month, day)
            } catch (_: Exception) {
                null
            }
        }

        fun fromCalendar(cal: Calendar): SimpleDate = SimpleDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}

enum class FueroProcesal(val label: String, val notaRegimen: String) {
    CIVIL_COMERCIAL(
        "Civil y Comercial (CPC)",
        "Cómputo por días hábiles judiciales (Arts. 145–150 CPC) y suspensión en feria judicial de enero (COJ Arts. 362–363)."
    ),
    LABORAL(
        "Laboral (CPT)",
        "Régimen procesal del trabajo; verificar plazos especiales en audiencias y apelaciones frente al CPT."
    ),
    PENAL(
        "Penal (CPP — Días corridos/hábiles según acto)",
        "En materia penal (Ley 1286/98, Art. 129 y ss.), los plazos de horas o etapas preparatorias corren distinto y la feria no suspende garantías de detenidos."
    ),
    NINEZ(
        "Niñez y Adolescencia (CNA)",
        "Ley 1680/01: plazos breves con interés superior y atención prioritaria; verificar habilitación en feria."
    ),
    CONTENCIOSO_ADMINISTRATIVO(
        "Contencioso Administrativo",
        "Ley 1462/35 y acordadas CSJ; confirmar cómputo específico de caducidad de la acción."
    )
}

enum class ModalidadNotificacion(val label: String) {
    CEDULA_O_ELECTRONICA("Cédula / Notificación electrónica (día siguiente hábil)"),
    AUTOMATICA("Notificación automática martes/jueves (Art. 131 CPC)"),
    ULTIMA_NOTIFICACION_COMUN("Plazo común — Última notificación a las partes")
}

data class ParaguayHoliday(
    val date: SimpleDate,
    val name: String,
    val sourceRef: String
)

data class ProceduralDeadlineRequest(
    val fuero: FueroProcesal,
    val tipoPlazo: String,
    val cantidadDias: Int,
    val fechaNotificacionRaw: String,
    val modalidadNotificacion: ModalidadNotificacion,
    val esPlazoEnHoras: Boolean = false,
    val diasCorridosPenal: Boolean = false,
    val feriaJudicialHabilitada: Boolean = false,
    val distanciaKm: Int = 0,
    val aplicarAmpliacionDistancia: Boolean = false,
    val feriadosPersonalizados: List<ParaguayHoliday> = emptyList()
)

enum class DayTraceStatus(val label: String) {
    NOTIFICACION("Día de notificación (excluido)"),
    FIN_DE_SEMANA("Fin de semana (inhábil)"),
    FERIADO("Feriado nacional (inhábil)"),
    FERIA_JUDICIAL("Feria judicial enero COJ Art. 362"),
    DIA_COMPUTADO("Día computado"),
    VENCIMIENTO("Vencimiento ordinario"),
    PLAZO_GRACIA("Plazo de gracia 09:00 hs (Art. 150 CPC)")
}

data class DeadlineDayTrace(
    val date: SimpleDate,
    val dayNumber: Int?,
    val status: DayTraceStatus,
    val detail: String
)

sealed interface DeadlineCalculationOutcome {
    data class IncompleteInput(val missingFields: List<String>) : DeadlineCalculationOutcome
    data class Computed(
        val fuero: FueroProcesal,
        val tipoPlazo: String,
        val fechaNotificacion: SimpleDate,
        val fechaInicioComputo: SimpleDate,
        val fechaVencimientoOrdinario: SimpleDate,
        val horaLimiteOrdinaria: String,
        val fechaPlazoGracia: SimpleDate?,
        val horaLimiteGracia: String?,
        val diasBase: Int,
        val diasAmpliacionDistancia: Int,
        val diasExcluidos: Int,
        val fundamentosLegales: List<String>,
        val trace: List<DeadlineDayTrace>,
        val advertenciaProfesional: String
    ) : DeadlineCalculationOutcome
}

object ParaguayJudicialCalendar {
    /**
     * Feriados nacionales fijos del Paraguay y referencia oficial orientativa.
     * Movimientos por decretos de traslado o asuetos CSJ deben confirmarse en gacetaoficial.gov.py y pj.gov.py/acordadas-digitales.
     */
    fun getHolidaysForYear(year: Int): List<ParaguayHoliday> {
        val list = mutableListOf(
            ParaguayHoliday(SimpleDate(year, 1, 1), "Año Nuevo", "Ley de Feriados / Gaceta Oficial"),
            ParaguayHoliday(SimpleDate(year, 3, 1), "Día de los Héroes", "Ley 1723/01 y decretos vigentes"),
            ParaguayHoliday(SimpleDate(year, 5, 1), "Día del Trabajador", "Ley 213/93 y calendario oficial"),
            ParaguayHoliday(SimpleDate(year, 5, 14), "Independencia Nacional", "Calendario oficial República del Paraguay"),
            ParaguayHoliday(SimpleDate(year, 5, 15), "Independencia Nacional", "Calendario oficial República del Paraguay"),
            ParaguayHoliday(SimpleDate(year, 6, 12), "Paz del Chaco", "Calendario oficial República del Paraguay"),
            ParaguayHoliday(SimpleDate(year, 8, 15), "Fundación de Asunción", "Calendario oficial República del Paraguay"),
            ParaguayHoliday(SimpleDate(year, 9, 29), "Victoria de Boquerón", "Calendario oficial República del Paraguay"),
            ParaguayHoliday(SimpleDate(year, 12, 8), "Virgen de Caacupé", "Calendario oficial República del Paraguay"),
            ParaguayHoliday(SimpleDate(year, 12, 25), "Navidad", "Calendario oficial República del Paraguay")
        )
        // Jueves y Viernes Santo (algoritmo astronómico gregoriano para Semana Santa)
        val easter = computeGregorianEaster(year)
        list.add(ParaguayHoliday(easter.plusDays(-3), "Jueves Santo", "Calendario litúrgico oficial"))
        list.add(ParaguayHoliday(easter.plusDays(-2), "Viernes Santo", "Calendario litúrgico oficial"))
        return list
    }

    fun isJanuaryJudicialFeria(date: SimpleDate): Boolean = date.month == 1

    private fun computeGregorianEaster(year: Int): SimpleDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return SimpleDate(year, month, day)
    }
}

object ProceduralDeadlineEngine {

    fun calculate(request: ProceduralDeadlineRequest): DeadlineCalculationOutcome {
        val missing = mutableListOf<String>()
        if (request.tipoPlazo.isBlank()) missing.add("Tipo de plazo procesal")
        if (request.cantidadDias <= 0) missing.add("Cantidad de días del plazo (> 0)")
        val notifDate = SimpleDate.parseIsoOrPy(request.fechaNotificacionRaw)
        if (notifDate == null) missing.add("Fecha de notificación válida (AAAA-MM-DD o DD/MM/AAAA)")
        if (request.aplicarAmpliacionDistancia && request.distanciaKm <= 0) {
            missing.add("Distancia en kilómetros (> 0 km) para ampliación del Art. 149 CPC")
        }
        if (missing.isNotEmpty() || notifDate == null) {
            return DeadlineCalculationOutcome.IncompleteInput(missing)
        }

        // Reglas de ampliación por distancia (Art. 149 CPC: 1 día por cada 50 km o fracción)
        val extraDistanceDays = if (request.aplicarAmpliacionDistancia &&
            (request.fuero == FueroProcesal.CIVIL_COMERCIAL || request.fuero == FueroProcesal.LABORAL) &&
            request.distanciaKm > 0
        ) {
            ceil(request.distanciaKm / 50.0).toInt()
        } else {
            0
        }

        val totalTargetDays = request.cantidadDias + extraDistanceDays
        val useContinuousDays = request.fuero == FueroProcesal.PENAL && request.diasCorridosPenal
        val skipFeria = !request.feriaJudicialHabilitada && !useContinuousDays

        val holidayCache = mutableMapOf<Int, Map<SimpleDate, ParaguayHoliday>>()
        fun findHoliday(date: SimpleDate): ParaguayHoliday? {
            val custom = request.feriadosPersonalizados.firstOrNull { it.date == date }
            if (custom != null) return custom
            val map = holidayCache.getOrPut(date.year) {
                ParaguayJudicialCalendar.getHolidaysForYear(date.year).associateBy { it.date }
            }
            return map[date]
        }

        fun isInhabil(date: SimpleDate): Pair<DayTraceStatus, String>? {
            if (useContinuousDays) return null
            if (date.isWeekend()) return DayTraceStatus.FIN_DE_SEMANA to "Sábado o domingo (inhábil)"
            val holiday = findHoliday(date)
            if (holiday != null) return DayTraceStatus.FERIADO to "${holiday.name} (${holiday.sourceRef})"
            if (skipFeria && ParaguayJudicialCalendar.isJanuaryJudicialFeria(date)) {
                return DayTraceStatus.FERIA_JUDICIAL to "Feria judicial de enero (COJ Arts. 362–363)"
            }
            return null
        }

        val trace = mutableListOf<DeadlineDayTrace>()
        trace.add(
            DeadlineDayTrace(
                date = notifDate,
                dayNumber = null,
                status = DayTraceStatus.NOTIFICACION,
                detail = "${request.modalidadNotificacion.label} — Día de notificación excluido (Art. 147 CPC)"
            )
        )

        var cursor = notifDate.plusDays(1)
        var computedCount = 0
        var excludedCount = 0
        var startDate: SimpleDate? = null
        var expiryDate = cursor

        // Guard loop limit (3 years max)
        var safety = 0
        while (computedCount < totalTargetDays && safety < 1100) {
            safety++
            val inhabilReason = isInhabil(cursor)
            if (inhabilReason != null) {
                excludedCount++
                trace.add(
                    DeadlineDayTrace(
                        date = cursor,
                        dayNumber = null,
                        status = inhabilReason.first,
                        detail = inhabilReason.second
                    )
                )
            } else {
                computedCount++
                if (startDate == null) startDate = cursor
                val isLast = computedCount == totalTargetDays
                if (isLast) {
                    expiryDate = cursor
                }
                trace.add(
                    DeadlineDayTrace(
                        date = cursor,
                        dayNumber = computedCount,
                        status = if (isLast) DayTraceStatus.VENCIMIENTO else DayTraceStatus.DIA_COMPUTADO,
                        detail = if (isLast) {
                            "Día $computedCount/$totalTargetDays — Vencimiento ordinario"
                        } else {
                            "Día hábil $computedCount de $totalTargetDays"
                        }
                    )
                )
            }
            cursor = cursor.plusDays(1)
        }

        // En días corridos penales si cae en día inhábil pasa al siguiente día hábil
        if (useContinuousDays) {
            while (expiryDate.isWeekend() || findHoliday(expiryDate) != null) {
                excludedCount++
                expiryDate = expiryDate.plusDays(1)
                trace.add(
                    DeadlineDayTrace(
                        date = expiryDate,
                        dayNumber = totalTargetDays,
                        status = DayTraceStatus.VENCIMIENTO,
                        detail = "Prórroga al siguiente día hábil"
                    )
                )
            }
        }

        // Plazo de gracia del Art. 150 CPC: hasta las 09:00 hs del día hábil inmediato siguiente
        val graceDate: SimpleDate? = if (!request.esPlazoEnHoras &&
            request.fuero != FueroProcesal.PENAL
        ) {
            var gCursor = expiryDate.plusDays(1)
            var gSafety = 0
            while (gSafety < 90) {
                gSafety++
                val inhabilReason = isInhabil(gCursor)
                if (inhabilReason == null) break
                trace.add(
                    DeadlineDayTrace(
                        date = gCursor,
                        dayNumber = null,
                        status = inhabilReason.first,
                        detail = "${inhabilReason.second} (antes de plazo de gracia)"
                    )
                )
                gCursor = gCursor.plusDays(1)
            }
            trace.add(
                DeadlineDayTrace(
                    date = gCursor,
                    dayNumber = null,
                    status = DayTraceStatus.PLAZO_GRACIA,
                    detail = "Presentación hasta las 09:00 hs del día hábil siguiente (Art. 150 CPC)"
                )
            )
            gCursor
        } else {
            null
        }

        val fundamentos = buildList {
            when (request.fuero) {
                FueroProcesal.CIVIL_COMERCIAL -> {
                    add("CPC Art. 145 (Carácter perentorio e improrrogable de los plazos legales y judiciales)")
                    add("CPC Art. 146 (Plazo supletorio de cinco días cuando la ley no fijare otro)")
                    add("CPC Art. 147 (Cómputo: exclusión del día de notificación y días inhábiles)")
                    if (extraDistanceDays > 0) {
                        add("CPC Art. 149 (Ampliación por distancia: +$extraDistanceDays día(s) para ${request.distanciaKm} km)")
                    }
                    add("CPC Art. 150 (Plazo de gracia: presentación válida hasta las 09:00 hs del día hábil siguiente)")
                }
                FueroProcesal.LABORAL -> {
                    add("Código Procesal del Trabajo — Cómputo de plazos hábiles y remisión supletoria CPC Art. 147 y Art. 150")
                }
                FueroProcesal.PENAL -> {
                    add("CPP Ley 1286/98 — Reglas especiales de cómputo penal (verificar si el acto corre en días corridos u hábiles y régimen de feria)")
                }
                FueroProcesal.NINEZ -> {
                    add("CNA Ley 1680/01 — Plazos especiales de niñez y adolescencia con prioridad procesal")
                }
                FueroProcesal.CONTENCIOSO_ADMINISTRATIVO -> {
                    add("Ley 1462/35 y Acordadas CSJ — Verificar plazos de caducidad frente a resoluciones administrativas")
                }
            }
            if (!request.feriaJudicialHabilitada && !useContinuousDays) {
                add("COJ Arts. 362–363 (Feria Judicial de enero excluida, salvo habilitación expresa de feria)")
            }
            add("Nota sobre CPC Art. 148: regula exclusivamente la abreviación convencional de plazos por acuerdo de partes, no el cómputo general.")
        }

        return DeadlineCalculationOutcome.Computed(
            fuero = request.fuero,
            tipoPlazo = request.tipoPlazo,
            fechaNotificacion = notifDate,
            fechaInicioComputo = startDate ?: notifDate.plusDays(1),
            fechaVencimientoOrdinario = expiryDate,
            horaLimiteOrdinaria = "Horario judicial / Expediente Electrónico CSJ hasta las 23:59 (verificar acordada vigente para escritos digitales)",
            fechaPlazoGracia = graceDate,
            horaLimiteGracia = graceDate?.let { "09:00 hs del día hábil siguiente (Art. 150 CPC)" },
            diasBase = request.cantidadDias,
            diasAmpliacionDistancia = extraDistanceDays,
            diasExcluidos = excludedCount,
            fundamentosLegales = fundamentos,
            trace = trace,
            advertenciaProfesional = "ASISTENCIA PROFESIONAL OBLIGATORIA: Este cálculo es orientativo. Antes de actuar, el abogado responsable debe cotejar asuetos extraordinarios de la CSJ, suspensiones de plazos por acordada, reglas de notificación electrónica y posibles reformas normativas."
        )
    }
}
