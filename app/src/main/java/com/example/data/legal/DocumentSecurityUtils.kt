package com.example.data.legal

import java.security.MessageDigest

data class PublicationGateResult(
    val canPublish: Boolean,
    val missingRequirements: List<String>
)

object DocumentSecurityUtils {

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeSha256Hex(text: String): String =
        computeSha256Hex(text.toByteArray(Charsets.UTF_8))

    /**
     * Anonimización preventiva para cumplimiento de Ley 1680/01 Art. 29 (texto Ley 6083/2018)
     * y salvaguarda prudencial de datos personales (Ley 7593/2025).
     */
    fun anonymizeSensitiveLegalText(
        rawText: String,
        protectMinors: Boolean = true
    ): String {
        var sanitized = rawText
        // Redactar cédulas de identidad paraguayas (C.I. N° 1.234.567 / CI 1234567) y RUC
        sanitized = sanitized.replace(
            Regex("(?i)(C\\.?\\s*I\\.?\\s*(?:N[°º]?\\s*)?[:.]?\\s*)\\d{1,3}(?:[.,]\\d{3}){1,2}"),
            "$1[CI_ANONIMIZADA]"
        )
        sanitized = sanitized.replace(
            Regex("(?i)(RUC\\s*[:.]?\\s*)\\d{5,9}-\\d"),
            "$1[RUC_ANONIMIZADO]"
        )
        // Redactar correos electrónicos y teléfonos paraguayos
        sanitized = sanitized.replace(
            Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"),
            "[EMAIL_ANONIMIZADO]"
        )
        sanitized = sanitized.replace(
            Regex("(?:\\+595|09\\d{2})[\\s-]?\\d{3}[\\s-]?\\d{3,4}"),
            "[TELEFONO_ANONIMIZADO]"
        )
        if (protectMinors) {
            // Anonimizar referencias explícitas tras "niño/a", "adolescente", "menor"
            sanitized = sanitized.replace(
                Regex("(?i)(niñ[oa]|adolescente|menor(?: de edad)?)\\s+([A-ZÁÉÍÓÚÑ][a-záéíóúñ]+(?:\\s+[A-ZÁÉÍÓÚÑ][a-záéíóúñ]+){1,3})"),
                "$1 [IDENTIDAD_RESERVADA_ART29_CNA]"
            )
        }
        return sanitized
    }

    /**
     * Compuerta de publicación obligatoria (Sección 7.1 del documento maestro).
     * Bloquea la publicación en Biblioteca Jurídica si falta cualquier requisito esencial.
     */
    fun evaluatePublicationGate(
        reviewerName: String,
        reviewDate: String,
        sha256: String,
        captureDate: String,
        sourceUrl: String,
        relationsResolved: Boolean,
        anonymizationValidated: Boolean
    ): PublicationGateResult {
        val missing = mutableListOf<String>()
        if (reviewerName.isBlank()) missing.add("Nombre del abogado revisor")
        if (reviewDate.isBlank()) missing.add("Fecha de revisión editorial")
        if (sha256.trim().length < 32) missing.add("Huella SHA-256 verificable del archivo/texto")
        if (captureDate.isBlank()) missing.add("Fecha de captura documental")
        if (!sourceUrl.startsWith("https://") && !sourceUrl.startsWith("http://") && !sourceUrl.startsWith("local://")) {
            missing.add("Procedencia verificable (URL oficial o referencia de archivo)")
        }
        if (!relationsResolved) missing.add("Resolución de relaciones normativas")
        if (!anonymizationValidated) missing.add("Validación de anonimización / privacidad (Art. 29 CNA / datos personales)")

        return PublicationGateResult(
            canPublish = missing.isEmpty(),
            missingRequirements = missing
        )
    }
}
