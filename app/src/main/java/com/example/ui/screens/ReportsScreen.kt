package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import com.example.ui.CardPayUiState
import com.example.ui.components.EmptyVaultState
import com.example.ui.theme.AmountCardStyle
import com.example.ui.theme.AmountHeroStyle
import com.example.ui.theme.AmountInlineStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

private enum class ReportPeriod(val label: String) {
    MONTHLY("Monthly Report"),
    YEARLY("Yearly Report")
}

private data class AppPaymentStat(
    val app: PaymentApp,
    val totalAmount: Double,
    val txCount: Int,
    val sharePercent: Float
)

@Composable
fun ReportsScreen(
    uiState: CardPayUiState,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    var reportPeriod by remember { mutableStateOf(ReportPeriod.MONTHLY) }

    val years = remember(uiState.availableMonths) {
        uiState.availableMonths.map { it.take(4) }.distinct().sortedDescending()
    }
    var selectedYear by remember(years) {
        mutableStateOf(years.firstOrNull() ?: Formatters.toYearMonth(System.currentTimeMillis()).take(4))
    }
    var selectedMonth by remember(uiState.selectedBillingMonth) {
        mutableStateOf(uiState.selectedBillingMonth)
    }

    val successfulTx = remember(uiState.allTransactions, reportPeriod, selectedMonth, selectedYear) {
        uiState.allTransactions.filter { item ->
            item.transaction.paymentStatus == TransactionStatus.SUCCESSFUL &&
                when (reportPeriod) {
                    ReportPeriod.MONTHLY -> item.billingMonth == selectedMonth
                    ReportPeriod.YEARLY -> item.billingMonth.startsWith(selectedYear)
                }
        }
    }

    val totalPaidInPeriod = remember(successfulTx) {
        successfulTx.sumOf { it.transaction.paymentAmount }
    }

    val appStats = remember(successfulTx, totalPaidInPeriod) {
        successfulTx
            .groupBy { it.transaction.paymentApp }
            .map { (app, list) ->
                val sum = list.sumOf { it.transaction.paymentAmount }
                val share = if (totalPaidInPeriod > 0.0) ((sum / totalPaidInPeriod) * 100f).toFloat() else 0f
                AppPaymentStat(
                    app = app,
                    totalAmount = sum,
                    txCount = list.size,
                    sharePercent = share
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    val monthlyBarSeries = remember(uiState.allBills, selectedYear) {
        uiState.allBills
            .filter { it.bill.billingMonth.startsWith(selectedYear) }
            .groupBy { it.bill.billingMonth }
            .toSortedMap()
            .map { (month, list) ->
                Triple(
                    Formatters.formatShortMonth(month),
                    list.sumOf { it.bill.totalAmount },
                    list.sumOf { it.bill.paidAmount }
                )
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Payment App Summary",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Analyze how much you paid through Google Pay, PhonePe, Paytm, CRED, and more.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Monthly vs Yearly Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportPeriod.entries.forEach { period ->
                            FilterChip(
                                selected = reportPeriod == period,
                                onClick = { reportPeriod = period },
                                label = { Text(period.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (reportPeriod == ReportPeriod.MONTHLY) {
                            uiState.availableMonths.forEach { month ->
                                FilterChip(
                                    selected = selectedMonth == month,
                                    onClick = { selectedMonth = month },
                                    label = { Text(Formatters.formatBillingMonth(month)) }
                                )
                            }
                        } else {
                            years.forEach { year ->
                                FilterChip(
                                    selected = selectedYear == year,
                                    onClick = { selectedYear = year },
                                    label = { Text("Year $year") }
                                )
                            }
                        }
                    }
                }
            }

            if (appStats.isEmpty()) {
                item {
                    EmptyVaultState(
                        title = "No payments in this period",
                        subtitle = "Record successful bill payments to view app-wise charts and insights."
                    )
                }
            } else {
                // Pie / Donut Chart Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Payment App Share",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (reportPeriod == ReportPeriod.MONTHLY) {
                                            Formatters.formatBillingMonth(selectedMonth)
                                        } else {
                                            "Full Year $selectedYear"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = Formatters.formatInr(totalPaidInPeriod),
                                    style = AmountHeroStyle.copy(fontFamily = JetBrainsMono),
                                    color = ext.paid
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                PaymentAppDonutChart(
                                    stats = appStats,
                                    modifier = Modifier.size(148.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    appStats.forEach { stat ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(stat.app.brandColorHex))
                                                )
                                                Text(
                                                    text = stat.app.shortLabel,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            Text(
                                                text = "${stat.sharePercent.toInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bar Chart Card (App-wise or Monthly Comparison)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "App Spend Comparison",
                                style = MaterialTheme.typography.titleMedium
                            )
                            PaymentAppBarChart(
                                stats = appStats,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            )
                        }
                    }
                }

                // Monthly Bill vs Paid Bar Summary (when available)
                if (monthlyBarSeries.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "$selectedYear Statement vs Paid",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                monthlyBarSeries.forEach { (monthLabel, totalBill, paid) ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(monthLabel, style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                "${Formatters.formatInr(paid)} / ${Formatters.formatInr(totalBill)}",
                                                style = AmountInlineStyle.copy(fontFamily = JetBrainsMono)
                                            )
                                        }
                                        val ratio = if (totalBill > 0) (paid / totalBill).toFloat().coerceIn(0f, 1f) else 1f
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(ratio)
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(ext.paid)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Individual App Breakdown List
                item {
                    Text(
                        text = "Breakdown by Application",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                items(appStats, key = { it.app.name }) { stat ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(stat.app.brandColorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stat.app.shortLabel.take(2).uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column {
                                    Text(stat.app.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${stat.txCount} payment(s) • ${stat.sharePercent.toInt()}% of total",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = Formatters.formatInr(stat.totalAmount),
                                style = AmountCardStyle.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentAppDonutChart(
    stats: List<AppPaymentStat>,
    modifier: Modifier = Modifier
) {
    val total = stats.sumOf { it.totalAmount }.coerceAtLeast(1.0)
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        var startAngle = -90f

        stats.forEach { stat ->
            val sweep = ((stat.totalAmount / total) * 360.0).toFloat()
            drawArc(
                color = Color(stat.app.brandColorHex),
                startAngle = startAngle,
                sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            startAngle += sweep
        }
    }
}

@Composable
private fun PaymentAppBarChart(
    stats: List<AppPaymentStat>,
    modifier: Modifier = Modifier
) {
    val maxAmt = stats.maxOfOrNull { it.totalAmount }?.coerceAtLeast(1.0) ?: 1.0
    val barBg = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val count = stats.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.56f).coerceAtMost(56.dp.toPx())
            val maxHeight = size.height - 8.dp.toPx()

            stats.forEachIndexed { index, stat ->
                val ratio = (stat.totalAmount / maxAmt).toFloat().coerceIn(0.05f, 1f)
                val barHeight = maxHeight * ratio
                val left = index * slotWidth + (slotWidth - barWidth) / 2f

                // Track
                drawRoundRect(
                    color = barBg,
                    topLeft = Offset(left, 4.dp.toPx()),
                    size = Size(barWidth, maxHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
                // Active Bar
                drawRoundRect(
                    color = Color(stat.app.brandColorHex),
                    topLeft = Offset(left, 4.dp.toPx() + (maxHeight - barHeight)),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            stats.forEach { stat ->
                Text(
                    text = stat.app.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
