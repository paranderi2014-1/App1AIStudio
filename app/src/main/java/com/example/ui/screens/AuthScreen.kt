package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.remote.FirebaseMfaManager
import com.example.data.remote.attemptAutoSignIn
import com.example.data.remote.onGoogleSignInClicked
import com.example.ui.theme.AbsoluteBlack
import com.example.ui.theme.MetallicGold
import com.google.firebase.auth.MultiFactorResolver
import com.google.firebase.auth.PhoneMultiFactorInfo
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var isAutoChecking by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var pendingMfaResolver by remember { mutableStateOf<MultiFactorResolver?>(null) }
    var mfaVerificationId by remember { mutableStateOf<String?>(null) }
    var mfaSmsCode by rememberSaveable { mutableStateOf("") }
    var mfaStatusMessage by remember { mutableStateOf<String?>(null) }
    var mfaBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isAutoChecking = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isAutoChecking = false
            },
            scope = scope,
            onMfaRequired = { resolver ->
                isAutoChecking = false
                isLoading = false
                pendingMfaResolver = resolver
                mfaVerificationId = null
                mfaSmsCode = ""
                mfaStatusMessage = "Se requiere verificación de segundo factor por SMS."
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MetallicGold),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalance,
                                contentDescription = stringResource(R.string.app_name),
                                tint = AbsoluteBlack,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("auth_theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (isDarkTheme) {
                                stringResource(R.string.toggle_theme_to_light)
                            } else {
                                stringResource(R.string.toggle_theme_to_dark)
                            },
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(152.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_legal_hero),
                                contentDescription = stringResource(R.string.auth_headline),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                AbsoluteBlack.copy(alpha = 0.25f),
                                                AbsoluteBlack.copy(alpha = 0.88f)
                                            )
                                        )
                                    )
                                    .padding(16.dp),
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    GoldStatusBadge(
                                        label = "GOLD LEGAL INTELLIGENCE · PARAGUAY",
                                        color = MetallicGold
                                    )
                                    Text(
                                        text = stringResource(R.string.auth_headline),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color(0xFFF8F8F8)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.auth_description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FeatureHighlightRow(
                                icon = Icons.Outlined.AutoAwesome,
                                title = "Copiloto Jurídico + Taller OCR y Estrategia",
                                subtitle = "6 modos especializados, análisis multimodal de expedientes, redacción y matriz FODA."
                            )
                            FeatureHighlightRow(
                                icon = Icons.Outlined.FactCheck,
                                title = "Biblioteca Versionada y Cómputo CPC/COJ",
                                subtitle = "Prelación CN Art. 137, estado normativo verificable, compuerta humana y plazos con gracia."
                            )
                            FeatureHighlightRow(
                                icon = Icons.Outlined.Security,
                                title = "Aislamiento Zero-Trust por Titular",
                                subtitle = "Expedientes, citas, logs y respaldos aislados bajo autenticación con Google."
                            )

                            if (errorMessage != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            val resolver = pendingMfaResolver
                            if (resolver != null) {
                                val phoneHint = resolver.hints.filterIsInstance<PhoneMultiFactorInfo>().firstOrNull()
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_mfa_challenge_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PhoneAndroid,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Verificación MFA (Segundo Factor SMS)",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "Número vinculado: ${phoneHint?.phoneNumber ?: "Teléfono registrado"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!mfaStatusMessage.isNullOrBlank()) {
                                            Text(
                                                text = mfaStatusMessage.orEmpty(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    val activity = context as? Activity
                                                    if (activity == null) {
                                                        errorMessage = "Se requiere Activity activa para verificar SMS."
                                                        return@OutlinedButton
                                                    }
                                                    errorMessage = null
                                                    mfaBusy = true
                                                    FirebaseMfaManager.sendSignInChallengeSms(
                                                        activity = activity,
                                                        resolver = resolver
                                                    ) { result ->
                                                        result.onSuccess { dispatch ->
                                                            if (dispatch.autoCredential != null) {
                                                                scope.launch {
                                                                    val finish = FirebaseMfaManager.completeSignInChallenge(
                                                                        resolver = resolver,
                                                                        verificationId = null,
                                                                        smsCode = null,
                                                                        autoCredential = dispatch.autoCredential
                                                                    )
                                                                    mfaBusy = false
                                                                    finish.onSuccess {
                                                                        pendingMfaResolver = null
                                                                        onAuthSuccess()
                                                                    }.onFailure { err ->
                                                                        errorMessage = err.localizedMessage
                                                                    }
                                                                }
                                                            } else {
                                                                mfaBusy = false
                                                                mfaVerificationId = dispatch.verificationId
                                                                mfaStatusMessage = "Código SMS enviado. Ingresa los 6 dígitos recibidos."
                                                            }
                                                        }.onFailure { err ->
                                                            mfaBusy = false
                                                            errorMessage = err.localizedMessage ?: "Error enviando SMS MFA."
                                                        }
                                                    }
                                                },
                                                enabled = !mfaBusy,
                                                modifier = Modifier.testTag("auth_mfa_send_sms_button")
                                            ) {
                                                Text(if (mfaVerificationId == null) "Enviar SMS" else "Reenviar SMS")
                                            }
                                            TextButton(
                                                onClick = {
                                                    pendingMfaResolver = null
                                                    mfaVerificationId = null
                                                    mfaSmsCode = ""
                                                    errorMessage = null
                                                    scope.launch {
                                                        try {
                                                            credentialManager.clearCredentialState(ClearCredentialStateRequest())
                                                        } catch (_: Exception) {
                                                        }
                                                    }
                                                },
                                                enabled = !mfaBusy
                                            ) {
                                                Text("Cambiar cuenta")
                                            }
                                        }

                                        if (mfaVerificationId != null) {
                                            OutlinedTextField(
                                                value = mfaSmsCode,
                                                onValueChange = { if (it.length <= 8) mfaSmsCode = it },
                                                label = { Text("Código SMS de 6 dígitos") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("auth_mfa_otp_input")
                                            )
                                            Button(
                                                onClick = {
                                                    errorMessage = null
                                                    mfaBusy = true
                                                    scope.launch {
                                                        val finish = FirebaseMfaManager.completeSignInChallenge(
                                                            resolver = resolver,
                                                            verificationId = mfaVerificationId,
                                                            smsCode = mfaSmsCode,
                                                            autoCredential = null
                                                        )
                                                        mfaBusy = false
                                                        finish.onSuccess {
                                                            pendingMfaResolver = null
                                                            onAuthSuccess()
                                                        }.onFailure { err ->
                                                            errorMessage = err.localizedMessage ?: "Código inválido."
                                                        }
                                                    }
                                                },
                                                enabled = !mfaBusy && mfaSmsCode.trim().length >= 4,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("auth_mfa_verify_button")
                                            ) {
                                                Text(if (mfaBusy) "Verificando…" else "Verificar segundo factor e ingresar")
                                            }
                                        }
                                    }
                                }
                            } else {
                                val cancelledMsg = stringResource(R.string.auth_error_cancelled)
                                Button(
                                    onClick = {
                                        errorMessage = null
                                        isLoading = true
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                isLoading = false
                                                onAuthSuccess()
                                            },
                                            onAuthError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isLoading = false
                                                errorMessage = cancelledMsg
                                            },
                                            onMfaRequired = { mfaResolver ->
                                                isLoading = false
                                                pendingMfaResolver = mfaResolver
                                                mfaVerificationId = null
                                                mfaSmsCode = ""
                                                mfaStatusMessage = "Cuenta protegida con segundo factor SMS. Solicita el código para continuar."
                                            }
                                        )
                                    },
                                    enabled = !isLoading && !isAutoChecking,
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("google_sign_in_button")
                                ) {
                                    if (isLoading || isAutoChecking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(text = stringResource(R.string.auth_loading))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Login,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(R.string.auth_google_button),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
