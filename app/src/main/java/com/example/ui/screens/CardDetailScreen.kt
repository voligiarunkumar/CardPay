package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.dao.CardWithBills
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentTransactionEntity
import com.example.domain.merchant.CardBenefitProfile
import com.example.domain.merchant.OfficialCardBenefitsCatalog
import com.example.domain.model.BillStatus
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import com.example.ui.components.BillStatusBadge
import com.example.ui.components.CardColorGradients
import com.example.ui.components.ScreenshotViewerDialog
import com.example.ui.components.TransactionStatusBadge
import com.example.ui.theme.AmountCardStyle
import com.example.ui.theme.AmountInlineStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailScreen(
    cardWithBills: CardWithBills?,
    onBack: () -> Unit,
    onPayNowClick: (BillWithDetails) -> Unit,
    onAddPaymentClick: (BillWithDetails) -> Unit,
    onAddMonthlyStatementClick: (CreditCardEntity) -> Unit,
    onEditDueScheduleClick: (CreditCardEntity) -> Unit,
    onConfirmPendingTransaction: (PaymentTransactionEntity) -> Unit = {},
    onMarkPendingTransactionFailed: (PaymentTransactionEntity) -> Unit = {},
    onDeleteTransaction: (PaymentTransactionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    var viewerScreenshotPath by remember { mutableStateOf<String?>(null) }

    if (cardWithBills == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Card Details") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Credit card not found.")
            }
        }
        return
    }

    val card = cardWithBills.card
    val sortedBills = remember(cardWithBills.bills) {
        cardWithBills.bills.sortedByDescending { it.bill.billingMonth }
    }
    var selectedBillId by remember(sortedBills) {
        mutableStateOf(sortedBills.firstOrNull()?.bill?.billId)
    }
    val selectedBill = sortedBills.firstOrNull { it.bill.billId == selectedBillId } ?: sortedBills.firstOrNull()
    val gradient = CardColorGradients[card.cardColorIndex.coerceIn(0, CardColorGradients.lastIndex)]

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("${card.bankName} •••• ${card.lastFourDigits}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Visual Card Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(gradient))
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = card.bankName.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = card.cardName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Text(
                                text = "••••  ••••  ••••  ${card.lastFourDigits}",
                                style = AmountInlineStyle.copy(fontFamily = JetBrainsMono),
                                color = Color.White
                            )
                            card.creditLimit?.let {
                                Text(
                                    text = "Credit Limit: ${Formatters.formatInr(it)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                // Bill Generation & Due Schedule Strip (Always visible & editable)
                item {
                    val billGenText = Formatters.formatCardBillGenSchedule(
                        billGenDayOfMonth = card.billGenDayOfMonth,
                        billGenDayRangeStart = card.billGenDayRangeStart,
                        billGenDayRangeEnd = card.billGenDayRangeEnd
                    )
                    val dueShort = Formatters.formatCardDueScheduleShort(
                        dueDayOfMonth = card.dueDayOfMonth,
                        dueDayRangeStart = card.dueDayRangeStart,
                        dueDayRangeEnd = card.dueDayRangeEnd
                    )
                    val inBillGenWindow = com.example.domain.logic.BillingCalculator.isWithinBillGenWindow(
                        card = card,
                        leadDays = 0
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (inBillGenWindow) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = "Monthly bill generation schedule",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (inBillGenWindow) "$billGenText • Auto-Detect Active" else billGenText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("detail_due_schedule_text")
                                    )
                                    if (dueShort != null) {
                                        Text(
                                            text = "Due Cycle: $dueShort",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Notifications & auto-detection trigger within your bill generation date range",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onEditDueScheduleClick(card) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("detail_edit_due_schedule_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Update", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Stored Card Benefits & Rewards Summary (for QR Best-Card Advisor)
                item {
                    val benefits = remember(card.benefitProfileJson, card.bankName, card.cardName) {
                        CardBenefitProfile.fromJson(card.benefitProfileJson)
                            ?: OfficialCardBenefitsCatalog.resolveDefault(card.bankName, card.cardName)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_card_benefits_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                        imageVector = Icons.Default.Stars,
                                        contentDescription = "Card benefits",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Stored Card Benefits",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (benefits.isRupayUpiEnabled) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ext.paidContainer
                                    ) {
                                        Text(
                                            text = "RuPay UPI",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.paid,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = benefits.benefitSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val topRates = benefits.categoryRates.entries
                                .sortedByDescending { it.value }
                                .take(4)
                                .joinToString(" • ") { "${it.key.label} ${it.value}%" }
                            Text(
                                text = "Base ${benefits.baseRewardRatePercent}%" +
                                    (if (topRates.isNotBlank()) " • $topRates" else ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Source: ${benefits.officialSourceLabel} (editable via My Cards > Edit)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Separate Monthly Statement Tabs
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Monthly Statements",
                                style = MaterialTheme.typography.titleMedium
                            )
                            OutlinedButton(
                                onClick = { onAddMonthlyStatementClick(card) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Month", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (sortedBills.isEmpty()) {
                            Text(
                                text = "No monthly statements yet. Tap 'Add Month' to add one.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sortedBills.forEach { item ->
                                    FilterChip(
                                        selected = item.bill.billId == selectedBill?.bill?.billId,
                                        onClick = { selectedBillId = item.bill.billId },
                                        label = {
                                            Text(
                                                "${Formatters.formatBillingMonth(item.bill.billingMonth)} (${item.bill.paymentStatus.label})"
                                            )
                                        },
                                        modifier = Modifier.testTag("statement_tab_${item.bill.billingMonth}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Selected Monthly Statement Details
                selectedBill?.let { b ->
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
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
                                    Text(
                                        text = Formatters.formatBillingMonth(b.bill.billingMonth),
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    BillStatusBadge(status = b.bill.paymentStatus)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Statement Bill", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(Formatters.formatInr(b.bill.totalAmount), style = AmountCardStyle.copy(fontFamily = JetBrainsMono))
                                    }
                                    Column {
                                        Text("Already Paid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(Formatters.formatInr(b.bill.paidAmount), style = AmountCardStyle.copy(fontFamily = JetBrainsMono), color = ext.paid)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            Formatters.formatInr(b.bill.remainingAmount),
                                            style = AmountCardStyle.copy(fontFamily = JetBrainsMono),
                                            color = if (b.bill.remainingAmount > 0) ext.partial else ext.paid
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Min Due: ${Formatters.formatInr(b.bill.minimumDue)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Due Date: ${Formatters.formatFullDate(b.bill.dueDate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                val pendingTxs = b.transactions.filter { it.paymentStatus == TransactionStatus.PENDING }
                                if (pendingTxs.isNotEmpty()) {
                                    val pendingTotal = pendingTxs.sumOf { it.paymentAmount }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = ext.partialContainer,
                                        border = BorderStroke(1.dp, ext.partial.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = "Processing payment",
                                                tint = ext.partial,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Processing ${Formatters.formatInr(pendingTotal)} • Will auto-confirm when bank SMS arrives (or confirm below).",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ext.partial,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (b.bill.paymentStatus != BillStatus.PAID && b.bill.remainingAmount > 0.0) {
                                        Button(
                                            onClick = { onPayNowClick(b) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("detail_pay_now_btn"),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (b.bill.paymentStatus == BillStatus.OVERDUE) ext.overdue else MaterialTheme.colorScheme.primary
                                            )
                                        ) {
                                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("PAY NOW", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onAddPaymentClick(b) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("detail_add_payment_btn"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add Payment")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Payments for ${Formatters.formatBillingMonth(b.bill.billingMonth)} (${b.transactions.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (b.transactions.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No payments recorded for this statement month yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = b.transactions.sortedByDescending { it.paymentDate },
                            key = { it.transactionId }
                        ) { tx ->
                            StatementTransactionRow(
                                tx = tx,
                                onConfirmPending = { onConfirmPendingTransaction(tx) },
                                onMarkFailed = { onMarkPendingTransactionFailed(tx) },
                                onViewScreenshot = { path -> viewerScreenshotPath = path },
                                onDelete = { onDeleteTransaction(tx) }
                            )
                        }
                    }
                }
            }
        }
    }

    viewerScreenshotPath?.let { path ->
        ScreenshotViewerDialog(pathOrUri = path, onDismiss = { viewerScreenshotPath = null })
    }
}

@Composable
private fun StatementTransactionRow(
    tx: PaymentTransactionEntity,
    onConfirmPending: () -> Unit,
    onMarkFailed: () -> Unit,
    onViewScreenshot: (String) -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalCardPayColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (tx.paymentStatus == TransactionStatus.PENDING) {
                ext.partial.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(tx.paymentApp.brandColorHex))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = tx.paymentApp.displayName,
                                style = MaterialTheme.typography.titleSmall
                            )
                            TransactionStatusBadge(status = tx.paymentStatus)
                        }
                        Text(
                            text = Formatters.formatDate(tx.paymentDate) +
                                if (tx.transactionReference.isNotBlank()) " • Ref: ${tx.transactionReference}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tx.notes.isNotBlank()) {
                            Text(
                                text = tx.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = Formatters.formatInr(tx.paymentAmount),
                        style = AmountInlineStyle.copy(fontFamily = JetBrainsMono),
                        color = when (tx.paymentStatus) {
                            TransactionStatus.SUCCESSFUL -> ext.paid
                            TransactionStatus.PENDING -> ext.partial
                            TransactionStatus.FAILED -> ext.overdue
                        },
                        fontWeight = FontWeight.Bold
                    )
                    if (!tx.screenshotPath.isNullOrBlank()) {
                        IconButton(onClick = { onViewScreenshot(tx.screenshotPath) }) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = "View receipt screenshot",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete transaction",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (tx.paymentStatus == TransactionStatus.PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onConfirmPending,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("confirm_pending_tx_${tx.transactionId}"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ext.paid),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Confirm Paid", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onMarkFailed,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("fail_pending_tx_${tx.transactionId}"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ext.overdue),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.overdue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Mark Failed", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
