package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.merchant.AdvisoryPaymentAppSuggestion
import com.example.domain.merchant.CardRecommendationItem
import com.example.domain.merchant.MccLookupResult
import com.example.domain.merchant.MerchantIdentificationReport
import com.example.domain.merchant.MerchantIdentificationStatus
import com.example.domain.merchant.MerchantVerificationResult
import com.example.domain.util.Formatters
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalCardPayColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantIdentificationScreen(
    report: MerchantIdentificationReport?,
    verificationProviderName: String,
    onBack: () -> Unit,
    onScanAnother: () -> Unit,
    onOpenMccDirectory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCardPayColors.current
    var showRawAuditPayload by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.merchant_details_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("merchant_detail_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (report == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = "No QR code scanned yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(onClick = onScanAnother) {
                        Text("Open QR Scanner")
                    }
                }
            }
            return@Scaffold
        }

        val payload = report.payload

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .align(Alignment.TopCenter)
                    .testTag("merchant_detail_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Merchant Identity Header & Identification Status Banner
                item {
                    MerchantHeaderCard(
                        report = report,
                        paidColor = ext.paid,
                        partialColor = ext.partial,
                        overdueColor = ext.overdue
                    )
                }

                // 2. MCC Business Category Card
                item {
                    MccCategoryCard(
                        mccLookup = report.mccLookup,
                        onOpenMccDirectory = onOpenMccDirectory
                    )
                }

                // 3. Extracted Fields Directly From QR (Clearly Marked Unverified)
                item {
                    ExtractedQrFieldsCard(report = report)
                }

                // 4. External Merchant Verification Architecture Status
                item {
                    VerificationStatusCard(
                        providerName = verificationProviderName,
                        result = report.verificationResult,
                        paidColor = ext.paid,
                        partialColor = ext.partial,
                        overdueColor = ext.overdue
                    )
                }

                // 5. Advisory Best Credit Card to Use
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merchant_card_recommendations"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Best Card to Use (Advisory)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Ranked using your saved cards' category benefits, RuPay UPI eligibility, and interest-free days from bill generation date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (report.recommendations.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Add your credit cards in CardPay to see personalized best-card recommendations for every merchant category.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = report.recommendations,
                        key = { _, rec -> rec.card.cardId }
                    ) { index, rec ->
                        CardRecommendationCard(
                            rank = index + 1,
                            item = rec,
                            currency = payload.currency,
                            paidColor = ext.paid,
                            partialColor = ext.partial
                        )
                    }
                }

                // 6. Advisory Payment Apps (Strictly Informational — No Payment Initiation)
                item {
                    AdvisoryPaymentAppsCard(apps = report.advisoryPaymentApps)
                }

                // 7. Original Decoded Payload (Audit & Debugging — Collapsed by Default)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Code,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Original Decoded QR Payload (Audit)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                IconButton(
                                    onClick = { showRawAuditPayload = !showRawAuditPayload },
                                    modifier = Modifier.testTag("toggle_raw_payload_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showRawAuditPayload) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (showRawAuditPayload) "Hide raw QR payload" else "Show raw QR payload"
                                    )
                                }
                            }
                            if (showRawAuditPayload) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = payload.rawPayload,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .testTag("raw_audit_payload_text")
                                    )
                                }
                            }
                        }
                    }
                }

                // 8. Scan Another QR + Done Actions
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onScanAnother,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scan_another_qr_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Another QR")
                        }
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("merchant_detail_done_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Back")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantHeaderCard(
    report: MerchantIdentificationReport,
    paidColor: Color,
    partialColor: Color,
    overdueColor: Color
) {
    val payload = report.payload
    val (statusBg, statusFg, statusIcon) = when (report.identificationStatus) {
        MerchantIdentificationStatus.EXTERNALLY_VERIFIED ->
            Triple(paidColor.copy(alpha = 0.14f), paidColor, Icons.Default.VerifiedUser)
        MerchantIdentificationStatus.VERIFICATION_MISMATCH ->
            Triple(overdueColor.copy(alpha = 0.14f), overdueColor, Icons.Default.WarningAmber)
        MerchantIdentificationStatus.PERSONAL_QR_NOT_MERCHANT ->
            Triple(partialColor.copy(alpha = 0.16f), partialColor, Icons.Default.Person)
        MerchantIdentificationStatus.QR_EXTRACTED_UNVERIFIED ->
            Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Default.Info)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merchant_header_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (payload.hasMerchantIndicators) Icons.Default.Storefront else Icons.Default.Person,
                            contentDescription = "Merchant icon",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = payload.payeeName ?: "Merchant Name Not Provided in QR",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("merchant_display_name")
                    )
                    Text(
                        text = payload.payeeVpa,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("merchant_vpa_text")
                    )
                }
            }

            // QR Type + Identification Status Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = payload.qrCodeType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("merchant_qr_type_badge")
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("merchant_identification_status_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = report.identificationStatus.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = statusFg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (report.identificationStatus) {
                                MerchantIdentificationStatus.QR_EXTRACTED_UNVERIFIED ->
                                    "Decoded locally from QR text only. Not verified with an acquiring bank or NPCI."
                                MerchantIdentificationStatus.PERSONAL_QR_NOT_MERCHANT ->
                                    "No merchant MCC/MID/MSID found. Do not treat this QR as a verified merchant."
                                MerchantIdentificationStatus.EXTERNALLY_VERIFIED ->
                                    "Confirmed by an authorized merchant verification provider."
                                MerchantIdentificationStatus.VERIFICATION_MISMATCH ->
                                    "External verification flagged a mismatch with the QR details."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = statusFg.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MccCategoryCard(
    mccLookup: MccLookupResult,
    onOpenMccDirectory: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merchant_mcc_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Merchant Business Category (MCC)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onOpenMccDirectory,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("merchant_edit_mcc_btn")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("MCC List", style = MaterialTheme.typography.labelSmall)
                }
            }

            when (mccLookup) {
                is MccLookupResult.Matched -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = mccLookup.mapping.code,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = mccLookup.mapping.categoryName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("merchant_mcc_category_name")
                            )
                            Text(
                                text = "Spend Group: ${mccLookup.mapping.spendCategory.label} • Source: Local MCC Reference",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is MccLookupResult.UnknownCode -> {
                    Text(
                        text = "MCC ${mccLookup.code} — Unknown / Unmapped Category",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("merchant_mcc_category_name")
                    )
                    Text(
                        text = "This 4-digit MCC is not yet in your local directory. Tap MCC List to add a mapping without guessing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MccLookupResult.PersonalUnclassifiedZero -> {
                    Text(
                        text = "MCC 0000 — Personal / Unclassified UPI QR",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("merchant_mcc_category_name")
                    )
                    Text(
                        text = "NPCI code 0000 indicates a personal (P2P) or unclassified QR rather than a categorized merchant.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MccLookupResult.MissingInQr -> {
                    Text(
                        text = "MCC Not Provided in QR",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("merchant_mcc_category_name")
                    )
                    Text(
                        text = "This QR code does not contain an mc parameter. CardPay never guesses a missing MCC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtractedQrFieldsCard(report: MerchantIdentificationReport) {
    val p = report.payload
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merchant_extracted_fields_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Extracted from QR Payload",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "QR Data Only • Unverified",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            QrDetailFieldRow("Merchant Name (pn)", p.payeeName, missingLabel = "Not provided in QR")
            QrDetailFieldRow("Merchant UPI ID (pa)", p.payeeVpa, monospace = true)
            QrDetailFieldRow(
                "Merchant Category Code (mc)",
                p.merchantCategoryCode ?: p.rawMerchantCategoryCode,
                monospace = true,
                missingLabel = "Not provided in QR"
            )
            QrDetailFieldRow("Merchant ID (mid)", p.merchantId, monospace = true)
            QrDetailFieldRow("Merchant Store ID (msid)", p.merchantStoreId, monospace = true)
            QrDetailFieldRow("Transaction Reference (tr)", p.transactionRef, monospace = true)
            QrDetailFieldRow("Transaction ID (tid)", p.transactionId, monospace = true)
            QrDetailFieldRow(
                "Transaction Amount (am)",
                p.amount?.let { Formatters.formatInr(it) } ?: p.rawAmount,
                monospace = true
            )
            QrDetailFieldRow(
                "Currency (cu)",
                if (p.currencyProvidedInQr) p.currency else "${p.currency} (default)",
                monospace = true
            )
            QrDetailFieldRow("Organization ID (orgid)", p.organizationId, monospace = true)
            if (!p.transactionNote.isNullOrBlank()) {
                QrDetailFieldRow("Note (tn)", p.transactionNote)
            }
            if (!p.mode.isNullOrBlank()) {
                QrDetailFieldRow("UPI Mode (mode)", p.mode, monospace = true)
            }
            if (!p.purpose.isNullOrBlank()) {
                QrDetailFieldRow("Purpose (purpose)", p.purpose, monospace = true)
            }

            if (p.warnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Parser Notes",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        p.warnings.forEach { warning ->
                            Text(
                                text = "• $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrDetailFieldRow(
    label: String,
    value: String?,
    monospace: Boolean = false,
    missingLabel: String = "Not present"
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.48f)
        )
        Text(
            text = value?.takeIf { it.isNotBlank() } ?: missingLabel,
            style = if (monospace && !value.isNullOrBlank()) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
            } else {
                MaterialTheme.typography.bodySmall
            },
            fontWeight = if (!value.isNullOrBlank()) FontWeight.SemiBold else FontWeight.Normal,
            color = if (!value.isNullOrBlank()) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
            modifier = Modifier.weight(0.52f)
        )
    }
}

@Composable
private fun VerificationStatusCard(
    providerName: String,
    result: MerchantVerificationResult,
    paidColor: Color,
    partialColor: Color,
    overdueColor: Color
) {
    val (accent, badgeLabel, primaryText, secondaryText) = when (result) {
        is MerchantVerificationResult.UnverifiedLocalOnly -> Quadruple(
            partialColor,
            "Unverified • Local Decode Only",
            result.reason,
            result.disclaimer
        )
        is MerchantVerificationResult.VerifiedByAuthority -> Quadruple(
            paidColor,
            "Verified by ${result.authorityName}",
            "Registered Name: ${result.registeredLegalName}" +
                (result.verifiedMcc?.let { " • Verified MCC: $it" } ?: ""),
            "Verified at ${Formatters.formatDate(result.verifiedAtMillis)} via authorized merchant verification API."
        )
        is MerchantVerificationResult.VerificationMismatch -> Quadruple(
            overdueColor,
            "Mismatch Flagged (${result.authorityName})",
            result.reason,
            "Do not assume this QR belongs to the displayed merchant without independent confirmation."
        )
        is MerchantVerificationResult.VerificationUnavailable -> Quadruple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            "External Verification Unavailable",
            result.reason,
            "Only locally decoded QR parameters are shown above."
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merchant_verification_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Merchant verification status",
                    tint = accent
                )
                Text(
                    text = "External Merchant Verification",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                text = primaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = secondaryText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Provider: $providerName",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CardRecommendationCard(
    rank: Int,
    item: CardRecommendationItem,
    currency: String,
    paidColor: Color,
    partialColor: Color
) {
    val isTopPick = rank == 1
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_recommendation_rank_$rank"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isTopPick) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isTopPick) 1.5.dp else 1.dp,
            color = if (isTopPick) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isTopPick) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "#1 Best Pick",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "#$rank",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (item.isRupayUpiReady) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = paidColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "RuPay UPI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = paidColor,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${item.card.bankName} ${item.card.cardName} •••• ${item.card.lastFourDigits}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatPercent(item.effectiveRewardRatePercent)}%",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.Bold,
                        color = if (item.isCategoryExcluded) partialColor else paidColor
                    )
                    item.estimatedRewardInr?.let { reward ->
                        if (currency.equals("INR", ignoreCase = true)) {
                            Text(
                                text = "~${Formatters.formatInr(reward)} est.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                item.reasons.forEach { reason ->
                    Text(
                        text = "• $reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Benefits: ${item.profile.benefitSummary} (${item.profile.officialSourceLabel})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdvisoryPaymentAppsCard(apps: List<AdvisoryPaymentAppSuggestion>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("merchant_advisory_apps"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Suggested Payment Apps",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Advisory Only",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Informational guidance only. CardPay does not open UPI payment links or initiate money transfers from scanned QR codes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            apps.forEach { suggestion ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(suggestion.app.brandColorHex))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = suggestion.app.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = suggestion.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private fun formatPercent(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format("%.2f", value).trimEnd('0').trimEnd('.')
    }
}
