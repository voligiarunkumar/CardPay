package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.dao.BillWithDetails
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import com.example.ui.theme.AmountCardStyle
import com.example.ui.theme.AmountInlineStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

val CardColorGradients = listOf(
    listOf(Color(0xFF0B1F3B), Color(0xFF1D4ED8)), // HDFC Deep Navy-Blue
    listOf(Color(0xFF0F2942), Color(0xFF0E7490)), // SBI Teal-Navy
    listOf(Color(0xFF3B1912), Color(0xFFC2410C)), // ICICI Amber-Espresso
    listOf(Color(0xFF3A0D2E), Color(0xFF9D174D)), // Axis Burgundy
    listOf(Color(0xFF1E1B4B), Color(0xFF4338CA)), // Indigo Slate
    listOf(Color(0xFF064E3B), Color(0xFF0F9D58))  // Emerald Vault
)

@Composable
fun BillStatusBadge(
    status: BillStatus,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    val (bg, fg, icon) = when (status) {
        BillStatus.PAID -> Triple(ext.paidContainer, ext.paid, Icons.Default.CheckCircle)
        BillStatus.PARTIALLY_PAID -> Triple(ext.partialContainer, ext.partial, Icons.Default.Schedule)
        BillStatus.OVERDUE -> Triple(ext.overdueContainer, ext.overdue, Icons.Default.WarningAmber)
        BillStatus.UNPAID -> Triple(ext.unpaidContainer, ext.unpaid, Icons.Default.ErrorOutline)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun TransactionStatusBadge(status: TransactionStatus) {
    val ext = LocalCardPayColors.current
    val (bg, fg, label) = when (status) {
        TransactionStatus.SUCCESSFUL -> Triple(ext.paidContainer, ext.paid, status.label)
        TransactionStatus.FAILED -> Triple(ext.overdueContainer, ext.overdue, status.label)
        TransactionStatus.PENDING -> Triple(ext.partialContainer, ext.partial, "Processing")
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (status == TransactionStatus.PENDING) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Processing",
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PaymentAppBreakdownChip(
    app: PaymentApp,
    amount: Double,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(app.brandColorHex))
            )
            Text(
                text = "${app.displayName}:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = Formatters.formatInr(amount),
                style = AmountInlineStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun CreditCardBillCard(
    billWithDetails: BillWithDetails,
    onPayNowClick: () -> Unit,
    onViewDetailsClick: () -> Unit,
    onAddPaymentClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val card = billWithDetails.card
    val bill = billWithDetails.bill
    val ext = LocalCardPayColors.current
    val gradient = CardColorGradients[card.cardColorIndex.coerceIn(0, CardColorGradients.lastIndex)]

    val appBreakdown = billWithDetails.transactions
        .filter { it.paymentStatus == TransactionStatus.SUCCESSFUL }
        .groupBy { it.paymentApp }
        .mapValues { (_, list) -> list.sumOf { it.paymentAmount } }
        .entries
        .sortedByDescending { it.value }

    val progress = if (bill.totalAmount > 0.0) {
        (bill.paidAmount / bill.totalAmount).toFloat().coerceIn(0f, 1f)
    } else 1f

    val progressColor = when (bill.paymentStatus) {
        BillStatus.PAID -> ext.paid
        BillStatus.PARTIALLY_PAID -> ext.partial
        BillStatus.OVERDUE -> ext.overdue
        BillStatus.UNPAID -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bill_card_${card.cardId}_${bill.billingMonth}")
            .clickable(onClick = onViewDetailsClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (bill.paymentStatus == BillStatus.OVERDUE) {
                ext.overdue.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Sleek Navy/Bank Header Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(gradient))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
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
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreditCard,
                                contentDescription = "${card.bankName} card",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = card.bankName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${card.cardName}  •••• ${card.lastFourDigits}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    BillStatusBadge(status = bill.paymentStatus)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Statement, Paid, Remaining metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AmountMetricColumn(
                        label = "Statement",
                        amount = bill.totalAmount,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AmountMetricColumn(
                        label = "Paid",
                        amount = bill.paidAmount,
                        color = ext.paid
                    )
                    AmountMetricColumn(
                        label = "Remaining",
                        amount = bill.remainingAmount,
                        color = when {
                            bill.remainingAmount <= 0.0 -> ext.paid
                            bill.paymentStatus == BillStatus.OVERDUE -> ext.overdue
                            else -> ext.partial
                        },
                        alignEnd = true
                    )
                }

                // Progress indicator + Due date
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = progressColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Due Date: ${Formatters.formatFullDate(bill.dueDate)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (bill.paymentStatus != BillStatus.PAID) {
                            val countdown = Formatters.dueCountdownLabel(bill.dueDate)
                            Text(
                                text = countdown,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bill.paymentStatus == BillStatus.OVERDUE) ext.overdue else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    val billGenShort = Formatters.formatCardBillGenScheduleShort(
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
                    val inDueWindow = com.example.domain.logic.BillingCalculator.isWithinCardDueWindow(
                        card = card,
                        leadDays = 2
                    )
                    val parts = buildList {
                        if (billGenShort != null) add("Bill Gen: $billGenShort")
                        if (dueShort != null) add("Due Cycle: $dueShort")
                    }
                    if (parts.isNotEmpty()) {
                        val suffix = when {
                            inBillGenWindow -> " • Bill Gen Window Active"
                            inDueWindow -> " • Due Window Active"
                            else -> ""
                        }
                        Text(
                            text = parts.joinToString("  |  ") + suffix,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (inBillGenWindow || inDueWindow) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (inBillGenWindow || inDueWindow) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.testTag("bill_card_schedule_${bill.billId}")
                        )
                    }
                }

                // Payment app breakdown
                if (appBreakdown.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Payment Breakdown",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            appBreakdown.forEach { (app, total) ->
                                PaymentAppBreakdownChip(app = app, amount = total)
                            }
                        }
                    }
                }

                val pendingTxs = billWithDetails.transactions.filter { it.paymentStatus == TransactionStatus.PENDING }
                if (pendingTxs.isNotEmpty() && bill.paymentStatus != BillStatus.PAID) {
                    val totalProcessing = pendingTxs.sumOf { it.paymentAmount }
                    val latestPending = pendingTxs.maxByOrNull { it.paymentDate }!!
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.partialContainer,
                        border = BorderStroke(1.dp, ext.partial.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_processing_payment_banner_${bill.billId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Payment processing",
                                tint = ext.partial,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Processing ${Formatters.formatInr(totalProcessing)} via ${latestPending.paymentApp.displayName} • Awaiting bank SMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.partial,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                val failedTxs = billWithDetails.transactions.filter { it.paymentStatus == TransactionStatus.FAILED }
                if (failedTxs.isNotEmpty() && bill.paymentStatus != BillStatus.PAID) {
                    val latestFailed = failedTxs.maxByOrNull { it.paymentDate }!!
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.overdueContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_failed_attempt_banner_${bill.billId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Failed payment",
                                tint = ext.overdue,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${failedTxs.size} failed attempt (${latestFailed.paymentApp.displayName} • ${Formatters.formatInr(latestFailed.paymentAmount)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.overdue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Action Row: Hide PAY NOW when fully paid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bill.paymentStatus != BillStatus.PAID && bill.remainingAmount > 0.0) {
                        Button(
                            onClick = onPayNowClick,
                            modifier = Modifier
                                .weight(1.2f)
                                .minimumInteractiveComponentSize()
                                .testTag("pay_now_btn_${bill.billId}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (bill.paymentStatus == BillStatus.OVERDUE) {
                                    ext.overdue
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Payments,
                                contentDescription = "Pay Now",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PAY NOW",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onViewDetailsClick,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("view_details_btn_${bill.billId}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "DETAILS",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "View details",
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (bill.paymentStatus != BillStatus.PAID && bill.remainingAmount > 0.0) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onAddPaymentClick)
                                .testTag("add_payment_icon_${bill.billId}"),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = "Record offline payment",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmountMetricColumn(
    label: String,
    amount: Double,
    color: Color,
    alignEnd: Boolean = false
) {
    Column(
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = Formatters.formatInr(amount),
            style = AmountCardStyle.copy(fontFamily = JetBrainsMono),
            color = color
        )
    }
}

@Composable
fun EmptyVaultState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_vault),
            contentDescription = title,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(170.dp)
                .clip(RoundedCornerShape(18.dp)),
            contentScale = ContentScale.Crop
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onActionClick != null) {
            Button(
                onClick = onActionClick,
                modifier = Modifier.minimumInteractiveComponentSize(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}
