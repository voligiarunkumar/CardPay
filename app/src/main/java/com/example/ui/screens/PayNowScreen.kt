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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.BillWithDetails
import com.example.domain.model.PaymentApp
import com.example.domain.model.PaymentAppCategory
import com.example.domain.payment.PaymentAppAvailability
import com.example.domain.util.Formatters
import com.example.ui.theme.AmountCardStyle
import com.example.ui.theme.AmountHeroStyle
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayNowScreen(
    billWithDetails: BillWithDetails?,
    appAvailability: List<PaymentAppAvailability>,
    onBack: () -> Unit,
    onLaunchPaymentApp: (PaymentApp, Double, String) -> Unit,
    onRecordAlreadyPaid: (Double, PaymentApp) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    val clipboard = LocalClipboardManager.current

    if (billWithDetails == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Pay Credit Card Bill") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Bill not found.")
            }
        }
        return
    }

    val card = billWithDetails.card
    val bill = billWithDetails.bill

    var amountText by remember(bill.billId, bill.remainingAmount) {
        val rem = bill.remainingAmount
        mutableStateOf(if (rem % 1.0 == 0.0) rem.toLong().toString() else rem.toString())
    }
    var selectedApp by remember {
        mutableStateOf(
            appAvailability.firstOrNull { it.isInstalled }?.app ?: PaymentApp.GOOGLE_PAY
        )
    }
    var optionalUpiVpa by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }
    var appSearchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<PaymentAppCategory?>(null) }
    var onlyInstalledFilter by remember { mutableStateOf(false) }

    val selectedAvailability = appAvailability.firstOrNull { it.app == selectedApp }
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0

    val displayedApps = remember(appAvailability, appSearchQuery, selectedCategory, onlyInstalledFilter) {
        val q = appSearchQuery.trim()
        appAvailability
            .filter { avail ->
                val matchesQuery = q.isEmpty() ||
                    avail.app.displayName.contains(q, ignoreCase = true) ||
                    avail.app.shortLabel.contains(q, ignoreCase = true)
                val matchesCategory = selectedCategory == null || avail.app.category == selectedCategory
                val matchesInstalled = !onlyInstalledFilter || avail.isInstalled
                matchesQuery && matchesCategory && matchesInstalled
            }
            .sortedByDescending { if (it.isInstalled) 1 else 0 }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Pay Credit Card Bill") },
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Step 2: Bill Summary Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(listOf(ext.navyBannerStart, ext.navyBannerEnd))
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = card.bankName.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = "${card.cardName} •••• ${card.lastFourDigits}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "Due Date: ${Formatters.formatFullDate(bill.dueDate)} (${Formatters.formatBillingMonth(bill.billingMonth)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Total Bill", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                Text(Formatters.formatInr(bill.totalAmount), style = AmountCardStyle.copy(fontFamily = JetBrainsMono), color = Color.White)
                            }
                            Column {
                                Text("Already Paid", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                Text(Formatters.formatInr(bill.paidAmount), style = AmountCardStyle.copy(fontFamily = JetBrainsMono), color = Color(0xFF6EE7B7))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Remaining", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                Text(Formatters.formatInr(bill.remainingAmount), style = AmountHeroStyle.copy(fontFamily = JetBrainsMono), color = Color(0xFFFCD34D))
                            }
                        }
                    }
                }

                // Step 5: Amount to Pay (Supports Partial Payment)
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Amount to Pay (₹)", style = MaterialTheme.typography.titleMedium)
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(parsedAmount.toString()))
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy amount",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                amountError = null
                            },
                            label = { Text("Enter full or partial amount") },
                            prefix = { Text("₹ ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            isError = amountError != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pay_now_amount_input")
                        )
                        amountError?.let {
                            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = kotlin.math.abs(parsedAmount - bill.remainingAmount) < 0.01,
                                onClick = {
                                    val rem = bill.remainingAmount
                                    amountText = if (rem % 1.0 == 0.0) rem.toLong().toString() else rem.toString()
                                },
                                label = { Text("Full ${Formatters.formatInr(bill.remainingAmount)}") }
                            )
                            if (bill.minimumDue > 0.0 && bill.minimumDue < bill.remainingAmount) {
                                FilterChip(
                                    selected = kotlin.math.abs(parsedAmount - bill.minimumDue) < 0.01,
                                    onClick = {
                                        val min = bill.minimumDue
                                        amountText = if (min % 1.0 == 0.0) min.toLong().toString() else min.toString()
                                    },
                                    label = { Text("Min Due ${Formatters.formatInr(bill.minimumDue)}") }
                                )
                            }
                            if (bill.remainingAmount >= 2000.0) {
                                val half = (bill.remainingAmount / 2.0)
                                FilterChip(
                                    selected = kotlin.math.abs(parsedAmount - half) < 0.01,
                                    onClick = {
                                        amountText = if (half % 1.0 == 0.0) half.toLong().toString() else half.toString()
                                    },
                                    label = { Text("50%") }
                                )
                            }
                        }

                        if (selectedApp.supportsUpiDeepLink) {
                            OutlinedTextField(
                                value = optionalUpiVpa,
                                onValueChange = { optionalUpiVpa = it },
                                label = { Text("Card Biller UPI ID (Optional)") },
                                placeholder = { Text("e.g. ccpay.${card.lastFourDigits}@bank") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Step 3 & 4: Select Payment Application
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Select Payment Application (${appAvailability.size})",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        placeholder = { Text("Search CRED, CheQ, GPay, PhonePe, PayZapp...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pay_now_search_app")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !onlyInstalledFilter && selectedCategory == null,
                            onClick = {
                                onlyInstalledFilter = false
                                selectedCategory = null
                            },
                            label = { Text("All (${appAvailability.size})") }
                        )
                        FilterChip(
                            selected = onlyInstalledFilter,
                            onClick = { onlyInstalledFilter = !onlyInstalledFilter },
                            label = { Text("Installed (${appAvailability.count { it.isInstalled }})") }
                        )
                        PaymentAppCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat && !onlyInstalledFilter,
                                onClick = {
                                    onlyInstalledFilter = false
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                },
                                label = { Text(cat.label) }
                            )
                        }
                    }

                    if (displayedApps.isEmpty()) {
                        Text(
                            text = "No matching payment app found. Clear filters to see all ${appAvailability.size} gateways.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val rows = displayedApps.chunked(2)
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { avail ->
                                    PaymentAppOptionCard(
                                        availability = avail,
                                        selected = avail.app == selectedApp,
                                        onClick = { selectedApp = avail.app },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("select_app_${avail.app.name}")
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Step 7 & 8: Honest integration behavior info banner
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        val infoText = when {
                            selectedAvailability?.isInstalled == false ->
                                "${selectedApp.displayName} is not detected on this device. Tapping Pay will guide you or let you pick another installed app."
                            selectedApp.supportsUpiDeepLink && optionalUpiVpa.contains("@") ->
                                "${selectedApp.displayName} will open via UPI deep link pre-filled with ${Formatters.formatInr(parsedAmount)}."
                            else ->
                                "${selectedApp.displayName} does not support direct credit card bill deep links without a biller VPA. CardPay will open ${selectedApp.displayName} and wait for your confirmation when you return."
                        }
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Safety rule banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.paidContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = ext.paid, modifier = Modifier.size(18.dp))
                        Text(
                            text = "CardPay never marks bills paid automatically. You confirm after paying.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.paid,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Primary Launch Button
                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull()
                        if (amt == null || amt <= 0.0) {
                            amountError = "Enter a valid payment amount greater than ₹0."
                            return@Button
                        }
                        onLaunchPaymentApp(selectedApp, amt, optionalUpiVpa)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("launch_payment_app_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "OPEN ${selectedApp.displayName.uppercase()} • ${Formatters.formatInr(parsedAmount)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = {
                        val amt = (amountText.toDoubleOrNull() ?: bill.remainingAmount).coerceAtLeast(0.01)
                        onRecordAlreadyPaid(amt, selectedApp)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("record_already_paid_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("I Already Paid — Record Transaction")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PaymentAppOptionCard(
    availability: PaymentAppAvailability,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val bgColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(availability.app.brandColorHex)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = availability.app.shortLabel.take(2).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column {
                    Text(
                        text = availability.app.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )
                    Text(
                        text = if (availability.isInstalled) "Installed" else "Not installed",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (availability.isInstalled) ext.paid else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
