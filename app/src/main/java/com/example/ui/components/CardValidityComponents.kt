package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CardValidityStatus
import com.example.data.model.CardValidityUtils
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun utcMillisToLocalDateString(utcMillis: Long): String {
    val formatter = SimpleDateFormat(CardValidityUtils.DATE_PATTERN, Locale.ROOT).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return formatter.format(Date(utcMillis))
}

private fun localDateStringToUtcMillis(dateStr: String): Long? {
    val parser = SimpleDateFormat(CardValidityUtils.DATE_PATTERN, Locale.ROOT).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return runCatching { parser.parse(dateStr.trim())?.time }.getOrNull()
}

@Composable
fun CardValidityStatusBadge(
    expiryDate: String,
    modifier: Modifier = Modifier
) {
    when (CardValidityUtils.getValidityStatus(expiryDate)) {
        CardValidityStatus.EXPIRED -> {
            Surface(
                shape = RoundedCornerShape(50),
                color = StatusErrorContainer,
                modifier = modifier
            ) {
                Text(
                    text = "Carte expirée",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusError,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        CardValidityStatus.EXPIRING_SOON -> {
            Surface(
                shape = RoundedCornerShape(50),
                color = StatusWarningContainer,
                modifier = modifier
            ) {
                Text(
                    text = "Expire bientôt",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusWarning,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        CardValidityStatus.VALID,
        CardValidityStatus.UNKNOWN -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardValidityDateFields(
    issueDate: String,
    expiryDate: String,
    validityYears: Int,
    onIssueDateChanged: (String) -> Unit,
    onExpiryDateChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showIssuePicker by remember { mutableStateOf(false) }
    var showExpiryPicker by remember { mutableStateOf(false) }

    if (showIssuePicker) {
        val initialMillis = remember(issueDate) {
            localDateStringToUtcMillis(issueDate)
                ?: localDateStringToUtcMillis(CardValidityUtils.todayFormatted())
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showIssuePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onIssueDateChanged(utcMillisToLocalDateString(millis))
                        }
                        showIssuePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showIssuePicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showExpiryPicker) {
        val initialMillis = remember(expiryDate) {
            localDateStringToUtcMillis(expiryDate)
                ?: localDateStringToUtcMillis(CardValidityUtils.todayFormatted())
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showExpiryPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onExpiryDateChanged(utcMillisToLocalDateString(millis))
                        }
                        showExpiryPicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showExpiryPicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "VALIDITÉ DE LA CARTE ($validityYears an${if (validityYears > 1) "s" else ""})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            CardValidityStatusBadge(expiryDate = expiryDate)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = issueDate,
                onValueChange = onIssueDateChanged,
                label = { Text("Émission") },
                placeholder = { Text("JJ/MM/AAAA") },
                singleLine = true,
                isError = issueDate.isNotBlank() && !CardValidityUtils.isValidDateString(issueDate),
                trailingIcon = {
                    IconButton(onClick = { showIssuePicker = true }) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = "Choisir la date d'émission"
                        )
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_issue_date_input")
            )
            OutlinedTextField(
                value = expiryDate,
                onValueChange = onExpiryDateChanged,
                label = { Text("Valable jusqu'au") },
                placeholder = { Text("JJ/MM/AAAA") },
                singleLine = true,
                isError = expiryDate.isNotBlank() && !CardValidityUtils.isValidDateString(expiryDate),
                trailingIcon = {
                    IconButton(onClick = { showExpiryPicker = true }) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = "Choisir la date de validité"
                        )
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_expiry_date_input")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDateEditDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    validityYears: Int,
    initialIssueDate: String = CardValidityUtils.todayFormatted(),
    onDismiss: () -> Unit,
    onConfirm: (issueDate: String, expiryDate: String) -> Unit
) {
    val safeInitial = if (CardValidityUtils.isValidDateString(initialIssueDate)) {
        initialIssueDate
    } else {
        CardValidityUtils.todayFormatted()
    }
    var issueDate by remember(safeInitial) { mutableStateOf(safeInitial) }
    var showDatePicker by remember { mutableStateOf(false) }

    val isIssueValid = CardValidityUtils.isValidDateString(issueDate)
    val computedExpiry = if (isIssueValid) {
        CardValidityUtils.computeExpiryDate(issueDate, validityYears)
    } else {
        "—"
    }

    if (showDatePicker) {
        val initialMillis = remember(issueDate) {
            localDateStringToUtcMillis(issueDate)
                ?: localDateStringToUtcMillis(CardValidityUtils.todayFormatted())
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            issueDate = utcMillisToLocalDateString(millis)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = issueDate,
                    onValueChange = { issueDate = it },
                    label = { Text("Date d'émission (JJ/MM/AAAA)") },
                    placeholder = { Text("18/12/2026") },
                    singleLine = true,
                    isError = !isIssueValid,
                    supportingText = if (!isIssueValid) {
                        { Text("Format invalide (attendu : JJ/MM/AAAA).") }
                    } else null,
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = "Ouvrir le calendrier"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_issue_date_input")
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Valable jusqu'au : $computedExpiry",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Durée appliquée : $validityYears an${if (validityYears > 1) "s" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isIssueValid) {
                        onConfirm(issueDate.trim(), computedExpiry)
                    }
                },
                enabled = isIssueValid,
                modifier = Modifier.testTag("dialog_issue_date_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}
