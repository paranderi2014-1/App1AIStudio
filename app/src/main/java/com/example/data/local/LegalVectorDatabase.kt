package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.legal.DocumentSecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.Normalizer
import kotlin.math.sqrt

@Entity(tableName = "legal_chunks")
data class LegalChunkEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val documentTitle: String,
    val fuero: String,
    val articleRef: String,
    val sourceName: String,
    val sourceUrl: String,
    val content: String,
    val customDoc: Boolean,
    val embeddingSerialized: String,
    val createdAtEpochMs: Long,
    // Metadatos jurídicos Sección 7 (Corporate Gold)
    val normType: String = "Norma",
    val normNumber: String = "",
    val normYear: String = "",
    val issuingOrgan: String = "",
    val prelacionLevel: Int = 3, // CN Art. 137: 1=Constitución, 2=Tratados, 3=Leyes, 4=Decretos/Acordadas/Resoluciones, 5=Ordenanzas/Estatutos
    val normativeStatus: String = "por_verificar",
    val editorialStatus: String = "en_revision",
    val isLegislativeProject: Boolean = false,
    val publicationDate: String = "",
    val effectiveDate: String = "",
    val effectiveEstimated: Boolean = false,
    val captureDate: String = "",
    val verificationDate: String = "",
    val verifiedBy: String = "",
    val sha256: String = "",
    val versionLabel: String = "Texto base",
    val historicalText: String = "",
    val amendmentNote: String = "",
    val relationsSummary: String = "",
    val requiresMinorAnonymization: Boolean = false
)

data class VectorSearchMatch(
    val chunk: LegalChunkEntity,
    val score: Float
)

@Dao
interface LegalChunkDao {
    @Query("SELECT * FROM legal_chunks ORDER BY customDoc DESC, prelacionLevel ASC, createdAtEpochMs DESC")
    fun observeAllChunks(): Flow<List<LegalChunkEntity>>

    @Query("SELECT * FROM legal_chunks")
    suspend fun getAllChunksOnce(): List<LegalChunkEntity>

    @Query("SELECT COUNT(*) FROM legal_chunks")
    suspend fun countChunks(): Int

    @Query("SELECT * FROM legal_chunks WHERE id = :chunkId LIMIT 1")
    suspend fun getById(chunkId: String): LegalChunkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(chunks: List<LegalChunkEntity>)

    @Query(
        """
        UPDATE legal_chunks
        SET normativeStatus = :normativeStatus,
            editorialStatus = :editorialStatus,
            verificationDate = :verificationDate,
            verifiedBy = :verifiedBy,
            relationsSummary = :relationsSummary
        WHERE id = :chunkId
        """
    )
    suspend fun updateHumanValidation(
        chunkId: String,
        normativeStatus: String,
        editorialStatus: String,
        verificationDate: String,
        verifiedBy: String,
        relationsSummary: String
    )

    @Query("DELETE FROM legal_chunks WHERE documentId = :documentId AND customDoc = 1")
    suspend fun deleteCustomDocument(documentId: String)
}

@Database(entities = [LegalChunkEntity::class], version = 2, exportSchema = false)
abstract class LegalVectorDatabase : RoomDatabase() {
    abstract fun legalChunkDao(): LegalChunkDao

