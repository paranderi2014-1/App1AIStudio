package com.example

import com.example.data.legal.DayTraceStatus
import com.example.data.legal.DeadlineCalculationOutcome
import com.example.data.legal.FueroProcesal
import com.example.data.legal.ModalidadNotificacion
import com.example.data.legal.ProceduralDeadlineEngine
import com.example.data.legal.ProceduralDeadlineRequest
import com.example.data.legal.SimpleDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProceduralDeadlineEngineTest {

    @Test
    fun `cpc 5 day deadline excludes notification day and weekend with 09h grace`() {
        // Notificado lunes 2026-08-03 -> Martes 4 (1), Mié 5 (2), Jue 6 (3), Vie 7 (4), Sáb 8 / Dom 9 inhábiles, Lun 10 (5 vence), Gracia Mar 11 09:00 hs
        val result = ProceduralDeadlineEngine.calculate(
            ProceduralDeadlineRequest(
                fuero = FueroProcesal.CIVIL_COMERCIAL,
                tipoPlazo = "Recurso de apelación",
                cantidadDias = 5,
                fechaNotificacionRaw = "2026-08-03",
                modalidadNotificacion = ModalidadNotificacion.CEDULA_O_ELECTRONICA
            )
        )
        assertTrue(result is DeadlineCalculationOutcome.Computed)
        val computed = result as DeadlineCalculationOutcome.Computed
        assertEquals(SimpleDate(2026, 8, 4), computed.fechaInicioComputo)
        assertEquals(SimpleDate(2026, 8, 10), computed.fechaVencimientoOrdinario)
        assertEquals(SimpleDate(2026, 8, 11), computed.fechaPlazoGracia)
        assertEquals(2, computed.diasExcluidos)
    }

    @Test
    fun `cpc deadline suspends during january judicial feria under COJ 362`() {
        // Notificado martes 2025-12-30, plazo 3 días: Mié 31 Dic (día 1), luego todo enero inhábil por feria, Feb 2 Lun (día 2), Feb 3 Mar (día 3 vence), Gracia Feb 4 Mié
        val result = ProceduralDeadlineEngine.calculate(
            ProceduralDeadlineRequest(
                fuero = FueroProcesal.CIVIL_COMERCIAL,
                tipoPlazo = "Traslado incidental",
                cantidadDias = 3,
                fechaNotificacionRaw = "30/12/2025",
                modalidadNotificacion = ModalidadNotificacion.CEDULA_O_ELECTRONICA,
                feriaJudicialHabilitada = false
            )
        )
        val computed = result as DeadlineCalculationOutcome.Computed
        assertEquals(SimpleDate(2025, 12, 31), computed.fechaInicioComputo)
        assertEquals(SimpleDate(2026, 2, 3), computed.fechaVencimientoOrdinario)
        assertEquals(SimpleDate(2026, 2, 4), computed.fechaPlazoGracia)
        assertTrue(computed.trace.any { it.status == DayTraceStatus.FERIA_JUDICIAL })
    }

    @Test
    fun `cpc art 149 adds one day per 50km or fraction`() {
        val result = ProceduralDeadlineEngine.calculate(
            ProceduralDeadlineRequest(
                fuero = FueroProcesal.CIVIL_COMERCIAL,
                tipoPlazo = "Contestación de demanda",
                cantidadDias = 5,
                fechaNotificacionRaw = "2026-08-03",
                modalidadNotificacion = ModalidadNotificacion.CEDULA_O_ELECTRONICA,
                aplicarAmpliacionDistancia = true,
                distanciaKm = 120 // ceil(120/50) = +3 días
            )
        )
        val computed = result as DeadlineCalculationOutcome.Computed
        assertEquals(3, computed.diasAmpliacionDistancia)
        // Lun 3 notificado -> Mar 4..Vie 7 (4) + Lun 10..Jue 13 (4) = 8 días -> vence 2026-08-13
        assertEquals(SimpleDate(2026, 8, 13), computed.fechaVencimientoOrdinario)
    }

    @Test
    fun `penal continuous days has no art 150 grace period`() {
        val result = ProceduralDeadlineEngine.calculate(
            ProceduralDeadlineRequest(
                fuero = FueroProcesal.PENAL,
                tipoPlazo = "Acusación / Etapa preparatoria",
                cantidadDias = 4,
                fechaNotificacionRaw = "2026-08-03",
                modalidadNotificacion = ModalidadNotificacion.CEDULA_O_ELECTRONICA,
                diasCorridosPenal = true
            )
        )
        val computed = result as DeadlineCalculationOutcome.Computed
        assertEquals(SimpleDate(2026, 8, 7), computed.fechaVencimientoOrdinario)
        assertNull(computed.fechaPlazoGracia)
    }

    @Test
    fun `incomplete inputs return IncompleteInput instead of silent defaults`() {
        val result = ProceduralDeadlineEngine.calculate(
            ProceduralDeadlineRequest(
                fuero = FueroProcesal.CIVIL_COMERCIAL,
                tipoPlazo = "",
                cantidadDias = 0,
                fechaNotificacionRaw = "fecha-invalida",
                modalidadNotificacion = ModalidadNotificacion.CEDULA_O_ELECTRONICA,
                aplicarAmpliacionDistancia = true,
                distanciaKm = 0
            )
        )
        assertTrue(result is DeadlineCalculationOutcome.IncompleteInput)
        val missing = (result as DeadlineCalculationOutcome.IncompleteInput).missingFields
        assertEquals(4, missing.size)
    }
}
