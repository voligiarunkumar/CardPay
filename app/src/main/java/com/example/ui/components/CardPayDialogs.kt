package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.merchant.CardBenefitProfile
import com.example.domain.merchant.MerchantSpendCategory
import com.example.domain.merchant.OfficialCardBenefitsCatalog
import com.example.domain.model.BankCardCatalog
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import com.example.ui.theme.LocalCardPayColors
import java.io.File
import java.util.Calendar

private enum class DueScheduleMode(val label: String) {
    NONE("Not Set"),
    EXACT_DAY("Exact Day"),
    DATE_RANGE("Date Range")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCardDialog(
    existingCard: CreditCardEntity? = null,
    defaultBillingMonth: String,
    onDismiss: () -> Unit,
    onSaveNewCard: (
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        creditLimit: Double?,
        colorIndex: Int,
        billingMonth: String,
        statementAmount: Double,
        minimumDue: Double,
        statementDate: Long,
        dueDate: Long,
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?,
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?
    ) -> Unit,
    onUpdateCard: (
        cardId: Long,
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        creditLimit: Double?,
        colorIndex: Int,
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?,
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?
    ) -> Unit,
    onBenefitProfilePrepared: (String) -> Unit = {}
) {
    val isEdit = existingCard != null
    var bankName by remember { mutableStateOf(existingCard?.bankName ?: "") }
    var cardName by remember { mutableStateOf(existingCard?.cardName ?: "") }
    val initialBenefits = remember(existingCard) {
        CardBenefitProfile.fromJson(existingCard?.benefitProfileJson)
            ?: OfficialCardBenefitsCatalog.resolveDefault(
                existingCard?.bankName.orEmpty(),
                existingCard?.cardName.orEmpty()
            )
    }
    var benefitsProfile by remember(existingCard) { mutableStateOf(initialBenefits) }
    var benefitsManuallyEdited by remember(existingCard) { mutableStateOf(existingCard?.benefitProfileJson != null) }
    var benefitsExpanded by remember { mutableStateOf(false) }
    var baseRateText by remember(existingCard) { mutableStateOf(initialBenefits.baseRewardRatePercent.toString()) }
    var groceryRateText by remember(existingCard) {
        mutableStateOf(initialBenefits.categoryRates[MerchantSpendCategory.GROCERY]?.toString() ?: "")
    }
    var diningRateText by remember(existingCard) {
        mutableStateOf(initialBenefits.categoryRates[MerchantSpendCategory.DINING]?.toString() ?: "")
    }
    var utilitiesRateText by remember(existingCard) {
        mutableStateOf(initialBenefits.categoryRates[MerchantSpendCategory.UTILITIES]?.toString() ?: "")
    }
    var travelRateText by remember(existingCard) {
        mutableStateOf(initialBenefits.categoryRates[MerchantSpendCategory.TRAVEL]?.toString() ?: "")
    }
    var benefitSummaryText by remember(existingCard) { mutableStateOf(initialBenefits.benefitSummary) }

    fun preloadIssuerBenefits(nextBank: String, nextCard: String) {
        if (benefitsManuallyEdited) return
        val resolved = OfficialCardBenefitsCatalog.resolveDefault(nextBank, nextCard)
        benefitsProfile = resolved
        baseRateText = resolved.baseRewardRatePercent.toString()
        groceryRateText = resolved.categoryRates[MerchantSpendCategory.GROCERY]?.toString() ?: ""
        diningRateText = resolved.categoryRates[MerchantSpendCategory.DINING]?.toString() ?: ""
        utilitiesRateText = resolved.categoryRates[MerchantSpendCategory.UTILITIES]?.toString() ?: ""
        travelRateText = resolved.categoryRates[MerchantSpendCategory.TRAVEL]?.toString() ?: ""
        benefitSummaryText = resolved.benefitSummary
    }
    var lastFour by remember { mutableStateOf(existingCard?.lastFourDigits ?: "") }
    var creditLimitText by remember {
        mutableStateOf(existingCard?.creditLimit?.toLong()?.toString() ?: "")
    }
    var selectedColorIdx by remember { mutableIntStateOf(existingCard?.cardColorIndex ?: 0) }

    var billGenMode by remember {
        mutableStateOf(
            when {
                existingCard?.billGenDayOfMonth != null -> DueScheduleMode.EXACT_DAY
                existingCard?.billGenDayRangeStart != null && existingCard.billGenDayRangeEnd != null -> DueScheduleMode.DATE_RANGE
                else -> DueScheduleMode.NONE
            }
        )
    }
    var exactBillGenDayText by remember { mutableStateOf(existingCard?.billGenDayOfMonth?.toString() ?: "") }
    var billGenStartDayText by remember { mutableStateOf(existingCard?.billGenDayRangeStart?.toString() ?: "") }
    var billGenEndDayText by remember { mutableStateOf(existingCard?.billGenDayRangeEnd?.toString() ?: "") }

    var scheduleMode by remember {
        mutableStateOf(
            when {
                existingCard?.dueDayOfMonth != null -> DueScheduleMode.EXACT_DAY
                existingCard?.dueDayRangeStart != null && existingCard.dueDayRangeEnd != null -> DueScheduleMode.DATE_RANGE
                else -> DueScheduleMode.NONE
            }
        )
    }
    var exactDueDayText by remember { mutableStateOf(existingCard?.dueDayOfMonth?.toString() ?: "") }
    var rangeStartDayText by remember { mutableStateOf(existingCard?.dueDayRangeStart?.toString() ?: "") }
    var rangeEndDayText by remember { mutableStateOf(existingCard?.dueDayRangeEnd?.toString() ?: "") }

    var billingMonth by remember { mutableStateOf(defaultBillingMonth) }
    var statementAmountText by remember { mutableStateOf("") }
    var minimumDueText by remember { mutableStateOf("") }

    val now = System.currentTimeMillis()
    val defaultDue = now + 10L * 24L * 60L * 60L * 1000L
    var statementDate by remember { mutableLongStateOf(now) }
    var stmtDateManuallyPicked by remember { mutableStateOf(false) }
    var dueDate by remember { mutableLongStateOf(defaultDue) }
    var dueDateManuallyPicked by remember { mutableStateOf(false) }
    var showStatementDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var bankDropdownExpanded by remember { mutableStateOf(false) }
    var cardDropdownExpanded by remember { mutableStateOf(false) }
    var customBankMode by remember { mutableStateOf(false) }
    var customCardMode by remember { mutableStateOf(false) }

    val filteredBanks = remember(bankName) {
        val q = bankName.trim()
        if (q.isEmpty() || BankCardCatalog.banks.any { it.bankName.equals(q, ignoreCase = true) }) {
            BankCardCatalog.banks.map { it.bankName }
        } else {
            BankCardCatalog.banks.map { it.bankName }.filter { it.contains(q, ignoreCase = true) }
        }
    }

    val cardsForSelectedBank = remember(bankName, cardName) {
        val base = BankCardCatalog.getCardsForBank(bankName)
        val q = cardName.trim()
        if (q.isEmpty() || base.any { it.equals(q, ignoreCase = true) }) {
            base
        } else {
            base.filter { it.contains(q, ignoreCase = true) }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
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
                    Text(
                        text = if (isEdit) "Edit Credit Card" else "Add Credit Card",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Bank Name Dropdown (All Banks + Search/Custom)
                ExposedDropdownMenuBox(
                    expanded = bankDropdownExpanded,
                    onExpandedChange = { bankDropdownExpanded = !bankDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = {
                            bankName = it
                            customBankMode = true
                            bankDropdownExpanded = true
                            errorMsg = null
                        },
                        label = { Text("Select Bank *") },
                        placeholder = { Text("Choose or type any bank") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankDropdownExpanded)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true)
                            .fillMaxWidth()
                            .testTag("input_bank_name")
                    )

                    ExposedDropdownMenu(
                        expanded = bankDropdownExpanded,
                        onDismissRequest = { bankDropdownExpanded = false }
                    ) {
                        filteredBanks.forEach { optionBank ->
                            DropdownMenuItem(
                                text = { Text(optionBank) },
                                onClick = {
                                    bankName = optionBank
                                    customBankMode = false
                                    selectedColorIdx = BankCardCatalog.getDefaultColorIndex(optionBank)
                                    val matchingCards = BankCardCatalog.getCardsForBank(optionBank)
                                    if (cardName.isNotBlank() && matchingCards.none { it.equals(cardName, ignoreCase = true) }) {
                                        cardName = ""
                                    }
                                    preloadIssuerBenefits(optionBank, cardName)
                                    bankDropdownExpanded = false
                                    errorMsg = null
                                },
                                modifier = Modifier.testTag("bank_option_$optionBank")
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    BankCardCatalog.CUSTOM_BANK_OPTION,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                bankName = ""
                                customBankMode = true
                                bankDropdownExpanded = false
                            }
                        )
                    }
                }

                // Credit Card Name Dropdown (Filtered by Selected Bank + Custom)
                ExposedDropdownMenuBox(
                    expanded = cardDropdownExpanded,
                    onExpandedChange = { cardDropdownExpanded = !cardDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = cardName,
                        onValueChange = {
                            cardName = it
                            customCardMode = true
                            cardDropdownExpanded = true
                            errorMsg = null
                        },
                        label = { Text("Select Credit Card *") },
                        placeholder = {
                            Text(
                                if (bankName.isBlank()) "Choose bank first or type card"
                                else "Choose ${bankName.substringBefore(" ")} card or type"
                            )
                        },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = cardDropdownExpanded)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true)
                            .fillMaxWidth()
                            .testTag("input_card_name")
                    )

                    ExposedDropdownMenu(
                        expanded = cardDropdownExpanded,
                        onDismissRequest = { cardDropdownExpanded = false }
                    ) {
                        cardsForSelectedBank.forEach { optionCard ->
                            DropdownMenuItem(
                                text = { Text(optionCard) },
                                onClick = {
                                    cardName = optionCard
                                    customCardMode = false
                                    preloadIssuerBenefits(bankName, optionCard)
                                    cardDropdownExpanded = false
                                    errorMsg = null
                                },
                                modifier = Modifier.testTag("card_option_$optionCard")
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    BankCardCatalog.CUSTOM_CARD_OPTION,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                cardName = ""
                                customCardMode = true
                                cardDropdownExpanded = false
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = lastFour,
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }.take(4)
                            lastFour = digitsOnly
                            errorMsg = null
                        },
                        label = { Text("Last 4 Digits *") },
                        placeholder = { Text("4821") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_last_four")
                    )

                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { input ->
                            creditLimitText = input.filter { it.isDigit() || it == '.' }
                        },
                        label = { Text("Limit (₹, Opt)") },
                        placeholder = { Text("300000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Card theme color selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Card Theme",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardColorGradients.forEachIndexed { idx, colors ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(colors))
                                    .clickable { selectedColorIdx = idx },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selectedColorIdx == idx) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }
                    }
                }

                MonthlyDayScheduleSelector(
                    title = "Bill Generation Date / Range (Optional)",
                    description = "Auto-detects statement notifications & alerts during this monthly date window.",
                    mode = billGenMode,
                    exactDayText = exactBillGenDayText,
                    rangeStartText = billGenStartDayText,
                    rangeEndText = billGenEndDayText,
                    exampleExact = "e.g. 2",
                    exampleStart = "3",
                    exampleEnd = "7",
                    tagPrefix = "billgen",
                    formatPreview = { d, s, e -> Formatters.formatCardBillGenSchedule(d, s, e) },
                    onModeChange = {
                        billGenMode = it
                        errorMsg = null
                    },
                    onExactDayChange = {
                        exactBillGenDayText = it
                        errorMsg = null
                        if (!isEdit && !stmtDateManuallyPicked) {
                            it.toIntOrNull()?.takeIf { d -> d in 1..31 }?.let { day ->
                                com.example.domain.logic.BillingCalculator
                                    .resolveScheduledBillGenDateMillis(day, null, null)
                                    ?.let { resolved -> statementDate = resolved }
                            }
                        }
                    },
                    onRangeStartChange = {
                        billGenStartDayText = it
                        errorMsg = null
                        if (!isEdit && !stmtDateManuallyPicked) {
                            it.toIntOrNull()?.takeIf { d -> d in 1..31 }?.let { sDay ->
                                val eDay = billGenEndDayText.toIntOrNull()?.takeIf { d -> d in 1..31 }
                                com.example.domain.logic.BillingCalculator
                                    .resolveScheduledBillGenDateMillis(null, sDay, eDay ?: sDay)
                                    ?.let { resolved -> statementDate = resolved }
                            }
                        }
                    },
                    onRangeEndChange = {
                        billGenEndDayText = it
                        errorMsg = null
                    }
                )

                MonthlyDayScheduleSelector(
                    title = "Payment Due Date / Range (Optional)",
                    description = "Optional monthly due date window for pre-filling bill due dates.",
                    mode = scheduleMode,
                    exactDayText = exactDueDayText,
                    rangeStartText = rangeStartDayText,
                    rangeEndText = rangeEndDayText,
                    exampleExact = "e.g. 20",
                    exampleStart = "18",
                    exampleEnd = "22",
                    tagPrefix = "due",
                    formatPreview = { d, s, e -> Formatters.formatCardDueSchedule(d, s, e) },
                    onModeChange = {
                        scheduleMode = it
                        errorMsg = null
                    },
                    onExactDayChange = {
                        exactDueDayText = it
                        errorMsg = null
                        if (!isEdit && !dueDateManuallyPicked) {
                            it.toIntOrNull()?.takeIf { d -> d in 1..31 }?.let { day ->
                                com.example.domain.logic.BillingCalculator
                                    .resolveScheduledDueDateMillis(day, null, null)
                                    ?.let { resolved -> dueDate = resolved }
                            }
                        }
                    },
                    onRangeStartChange = {
                        rangeStartDayText = it
                        errorMsg = null
                    },
                    onRangeEndChange = {
                        rangeEndDayText = it
                        errorMsg = null
                        if (!isEdit && !dueDateManuallyPicked) {
                            it.toIntOrNull()?.takeIf { d -> d in 1..31 }?.let { endDay ->
                                val startDay = rangeStartDayText.toIntOrNull()?.takeIf { d -> d in 1..31 }
                                com.example.domain.logic.BillingCalculator
                                    .resolveScheduledDueDateMillis(null, startDay ?: endDay, endDay)
                                    ?.let { resolved -> dueDate = resolved }
                            }
                        }
                    }
                )

                // Preloaded & Editable Card Benefits (used by QR Best-Card Recommender)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { benefitsExpanded = !benefitsExpanded }
                                .testTag("card_benefits_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stars,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Card Benefits & Rewards (Editable)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${benefitsProfile.officialSourceLabel} • Base ${baseRateText.ifBlank { "1.0" }}%" +
                                            if (benefitsProfile.isRupayUpiEnabled) " • RuPay UPI" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (benefitsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (benefitsExpanded) "Collapse benefits" else "Expand benefits"
                            )
                        }

                        if (benefitsExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("RuPay Credit-on-UPI", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Enable if this card links to UPI merchant QR apps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = benefitsProfile.isRupayUpiEnabled,
                                    onCheckedChange = { checked ->
                                        benefitsManuallyEdited = true
                                        benefitsProfile = benefitsProfile.copy(
                                            isRupayUpiEnabled = checked,
                                            officialSourceLabel = "Custom Edited Benefits"
                                        )
                                    },
                                    modifier = Modifier.testTag("switch_rupay_upi")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = baseRateText,
                                    onValueChange = { v ->
                                        benefitsManuallyEdited = true
                                        baseRateText = v.filter { it.isDigit() || it == '.' }
                                    },
                                    label = { Text("Base %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_benefit_base_rate")
                                )
                                OutlinedTextField(
                                    value = groceryRateText,
                                    onValueChange = { v ->
                                        benefitsManuallyEdited = true
                                        groceryRateText = v.filter { it.isDigit() || it == '.' }
                                    },
                                    label = { Text("Grocery %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = diningRateText,
                                    onValueChange = { v ->
                                        benefitsManuallyEdited = true
                                        diningRateText = v.filter { it.isDigit() || it == '.' }
                                    },
                                    label = { Text("Dining %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = utilitiesRateText,
                                    onValueChange = { v ->
                                        benefitsManuallyEdited = true
                                        utilitiesRateText = v.filter { it.isDigit() || it == '.' }
                                    },
                                    label = { Text("Utilities %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = travelRateText,
                                    onValueChange = { v ->
                                        benefitsManuallyEdited = true
                                        travelRateText = v.filter { it.isDigit() || it == '.' }
                                    },
                                    label = { Text("Travel %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            OutlinedTextField(
                                value = benefitSummaryText,
                                onValueChange = {
                                    benefitsManuallyEdited = true
                                    benefitSummaryText = it
                                },
                                label = { Text("Benefits Summary") },
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (!isEdit) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Initial Monthly Statement (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    MonthSelectorRow(
                        selectedMonth = billingMonth,
                        onMonthChanged = { billingMonth = it }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = statementAmountText,
                            onValueChange = {
                                statementAmountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                errorMsg = null
                            },
                            label = { Text("Statement (₹)") },
                            placeholder = { Text("25000") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_statement_amount")
                        )

                        OutlinedTextField(
                            value = minimumDueText,
                            onValueChange = {
                                minimumDueText = it.filter { ch -> ch.isDigit() || ch == '.' }
                            },
                            label = { Text("Min Due (₹)") },
                            placeholder = { Text("1250") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showStatementDatePicker = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stmt: ${Formatters.formatShortDate(statementDate)}", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(
                            onClick = { showDueDatePicker = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Due: ${Formatters.formatShortDate(dueDate)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Security pledge
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Security notice",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Never enter full card numbers, CVV, PIN, or OTP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (bankName.isBlank() || cardName.isBlank() || lastFour.length != 4) {
                                errorMsg = "Enter bank name, card name, and exactly 4 digits."
                                return@Button
                            }
                            val parsedGenExact = if (billGenMode == DueScheduleMode.EXACT_DAY) exactBillGenDayText.toIntOrNull() else null
                            val parsedGenStart = if (billGenMode == DueScheduleMode.DATE_RANGE) billGenStartDayText.toIntOrNull() else null
                            val parsedGenEnd = if (billGenMode == DueScheduleMode.DATE_RANGE) billGenEndDayText.toIntOrNull() else null

                            if (billGenMode == DueScheduleMode.EXACT_DAY && (parsedGenExact == null || parsedGenExact !in 1..31)) {
                                errorMsg = "Enter a valid bill generation day between 1 and 31."
                                return@Button
                            }
                            if (billGenMode == DueScheduleMode.DATE_RANGE && (parsedGenStart == null || parsedGenEnd == null || parsedGenStart !in 1..31 || parsedGenEnd !in 1..31)) {
                                errorMsg = "Enter valid start and end days (1–31) for bill generation."
                                return@Button
                            }

                            val parsedExact = if (scheduleMode == DueScheduleMode.EXACT_DAY) exactDueDayText.toIntOrNull() else null
                            val parsedStart = if (scheduleMode == DueScheduleMode.DATE_RANGE) rangeStartDayText.toIntOrNull() else null
                            val parsedEnd = if (scheduleMode == DueScheduleMode.DATE_RANGE) rangeEndDayText.toIntOrNull() else null

                            if (scheduleMode == DueScheduleMode.EXACT_DAY && (parsedExact == null || parsedExact !in 1..31)) {
                                errorMsg = "Enter a valid due day between 1 and 31."
                                return@Button
                            }
                            if (scheduleMode == DueScheduleMode.DATE_RANGE && (parsedStart == null || parsedEnd == null || parsedStart !in 1..31 || parsedEnd !in 1..31)) {
                                errorMsg = "Enter valid start and end days (1–31) for the due date range."
                                return@Button
                            }

                            val updatedCategoryRates = benefitsProfile.categoryRates.toMutableMap()
                            groceryRateText.toDoubleOrNull()?.let { updatedCategoryRates[MerchantSpendCategory.GROCERY] = it.coerceIn(0.0, 50.0) }
                            diningRateText.toDoubleOrNull()?.let { updatedCategoryRates[MerchantSpendCategory.DINING] = it.coerceIn(0.0, 50.0) }
                            utilitiesRateText.toDoubleOrNull()?.let { updatedCategoryRates[MerchantSpendCategory.UTILITIES] = it.coerceIn(0.0, 50.0) }
                            travelRateText.toDoubleOrNull()?.let { updatedCategoryRates[MerchantSpendCategory.TRAVEL] = it.coerceIn(0.0, 50.0) }

                            val finalBenefits = benefitsProfile.copy(
                                baseRewardRatePercent = (baseRateText.toDoubleOrNull() ?: benefitsProfile.baseRewardRatePercent).coerceIn(0.0, 50.0),
                                categoryRates = updatedCategoryRates,
                                benefitSummary = benefitSummaryText.trim().ifBlank { benefitsProfile.benefitSummary },
                                officialSourceLabel = if (benefitsManuallyEdited) "Custom Edited Benefits" else benefitsProfile.officialSourceLabel
                            )
                            onBenefitProfilePrepared(finalBenefits.toJson())

                            val limit = creditLimitText.toDoubleOrNull()
                            if (isEdit && existingCard != null) {
                                onUpdateCard(
                                    existingCard.cardId,
                                    bankName,
                                    cardName,
                                    lastFour,
                                    limit,
                                    selectedColorIdx,
                                    parsedGenExact,
                                    parsedGenStart,
                                    parsedGenEnd,
                                    parsedExact,
                                    parsedStart,
                                    parsedEnd
                                )
                            } else {
                                val stmtAmt = statementAmountText.toDoubleOrNull() ?: 0.0
                                val minDue = minimumDueText.toDoubleOrNull() ?: (stmtAmt * 0.05)
                                onSaveNewCard(
                                    bankName,
                                    cardName,
                                    lastFour,
                                    limit,
                                    selectedColorIdx,
                                    billingMonth,
                                    stmtAmt,
                                    minDue,
                                    statementDate,
                                    dueDate,
                                    parsedGenExact,
                                    parsedGenStart,
                                    parsedGenEnd,
                                    parsedExact,
                                    parsedStart,
                                    parsedEnd
                                )
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_card_btn")
                    ) {
                        Text(if (isEdit) "Save Changes" else "Save Card")
                    }
                }
            }
        }
    }

    if (showStatementDatePicker) {
        DatePickerModal(
            initialMillis = statementDate,
            onDateSelected = {
                statementDate = it
                stmtDateManuallyPicked = true
                showStatementDatePicker = false
            },
            onDismiss = { showStatementDatePicker = false }
        )
    }
    if (showDueDatePicker) {
        DatePickerModal(
            initialMillis = dueDate,
            onDateSelected = {
                dueDate = it
                dueDateManuallyPicked = true
                showDueDatePicker = false
            },
            onDismiss = { showDueDatePicker = false }
        )
    }
}

@Composable
private fun MonthlyDayScheduleSelector(
    title: String,
    description: String,
    mode: DueScheduleMode,
    exactDayText: String,
    rangeStartText: String,
    rangeEndText: String,
    exampleExact: String,
    exampleStart: String,
    exampleEnd: String,
    tagPrefix: String,
    formatPreview: (Int?, Int?, Int?) -> String,
    onModeChange: (DueScheduleMode) -> Unit,
    onExactDayChange: (String) -> Unit,
    onRangeStartChange: (String) -> Unit,
    onRangeEndChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DueScheduleMode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    onClick = { onModeChange(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("${tagPrefix}_mode_${option.name.lowercase()}")
                )
            }
        }

        when (mode) {
            DueScheduleMode.NONE -> Unit
            DueScheduleMode.EXACT_DAY -> {
                OutlinedTextField(
                    value = exactDayText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(2)
                        onExactDayChange(digits)
                    },
                    label = { Text("Day of Month (1–31) *") },
                    placeholder = { Text(exampleExact) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_${tagPrefix}_day_exact")
                )
                exactDayText.toIntOrNull()?.takeIf { it in 1..31 }?.let { day ->
                    Text(
                        text = formatPreview(day, null, null),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            DueScheduleMode.DATE_RANGE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = rangeStartText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(2)
                            onRangeStartChange(digits)
                        },
                        label = { Text("From Day (1–31) *") },
                        placeholder = { Text(exampleStart) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_${tagPrefix}_day_start")
                    )
                    OutlinedTextField(
                        value = rangeEndText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(2)
                            onRangeEndChange(digits)
                        },
                        label = { Text("To Day (1–31) *") },
                        placeholder = { Text(exampleEnd) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_${tagPrefix}_day_end")
                    )
                }
                val s = rangeStartText.toIntOrNull()?.takeIf { it in 1..31 }
                val e = rangeEndText.toIntOrNull()?.takeIf { it in 1..31 }
                if (s != null && e != null) {
                    Text(
                        text = formatPreview(null, s, e),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun EditDueScheduleDialog(
    card: CreditCardEntity,
    onDismiss: () -> Unit,
    onSaveSchedule: (
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?,
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?
    ) -> Unit
) {
    var billGenMode by remember(card.cardId) {
        mutableStateOf(
            when {
                card.billGenDayOfMonth != null -> DueScheduleMode.EXACT_DAY
                card.billGenDayRangeStart != null && card.billGenDayRangeEnd != null -> DueScheduleMode.DATE_RANGE
                else -> DueScheduleMode.NONE
            }
        )
    }
    var exactBillGenDayText by remember(card.cardId) { mutableStateOf(card.billGenDayOfMonth?.toString() ?: "") }
    var billGenStartDayText by remember(card.cardId) { mutableStateOf(card.billGenDayRangeStart?.toString() ?: "") }
    var billGenEndDayText by remember(card.cardId) { mutableStateOf(card.billGenDayRangeEnd?.toString() ?: "") }

    var mode by remember(card.cardId) {
        mutableStateOf(
            when {
                card.dueDayOfMonth != null -> DueScheduleMode.EXACT_DAY
                card.dueDayRangeStart != null && card.dueDayRangeEnd != null -> DueScheduleMode.DATE_RANGE
                else -> DueScheduleMode.NONE
            }
        )
    }
    var exactDayText by remember(card.cardId) { mutableStateOf(card.dueDayOfMonth?.toString() ?: "") }
    var startDayText by remember(card.cardId) { mutableStateOf(card.dueDayRangeStart?.toString() ?: "") }
    var endDayText by remember(card.cardId) { mutableStateOf(card.dueDayRangeEnd?.toString() ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bill Generation & Due Dates",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${card.bankName} ${card.cardName} •••• ${card.lastFourDigits}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                MonthlyDayScheduleSelector(
                    title = "Bill Generation Date / Range",
                    description = "Auto-detects statement notifications & triggers alerts within this date window.",
                    mode = billGenMode,
                    exactDayText = exactBillGenDayText,
                    rangeStartText = billGenStartDayText,
                    rangeEndText = billGenEndDayText,
                    exampleExact = "e.g. 2",
                    exampleStart = "3",
                    exampleEnd = "7",
                    tagPrefix = "billgen",
                    formatPreview = { d, s, e -> Formatters.formatCardBillGenSchedule(d, s, e) },
                    onModeChange = { billGenMode = it; errorMsg = null },
                    onExactDayChange = { exactBillGenDayText = it; errorMsg = null },
                    onRangeStartChange = { billGenStartDayText = it; errorMsg = null },
                    onRangeEndChange = { billGenEndDayText = it; errorMsg = null }
                )

                MonthlyDayScheduleSelector(
                    title = "Payment Due Date / Range (Optional)",
                    description = "Optional monthly due window used as default due date.",
                    mode = mode,
                    exactDayText = exactDayText,
                    rangeStartText = startDayText,
                    rangeEndText = endDayText,
                    exampleExact = "e.g. 20",
                    exampleStart = "18",
                    exampleEnd = "22",
                    tagPrefix = "due",
                    formatPreview = { d, s, e -> Formatters.formatCardDueSchedule(d, s, e) },
                    onModeChange = { mode = it; errorMsg = null },
                    onExactDayChange = { exactDayText = it; errorMsg = null },
                    onRangeStartChange = { startDayText = it; errorMsg = null },
                    onRangeEndChange = { endDayText = it; errorMsg = null }
                )

                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val genExact = if (billGenMode == DueScheduleMode.EXACT_DAY) exactBillGenDayText.toIntOrNull() else null
                            val genStart = if (billGenMode == DueScheduleMode.DATE_RANGE) billGenStartDayText.toIntOrNull() else null
                            val genEnd = if (billGenMode == DueScheduleMode.DATE_RANGE) billGenEndDayText.toIntOrNull() else null
                            if (billGenMode == DueScheduleMode.EXACT_DAY && (genExact == null || genExact !in 1..31)) {
                                errorMsg = "Enter a valid bill generation day (1–31)."
                                return@Button
                            }
                            if (billGenMode == DueScheduleMode.DATE_RANGE && (genStart == null || genEnd == null || genStart !in 1..31 || genEnd !in 1..31)) {
                                errorMsg = "Enter valid start and end days (1–31) for bill generation."
                                return@Button
                            }

                            val dueExact = if (mode == DueScheduleMode.EXACT_DAY) exactDayText.toIntOrNull() else null
                            val dueStart = if (mode == DueScheduleMode.DATE_RANGE) startDayText.toIntOrNull() else null
                            val dueEnd = if (mode == DueScheduleMode.DATE_RANGE) endDayText.toIntOrNull() else null
                            if (mode == DueScheduleMode.EXACT_DAY && (dueExact == null || dueExact !in 1..31)) {
                                errorMsg = "Enter a valid due day between 1 and 31."
                                return@Button
                            }
                            if (mode == DueScheduleMode.DATE_RANGE && (dueStart == null || dueEnd == null || dueStart !in 1..31 || dueEnd !in 1..31)) {
                                errorMsg = "Enter valid start and end days (1–31) for due date range."
                                return@Button
                            }

                            onSaveSchedule(dueExact, dueStart, dueEnd, genExact, genStart, genEnd)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_due_schedule_btn")
                    ) {
                        Text("Save Schedule")
                    }
                }
            }
        }
    }
}

@Composable
fun AddMonthlyStatementDialog(
    card: CreditCardEntity,
    initialMonth: String,
    existingBill: BillWithDetails? = null,
    onDismiss: () -> Unit,
    onSave: (
        billingMonth: String,
        totalAmount: Double,
        minimumDue: Double,
        statementDate: Long,
        dueDate: Long
    ) -> Unit
) {
    var billingMonth by remember { mutableStateOf(existingBill?.bill?.billingMonth ?: initialMonth) }
    var totalAmountText by remember {
        mutableStateOf(existingBill?.bill?.totalAmount?.toLong()?.toString() ?: "")
    }
    var minDueText by remember {
        mutableStateOf(existingBill?.bill?.minimumDue?.toLong()?.toString() ?: "")
    }
    var statementDate by remember {
        mutableLongStateOf(
            existingBill?.bill?.statementDate
                ?: com.example.domain.logic.BillingCalculator.resolveScheduledBillGenDateMillis(card)
                ?: System.currentTimeMillis()
        )
    }
    var dueDate by remember {
        mutableLongStateOf(
            existingBill?.bill?.dueDate
                ?: com.example.domain.logic.BillingCalculator.resolveScheduledDueDateMillis(card)
                ?: (System.currentTimeMillis() + 15L * 24L * 60L * 60L * 1000L)
        )
    }
    var showStmtPicker by remember { mutableStateOf(false) }
    var showDuePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${card.bankName} •••• ${card.lastFourDigits}",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = if (existingBill != null) "Update Monthly Statement" else "Add Monthly Statement",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Formatters.formatCardBillGenScheduleShort(
                    billGenDayOfMonth = card.billGenDayOfMonth,
                    billGenDayRangeStart = card.billGenDayRangeStart,
                    billGenDayRangeEnd = card.billGenDayRangeEnd
                )?.let {
                    Text(
                        text = "Bill Gen Schedule: $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Formatters.formatCardDueScheduleShort(
                    dueDayOfMonth = card.dueDayOfMonth,
                    dueDayRangeStart = card.dueDayRangeStart,
                    dueDayRangeEnd = card.dueDayRangeEnd
                )?.let {
                    Text(
                        text = "Due Cycle: $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                MonthSelectorRow(
                    selectedMonth = billingMonth,
                    onMonthChanged = { billingMonth = it }
                )

                OutlinedTextField(
                    value = totalAmountText,
                    onValueChange = {
                        totalAmountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        errorMsg = null
                    },
                    label = { Text("Statement Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = minDueText,
                    onValueChange = { minDueText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Minimum Amount Due (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showStmtPicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stmt: ${Formatters.formatShortDate(statementDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(
                        onClick = { showDuePicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Due: ${Formatters.formatShortDate(dueDate)}", style = MaterialTheme.typography.bodySmall)
                    }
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
                            val total = totalAmountText.toDoubleOrNull()
                            if (total == null || total <= 0.0) {
                                errorMsg = "Enter a valid statement amount."
                                return@Button
                            }
                            val minDue = minDueText.toDoubleOrNull() ?: (total * 0.05)
                            onSave(billingMonth, total, minDue, statementDate, dueDate)
                        }
                    ) {
                        Text("Save Statement")
                    }
                }
            }
        }
    }

    if (showStmtPicker) {
        DatePickerModal(statementDate, { statementDate = it; showStmtPicker = false }, { showStmtPicker = false })
    }
    if (showDuePicker) {
        DatePickerModal(dueDate, { dueDate = it; showDuePicker = false }, { showDuePicker = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentDialog(
    bills: List<BillWithDetails>,
    initialBillId: Long?,
    initialAmount: Double?,
    initialApp: PaymentApp?,
    onPickScreenshot: (onPicked: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSubmitPayment: (
        billId: Long,
        amount: Double,
        app: PaymentApp,
        transactionRef: String,
        paymentDate: Long,
        status: TransactionStatus,
        screenshotUri: String?,
        notes: String
    ) -> Unit
) {
    val activeBills = remember(bills) {
        bills.sortedWith(
            compareByDescending<BillWithDetails> { it.bill.remainingAmount > 0.0 }
                .thenByDescending { it.bill.billingMonth }
        )
    }

    var selectedBillId by remember {
        mutableLongStateOf(initialBillId ?: activeBills.firstOrNull()?.bill?.billId ?: 0L)
    }
    val selectedBill = activeBills.firstOrNull { it.bill.billId == selectedBillId }

    var amountText by remember {
        mutableStateOf(
            (initialAmount ?: selectedBill?.bill?.remainingAmount?.takeIf { it > 0.0 })
                ?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
                ?: ""
        )
    }
    var selectedApp by remember { mutableStateOf(initialApp ?: PaymentApp.GOOGLE_PAY) }
    var transactionRef by remember { mutableStateOf("") }
    var paymentDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedStatus by remember { mutableStateOf(TransactionStatus.SUCCESSFUL) }
    var notes by remember { mutableStateOf("") }
    var screenshotUri by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                    Text("Record Payment", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Select Credit Card Bill
                Text(
                    text = "Credit Card & Statement Month",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeBills.forEach { item ->
                        FilterChip(
                            selected = item.bill.billId == selectedBillId,
                            onClick = {
                                selectedBillId = item.bill.billId
                                if (item.bill.remainingAmount > 0.0) {
                                    val rem = item.bill.remainingAmount
                                    amountText = if (rem % 1.0 == 0.0) rem.toLong().toString() else rem.toString()
                                }
                            },
                            label = {
                                Text(
                                    "${item.card.bankName} ••${item.card.lastFourDigits} (${Formatters.formatShortMonth(item.bill.billingMonth)})"
                                )
                            }
                        )
                    }
                }

                selectedBill?.let { b ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Pending: ${Formatters.formatInr(b.bill.remainingAmount)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Total: ${Formatters.formatInr(b.bill.totalAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        errorMsg = null
                    },
                    label = { Text("Payment Amount (₹) *") },
                    placeholder = { Text("10000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("record_payment_amount")
                )

                // Quick partial / full helpers
                selectedBill?.takeIf { it.bill.remainingAmount > 0.0 }?.let { b ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                val rem = b.bill.remainingAmount
                                amountText = if (rem % 1.0 == 0.0) rem.toLong().toString() else rem.toString()
                            },
                            label = { Text("Full ${Formatters.formatInr(b.bill.remainingAmount)}") }
                        )
                        if (b.bill.minimumDue > 0.0 && b.bill.minimumDue < b.bill.remainingAmount) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val min = b.bill.minimumDue
                                    amountText = if (min % 1.0 == 0.0) min.toLong().toString() else min.toString()
                                },
                                label = { Text("Min ${Formatters.formatInr(b.bill.minimumDue)}") }
                            )
                        }
                    }
                }

                var appDropdownExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = appDropdownExpanded,
                    onExpandedChange = { appDropdownExpanded = !appDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedApp.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Payment App Used *") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = appDropdownExpanded)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            .fillMaxWidth()
                            .testTag("record_payment_app_dropdown")
                    )

                    ExposedDropdownMenu(
                        expanded = appDropdownExpanded,
                        onDismissRequest = { appDropdownExpanded = false }
                    ) {
                        PaymentApp.entries.forEach { app ->
                            DropdownMenuItem(
                                text = { Text(app.displayName) },
                                onClick = {
                                    selectedApp = app
                                    appDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = transactionRef,
                    onValueChange = { transactionRef = it; errorMsg = null },
                    label = { Text("Transaction ID / UTR Number") },
                    placeholder = { Text("e.g. UTR481920441122") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("record_payment_utr")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Formatters.formatDate(paymentDate), style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedButton(
                        onClick = {
                            onPickScreenshot { uri -> screenshotUri = uri }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (screenshotUri != null) "Receipt Attached" else "Add Receipt",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Payment Status selector
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Payment Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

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
                            val amt = amountText.toDoubleOrNull()
                            if (selectedBillId == 0L) {
                                errorMsg = "Please add a credit card statement first."
                                return@Button
                            }
                            if (amt == null || amt <= 0.0) {
                                errorMsg = "Enter a valid payment amount."
                                return@Button
                            }
                            onSubmitPayment(
                                selectedBillId,
                                amt,
                                selectedApp,
                                transactionRef,
                                paymentDate,
                                selectedStatus,
                                screenshotUri,
                                notes
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("submit_payment_btn")
                    ) {
                        Text("Save Payment")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        DatePickerModal(paymentDate, { paymentDate = it; showDatePicker = false }, { showDatePicker = false })
    }
}

@Composable
fun PayNowReturnConfirmDialog(
    bankName: String,
    cardName: String,
    amount: Double,
    app: PaymentApp,
    onSuccessful: () -> Unit,
    onProcessing: () -> Unit = {},
    onFailed: () -> Unit,
    onLater: () -> Unit
) {
    val ext = LocalCardPayColors.current
    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Text(
                text = "Did you complete the payment?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$bankName ($cardName) via ${app.displayName} • ${Formatters.formatInr(amount)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "If your credit card bank SMS hasn't arrived yet, mark it Processing and CardPay will auto-confirm it when the bank alert arrives.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSuccessful,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_payment_success_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = ext.paid),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Payment Successful", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_payment_processing_btn"),
                    border = BorderStroke(1.dp, ext.partial),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.partial),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Processing (Wait for Bank SMS)", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onFailed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_payment_failed_btn"),
                    border = BorderStroke(1.dp, ext.overdue),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.overdue),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Payment Failed")
                }
                TextButton(
                    onClick = onLater,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_payment_later_btn")
                ) {
                    Text("I'll Update Later")
                }
            }
        }
    )
}

@Composable
fun MonthSelectorRow(
    selectedMonth: String,
    onMonthChanged: (String) -> Unit
) {
    val options = remember {
        val cal = Calendar.getInstance()
        (-2..2).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.MONTH, offset) }
            Formatters.toYearMonth(c.timeInMillis)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { monthStr ->
            FilterChip(
                selected = selectedMonth == monthStr,
                onClick = { onMonthChanged(monthStr) },
                label = { Text(Formatters.formatBillingMonth(monthStr)) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerModal(
    initialMillis: Long,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onDateSelected(state.selectedDateMillis ?: initialMillis)
            }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = state)
    }
}

@Composable
fun ScreenshotViewerDialog(
    pathOrUri: String,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Payment Receipt", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val model: Any = if (pathOrUri.startsWith("/")) File(pathOrUri) else pathOrUri
                AsyncImage(
                    model = model,
                    contentDescription = "Payment receipt screenshot",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}