    companion object {
        @Volatile
        private var INSTANCE: LegalVectorDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN normType TEXT NOT NULL DEFAULT 'Norma'")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN normNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN normYear TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN issuingOrgan TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN prelacionLevel INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN normativeStatus TEXT NOT NULL DEFAULT 'por_verificar'")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN editorialStatus TEXT NOT NULL DEFAULT 'en_revision'")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN isLegislativeProject INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN publicationDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN effectiveDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN effectiveEstimated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN captureDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN verificationDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN verifiedBy TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN sha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN versionLabel TEXT NOT NULL DEFAULT 'Texto base'")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN historicalText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN amendmentNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN relationsSummary TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE legal_chunks ADD COLUMN requiresMinorAnonymization INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): LegalVectorDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LegalVectorDatabase::class.java,
                    "lexiapy_vector_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object VectorMath {
    private const val DIMENSIONS = 128

    private val stopWords = setOf(
        "el", "la", "los", "las", "de", "del", "en", "y", "o", "a", "un", "una",
        "por", "para", "con", "sin", "sobre", "entre", "que", "se", "su", "sus",
        "al", "lo", "como", "mas", "pero", "si", "no", "es", "son", "ser", "esta"
    )

    fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun tokenize(input: String): List<String> {
        return normalizeText(input)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in stopWords }
    }

    fun embed(text: String): FloatArray {
        val vec = FloatArray(DIMENSIONS)
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return vec

        for (i in tokens.indices) {
            val token = tokens[i]
            addHashedFeature(vec, token, 1.5f)
            if (token.length >= 5) {
                for (j in 0..token.length - 3) {
                    val trigram = token.substring(j, j + 3)
                    addHashedFeature(vec, trigram, 0.45f)
                }
            }
            if (i + 1 < tokens.size) {
                addHashedFeature(vec, "${token}_${tokens[i + 1]}", 1.2f)
            }
        }

        var norm = 0f
        for (v in vec) norm += v * v
        val denom = sqrt(norm)
        if (denom > 1e-6f) {
            for (i in vec.indices) vec[i] /= denom
        }
        return vec
    }

    private fun addHashedFeature(vec: FloatArray, feature: String, weight: Float) {
        val h1 = feature.hashCode()
        val idx = ((h1 and 0x7FFFFFFF) % DIMENSIONS)
        val sign = if ((h1 ushr 31) == 0) 1f else -1f
        vec[idx] += sign * weight
    }

    fun serialize(vec: FloatArray): String = vec.joinToString(",") { "%.5f".format(it) }

    fun deserialize(raw: String): FloatArray {
        if (raw.isBlank()) return FloatArray(DIMENSIONS)
        val parts = raw.split(",")
        return FloatArray(DIMENSIONS) { idx ->
            parts.getOrNull(idx)?.toFloatOrNull() ?: 0f
        }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        val len = minOf(a.size, b.size)
        var dot = 0f
        for (i in 0 until len) dot += a[i] * b[i]
        return dot.coerceIn(-1f, 1f)
    }
}

class LegalVectorRepository(private val database: LegalVectorDatabase) {
    private val dao = database.legalChunkDao()

