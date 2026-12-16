package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.logic.ParsedMessageType
import com.example.domain.logic.PaymentCoverage
import com.example.domain.logic.StatementTextParser
import com.example.domain.model.PaymentApp
import com.example.domain.util.Formatters
import com.example.ui.theme.LocalCardPayColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportStatementDialog(
    cards: List<CreditCardEntity>,
    openBills: List<BillWithDetails> = emptyList(),
    initialText: String = "",
    initialBillingMonth: String,
    onDismiss: () -> Unit,
    onSaveParsedStatement: (
        cardId: Long,
        billingMonth: String,
        totalAmount: Double,
        minimumDue: Double,
        dueDateMillis: Long
    ) -> Unit,
    onSaveParsedPayment: (
        cardId: Long,
        billingMonth: String,
        amount: Double,
        app: PaymentApp,
        transactionRef: String
    ) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val ext = LocalCardPayColors.current

    var rawText by remember { mutableStateOf(initialText) }
    val classified = remember(rawText, cards, openBills) {
        if (rawText.trim().length >= 8) {
            StatementTextParser.classify(rawText, cards, openBills = openBills)
        } else {
            null
        }
    }
    val parsed = classified?.parsed

    var selectedCardId by remember(cards) {
        mutableLongStateOf(cards.firstOrNull()?.cardId ?: 0L)
    }
    var messageType by remember { mutableStateOf(ParsedMessageType.BILL_STATEMENT) }
    var amountText by remember { mutableStateOf("") }
    var minDueText by remember { mutableStateOf("") }
    var dueDateMillis by remember {
        mutableLongStateOf(System.currentTimeMillis() + 10L * 24L * 60L * 60L * 1000L)
    }
    var billingMonth by remember { mutableStateOf(initialBillingMonth) }
    var selectedApp by remember { mutableStateOf(PaymentApp.CRED) }
    var transactionRef by remember { mutableStateOf("") }
    var showDuePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(parsed, selectedCardId) {
        if (parsed != null) {
            parsed.matchedCardId?.let { selectedCardId = it }
            messageType = parsed.messageType
            parsed.amount?.let { amt ->
                amountText = if (amt % 1.0 == 0.0) amt.toLong().toString() else amt.toString()
            }
            parsed.minimumDue?.let { min ->
                minDueText = if (min % 1.0 == 0.0) min.toLong().toString() else min.toString()
            }
            val matchedCard = cards.firstOrNull { it.cardId == (parsed.matchedCardId ?: selectedCardId) }
            val resolvedDue = parsed.dueDateMillis
                ?: matchedCard?.let { com.example.domain.logic.BillingCalculator.resolveScheduledDueDateMillis(it) }
            resolvedDue?.let { dueDateMillis = it }
            billingMonth = parsed.billingMonth
            parsed.detectedPaymentApp?.let { selectedApp = it }
            parsed.transactionRef?.let { transactionRef = it }
            errorMsg = null
        } else {
            val selectedCard = cards.firstOrNull { it.cardId == selectedCardId }
            selectedCard?.let {
                com.example.domain.logic.BillingCalculator.resolveScheduledDueDateMillis(it)?.let { scheduled ->
                    dueDateMillis = scheduled
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MarkEmailRead,
                            contentDescription = "Import statement",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Import SMS / Email Alert", style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Text(
                    text = "Paste or share a bank credit card SMS or email alert. CardPay extracts the card, amount, and due date locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.getText()?.text?.let { rawText = it }
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste Clipboard", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            val sampleCard = cards.firstOrNull()
                            val bank = sampleCard?.bankName ?: "HDFC Bank"
                            val last4 = sampleCard?.lastFourDigits ?: "4821"
                            rawText = "$bank Credit Card xx$last4 Statement generated. Total Amount Due: Rs. 28,500.00, Min Due: Rs. 1,425.00. Due Date: 20-Jan-2027."
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("load_sample_sms_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sample Bill SMS", style = MaterialTheme.typography.labelMedium)
                    }
                }

                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it; errorMsg = null },
                    label = { Text("Bank SMS or Email text") },
                    placeholder = { Text("e.g. HDFC Bank Card xx4821 Total Due Rs.25,000 Due Date 20-Dec-2026") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_sms_text_input")
                )

                if (parsed != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.paidContainer,
                        border = BorderStroke(1.dp, ext.paid.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "On-Device Engine (${parsed.confidencePercent}%): ${parsed.classification.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.paid,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Card: ${parsed.detectedBank ?: "Unknown"} •••• ${parsed.lastFourDigits ?: "????"}" +
                                    (parsed.amount?.let { " • ${Formatters.formatInr(it)}" } ?: ""),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (parsed.paymentCoverage != PaymentCoverage.NOT_APPLICABLE) {
                                val remText = parsed.remainingAfterPayment?.let { rem ->
                                    if (rem <= 0.01) " • ₹0 remaining" else " • ${Formatters.formatInr(rem)} remaining"
                                }.orEmpty()
                                Text(
                                    text = "${parsed.paymentCoverage.label} (${Formatters.formatBillingMonth(parsed.billingMonth)})$remText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.paid,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (parsed.minimumDue != null) {
                                Text(
                                    text = "Min Due: ${Formatters.formatInr(parsed.minimumDue)} • Bill: ${Formatters.formatBillingMonth(parsed.billingMonth)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (classified != null && rawText.trim().length >= 10) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.partialContainer,
                        border = BorderStroke(1.dp, ext.partial.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = classified.classification.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.partial,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${classified.reason}. Not auto-imported as a credit card bill.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Select matching card
                Text(
                    text = "Target Credit Card",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cards.forEach { card ->
                        FilterChip(
                            selected = selectedCardId == card.cardId,
                            onClick = { selectedCardId = card.cardId },
                            label = { Text("${card.bankName} ••${card.lastFourDigits}") }
                        )
                    }
                }

                // Statement vs Payment mode toggle
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = messageType == ParsedMessageType.BILL_STATEMENT,
                        onClick = { messageType = ParsedMessageType.BILL_STATEMENT },
                        label = { Text("Update Bill Statement") }
                    )
                    FilterChip(
                        selected = messageType == ParsedMessageType.PAYMENT_CONFIRMATION,
                        onClick = { messageType = ParsedMessageType.PAYMENT_CONFIRMATION },
                        label = { Text("Record Payment") }
                    )
                }

                MonthSelectorRow(
                    selectedMonth = billingMonth,
                    onMonthChanged = { billingMonth = it }
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        errorMsg = null
                    },
                    label = {
                        Text(
                            if (messageType == ParsedMessageType.BILL_STATEMENT) "Statement Amount (₹) *"
                            else "Payment Amount (₹) *"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_parsed_amount")
                )

                if (messageType == ParsedMessageType.BILL_STATEMENT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = minDueText,
                            onValueChange = { minDueText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Min Due (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { showDuePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .align(Alignment.CenterVertically)
                        ) {
                            Text("Due: ${Formatters.formatShortDate(dueDateMillis)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    var importAppExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = importAppExpanded,
                        onExpandedChange = { importAppExpanded = !importAppExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedApp.displayName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Payment App Used") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = importAppExpanded)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = importAppExpanded,
                            onDismissRequest = { importAppExpanded = false }
                        ) {
                            PaymentApp.entries.forEach { app ->
                                DropdownMenuItem(
                                    text = { Text(app.displayName) },
                                    onClick = {
                                        selectedApp = app
                                        importAppExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = transactionRef,
                        onValueChange = { transactionRef = it },
                        label = { Text("Transaction Ref / UTR (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                errorMsg?.let {
                    Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (selectedCardId == 0L) {
                                errorMsg = "Add a credit card first."
                                return@Button
                            }
                            val amt = amountText.toDoubleOrNull()
                            if (amt == null || amt <= 0.0) {
                                errorMsg = "Enter a valid amount."
                                return@Button
                            }
                            if (messageType == ParsedMessageType.BILL_STATEMENT) {
                                val minDue = minDueText.toDoubleOrNull() ?: (amt * 0.05)
                                onSaveParsedStatement(selectedCardId, billingMonth, amt, minDue, dueDateMillis)
                            } else {
                                onSaveParsedPayment(selectedCardId, billingMonth, amt, selectedApp, transactionRef)
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("apply_imported_alert_btn")
                    ) {
                        Text(
                            if (messageType == ParsedMessageType.BILL_STATEMENT) "Update Card Bill"
                            else "Save Payment"
                        )
                    }
                }
            }
        }
    }

    if (showDuePicker) {
        DatePickerModal(dueDateMillis, { dueDateMillis = it; showDuePicker = false }, { showDuePicker = false })
    }
}
