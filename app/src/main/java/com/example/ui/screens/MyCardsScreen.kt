package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.CardWithBills
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.util.Formatters
import com.example.ui.CardPayUiState
import com.example.ui.components.BillStatusBadge
import com.example.ui.components.CardColorGradients
import com.example.ui.components.EmptyVaultState
import com.example.ui.theme.AmountInlineStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

@Composable
fun MyCardsScreen(
    uiState: CardPayUiState,
    onAddCardClick: () -> Unit,
    onEditCardClick: (CreditCardEntity) -> Unit,
    onEditDueScheduleClick: (CreditCardEntity) -> Unit,
    onDeleteCardConfirmed: (CreditCardEntity) -> Unit,
    onAddStatementClick: (CreditCardEntity) -> Unit,
    onCardClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var cardPendingDelete by remember { mutableStateOf<CreditCardEntity?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddCardClick,
                icon = { Icon(Icons.Default.Add, contentDescription = "Add Credit Card") },
                text = { Text("Add Credit Card") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_credit_card")
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "My Credit Cards",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Manage cards, limits, and monthly statements securely offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (uiState.cardsWithBills.isEmpty()) {
                    item {
                        EmptyVaultState(
                            title = "No credit cards added yet",
                            subtitle = "Add your HDFC, SBI, ICICI, Axis, or other cards using only the last 4 digits.",
                            actionLabel = "Add Credit Card",
                            onActionClick = onAddCardClick
                        )
                    }
                } else {
                    items(
                        items = uiState.cardsWithBills,
                        key = { it.card.cardId }
                    ) { cardWithBills ->
                        WalletCardItem(
                            cardWithBills = cardWithBills,
                            selectedMonth = uiState.selectedBillingMonth,
                            onClick = { onCardClick(cardWithBills.card.cardId) },
                            onEdit = { onEditCardClick(cardWithBills.card) },
                            onEditDueSchedule = { onEditDueScheduleClick(cardWithBills.card) },
                            onDelete = { cardPendingDelete = cardWithBills.card },
                            onAddStatement = { onAddStatementClick(cardWithBills.card) }
                        )
                    }
                }
            }
        }
    }

    cardPendingDelete?.let { card ->
        AlertDialog(
            onDismissRequest = { cardPendingDelete = null },
            title = { Text("Delete ${card.bankName}?") },
            text = {
                Text("This will permanently remove ${card.cardName} (•••• ${card.lastFourDigits}), its monthly statements, and linked payment history.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCardConfirmed(card)
                        cardPendingDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { cardPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun WalletCardItem(
    cardWithBills: CardWithBills,
    selectedMonth: String,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onEditDueSchedule: () -> Unit,
    onDelete: () -> Unit,
    onAddStatement: () -> Unit
) {
    val card = cardWithBills.card
    val ext = LocalCardPayColors.current
    val gradient = CardColorGradients[card.cardColorIndex.coerceIn(0, CardColorGradients.lastIndex)]
    val latestBill = cardWithBills.bills.firstOrNull { it.bill.billingMonth == selectedMonth }
        ?: cardWithBills.bills.maxByOrNull { it.bill.billingMonth }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("wallet_card_${card.cardId}"),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(gradient))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = card.bankName.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = card.cardName,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.testTag("edit_card_${card.cardId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit card",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.testTag("delete_card_${card.cardId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete card",
                                    tint = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreditCard,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "••••  ••••  ••••  ${card.lastFourDigits}",
                                style = AmountInlineStyle.copy(fontFamily = JetBrainsMono),
                                color = Color.White
                            )
                        }
                        card.creditLimit?.let { limit ->
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Credit Limit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = Formatters.formatInr(limit),
                                    style = AmountInlineStyle.copy(fontFamily = JetBrainsMono),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (latestBill != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${Formatters.formatBillingMonth(latestBill.bill.billingMonth)} Bill",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Remaining ${Formatters.formatInr(latestBill.bill.remainingAmount)} of ${Formatters.formatInr(latestBill.bill.totalAmount)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (latestBill.bill.remainingAmount > 0) ext.partial else ext.paid
                            )
                        }
                        BillStatusBadge(status = latestBill.bill.paymentStatus)
                    }
                } else {
                    Text(
                        text = "No monthly statements added yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val billGenLabel = Formatters.formatCardBillGenSchedule(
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
                val hasAnySchedule = card.billGenDayOfMonth != null ||
                    card.billGenDayRangeStart != null ||
                    card.dueDayOfMonth != null ||
                    card.dueDayRangeStart != null
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (inBillGenWindow) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onEditDueSchedule)
                        .testTag("card_due_schedule_${card.cardId}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Bill generation schedule",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (inBillGenWindow) "$billGenLabel • Window Active" else billGenLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (dueShort != null) {
                                    Text(
                                        text = "Due Cycle: $dueShort",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (hasAnySchedule) "Update" else "Set Date",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddStatement,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Statement")
                    }
                    Button(
                        onClick = onClick,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Open Statements")
                    }
                }
            }
        }
    }
}
