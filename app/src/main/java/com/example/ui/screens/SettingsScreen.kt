package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.preferences.NotificationActivityEntry
import com.example.domain.audio.PaymentSoundEffect
import com.example.domain.logic.MessageClassification
import com.example.domain.util.Formatters
import com.example.ui.CardPayUiState
import com.example.ui.theme.LocalCardPayColors

@Composable
fun SettingsScreen(
    uiState: CardPayUiState,
    notificationAccessEnabled: Boolean,
    notificationActivity: List<NotificationActivityEntry> = emptyList(),
    onOpenNotificationAccessSettings: () -> Unit,
    onClearNotificationActivity: () -> Unit = {},
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleSoundEffects: (Boolean) -> Unit,
    onPreviewSound: (PaymentSoundEffect) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleAutoRecordPayments: (Boolean) -> Unit = {},
    onTriggerTestReminder: () -> Unit,
    onSaveLocalVault: () -> Unit,
    onRestoreLocalVault: () -> Unit,
    onExportPassphraseBackup: (String) -> Unit,
    onImportPassphraseBackup: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var showImportPassphraseDialog by remember { mutableStateOf(false) }
    var passphraseInput by remember { mutableStateOf("") }
    var activityExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Settings & Security",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Offline-first storage, due-date reminders, and encrypted vault backup.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Notifications & Reminders
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Reminders",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text("Bill Due Reminders", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Alerts 5, 3, and 1 day before due date, on due date, and when overdue.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.settings.notificationsEnabled,
                                onCheckedChange = onToggleNotifications,
                                modifier = Modifier.testTag("switch_notifications")
                            )
                        }

                        OutlinedButton(
                            onClick = onTriggerTestReminder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("test_reminder_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Send Test Due Reminder Notification")
                        }
                    }
                }
            }

            // Auto-Detect Bills from SMS / Email Notifications
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MarkEmailRead,
                                contentDescription = "Auto-detect bank alerts",
                                tint = if (notificationAccessEnabled) ext.paid else MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("On-Device Smart Bill & Payment Engine", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (notificationAccessEnabled) {
                                        if (uiState.settings.autoRecordPaymentsEnabled) {
                                            "Active (100% Offline): Scores bank SMS & UPI alerts locally to match cards, bills, and full/partial payments. Bank account debits/credits & card spends are strictly ignored."
                                        } else {
                                            "Active (Manual Review, 100% Offline): Smart-scored credit card bill & payment alerts appear on Home for 1-tap approval."
                                        }
                                    } else {
                                        "Enable Notification Access so CardPay's 100% offline scoring engine can detect bills, match full/partial payments, and ignore regular account debits."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Record Payments Automatically",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Marks gateway payments Processing right away and confirms paid balance when your credit card bank SMS arrives.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.settings.autoRecordPaymentsEnabled,
                                onCheckedChange = onToggleAutoRecordPayments,
                                modifier = Modifier.testTag("switch_auto_record_payments")
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenNotificationAccessSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_notification_listener_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                if (notificationAccessEnabled) "Manage Notification Access"
                                else "Enable Notification Access"
                            )
                        }
                    }
                }
            }

            // Recent Notification Activity (Diagnostic Classification Log)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_activity_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activityExpanded = !activityExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = "Notification activity log",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Notification Activity (${notificationActivity.size})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "See why recent alerts were classified as Bill, Payment, or Ignored Debit/Credit.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { activityExpanded = !activityExpanded },
                                modifier = Modifier.testTag("toggle_notification_activity_btn")
                            ) {
                                Icon(
                                    imageVector = if (activityExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (activityExpanded) "Collapse activity" else "Expand activity"
                                )
                            }
                        }

                        AnimatedVisibility(visible = activityExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (notificationActivity.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No financial notifications inspected yet. Newly received bank SMS and UPI alerts will appear here showing their exact classification.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = onClearNotificationActivity,
                                            modifier = Modifier.testTag("clear_notification_activity_btn")
                                        ) {
                                            Text("Clear Log")
                                        }
                                    }
                                    notificationActivity.forEachIndexed { idx, entry ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                        }
                                        NotificationActivityRow(entry = entry)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Appearance
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DarkMode,
                                contentDescription = "Dark Theme",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("Dark Navy Theme", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Switch between clean white and dark navy surfaces",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.darkModeEnabled,
                            onCheckedChange = onToggleDarkMode,
                            modifier = Modifier.testTag("switch_dark_mode")
                        )
                    }
                }
            }

            // Payment Feedback Sounds
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = "Payment Sounds",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text("Payment Feedback Sounds", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Loud distinct tones for full payment, partial payment, failed payment, and update later.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.settings.soundEffectsEnabled,
                                onCheckedChange = onToggleSoundEffects,
                                modifier = Modifier.testTag("switch_sound_effects")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPreviewSound(PaymentSoundEffect.FULL_PAYMENT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_sound_full"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("Full Paid", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onPreviewSound(PaymentSoundEffect.PARTIAL_PAYMENT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_sound_partial"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("Partial", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPreviewSound(PaymentSoundEffect.PAYMENT_FAILED) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_sound_failed"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("Failed", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onPreviewSound(PaymentSoundEffect.UPDATE_LATER) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_sound_later"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("Update Later", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Encrypted Backup & Restore
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EnhancedEncryption,
                                contentDescription = "Encryption",
                                tint = ext.paid
                            )
                            Column {
                                Text("Encrypted Backup & Restore", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "AES-256-GCM encrypted using Android Keystore or a portable passphrase.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (uiState.settings.lastVaultBackupMillis > 0L) {
                            Text(
                                text = "Last local vault backup: ${Formatters.formatDate(uiState.settings.lastVaultBackupMillis)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.paid
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSaveLocalVault,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_vault_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Vault")
                            }
                            OutlinedButton(
                                onClick = onRestoreLocalVault,
                                enabled = uiState.hasLocalVaultBackup,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("restore_vault_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore Vault")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    passphraseInput = ""
                                    showExportPassphraseDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export .cpbak")
                            }
                            OutlinedButton(
                                onClick = {
                                    passphraseInput = ""
                                    showImportPassphraseDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import .cpbak")
                            }
                        }
                    }
                }
            }

            // Security & Privacy Commitment
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CardPay Privacy & Security Pledge",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• All cards, bills, and payment transactions stay 100% offline on your device.\n" +
                                "• Never collects full card numbers, CVV, PIN, OTP, or banking passwords.\n" +
                                "• Auto-updates payments only when you explicitly grant Notification Access & enable auto-recording.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showExportPassphraseDialog) {
        PassphrasePromptDialog(
            title = "Encrypt Backup File",
            subtitle = "Choose a passphrase (min 4 characters) to encrypt your .cpbak backup file.",
            passphrase = passphraseInput,
            onPassphraseChange = { passphraseInput = it },
            confirmLabel = "Export",
            onConfirm = {
                showExportPassphraseDialog = false
                onExportPassphraseBackup(passphraseInput)
            },
            onDismiss = { showExportPassphraseDialog = false }
        )
    }

    if (showImportPassphraseDialog) {
        PassphrasePromptDialog(
            title = "Decrypt Backup File",
            subtitle = "Enter the passphrase used when creating your .cpbak backup file.",
            passphrase = passphraseInput,
            onPassphraseChange = { passphraseInput = it },
            confirmLabel = "Choose File & Restore",
            onConfirm = {
                showImportPassphraseDialog = false
                onImportPassphraseBackup(passphraseInput)
            },
            onDismiss = { showImportPassphraseDialog = false }
        )
    }
}

@Composable
private fun PassphrasePromptDialog(
    title: String,
    subtitle: String,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = passphrase.length >= 4
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun NotificationActivityRow(entry: NotificationActivityEntry) {
    val ext = LocalCardPayColors.current
    val (badgeBg, badgeFg) = when (entry.classification) {
        MessageClassification.PAYMENT_BANK_CONFIRMED -> ext.paidContainer to ext.paid
        MessageClassification.PAYMENT_GATEWAY_PROCESSING -> ext.partialContainer to ext.partial
        MessageClassification.BILL_STATEMENT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        MessageClassification.PAYMENT_FAILED -> ext.overdueContainer to ext.overdue
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg
            ) {
                Text(
                    text = entry.classification.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeFg,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = Formatters.formatDate(entry.timestampMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val metaParts = buildList {
            add(entry.sourceLabel)
            entry.matchedCardLabel?.let { add(it) }
            entry.amount?.let { add(Formatters.formatInr(it)) }
        }
        Text(
            text = metaParts.joinToString(" • "),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = entry.reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
