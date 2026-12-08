package com.example

import com.example.data.ai.AiFailureKind
import com.example.data.ai.AiResiliencePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeoutException

class AiResiliencePolicyTest {

    @Test
    fun `classifies 429 resource exhausted as QUOTA_EXCEEDED and retryable`() {
        val err = IllegalStateException("HTTP 429 RESOURCE_EXHAUSTED: Quota exceeded for quota metric")
        assertEquals(AiFailureKind.QUOTA_EXCEEDED, AiResiliencePolicy.classifyFailure(err))
        assertTrue(AiResiliencePolicy.isRetryableOrFailover(err))

        val msg = AiResiliencePolicy.formatSpanishError(
            err,
            listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")
        )
        assertTrue(msg.contains("cuota", ignoreCase = true))
        assertTrue(msg.contains("gemini-4-hydrogen"))
        assertTrue(msg.contains("gemini-3.5-flash-lite"))
    }

    @Test
    fun `classifies transient overload and timeout properly`() {
        val err503 = RuntimeException("503 Service Unavailable - overloaded")
        assertEquals(AiFailureKind.TRANSIENT_OVERLOAD, AiResiliencePolicy.classifyFailure(err503))
        assertTrue(AiResiliencePolicy.isRetryableOrFailover(err503))

        val timeoutErr = TimeoutException("Request timed out")
        assertEquals(AiFailureKind.TRANSIENT_OVERLOAD, AiResiliencePolicy.classifyFailure(timeoutErr))
        assertTrue(AiResiliencePolicy.isRetryableOrFailover(timeoutErr))
    }

    @Test
    fun `classifies 401 403 and 400 as non-retryable auth or request errors`() {
        val authErr = IllegalStateException("403 App Check token rejected")
        assertEquals(AiFailureKind.APP_CHECK_OR_AUTH, AiResiliencePolicy.classifyFailure(authErr))
        assertFalse(AiResiliencePolicy.isRetryableOrFailover(authErr))

        val badReq = IllegalArgumentException("HTTP 400 INVALID_ARGUMENT")
        assertEquals(AiFailureKind.INVALID_REQUEST, AiResiliencePolicy.classifyFailure(badReq))
        assertFalse(AiResiliencePolicy.isRetryableOrFailover(badReq))
    }
}
