package com.example

import com.example.data.notifications.LegalAlertCategory
import com.example.data.notifications.LegalNotificationPlanner
import com.example.data.remote.FirebaseMfaManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalNotificationPlannerTest {

    @Test
    fun `maps api key validation rejects placeholders and accepts real keys`() {
        assertFalse(LegalNotificationPlanner.isMapsApiKeyConfigured(""))
        assertFalse(LegalNotificationPlanner.isMapsApiKeyConfigured("MY_MAPS_API_KEY"))
        assertFalse(LegalNotificationPlanner.isMapsApiKeyConfigured("YOUR_MAPS_API_KEY"))
        assertFalse(LegalNotificationPlanner.isMapsApiKeyConfigured("short"))
        assertTrue(LegalNotificationPlanner.isMapsApiKeyConfigured("AIzaSyDummyValidFormatKeyForTest123"))
    }

    @Test
    fun `dedupKey is deterministic, Firestore-ID safe, and distinct across offsets`() {
        val k1 = LegalNotificationPlanner.buildDedupKey(
            category = LegalAlertCategory.VENCIMIENTO,
            resourceId = "dl_123",
            scheduledDateTimeIso = "2027-02-02T08:00",
            offsetTag = "48h"
        )
        val k2 = LegalNotificationPlanner.buildDedupKey(
            category = LegalAlertCategory.VENCIMIENTO,
            resourceId = "dl_123",
            scheduledDateTimeIso = "2027-02-02T08:00",
            offsetTag = "48h"
        )
        val k3 = LegalNotificationPlanner.buildDedupKey(
            category = LegalAlertCategory.VENCIMIENTO,
            resourceId = "dl_123",
            scheduledDateTimeIso = "2027-02-04T07:30",
            offsetTag = "hoy"
        )

        assertEquals(k1, k2)
        assertNotEquals(k1, k3)
        assertTrue(k1.matches(Regex("^[a-zA-Z0-9_-]{1,128}$")))
    }

    @Test
    fun `deadline reminders generate 48h prior and day-of specs in Paraguay timezone`() {
        val specs = LegalNotificationPlanner.buildDeadlineReminderSpecs(
            resourceId = "dl_civil_01",
            titulo = "Contestación de demanda",
            fuero = "Civil y Comercial",
            fechaVencimientoRaw = "2027-02-04",
            fechaGraciaRaw = "05/02/2027 09:00"
        )
        assertEquals(2, specs.size)
        assertEquals("2027-02-02T08:00", specs[0].scheduledAtIso)
        assertEquals("2027-02-04T07:30", specs[1].scheduledAtIso)
        assertTrue(specs[0].scheduledEpochMs < specs[1].scheduledEpochMs)
        assertNotNull(LegalNotificationPlanner.parseScheduledIsoToEpoch("2027-02-04T07:30"))
    }

    @Test
    fun `e164 phone validator validates Paraguay and rejects invalid formats`() {
        assertTrue(FirebaseMfaManager.isValidE164Phone("+595981123456"))
        assertTrue(FirebaseMfaManager.isValidE164Phone(FirebaseMfaManager.normalizePhoneInput("+595 981-123456")))
        assertFalse(FirebaseMfaManager.isValidE164Phone("0981123456"))
        assertFalse(FirebaseMfaManager.isValidE164Phone("+0981"))
    }
}
