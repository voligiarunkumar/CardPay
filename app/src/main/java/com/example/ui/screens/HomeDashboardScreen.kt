package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.BillWithDetails
import com.example.domain.model.BillStatus
import com.example.domain.util.Formatters
import com.example.ui.CardPayUiState
import com.example.ui.components.CreditCardBillCard
import com.example.ui.components.EmptyVaultState
import com.example.ui.theme.AmountCardStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

private enum class DashboardFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    PAID("Paid"),
    OVERDUE("Overdue")
}

@Composable
fun HomeDashboardScreen(
    uiState: CardPayUiState,
    onSelectMonth: (String) -> Unit,
    onPayNowClick: (BillWithDetails) -> Unit,
    onViewDetailsClick: (Long) -> Unit,
    onAddPaymentClick: (BillWithDetails) -> Unit,
    onAddCardClick: () -> Unit,
    onImportAlertClick: () -> Unit,
    onScanQrClick: () -> Unit = {},
    onApplyDetectedAlert: (com.example.data.preferences.DetectedAlertDraft) -> Unit,
    onDismissDetectedAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeFilter by remember { mutableStateOf(DashboardFilter.ALL) }
    val ext = LocalCardPayColors.current

    val filteredBills = remember(uiState.currentMonthBills, activeFilter) {
        when (activeFilter) {
            DashboardFilter.ALL -> uiState.currentMonthBills
            DashboardFilter.PENDING -> uiState.currentMonthBills.filter {
                it.bill.paymentStatus == BillStatus.UNPAID ||
                    it.bill.paymentStatus == BillStatus.PARTIALLY_PAID ||
                    it.bill.paymentStatus == BillStatus.OVERDUE
            }
            DashboardFilter.PAID -> uiState.currentMonthBills.filter {
                it.bill.paymentStatus == BillStatus.PAID
            }
            DashboardFilter.OVERDUE -> uiState.currentMonthBills.filter {
                it.bill.paymentStatus == BillStatus.OVERDUE
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Navy Fintech Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(ext.navyBannerStart, ext.navyBannerEnd)
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "CardPay",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "All Credit Cards in One Place • ${uiState.dashboardSummary.activeCardsCount} Cards",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onImportAlertClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_import_sms_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.MarkEmailRead, contentDescription = "Import SMS or Email", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import Bill", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                            Button(
                                onClick = onAddCardClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_add_card_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = ext.navyBannerStart
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add card", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Card", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        // Quick Shortcut: Merchant UPI QR Scanner & Best Card Advisor
                        Button(
                            onClick = onScanQrClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_scan_qr_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.paid,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "Scan Merchant QR",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Scan Merchant QR • Best Card Advisor",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        // Billing Month Switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.availableMonths.forEach { month ->
                                val selected = month == uiState.selectedBillingMonth
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectMonth(month) },
                                    label = {
                                        Text(
                                            text = Formatters.formatBillingMonth(month),
                                            color = if (selected) ext.navyBannerStart else Color.White
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color.White,
                                        containerColor = Color.White.copy(alpha = 0.12f)
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = Color.White.copy(alpha = 0.25f)
                                    )
                                )
                            }
                        }

                        if (uiState.dashboardSummary.overdueCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ext.overdue.copy(alpha = 0.92f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = "Overdue alert",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${uiState.dashboardSummary.overdueCount} credit card bill(s) overdue! Pay now to avoid late fees.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Detected SMS / Email Notification Drafts Banner
            if (uiState.detectedAlerts.isNotEmpty()) {
                items(
                    items = uiState.detectedAlerts,
                    key = { "alert_${it.id}" }
                ) { draft ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = ext.paidContainer),
                        border = BorderStroke(1.dp, ext.paid.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${draft.sourceLabel} Detected • ${draft.bankName} •••• ${draft.lastFourDigits}",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.paid,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (draft.messageType == com.example.domain.logic.ParsedMessageType.BILL_STATEMENT) {
                                    "Statement Bill: ${Formatters.formatInr(draft.amount)} (${Formatters.formatBillingMonth(draft.billingMonth)})"
                                } else {
                                    "Payment Alert: ${Formatters.formatInr(draft.amount)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onApplyDetectedAlert(draft) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.paid)
                                ) {
                                    Text("Update Card Bill")
                                }
                                androidx.compose.material3.TextButton(
                                    onClick = { onDismissDetectedAlert(draft.id) }
                                ) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }

            // 4 Summary KPI Cards
            item {
                val summary = uiState.dashboardSummary
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryKpiCard(
                                title = "Total Bills",
                                amount = summary.totalBillsAmount,
                                subtitle = "${summary.activeCardsCount} cards",
                                icon = Icons.Default.AccountBalanceWallet,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f).testTag("kpi_total_bills")
                            )
                            SummaryKpiCard(
                                title = "Total Paid",
                                amount = summary.totalPaidAmount,
                                subtitle = "Confirmed",
                                icon = Icons.Default.CheckCircle,
                                accentColor = ext.paid,
                                modifier = Modifier.weight(1f).testTag("kpi_total_paid")
                            )
                            SummaryKpiCard(
                                title = "Pending Amount",
                                amount = summary.totalPendingAmount,
                                subtitle = "Remaining",
                                icon = Icons.Default.Schedule,
                                accentColor = ext.partial,
                                modifier = Modifier.weight(1f).testTag("kpi_total_pending")
                            )
                            SummaryKpiCard(
                                title = "Upcoming Due",
                                amount = summary.upcomingDueAmount,
                                subtitle = "${summary.overdueCount} overdue",
                                icon = Icons.Default.WarningAmber,
                                accentColor = if (summary.overdueCount > 0) ext.overdue else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f).testTag("kpi_upcoming_due")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryKpiCard(
                                title = "Total Bills",
                                amount = summary.totalBillsAmount,
                                subtitle = "${summary.activeCardsCount} active cards",
                                icon = Icons.Default.AccountBalanceWallet,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f).testTag("kpi_total_bills")
                            )
                            SummaryKpiCard(
                                title = "Total Paid",
                                amount = summary.totalPaidAmount,
                                subtitle = "Successful",
                                icon = Icons.Default.CheckCircle,
                                accentColor = ext.paid,
                                modifier = Modifier.weight(1f).testTag("kpi_total_paid")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryKpiCard(
                                title = "Pending Amount",
                                amount = summary.totalPendingAmount,
                                subtitle = "To be settled",
                                icon = Icons.Default.Schedule,
                                accentColor = ext.partial,
                                modifier = Modifier.weight(1f).testTag("kpi_total_pending")
                            )
                            SummaryKpiCard(
                                title = "Upcoming Due",
                                amount = summary.upcomingDueAmount,
                                subtitle = if (summary.overdueCount > 0) "${summary.overdueCount} overdue" else "Due soon",
                                icon = Icons.Default.WarningAmber,
                                accentColor = if (summary.overdueCount > 0) ext.overdue else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f).testTag("kpi_upcoming_due")
                            )
                        }
                    }
                }
            }

            // Section Header + Filter Pills
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Credit Card Bills (${Formatters.formatBillingMonth(uiState.selectedBillingMonth)})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashboardFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("dashboard_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (filteredBills.isEmpty()) {
                item {
                    EmptyVaultState(
                        title = "No bills in ${Formatters.formatBillingMonth(uiState.selectedBillingMonth)}",
                        subtitle = "Add a credit card or record a monthly statement to start tracking bills and payments.",
                        actionLabel = "Add Credit Card",
                        onActionClick = onAddCardClick
                    )
                }
            } else {
                items(
                    items = filteredBills,
                    key = { it.bill.billId }
                ) { billWithDetails ->
                    CreditCardBillCard(
                        billWithDetails = billWithDetails,
                        onPayNowClick = { onPayNowClick(billWithDetails) },
                        onViewDetailsClick = { onViewDetailsClick(billWithDetails.card.cardId) },
                        onAddPaymentClick = { onAddPaymentClick(billWithDetails) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryKpiCard(
    title: String,
    amount: Double,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = Formatters.formatInr(amount),
                style = AmountCardStyle.copy(fontFamily = JetBrainsMono),
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
