package com.example.ui.screens.security

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.CodeValidationOutcome
import com.example.security.TrialLockReason
import com.example.security.TrialLogic
import com.example.security.TrialManager
import com.example.security.TrialStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TrialLockScreen(
    trialManager: TrialManager,
    status: TrialStatus
) {
    // Bloque le bouton retour système tant que le code n'est pas validé
    BackHandler(enabled = true) {}

    val scope = rememberCoroutineScope()
    var codeInput by remember { mutableStateOf("") }
    var obscureCode by remember { mutableStateOf(true) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val lockoutSeconds = TrialLogic.remainingLockoutSeconds(status.lockoutUntilMillis, nowMillis)
    val isRateLimited = lockoutSeconds > 0L

    LaunchedEffect(status.lockoutUntilMillis) {
        if (status.lockoutUntilMillis > System.currentTimeMillis()) {
            while (System.currentTimeMillis() < status.lockoutUntilMillis) {
                nowMillis = System.currentTimeMillis()
                delay(1000L)
            }
            nowMillis = System.currentTimeMillis()
            trialManager.refresh(nowMillis)
        }
    }

    fun submit() {
        if (isVerifying || isRateLimited) return
        if (codeInput.isBlank()) {
            errorMessage = "Veuillez saisir le code de validation."
            return
        }
        val submitted = codeInput
        isVerifying = true
        errorMessage = null
        scope.launch {
            val outcome = trialManager.submitValidationCode(submitted)
            isVerifying = false
            nowMillis = System.currentTimeMillis()
            when (outcome) {
                CodeValidationOutcome.Activated -> {
                    codeInput = ""
                    errorMessage = null
                }
                is CodeValidationOutcome.InvalidCode -> {
                    codeInput = ""
                    errorMessage = if (outcome.attemptsLeftBeforeLockout > 0) {
                        "Code incorrect. Il reste ${outcome.attemptsLeftBeforeLockout} tentative(s) avant blocage temporaire."
                    } else {
                        "Code incorrect."
                    }
                }
                is CodeValidationOutcome.RateLimited -> {
                    codeInput = ""
                    val secs = TrialLogic.remainingLockoutSeconds(outcome.lockoutUntilMillis, nowMillis)
                    errorMessage = "Trop de tentatives erronées. Veuillez patienter ${formatCountdown(secs)}."
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("trial_lock_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Application verrouillée",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Text(
                        text = "Période d'essai terminée",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "Pour obtenir le code de validation, contactez le créateur / l'administrateur : BATCHO HERMANN.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (status.lockReason == TrialLockReason.CLOCK_ROLLBACK) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Une modification de la date ou de l'heure de l'appareil a été détectée. La période d'essai est clôturée.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Text(
                        text = "Vos données enregistrées sur l'appareil restent intactes et ne sont jamais supprimées.",
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { raw ->
                            if (raw.all { it.isDigit() } && raw.length <= 24) {
                                codeInput = raw
                                errorMessage = null
                            }
                        },
                        enabled = !isVerifying && !isRateLimited,
                        label = { Text("Code de validation") },
                        singleLine = true,
                        visualTransformation = if (obscureCode) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        trailingIcon = {
                            IconButton(onClick = { obscureCode = !obscureCode }) {
                                Icon(
                                    imageVector = if (obscureCode) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (obscureCode) "Afficher le code" else "Masquer le code"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trial_code_input")
                    )

                    if (isRateLimited) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Saisie temporairement bloquée. Nouvelle tentative possible dans ${formatCountdown(lockoutSeconds)}.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = { submit() },
                        enabled = !isVerifying && !isRateLimited && codeInput.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("trial_validate_button")
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Valider", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

private fun formatCountdown(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val minutes = safe / 60L
    val seconds = safe % 60L
    return if (minutes > 0L) {
        String.format("%d min %02d s", minutes, seconds)
    } else {
        "$seconds s"
    }
}
