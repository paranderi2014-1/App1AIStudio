package com.example

import com.example.data.legal.DocumentSecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentSecurityUtilsTest {

    @Test
    fun `sha256 digest is deterministic 64 hex chars`() {
        val h1 = DocumentSecurityUtils.computeSha256Hex("Ley 1680/01 Art. 29 Paraguay")
        val h2 = DocumentSecurityUtils.computeSha256Hex("Ley 1680/01 Art. 29 Paraguay")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
    }

    @Test
    fun `anonymization masks paraguayan CI, RUC, email, phone and minor identity under Art 29 CNA`() {
        val raw = "Comparece el niño Juan Carlos Benítez con C.I. N° 4.123.456, RUC 80012345-7, tel 0981 234 567 y correo abogado@estudio.com.py."
        val clean = DocumentSecurityUtils.anonymizeSensitiveLegalText(raw, protectMinors = true)
        assertFalse(clean.contains("Juan Carlos Benítez"))
        assertFalse(clean.contains("4.123.456"))
        assertFalse(clean.contains("80012345-7"))
        assertFalse(clean.contains("0981 234 567"))
        assertFalse(clean.contains("abogado@estudio.com.py"))
        assertTrue(clean.contains("[IDENTIDAD_RESERVADA_ART29_CNA]"))
        assertTrue(clean.contains("[CI_ANONIMIZADA]"))
    }

    @Test
    fun `publication gate blocks publishing if any mandatory safeguard is missing`() {
        val blocked = DocumentSecurityUtils.evaluatePublicationGate(
            reviewerName = "",
            reviewDate = "2026-12-08",
            sha256 = "abc123",
            captureDate = "2026-12-08",
            sourceUrl = "ftp://invalid",
            relationsResolved = false,
            anonymizationValidated = false
        )
        assertFalse(blocked.canPublish)
        assertEquals(5, blocked.missingRequirements.size)

        val validSha = DocumentSecurityUtils.computeSha256Hex("Contenido oficial verificado")
        val allowed = DocumentSecurityUtils.evaluatePublicationGate(
            reviewerName = "Dr. Matrícula CSJ 1234",
            reviewDate = "2026-12-08",
            sha256 = validSha,
            captureDate = "2026-12-08",
            sourceUrl = "https://www.gacetaoficial.gov.py/",
            relationsResolved = true,
            anonymizationValidated = true
        )
        assertTrue(allowed.canPublish)
        assertTrue(allowed.missingRequirements.isEmpty())
    }
}
