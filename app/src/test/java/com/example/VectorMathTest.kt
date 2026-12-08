package com.example

import com.example.data.local.VectorMath
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorMathTest {

    @Test
    fun `semantic vector ranks matching Paraguayan legal norms higher`() {
        val queryVec = VectorMath.embed("prescripción adquisitiva inmueble usucapión")
        val matchingVec = VectorMath.embed("Código Civil Paraguayo Art. 1989 quien poseyere inmueble veinte años adquiere dominio usucapión")
        val unrelatedVec = VectorMath.embed("Código Laboral causas justificadas de despido por el empleador")

        val matchScore = VectorMath.cosineSimilarity(queryVec, matchingVec)
        val unrelatedScore = VectorMath.cosineSimilarity(queryVec, unrelatedVec)

        assertTrue("Expected matchScore ($matchScore) > unrelatedScore ($unrelatedScore)", matchScore > unrelatedScore)
    }
}