    fun observeAllChunks(): Flow<List<LegalChunkEntity>> = dao.observeAllChunks()

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val seeds = buildSeedCorpus()
        val existing = dao.getAllChunksOnce()
        if (existing.isEmpty()) {
            dao.insertAll(seeds)
        } else {
            // Añadir nuevos registros del corpus semilla sin sobrescribir documentos propios ni validaciones humanas existentes
            val existingIds = existing.map { it.id }.toSet()
            val missing = seeds.filter { it.id !in existingIds }
            if (missing.isNotEmpty()) {
                dao.insertAll(missing)
            }
        }
    }

    suspend fun searchHybrid(
        query: String,
        expandedTerms: String = "",
        fueroFilter: String = "Todos",
        statusFilter: String = "Todos",
        onlyCustom: Boolean = false,
        onlyProjects: Boolean = false,
        includeProjects: Boolean = true,
        limit: Int = 18
    ): List<VectorSearchMatch> = withContext(Dispatchers.IO) {
        ensureSeeded()
        val all = dao.getAllChunksOnce().filter { chunk ->
            val fueroOk = fueroFilter == "Todos" || chunk.fuero.equals(fueroFilter, ignoreCase = true)
            val statusOk = statusFilter == "Todos" || chunk.normativeStatus.equals(statusFilter, ignoreCase = true)
            val customOk = !onlyCustom || chunk.customDoc
            val projectOk = when {
                onlyProjects -> chunk.isLegislativeProject
                !includeProjects -> !chunk.isLegislativeProject
                else -> true
            }
            fueroOk && statusOk && customOk && projectOk
        }
        if (query.isBlank()) {
            return@withContext all.take(limit).map { VectorSearchMatch(it, 1.0f) }
        }

        val combinedQuery = if (expandedTerms.isBlank()) query else "$query $expandedTerms"
        val queryVec = VectorMath.embed(combinedQuery)
        val queryTokens = VectorMath.tokenize(query).toSet()
        val normalizedQuery = VectorMath.normalizeText(query)

        all.map { chunk ->
            val chunkVec = VectorMath.deserialize(chunk.embeddingSerialized)
            val cosine = VectorMath.cosineSimilarity(queryVec, chunkVec).coerceAtLeast(0f)

            val searchable = VectorMath.normalizeText(
                "${chunk.documentTitle} ${chunk.articleRef} ${chunk.normNumber} ${chunk.relationsSummary} ${chunk.content}"
            )
            val exactPhraseBoost = if (searchable.contains(normalizedQuery)) 0.35f else 0f
            val overlapCount = queryTokens.count { searchable.contains(it) }
            val lexicalScore = if (queryTokens.isNotEmpty()) overlapCount.toFloat() / queryTokens.size else 0f

            val totalScore = (cosine * 0.58f + lexicalScore * 0.32f + exactPhraseBoost).coerceIn(0f, 1f)
            VectorSearchMatch(chunk, totalScore)
        }
            .filter { it.score > 0.08f }
            .sortedByDescending { it.score }
            .take(limit)
    }

    suspend fun indexCustomDocument(
        documentId: String,
        title: String,
        fuero: String,
        rawText: String,
        sourceLabel: String = "Documento del Usuario",
        isLegislativeProject: Boolean = false,
        requiresMinorAnonymization: Boolean = false
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val cleanText = rawText.trim()
        require(cleanText.isNotEmpty()) { "El documento no contiene texto legible." }

        val sha256 = DocumentSecurityUtils.computeSha256Hex(cleanText)
        val captureDate = com.example.data.legal.SimpleDate.today().formatIso()
        val blocks = splitIntoLegalChunks(cleanText)
        val now = System.currentTimeMillis()
        val entities = blocks.mapIndexed { idx, (articleHint, chunkBody) ->
            val embedSource = "$title $fuero $articleHint $chunkBody"
            val vec = VectorMath.embed(embedSource)
            LegalChunkEntity(
                id = "${documentId}_chunk_${idx + 1}",
                documentId = documentId,
                documentTitle = title,
                fuero = fuero,
                articleRef = articleHint.ifBlank { "Sección ${idx + 1}" },
                sourceName = sourceLabel,
                sourceUrl = "local://document/$documentId",
                content = chunkBody,
                customDoc = true,
                embeddingSerialized = VectorMath.serialize(vec),
                createdAtEpochMs = now + idx,
                normType = if (isLegislativeProject) "Proyecto de Ley" else "Documento Adjunto",
                prelacionLevel = if (isLegislativeProject) 5 else 4,
                // Regla Sección 5.1: Todo documento nuevo inicia como por_verificar y borrador hasta validación humana
                normativeStatus = "por_verificar",
                editorialStatus = "borrador",
                isLegislativeProject = isLegislativeProject,
                captureDate = captureDate,
                sha256 = sha256,
                versionLabel = "Ingesta inicial",
                requiresMinorAnonymization = requiresMinorAnonymization
            )
        }
        dao.insertAll(entities)
        entities.size to sha256
    }

    suspend fun applyHumanValidation(
        chunkId: String,
        normativeStatus: String,
        editorialStatus: String,
        verifiedBy: String,
        relationsSummary: String
    ) = withContext(Dispatchers.IO) {
        val date = com.example.data.legal.SimpleDate.today().formatIso()
        dao.updateHumanValidation(
            chunkId = chunkId,
            normativeStatus = normativeStatus,
            editorialStatus = editorialStatus,
            verificationDate = date,
            verifiedBy = verifiedBy,
            relationsSummary = relationsSummary
        )
    }

    suspend fun deleteCustomDocument(documentId: String) = withContext(Dispatchers.IO) {
        dao.deleteCustomDocument(documentId)
    }

    private fun splitIntoLegalChunks(text: String): List<Pair<String, String>> {
        val normalized = text.replace("\r\n", "\n")
        val articleRegex = Regex(
            "(?m)(?=^(?:Art(?:ículo|\\.)?\\s*\\d+[^\\n]*|CAP[ÍI]TULO[^\\n]*|SECCI[ÓO]N[^\\n]*))",
            RegexOption.IGNORE_CASE
        )
        val rawSections = normalized.split(articleRegex).map { it.trim() }.filter { it.isNotEmpty() }

        val chunks = mutableListOf<Pair<String, String>>()
        val targetMaxChars = 650
        for (section in rawSections) {
            val firstLine = section.lineSequence().firstOrNull().orEmpty().trim()
            val header = if (firstLine.length <= 64 && firstLine.contains(Regex("Art|Cap|Sec|Ley|Acordada", RegexOption.IGNORE_CASE))) {
                firstLine
            } else {
                ""
            }
            if (section.length <= targetMaxChars) {
                chunks.add(header to section)
            } else {
                val paragraphs = section.split(Regex("\n{2,}"))
                val buffer = StringBuilder()
                for (p in paragraphs) {
                    if (buffer.length + p.length + 2 > targetMaxChars && buffer.isNotEmpty()) {
                        chunks.add(header to buffer.toString().trim())
                        buffer.clear()
                    }
                    if (buffer.isNotEmpty()) buffer.append("\n\n")
                    buffer.append(p.trim())
                }
                if (buffer.isNotEmpty()) {
                    chunks.add(header to buffer.toString().trim())
                }
            }
        }
        return chunks.take(500)
    }

    private fun buildSeedCorpus(): List<LegalChunkEntity> {
        val now = 1700000000000L
        data class SeedSpec(
            val id: String,
            val docId: String,
            val docTitle: String,
            val fuero: String,
            val articleRef: String,
            val sourceName: String,
            val sourceUrl: String,
            val content: String,
            val normType: String,
            val normNumber: String,
            val normYear: String,
            val issuingOrgan: String,
            val prelacionLevel: Int,
            val normativeStatus: String,
            val editorialStatus: String,
            val isProject: Boolean = false,
            val publicationDate: String = "",
            val effectiveDate: String = "",
            val effectiveEstimated: Boolean = false,
            val versionLabel: String = "Redacción de referencia (requiere cotejo Gaceta)",
            val historicalText: String = "",
            val amendmentNote: String = "",
            val relationsSummary: String = "",
            val minorProtection: Boolean = false
        )

        val seeds = listOf(
            SeedSpec(
                id = "cn_137", docId = "cn_1992",
                docTitle = "Constitución Nacional de la República del Paraguay (1992)",
                fuero = "Constitucional", articleRef = "Art. 137 — De la supremacía de la Constitución",
                sourceName = "BACN Leyes Paraguayas (Cotejo pendiente con edición oficial)",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "La ley suprema de la República es la Constitución. Esta, los tratados, convenios y acuerdos internacionales aprobados y ratificados, las leyes dictadas por el Congreso y otras disposiciones jurídicas de inferior jerarquía, sancionadas en consecuencia, integran el derecho positivo nacional en el orden de prelación enunciado. Carecen de validez todas las disposiciones o actos de autoridad opuestos a lo establecido en esta Constitución.",
                normType = "Constitución", normNumber = "CN-1992", normYear = "1992",
                issuingOrgan = "Convención Nacional Constituyente", prelacionLevel = 1,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                publicationDate = "1992-06-20", effectiveDate = "1992-06-20",
                relationsSummary = "Regla rectora de prelación normativa (CN Art. 137) y control de constitucionalidad (CN Art. 260.1)."
            ),
            SeedSpec(
                id = "cn_213", docId = "cn_1992",
                docTitle = "Constitución Nacional de la República del Paraguay (1992)",
                fuero = "Constitucional", articleRef = "Art. 213 — De la publicación",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "La ley no obliga sino en virtud de su promulgación y su publicación. Si el Poder Ejecutivo no cumpliese el deber de hacer publicar las leyes en los términos y en las condiciones que esta Constitución establece, el Presidente del Congreso o en su defecto el Presidente de la Cámara de Diputados, dispondrá su publicación.",
                normType = "Constitución", normNumber = "CN-1992", normYear = "1992",
                issuingOrgan = "Convención Nacional Constituyente", prelacionLevel = 1,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                publicationDate = "1992-06-20", effectiveDate = "1992-06-20",
                relationsSummary = "Concordante con Art. 1 del Código Civil sobre inicio de obligatoriedad."
            ),
            SeedSpec(
                id = "cn_260_1", docId = "cn_1992",
                docTitle = "Constitución Nacional de la República del Paraguay (1992)",
                fuero = "Constitucional", articleRef = "Art. 260.1 — Sala Constitucional CSJ",
                sourceName = "BACN / CSJ Legislación",
                sourceUrl = "https://www.csj.gov.py/legislacion",
                content = "Son deberes y atribuciones de la Sala Constitucional conocer y resolver sobre la inconstitucionalidad de las leyes y de otros instrumentos normativos, declarando la inaplicabilidad de las disposiciones contrarias a esta Constitución en cada caso concreto y en fallo que solo tendrá efecto con relación a ese caso.",
                normType = "Constitución", normNumber = "CN-1992", normYear = "1992",
                issuingOrgan = "Convención Nacional Constituyente", prelacionLevel = 1,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                relationsSummary = "El control concreto declara inaplicabilidad en el caso; no deroga erga omnes por sí solo."
            ),
            SeedSpec(
                id = "cn_132", docId = "cn_1992",
                docTitle = "Constitución Nacional de la República del Paraguay (1992)",
                fuero = "Constitucional", articleRef = "Art. 132 — De la inconstitucionalidad",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "La Corte Suprema de Justicia tiene facultad para declarar la inconstitucionalidad de las normas jurídicas y de las resoluciones judiciales, en la forma y con los alcances establecidos en esta Constitución y en la ley.",
                normType = "Constitución", normNumber = "CN-1992", normYear = "1992",
                issuingOrgan = "Convención Nacional Constituyente", prelacionLevel = 1,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                relationsSummary = "Reglamentado por Arts. 550 y ss. del Código Procesal Civil."
            ),
            SeedSpec(
                id = "cn_134", docId = "cn_1992",
                docTitle = "Constitución Nacional de la República del Paraguay (1992)",
                fuero = "Constitucional", articleRef = "Art. 134 — Del Amparo",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "Toda persona que por un acto u omisión, manifiestamente ilegítimo, de una autoridad o de un particular, se considere lesionada gravemente, o en peligro inminente de serlo en derechos o garantías consagrados en esta Constitución o en la ley, y que debido a la urgencia del caso no pudiera remediarse por la vía ordinaria, puede promover amparo ante el magistrado competente.",
                normType = "Constitución", normNumber = "CN-1992", normYear = "1992",
                issuingOrgan = "Convención Nacional Constituyente", prelacionLevel = 1,
                normativeStatus = "por_verificar", editorialStatus = "en_revision"
            ),
            SeedSpec(
                id = "cc_1_2_7", docId = "ley_1183_85",
                docTitle = "Código Civil Paraguayo (Ley N° 1183/85)",
                fuero = "Civil y Comercial", articleRef = "Arts. 1, 2 y 7 — Obligatoriedad, Irretroactividad y Derogación",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "Art. 1: Las leyes son obligatorias en todo el territorio de la República desde el día siguiente al de su publicación, o desde el día que ellas determinen. Art. 2: Las leyes disponen para el futuro, no tienen efecto retroactivo, ni pueden alterar derechos adquiridos. Art. 7: Las leyes no pueden ser derogadas en todo o en parte, sino por otras leyes; la derogación tácita y la relación entre ley general posterior y ley especial exigen análisis expreso.",
                normType = "Código / Ley", normNumber = "1183", normYear = "1985",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                relationsSummary = "Reglas de temporalidad, irretroactividad, derogación y especialidad normativa."
            ),
            SeedSpec(
                id = "cc_1989", docId = "ley_1183_85",
                docTitle = "Código Civil Paraguayo (Ley N° 1183/85)",
                fuero = "Civil y Comercial", articleRef = "Art. 1989 — Prescripción adquisitiva larga (Usucapión)",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "El que poseyere ininterrumpidamente un inmueble durante veinte años sin oposición y sin distinción entre presentes y ausentes, adquiere el dominio de él sin necesidad de título ni de buena fe, la que en este caso se presume.",
                normType = "Código / Ley", normNumber = "1183", normYear = "1985",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision"
            ),
            SeedSpec(
                id = "cc_1833", docId = "ley_1183_85",
                docTitle = "Código Civil Paraguayo (Ley N° 1183/85)",
                fuero = "Civil y Comercial", articleRef = "Art. 1833 — Responsabilidad civil por hecho ilícito",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "El que comete un acto ilícito queda obligado a resarcir el daño. Si no mediare culpa, se debe igualmente indemnización en los casos previstos por la ley, directa o indirectamente.",
                normType = "Código / Ley", normNumber = "1183", normYear = "1985",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision"
            ),
            SeedSpec(
                id = "cpc_145_150", docId = "ley_1337_88",
                docTitle = "Código Procesal Civil (Ley N° 1337/88)",
                fuero = "Civil y Comercial", articleRef = "Arts. 145–150 — Plazos procesales, cómputo, distancia y gracia",
                sourceName = "CSJ Legislación",
                sourceUrl = "https://www.csj.gov.py/legislacion",
                content = "Art. 145: Carácter perentorio e improrrogable de los plazos legales y judiciales. Art. 146: Plazo supletorio de cinco días. Art. 147: Cómputo excluyendo el día de la notificación y los días inhábiles. Art. 148: Abreviación convencional de plazos por las partes (no es regla general de cómputo). Art. 149: Ampliación en razón de la distancia. Art. 150: Plazo de gracia hasta las nueve horas del día hábil inmediato siguiente.",
                normType = "Código / Ley", normNumber = "1337", normYear = "1988",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                relationsSummary = "Concordante con Arts. 362–363 COJ (Feria Judicial de enero) y Acordadas CSJ sobre expediente electrónico."
            ),
            SeedSpec(
                id = "cpc_215", docId = "ley_1337_88",
                docTitle = "Código Procesal Civil (Ley N° 1337/88)",
                fuero = "Civil y Comercial", articleRef = "Art. 215 — Requisitos de la demanda",
                sourceName = "CSJ Legislación",
                sourceUrl = "https://www.csj.gov.py/legislacion",
                content = "La demanda será deducida por escrito y contendrá: el nombre y domicilio real del demandante; el nombre y domicilio del demandado; la cosa demandada, designándola con exactitud; los hechos en que se funde, explicados claramente; el derecho expuesto sucintamente; y la petición en términos claros y positivos.",
                normType = "Código / Ley", normNumber = "1337", normYear = "1988",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision"
            ),
            SeedSpec(
                id = "cp_14", docId = "ley_1160_97",
                docTitle = "Código Penal Paraguayo (Ley N° 1160/97)",
                fuero = "Penal", articleRef = "Art. 14 — Clasificación de hechos punibles",
                sourceName = "BACN Leyes Paraguayas",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "Son crímenes los hechos punibles cuya sanción legal sea pena privativa de libertad mayor de cinco años. Son delitos los hechos punibles cuya sanción legal sea pena privativa de libertad de hasta cinco años, o multa.",
                normType = "Código / Ley", normNumber = "1160", normYear = "1997",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision"
            ),
            SeedSpec(
                id = "ct_81", docId = "ley_213_93",
                docTitle = "Código del Trabajo (Ley N° 213/93)",
                fuero = "Laboral", articleRef = "Art. 81 — Causas justificadas de despido por el empleador",
                sourceName = "BACN / MTESS",
                sourceUrl = "https://www.mtess.gov.py/",
                content = "Enumera las causas justificadas de terminación del contrato por voluntad unilateral del empleador (engaño con certificados, hurto, violencia, daño intencional, abandono o inasistencia injustificada conforme al régimen legal).",
                normType = "Código / Ley", normNumber = "213", normYear = "1993",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision"
            ),
            SeedSpec(
                id = "cna_29_mod", docId = "ley_1680_01",
                docTitle = "Código de la Niñez y la Adolescencia (Ley N° 1680/01)",
                fuero = "Niñez y Adolescencia", articleRef = "Art. 29 — Prohibición de publicación y anonimización (mod. Ley 6083/2018)",
                sourceName = "BACN / Gaceta Oficial (cotejar texto íntegro)",
                sourceUrl = "https://www.bacn.gov.py/leyes-paraguayas",
                content = "Prohíbese publicar por la prensa escrita, radial, televisiva o por cualquier otro medio de comunicación, o formato de transmisión digital de informaciones, sistemas de mensajería y redes sociales, los nombres, las imágenes o cualquier dato que posibilite identificar al niño o adolescente víctima o supuesto autor de hechos punibles o que hayan presenciado accidentes o eventos catastróficos (texto modificado conforme a referencia Ley 6083/2018; verificar texto consolidado oficial).",
                normType = "Código / Ley", normNumber = "1680", normYear = "2001",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "vigente_con_modificaciones", editorialStatus = "en_revision",
                versionLabel = "Texto modificado (ref. Ley 6083/2018)",
                historicalText = "Redacción original Ley 1680/01 (2001): Prohibición centrada en prensa escrita, radial o televisiva y datos del niño o adolescente en causas o hechos punibles antes de la ampliación explícita a medios digitales y mensajería.",
                amendmentNote = "Modificado por Ley N° 6083/2018. Exige anonimización obligatoria de menores en fichas y documentos.",
                relationsSummary = "Modificada por Ley 6083/2018 · Concordante con Art. 3 (Interés Superior).",
                minorProtection = true
            ),
            SeedSpec(
                id = "dncp_7021", docId = "ley_7021_22",
                docTitle = "Ley N° 7021/2022 de Suministro y Contrataciones Públicas",
                fuero = "Contrataciones Públicas", articleRef = "Régimen General y Principios — DNCP",
                sourceName = "DNCP Marco Legal / Gaceta Oficial",
                sourceUrl = "https://contrataciones.gov.py/buscador/marco-legal.html",
                content = "Establece el sistema nacional de suministro y contrataciones públicas, principios de eficiencia, transparencia, publicidad y competencia, bajo rectoría de la DNCP. Verificar reglamentación vigente y decretos modificatorios antes de actuar.",
                normType = "Ley", normNumber = "7021", normYear = "2022",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "por_verificar", editorialStatus = "en_revision",
                relationsSummary = "Reglamentada por decretos del Poder Ejecutivo y resoluciones DNCP."
            ),
            SeedSpec(
                id = "datos_7593", docId = "ley_7593_25",
                docTitle = "Ley N° 7593/2025 de Protección de Datos Personales (Verificación requerida)",
                fuero = "Contencioso Administrativo", articleRef = "Art. 57 y régimen de entrada en vigor diferida",
                sourceName = "Gaceta Oficial / Congreso (verificar texto oficial)",
                sourceUrl = "https://www.gacetaoficial.gov.py/",
                content = "El informe técnico señala la existencia de la Ley 7593/2025 sobre bases jurídicas, transferencias internacionales y entrada en vigor diferida conforme a su Art. 57. Antes de aplicar reglas operativas definitivas, debe cotejarse el texto oficial publicado en la Gaceta Oficial y computar exactamente la fecha de entrada en vigor.",
                normType = "Ley", normNumber = "7593", normYear = "2025",
                issuingOrgan = "Congreso Nacional", prelacionLevel = 3,
                normativeStatus = "publicada_no_vigente", editorialStatus = "en_revision",
                effectiveEstimated = true,
                amendmentNote = "No asumir entrada en vigor inmediata sin comprobar el plazo de vacatio legis del Art. 57 en Gaceta Oficial.",
                relationsSummary = "Impacta consentimiento, aislamiento de datos y transferencias internacionales."
            ),
            SeedSpec(
                id = "proyecto_ejemplo_silpy", docId = "proy_silpy_ref",
                docTitle = "[PROYECTO EN TRÁMITE] Seguimiento Legislativo SILpy — No vigente",
                fuero = "Constitucional", articleRef = "Espacio separado de Proyectos Legislativos",
                sourceName = "SILpy / API Datos Abiertos Congreso (CC BY 4.0)",
                sourceUrl = "https://silpy.congreso.gov.py/web/",
                content = "Los proyectos de ley recuperados desde SILpy o la API de datos abiertos del Congreso Nacional se indexan en un espacio separado e inequívocamente rotulados como PROYECTO. Nunca pueden utilizarse ni citarse como ley promulgada o vigente.",
                normType = "Proyecto de Ley", normNumber = "SILPY-REF", normYear = "2026",
                issuingOrgan = "Congreso Nacional (Trámite)", prelacionLevel = 5,
                normativeStatus = "por_verificar", editorialStatus = "borrador",
                isProject = true,
                relationsSummary = "Pendiente de sanción, promulgación y publicación (CN Art. 213)."
            )
        )

        return seeds.mapIndexed { idx, s ->
            val vec = VectorMath.embed("${s.docTitle} ${s.fuero} ${s.articleRef} ${s.content}")
            LegalChunkEntity(
                id = s.id,
                documentId = s.docId,
                documentTitle = s.docTitle,
                fuero = s.fuero,
                articleRef = s.articleRef,
                sourceName = s.sourceName,
                sourceUrl = s.sourceUrl,
                content = s.content,
                customDoc = false,
                embeddingSerialized = VectorMath.serialize(vec),
                createdAtEpochMs = now + idx,
                normType = s.normType,
                normNumber = s.normNumber,
                normYear = s.normYear,
                issuingOrgan = s.issuingOrgan,
                prelacionLevel = s.prelacionLevel,
                normativeStatus = s.normativeStatus,
                editorialStatus = s.editorialStatus,
                isLegislativeProject = s.isProject,
                publicationDate = s.publicationDate,
                effectiveDate = s.effectiveDate,
                effectiveEstimated = s.effectiveEstimated,
                captureDate = "2026-12-08",
                sha256 = DocumentSecurityUtils.computeSha256Hex(s.content),
                versionLabel = s.versionLabel,
                historicalText = s.historicalText,
                amendmentNote = s.amendmentNote,
                relationsSummary = s.relationsSummary,
                requiresMinorAnonymization = s.minorProtection
            )
        }
    }
}
