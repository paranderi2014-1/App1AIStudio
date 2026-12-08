package com.example.data.remote

import android.app.Activity
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.MultiFactorInfo
import com.google.firebase.auth.MultiFactorResolver
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.PhoneMultiFactorGenerator
import com.google.firebase.auth.PhoneMultiFactorInfo
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

data class EnrolledMfaFactorUi(
    val uid: String,
    val displayName: String,
    val phoneNumber: String,
    val enrolledAtEpochSec: Long
)

data class SmsCodeDispatchResult(
    val verificationId: String?,
    val autoCredential: PhoneAuthCredential?,
    val resendToken: PhoneAuthProvider.ForceResendingToken?
)

object FirebaseMfaManager {
    private const val TAG = "FirebaseMfaManager"
    private val E164_REGEX = Regex("^\\+[1-9]\\d{7,14}$")

    fun isValidE164Phone(raw: String): Boolean =
        E164_REGEX.matches(raw.trim())

    fun normalizePhoneInput(raw: String): String =
        raw.trim().replace(" ", "").replace("-", "")

    fun getEnrolledFactors(): List<EnrolledMfaFactorUi> {
        val user = Firebase.auth.currentUser ?: return emptyList()
        return user.multiFactor.enrolledFactors.mapNotNull { info: MultiFactorInfo ->
            val phoneInfo = info as? PhoneMultiFactorInfo
            EnrolledMfaFactorUi(
                uid = info.uid,
                displayName = info.displayName?.takeIf { it.isNotBlank() } ?: "Segundo factor SMS",
                phoneNumber = phoneInfo?.phoneNumber ?: "Teléfono verificado",
                enrolledAtEpochSec = info.enrollmentTimestamp
            )
        }
    }

