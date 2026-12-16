package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.PaymentTransactionEntity
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import com.example.ui.CardPayUiState
import com.example.ui.TransactionItemUi
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.ScreenshotViewerDialog
import com.example.ui.components.TransactionStatusBadge
import com.example.ui.theme.AmountCardStyle
import com.example.ui.theme.AmountInlineStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

@Composable
fun PaymentsHistoryScreen(
    uiState: CardPayUiState,
    onAddPaymentClick: () -> Unit,
    onConfirmPendingTransaction: (PaymentTransactionEntity) -> Unit = {},
    onMarkPendingTransactionFailed: (PaymentTransactionEntity) -> Unit = {},
    onDeleteTransaction: (PaymentTransactionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    var selectedMonth by remember { mutableStateOf<String?>(null) }
    var selectedCardId by remember { mutableStateOf<Long?>(null) }
    var selectedApp by remember { mutableStateOf<PaymentApp?>(null) }
    var selectedStatus by remember { mutableStateOf<TransactionStatus?>(null) }
    var viewerScreenshotPath by remember { mutableStateOf<String?>(null) }

    val filtered = remember(
        uiState.allTransactions,
        selectedMonth,
        selectedCardId,
        selectedApp,
        selectedStatus
    ) {
        uiState.allTransactions.filter { item ->
            (selectedMonth == null || item.billingMonth == selectedMonth) &&
                (selectedCardId == null || item.cardId == selectedCardId) &&
                (selectedApp == null || item.transaction.paymentApp == selectedApp) &&
                (selectedStatus == null || item.transaction.paymentStatus == selectedStatus)
        }
    }

    val totalFilteredSuccess = remember(filtered) {
        filtered.filter { it.transaction.paymentStatus == TransactionStatus.SUCCESSFUL }
            .sumOf { it.transaction.paymentAmount }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddPaymentClick,
                icon = { Icon(Icons.Default.Add, contentDescription = "Add Payment") },
                text = { Text("Add Payment") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_payment")
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 920.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Payment History",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Track every payment across GPay, PhonePe, Paytm, CRED, and bank apps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Summary Strip
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total Paid (Filtered)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = Formatters.formatInr(totalFilteredSuccess),
                                    style = AmountCardStyle.copy(fontFamily = JetBrainsMono),
                                    color = ext.paid
                                )
                            }
                            Text(
                                text = "${filtered.size} transaction(s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Multi-Filter Rows: Month, Card, App, Status
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Month filter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedMonth == null,
                                onClick = { selectedMonth = null },
                                label = { Text("All Months") }
                            )
                            uiState.availableMonths.forEach { m ->
                                FilterChip(
                                    selected = selectedMonth == m,
                                    onClick = { selectedMonth = if (selectedMonth == m) null else m },
                                    label = { Text(Formatters.formatShortMonth(m)) }
                                )
                            }
                        }

                        // Card filter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedCardId == null,
                                onClick = { selectedCardId = null },
                                label = { Text("All Cards") }
                            )
                            uiState.cardsWithBills.forEach { c ->
                                FilterChip(
                                    selected = selectedCardId == c.card.cardId,
                                    onClick = {
                                        selectedCardId = if (selectedCardId == c.card.cardId) null else c.card.cardId
                                    },
                                    label = { Text("${c.card.bankName} ••${c.card.lastFourDigits}") }
                                )
                            }
                        }

                        // App & Status filters
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedApp == null,
                                onClick = { selectedApp = null },
                                label = { Text("All Apps") }
                            )
                            PaymentApp.entries.forEach { app ->
                                FilterChip(
                                    selected = selectedApp == app,
                                    onClick = { selectedApp = if (selectedApp == app) null else app },
                                    label = { Text(app.displayName) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedStatus == null,
                                onClick = { selectedStatus = null },
                                label = { Text("All Statuses") }
                            )
                            TransactionStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = selectedStatus == st,
                                    onClick = { selectedStatus = if (selectedStatus == st) null else st },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyVaultState(
                            title = "No matching payments",
                            subtitle = "Adjust filters or record a payment made via any UPI or banking app.",
                            actionLabel = "Add Payment",
                            onActionClick = onAddPaymentClick
                        )
                    }
                } else {
                    items(
                        items = filtered,
                        key = { it.transaction.transactionId }
                    ) { item ->
                        TransactionHistoryCard(
                            item = item,
                            onConfirmPending = { onConfirmPendingTransaction(item.transaction) },
                            onMarkFailed = { onMarkPendingTransactionFailed(item.transaction) },
                            onViewScreenshot = { path -> viewerScreenshotPath = path },
                            onDelete = { onDeleteTransaction(item.transaction) }
                        )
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
private fun TransactionHistoryCard(
    item: TransactionItemUi,
    onConfirmPending: () -> Unit,
    onMarkFailed: () -> Unit,
    onViewScreenshot: (String) -> Unit,
    onDelete: () -> Unit
) {
    val tx = item.transaction
    val ext = LocalCardPayColors.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_item_${tx.transactionId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (tx.paymentStatus == TransactionStatus.PENDING) {
                ext.partial.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(tx.paymentApp.brandColorHex).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tx.paymentApp.shortLabel.take(2).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(tx.paymentApp.brandColorHex),
                            fontWeight = FontWeight.Bold
                        )
                    }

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
                            text = "${item.bankName} ${item.cardName} (•••• ${item.lastFourDigits})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${Formatters.formatDate(tx.paymentDate)} • Bill: ${Formatters.formatBillingMonth(item.billingMonth)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tx.transactionReference.isNotBlank()) {
                            Text(
                                text = "Ref: ${tx.transactionReference}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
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
                    Row {
                        if (!tx.screenshotPath.isNullOrBlank()) {
                            IconButton(onClick = { onViewScreenshot(tx.screenshotPath) }) {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = "View screenshot",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete transaction",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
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
                            .testTag("history_confirm_pending_${tx.transactionId}"),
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
                            .testTag("history_fail_pending_${tx.transactionId}"),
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