    suspend fun reauthenticateWithGoogle(
        activity: Activity,
        credentialManager: CredentialManager
    ): Result<Unit> {
        return try {
            val user = Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("No hay sesión activa."))
            val clientId = activity.getString(R.string.default_web_client_id)
            val option = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Credencial de Google no reconocida para reautenticación."))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Reautenticación cancelada por el usuario.", e))
        } catch (e: Exception) {
            Log.e(TAG, "Reauthentication failed", e)
            Result.failure(IllegalStateException(translateMfaError(e), e))
        }
    }

    fun sendEnrollmentSmsCode(
        activity: Activity,
        phoneE164: String,
        credentialManager: CredentialManager,
        onResult: (Result<SmsCodeDispatchResult>) -> Unit,
        onNeedReauthAndRetry: suspend () -> Unit = {}
    ) {
        val normalized = normalizePhoneInput(phoneE164)
        if (!isValidE164Phone(normalized)) {
            onResult(Result.failure(IllegalArgumentException("Ingresa un número válido en formato internacional E.164 (ej: +595981123456).")))
            return
        }
        val user = Firebase.auth.currentUser
        if (user == null) {
            onResult(Result.failure(IllegalStateException("Debes iniciar sesión con Google primero.")))
            return
        }

        user.multiFactor.session
            .addOnSuccessListener { session ->
                val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                        onResult(Result.success(SmsCodeDispatchResult(null, credential, null)))
                    }

                    override fun onVerificationFailed(e: FirebaseException) {
                        Log.e(TAG, "Enrollment SMS verification failed", e)
                        onResult(Result.failure(IllegalStateException(translateMfaError(e), e)))
                    }

                    override fun onCodeSent(
                        verificationId: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        onResult(Result.success(SmsCodeDispatchResult(verificationId, null, token)))
                    }
                }

                val options = PhoneAuthOptions.newBuilder(Firebase.auth)
                    .setPhoneNumber(normalized)
                    .setTimeout(60L, TimeUnit.SECONDS)
                    .setActivity(activity)
                    .setMultiFactorSession(session)
                    .setCallbacks(callbacks)
                    .build()

                PhoneAuthProvider.verifyPhoneNumber(options)
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Failed to get MFA session", e)
                onResult(Result.failure(IllegalStateException(translateMfaError(e), e)))
            }
    }

    suspend fun completeEnrollment(
        verificationId: String?,
        smsCode: String?,
        autoCredential: PhoneAuthCredential?,
        displayName: String
    ): Result<Unit> {
        return try {
            val user = Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Sesión expirada. Vuelve a iniciar sesión."))
            val credential = autoCredential ?: run {
                val vid = verificationId?.takeIf { it.isNotBlank() }
                    ?: return Result.failure(IllegalArgumentException("Primero solicita el código SMS."))
                val code = smsCode?.trim().orEmpty()
                if (code.length < 4) {
                    return Result.failure(IllegalArgumentException("Ingresa el código SMS de 6 dígitos."))
                }
                PhoneAuthProvider.getCredential(vid, code)
            }
            val assertion = PhoneMultiFactorGenerator.getAssertion(credential)
            val safeLabel = displayName.trim().ifEmpty { "Teléfono Corporate Gold" }.take(40)
            user.multiFactor.enroll(assertion, safeLabel).await()
            user.reload().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "MFA enroll failed", e)
            Result.failure(IllegalStateException(translateMfaError(e), e))
        }
    }

    suspend fun unenrollFactor(factorUid: String): Result<Unit> {
        return try {
            val user = Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Sesión no activa."))
            user.multiFactor.unenroll(factorUid).await()
            user.reload().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "MFA unenroll failed", e)
            Result.failure(IllegalStateException(translateMfaError(e), e))
        }
    }

    fun sendSignInChallengeSms(
        activity: Activity,
        resolver: MultiFactorResolver,
        hintIndex: Int = 0,
        onResult: (Result<SmsCodeDispatchResult>) -> Unit
    ) {
        val hint = resolver.hints.getOrNull(hintIndex) as? PhoneMultiFactorInfo
        if (hint == null) {
            onResult(Result.failure(IllegalStateException("No se encontró un factor SMS válido en la cuenta.")))
            return
        }
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onResult(Result.success(SmsCodeDispatchResult(null, credential, null)))
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e(TAG, "Sign-in MFA SMS failed", e)
                onResult(Result.failure(IllegalStateException(translateMfaError(e), e)))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onResult(Result.success(SmsCodeDispatchResult(verificationId, null, token)))
            }
        }

        val options = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setActivity(activity)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setMultiFactorHint(hint)
            .setMultiFactorSession(resolver.session)
            .setCallbacks(callbacks)
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    suspend fun completeSignInChallenge(
        resolver: MultiFactorResolver,
        verificationId: String?,
        smsCode: String?,
        autoCredential: PhoneAuthCredential?
    ): Result<Unit> {
        return try {
            val credential = autoCredential ?: run {
                val vid = verificationId?.takeIf { it.isNotBlank() }
                    ?: return Result.failure(IllegalArgumentException("Primero solicita el código SMS."))
                val code = smsCode?.trim().orEmpty()
                if (code.length < 4) {
                    return Result.failure(IllegalArgumentException("Ingresa el código SMS de 6 dígitos."))
                }
                PhoneAuthProvider.getCredential(vid, code)
            }
            val assertion = PhoneMultiFactorGenerator.getAssertion(credential)
            resolver.resolveSignIn(assertion).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "MFA sign-in resolution failed", e)
            Result.failure(IllegalStateException(translateMfaError(e), e))
        }
    }

    fun translateMfaError(e: Throwable): String {
        if (e is FirebaseAuthRecentLoginRequiredException) {
            return "Por seguridad, reautentícate con Google antes de modificar factores MFA."
        }
        if (e is FirebaseTooManyRequestsException) {
            return "Demasiados intentos SMS en poco tiempo. Espera unos minutos antes de reintentar."
        }
        if (e is FirebaseAuthInvalidCredentialsException) {
            return "El código SMS o el número telefónico ingresado no es válido o expiró."
        }
        if (e is FirebaseAuthException) {
            val code = e.errorCode
            return when (code) {
                "ERROR_OPERATION_NOT_ALLOWED", "ERROR_UNSUPPORTED_FIRST_FACTOR" ->
                    "MFA por SMS aún no está habilitado en Firebase Console (requiere actualizar a Identity Platform y habilitar SMS / región Paraguay +595)."
                "ERROR_REQUIRES_RECENT_LOGIN" ->
                    "Se requiere reautenticación reciente con Google para continuar."
                "ERROR_INVALID_VERIFICATION_CODE" ->
                    "Código SMS incorrecto. Verifica los 6 dígitos recibidos."
                "ERROR_SESSION_EXPIRED" ->
                    "El código SMS expiró. Solicita un nuevo código."
                "ERROR_MAXIMUM_SECOND_FACTOR_COUNT_EXCEEDED" ->
                    "Alcanzaste el máximo de factores MFA permitidos en la cuenta."
                else -> e.localizedMessage ?: "Error MFA ($code)."
            }
        }
        val raw = e.localizedMessage.orEmpty()
        if (raw.contains("Identity Platform", ignoreCase = true) ||
            raw.contains("MULTI_FACTOR", ignoreCase = true) ||
            raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true)
        ) {
            return "Habilita MFA SMS en Firebase Console > Authentication > Sign-in method / Identity Platform (y autoriza la región +595)."
        }
        return raw.ifBlank { "No se pudo completar la operación MFA." }
    }
}
