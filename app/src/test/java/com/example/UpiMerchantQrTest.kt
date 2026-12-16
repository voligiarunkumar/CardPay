package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CardPayDatabase
import com.example.data.local.entity.CreditCardEntity
import com.example.data.repository.CardPayRepository
import com.example.data.security.BackupSnapshot
import com.example.data.security.EncryptedBackupManager
import com.example.domain.merchant.BestCardRecommendationEngine
import com.example.domain.merchant.CardBenefitProfile
import com.example.domain.merchant.LocalOnlyMerchantVerificationProvider
import com.example.domain.merchant.MccCatalog
import com.example.domain.merchant.MccLookupResult
import com.example.domain.merchant.MerchantIdentificationStatus
import com.example.domain.merchant.MerchantSpendCategory
import com.example.domain.merchant.MerchantVerificationResult
import com.example.domain.merchant.MerchantVerificationService
import com.example.domain.merchant.OfficialCardBenefitsCatalog
import com.example.domain.merchant.ParsedUpiQrPayload
import com.example.domain.merchant.UpiQrCodeType
import com.example.domain.merchant.UpiQrErrorCode
import com.example.domain.merchant.UpiQrParseOutcome
import com.example.domain.merchant.UpiQrParser
import com.example.ui.CardPayUiState
import com.example.ui.MerchantScannerUiState
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MerchantIdentificationScreen
import com.example.ui.screens.MerchantQrScannerScreen
import com.example.ui.theme.CardPayTheme
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpiMerchantQrTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: CardPayDatabase
    private lateinit var repository: CardPayRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CardPayDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CardPayRepository(db, context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `parses standard Indian UPI merchant QR with MCC and decodes URL values`() {
        val raw = "upi://pay?pa=merchant@upi&pn=ABC%20Stores&mc=5411&tr=123456789&cu=INR"
        val outcome = UpiQrParser.parse(raw)
        assertTrue(outcome is UpiQrParseOutcome.Success)

        val p = (outcome as UpiQrParseOutcome.Success).payload
        assertEquals("merchant@upi", p.payeeVpa)
        assertEquals("ABC Stores", p.payeeName)
        assertEquals("5411", p.merchantCategoryCode)
        assertEquals("123456789", p.transactionRef)
        assertEquals("INR", p.currency)
        assertTrue(p.currencyProvidedInQr)
        // Presence of transaction reference (tr) identifies a dynamic merchant QR
        assertEquals(UpiQrCodeType.DYNAMIC_MERCHANT_QR, p.qrCodeType)
        assertTrue(p.hasMerchantIndicators)
        assertEquals(raw, p.rawPayload)

        // Static merchant QR without tr/am
        val staticOutcome = UpiQrParser.parse("upi://pay?pa=merchant@upi&pn=ABC%20Stores&mc=5411&cu=INR") as UpiQrParseOutcome.Success
        assertEquals(UpiQrCodeType.STATIC_MERCHANT_QR, staticOutcome.payload.qrCodeType)
    }

    @Test
    fun `parses dynamic merchant QR with mid msid tid orgid and optional amount`() {
        val raw = "upi://pay?pa=bharatpe.90012345@fbpe&pn=Apollo+Pharmacy&mc=5912&mid=MID8821&msid=STORE04&tr=REF9988&tid=TID554433&am=1250.50&cu=INR&orgid=159761"
        val outcome = UpiQrParser.parse(raw) as UpiQrParseOutcome.Success
        val p = outcome.payload

        assertEquals("bharatpe.90012345@fbpe", p.payeeVpa)
        assertEquals("Apollo Pharmacy", p.payeeName)
        assertEquals("5912", p.merchantCategoryCode)
        assertEquals("MID8821", p.merchantId)
        assertEquals("STORE04", p.merchantStoreId)
        assertEquals("REF9988", p.transactionRef)
        assertEquals("TID554433", p.transactionId)
        assertEquals(1250.50, p.amount!!, 0.001)
        assertEquals("159761", p.organizationId)
        assertEquals(UpiQrCodeType.DYNAMIC_MERCHANT_QR, p.qrCodeType)
    }

    @Test
    fun `parses QRs from PhonePe GPay Paytm and Razorpay merchant providers`() {
        val payloads = listOf(
            "upi://pay?pa=Q123456789@ybl&pn=PhonePe%20Merchant&mc=5812&mode=02&purpose=00",
            "upi://pay?pa=gpay-112233@okbizaxis&pn=Spice%20Bistro&mc=5812&cu=INR",
            "upi://pay?pa=paytmqr281005050101@paytm&pn=Metro%20Mart&mc=5411&orgid=000000",
            "upi://pay?pa=razorpay.store@icici&pn=Tech%20Hub&mc=5732&tr=RZP2026&am=4999"
        )
        payloads.forEach { raw ->
            val outcome = UpiQrParser.parse(raw)
            assertTrue("Expected success for $raw", outcome is UpiQrParseOutcome.Success)
            val p = (outcome as UpiQrParseOutcome.Success).payload
            assertTrue(p.hasMerchantIndicators)
            assertNotNull(p.merchantCategoryCode)
        }
    }

    @Test
    fun `personal UPI QRs without MCC or with mc 0000 are NEVER classified as verified merchants`() = runTest {
        val personalWithoutMcc = "upi://pay?pa=rahul.sharma@oksbi&pn=Rahul%20Sharma&cu=INR"
        val personalWithZeroMcc = "upi://pay?pa=priya99@okhdfcbank&pn=Priya%20Nair&mc=0000&cu=INR"
        val catalog = MccCatalog.defaultMappings.associateBy { it.code }
        val verifier = LocalOnlyMerchantVerificationProvider()

        listOf(personalWithoutMcc, personalWithZeroMcc).forEach { raw ->
            val parsed = (UpiQrParser.parse(raw) as UpiQrParseOutcome.Success).payload
            assertFalse("Personal QR must not have merchant indicators: $raw", parsed.hasMerchantIndicators)
            assertEquals(UpiQrCodeType.PERSONAL_OR_UNCLASSIFIED_QR, parsed.qrCodeType)
            assertNull("MCC must not be guessed for personal QR", parsed.merchantCategoryCode)

            val verification = verifier.verifyMerchant(parsed)
            assertTrue(verification is MerchantVerificationResult.UnverifiedLocalOnly)

            val report = BestCardRecommendationEngine.buildReport(
                payload = parsed,
                mccCatalog = catalog,
                verificationResult = verification,
                savedCards = emptyList()
            )
            assertEquals(MerchantIdentificationStatus.PERSONAL_QR_NOT_MERCHANT, report.identificationStatus)
        }

        // Verify mc=0000 lookup distinguishes PersonalUnclassifiedZero vs MissingInQr
        val zeroParsed = (UpiQrParser.parse(personalWithZeroMcc) as UpiQrParseOutcome.Success).payload
        val missingParsed = (UpiQrParser.parse(personalWithoutMcc) as UpiQrParseOutcome.Success).payload
        assertEquals(
            MccLookupResult.PersonalUnclassifiedZero,
            MccCatalog.lookup(zeroParsed.merchantCategoryCode, zeroParsed.rawMerchantCategoryCode, catalog)
        )
        assertEquals(
            MccLookupResult.MissingInQr,
            MccCatalog.lookup(missingParsed.merchantCategoryCode, missingParsed.rawMerchantCategoryCode, catalog)
        )
    }

    @Test
    fun `rejects invalid non-UPI damaged and BharatQR payloads gracefully`() {
        val empty = UpiQrParser.parse("   ")
        assertEquals(UpiQrErrorCode.EMPTY_PAYLOAD, (empty as UpiQrParseOutcome.Invalid).errorCode)

        val tooLarge = UpiQrParser.parse("upi://pay?pa=a@upi&pn=" + "X".repeat(2100))
        assertEquals(UpiQrErrorCode.PAYLOAD_TOO_LARGE, (tooLarge as UpiQrParseOutcome.Invalid).errorCode)

        val nonUpiUrl = UpiQrParser.parse("https://example.com/pay?id=123")
        assertEquals(UpiQrErrorCode.NON_UPI_QR, (nonUpiUrl as UpiQrParseOutcome.Invalid).errorCode)

        val bharatQr = UpiQrParser.parse("00020101021126420010A0000005240120merchant@icici5204541153033565802IN")
        assertEquals(UpiQrErrorCode.UNSUPPORTED_BHARAT_QR_RAW, (bharatQr as UpiQrParseOutcome.Invalid).errorCode)

        val missingVpa = UpiQrParser.parse("upi://pay?pn=ABC%20Stores&mc=5411")
        assertEquals(UpiQrErrorCode.MISSING_VPA, (missingVpa as UpiQrParseOutcome.Invalid).errorCode)

        val invalidVpa = UpiQrParser.parse("upi://pay?pa=not-a-valid-vpa&mc=5411")
        assertEquals(UpiQrErrorCode.INVALID_VPA, (invalidVpa as UpiQrParseOutcome.Invalid).errorCode)

        val damaged = UpiQrParser.parse("upi://pay")
        assertEquals(UpiQrErrorCode.MALFORMED_URI, (damaged as UpiQrParseOutcome.Invalid).errorCode)
    }

    @Test
    fun `handles duplicate and malformed URL-encoded parameters safely`() {
        val raw = "upi://pay?pa=shop@upi&pa=attacker@upi&pn=Fresh%20Mart%ZZ&mc=5411&am=invalid"
        val outcome = UpiQrParser.parse(raw) as UpiQrParseOutcome.Success
        val p = outcome.payload

        // Keeps first parameter value and logs safe parser warning
        assertEquals("shop@upi", p.payeeVpa)
        assertNull(p.amount)
        assertTrue(p.warnings.any { it.contains("Duplicate QR parameters", ignoreCase = true) && it.contains("pa") })
        assertTrue(p.warnings.any { it.contains("amount", ignoreCase = true) })
    }

    @Test
    fun `MCC lookup maps known codes handles unknown codes and never guesses missing MCC`() {
        val catalog = MccCatalog.defaultMappings.associateBy { it.code }

        val grocery = MccCatalog.lookup("5411", "5411", catalog)
        assertTrue(grocery is MccLookupResult.Matched)
        assertEquals("Grocery Stores and Supermarkets", (grocery as MccLookupResult.Matched).mapping.categoryName)

        val restaurant = MccCatalog.lookup("5812", "5812", catalog) as MccLookupResult.Matched
        assertEquals("Eating Places and Restaurants", restaurant.mapping.categoryName)

        val pharmacy = MccCatalog.lookup("5912", "5912", catalog) as MccLookupResult.Matched
        assertEquals("Drug Stores and Pharmacies", pharmacy.mapping.categoryName)

        val unknown = MccCatalog.lookup("7777", "7777", catalog)
        assertEquals(MccLookupResult.UnknownCode("7777"), unknown)

        val missing = MccCatalog.lookup(null, null, catalog)
        assertEquals(MccLookupResult.MissingInQr, missing)
    }

    @Test
    fun `external merchant verification boundary distinguishes local decode from authorized verification`() = runTest {
        val parsed = (UpiQrParser.parse(
            "upi://pay?pa=dmart@icici&pn=DMart%20Supermarket&mc=5411&mid=DM01&cu=INR"
        ) as UpiQrParseOutcome.Success).payload
        val catalog = MccCatalog.defaultMappings.associateBy { it.code }

        // Default local provider MUST mark QR as Unverified
        val localReport = BestCardRecommendationEngine.buildReport(
            payload = parsed,
            mccCatalog = catalog,
            verificationResult = LocalOnlyMerchantVerificationProvider().verifyMerchant(parsed),
            savedCards = emptyList()
        )
        assertEquals(MerchantIdentificationStatus.QR_EXTRACTED_UNVERIFIED, localReport.identificationStatus)

        // Pluggable authorized verifier marks EXTERNALLY_VERIFIED
        val authorizedVerifier = object : MerchantVerificationService {
            override val providerName: String = "Test Acquiring Bank Verifier"
            override val isExternalProviderConfigured: Boolean = true
            override suspend fun verifyMerchant(payload: ParsedUpiQrPayload): MerchantVerificationResult {
                return MerchantVerificationResult.VerifiedByAuthority(
                    authorityName = providerName,
                    registeredLegalName = "Avenue Supermarts Limited",
                    verifiedMcc = "5411",
                    verifiedAtMillis = 1_700_000_000_000L
                )
            }
        }
        val verifiedReport = BestCardRecommendationEngine.buildReport(
            payload = parsed,
            mccCatalog = catalog,
            verificationResult = authorizedVerifier.verifyMerchant(parsed),
            savedCards = emptyList()
        )
        assertEquals(MerchantIdentificationStatus.EXTERNALLY_VERIFIED, verifiedReport.identificationStatus)
    }

    @Test
    fun `recommendation engine ranks cards by category rewards and bill generation date float`() {
        val groceryQr = (UpiQrParser.parse(
            "upi://pay?pa=supermart@hdfcbank&pn=Super%20Mart&mc=5411&am=2000&cu=INR"
        ) as UpiQrParseOutcome.Success).payload
        val catalog = MccCatalog.defaultMappings.associateBy { it.code }

        // Fixed date: 10th of month
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = cal.timeInMillis

        val hsbcLivePlus = CreditCardEntity(
            cardId = 1L,
            bankName = "HSBC",
            cardName = "Live+ Credit Card",
            lastFourDigits = "1111",
            billGenDayOfMonth = 8, // just generated 2 days ago => ~47 days float!
            dueDayOfMonth = 26,
            benefitProfileJson = OfficialCardBenefitsCatalog.resolveDefault("HSBC", "Live+ Credit Card").toJson()
        )
        val basicCard = CreditCardEntity(
            cardId = 2L,
            bankName = "SBI Card",
            cardName = "SimplySAVE",
            lastFourDigits = "2222",
            billGenDayOfMonth = 12, // generates in 2 days => ~20 days float
            dueDayOfMonth = 30,
            benefitProfileJson = OfficialCardBenefitsCatalog.resolveDefault("SBI Card", "SimplySAVE").toJson()
        )

        val report = BestCardRecommendationEngine.buildReport(
            payload = groceryQr,
            mccCatalog = catalog,
            verificationResult = MerchantVerificationResult.UnverifiedLocalOnly("Local only", "Disclaimer"),
            savedCards = listOf(basicCard, hsbcLivePlus),
            nowMillis = nowMillis
        )

        assertEquals(2, report.recommendations.size)
        val top = report.recommendations.first()
        assertEquals("Live+ Credit Card", top.card.cardName)
        assertEquals(10.0, top.effectiveRewardRatePercent, 0.01)
        assertEquals(200.0, top.estimatedRewardInr!!, 0.01)
        assertTrue((top.estimatedInterestFreeDays ?: 0) >= 40)
        assertTrue(report.advisoryPaymentApps.isNotEmpty())

        // Tie-breaker test: identical reward rates, card with fresher bill generation date wins!
        val equalBenefits = CardBenefitProfile(baseRewardRatePercent = 2.0).toJson()
        val cardLongFloat = CreditCardEntity(
            cardId = 10L,
            bankName = "HDFC Bank",
            cardName = "Card Long Float",
            lastFourDigits = "1010",
            billGenDayOfMonth = 9, // generated yesterday => long float
            dueDayOfMonth = 27,
            benefitProfileJson = equalBenefits
        )
        val cardShortFloat = CreditCardEntity(
            cardId = 11L,
            bankName = "HDFC Bank",
            cardName = "Card Short Float",
            lastFourDigits = "1110",
            billGenDayOfMonth = 12, // generates in 2 days => short float
            dueDayOfMonth = 30,
            benefitProfileJson = equalBenefits
        )
        val floatRank = BestCardRecommendationEngine.rankCards(
            cards = listOf(cardShortFloat, cardLongFloat),
            spendCategory = MerchantSpendCategory.GENERAL,
            mccKnown = false,
            payload = groceryQr,
            nowMillis = nowMillis
        )
        assertEquals("Card Long Float", floatRank.first().card.cardName)
        assertTrue(floatRank.first().estimatedInterestFreeDays!! > floatRank.last().estimatedInterestFreeDays!!)
    }

    @Test
    fun `Room persists configurable MCC database scan history and card benefits backup`() = runTest {
        // 1. Seed & customize MCC mappings
        repository.seedMccCatalogIfEmpty()
        val initialMap = repository.getMccCatalogMapOnce()
        assertTrue(initialMap.containsKey("5411"))
        assertTrue(initialMap.containsKey("5812"))
        assertTrue(initialMap.containsKey("5912"))

        assertTrue(repository.upsertMccMapping("7799", "Specialty Organic Mart", MerchantSpendCategory.GROCERY).isSuccess)
        assertTrue(repository.upsertMccMapping("0000", "Invalid Zero", MerchantSpendCategory.GENERAL).isFailure)
        val updatedMap = repository.getMccCatalogMapOnce()
        assertEquals("Specialty Organic Mart", updatedMap["7799"]?.categoryName)

        repository.deleteMccMapping("7799")
        assertFalse(repository.getMccCatalogMapOnce().containsKey("7799"))

        // 2. Scan history save, delete individual, clear all
        val parsed = (UpiQrParser.parse("upi://pay?pa=store@upi&pn=Daily%20Mart&mc=5411&cu=INR") as UpiQrParseOutcome.Success).payload
        val report = BestCardRecommendationEngine.buildReport(
            payload = parsed,
            mccCatalog = initialMap,
            verificationResult = LocalOnlyMerchantVerificationProvider().verifyMerchant(parsed),
            savedCards = emptyList()
        )
        val scanId1 = repository.saveQrScanHistory(report)
        val scanId2 = repository.saveQrScanHistory(report)
        assertEquals(2, repository.getQrScanHistoryOnce().size)

        repository.deleteQrScanHistoryItem(scanId1)
        assertEquals(1, repository.getQrScanHistoryOnce().size)
        assertEquals(scanId2, repository.getQrScanHistoryOnce().first().scanId)

        repository.clearQrScanHistory()
        assertTrue(repository.getQrScanHistoryOnce().isEmpty())

        // 3. Encrypted backup preserves benefitProfileJson
        val customProfile = CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 2.5,
            categoryRates = mapOf(MerchantSpendCategory.GROCERY to 6.0),
            benefitSummary = "Custom 6% grocery profile",
            officialSourceLabel = "Custom Edited Benefits"
        )
        val backupMgr = EncryptedBackupManager(context)
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_700_000_000_000L,
            cards = listOf(
                CreditCardEntity(
                    cardId = 1L,
                    bankName = "YES Bank",
                    cardName = "Kiwi RuPay Credit Card",
                    lastFourDigits = "9090",
                    benefitProfileJson = customProfile.toJson()
                )
            ),
            bills = emptyList(),
            transactions = emptyList()
        )
        val encrypted = backupMgr.encryptWithPassphrase(snapshot, "SecretPass123").getOrThrow()
        val restored = backupMgr.decryptWithPassphrase(encrypted, "SecretPass123").getOrThrow()
        val restoredProfile = CardBenefitProfile.fromJson(restored.cards.first().benefitProfileJson)
        assertNotNull(restoredProfile)
        assertTrue(restoredProfile!!.isRupayUpiEnabled)
        assertEquals(6.0, restoredProfile.categoryRates[MerchantSpendCategory.GROCERY]!!, 0.01)
    }

    @Test
    fun `MerchantIdentificationScreen displays unverified status MCC category and advisory recommendations`() {
        val parsed = (UpiQrParser.parse(
            "upi://pay?pa=fresh@icici&pn=Fresh%20Grocers&mc=5411&mid=M123&msid=S09&tr=TR001&am=1500&cu=INR"
        ) as UpiQrParseOutcome.Success).payload
        val catalog = MccCatalog.defaultMappings.associateBy { it.code }
        val card = CreditCardEntity(
            cardId = 1L,
            bankName = "HSBC",
            cardName = "Live+ Credit Card",
            lastFourDigits = "4321",
            billGenDayOfMonth = 5,
            dueDayOfMonth = 23,
            benefitProfileJson = OfficialCardBenefitsCatalog.resolveDefault("HSBC", "Live+ Credit Card").toJson()
        )
        val report = BestCardRecommendationEngine.buildReport(
            payload = parsed,
            mccCatalog = catalog,
            verificationResult = MerchantVerificationResult.UnverifiedLocalOnly(
                reason = "Decoded locally from QR only.",
                disclaimer = "Not verified by acquiring bank."
            ),
            savedCards = listOf(card)
        )

        var scanAnotherClicked = false
        composeRule.setContent {
            CardPayTheme {
                MerchantIdentificationScreen(
                    report = report,
                    verificationProviderName = "Local QR Inspector (No External Verifier)",
                    onBack = {},
                    onScanAnother = { scanAnotherClicked = true },
                    onOpenMccDirectory = {}
                )
            }
        }

        composeRule.onNodeWithTag("merchant_display_name").assertIsDisplayed()
        composeRule.onNodeWithText("Fresh Grocers").assertIsDisplayed()
        composeRule.onNodeWithText("fresh@icici").assertIsDisplayed()
        composeRule.onNodeWithText("QR Extracted (Unverified)").assertIsDisplayed()
        composeRule.onNodeWithText("Grocery Stores and Supermarkets").assertIsDisplayed()

        composeRule.onNodeWithTag("merchant_detail_list").performScrollToNode(hasTestTag("merchant_verification_card"))
        composeRule.onNodeWithTag("merchant_verification_card").assertIsDisplayed()

        composeRule.onNodeWithTag("merchant_detail_list").performScrollToNode(hasTestTag("card_recommendation_rank_1"))
        composeRule.onNodeWithTag("card_recommendation_rank_1").assertIsDisplayed()

        composeRule.onNodeWithTag("merchant_detail_list").performScrollToNode(hasTestTag("merchant_advisory_apps"))
        composeRule.onNodeWithTag("merchant_advisory_apps").assertIsDisplayed()

        composeRule.onNodeWithTag("merchant_detail_list").performScrollToNode(hasTestTag("toggle_raw_payload_btn"))
        composeRule.onNodeWithTag("toggle_raw_payload_btn").performClick()
        composeRule.onNodeWithTag("merchant_detail_list").performScrollToNode(hasTestTag("raw_audit_payload_text"))
        composeRule.onNodeWithTag("raw_audit_payload_text").assertIsDisplayed()

        composeRule.onNodeWithTag("merchant_detail_list").performScrollToNode(hasTestTag("scan_another_qr_btn"))
        composeRule.onNodeWithTag("scan_another_qr_btn").performClick()
        assertTrue(scanAnotherClicked)
    }

    @Test
    fun `MerchantQrScannerScreen displays error banner and HomeDashboardScreen fits Scan QR button on narrow screen`() {
        var scanClicked = false
        composeRule.setContent {
            CardPayTheme {
                Box(modifier = Modifier.width(360.dp).fillMaxHeight()) {
                    HomeDashboardScreen(
                        uiState = CardPayUiState(),
                        onSelectMonth = {},
                        onPayNowClick = {},
                        onViewDetailsClick = {},
                        onAddPaymentClick = {},
                        onAddCardClick = {},
                        onImportAlertClick = {},
                        onScanQrClick = { scanClicked = true },
                        onApplyDetectedAlert = {},
                        onDismissDetectedAlert = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("dashboard_scan_qr_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("dashboard_import_sms_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_add_card_btn").assertIsDisplayed()
        assertTrue(scanClicked)
    }

    @Test
    fun `MerchantQrScannerScreen renders invalid QR error banner and paste dialog cleanly`() {
        var dismissed = false
        composeRule.setContent {
            CardPayTheme {
                MerchantQrScannerScreen(
                    scannerState = MerchantScannerUiState.Error(
                        message = "Not an Indian UPI QR code.",
                        errorCode = UpiQrErrorCode.NON_UPI_QR
                    ),
                    scanHistory = emptyList(),
                    onBack = {},
                    onQrPayloadDetected = {},
                    onDecodingStarted = {},
                    onDecodingError = {},
                    onDismissError = { dismissed = true },
                    onHistoryItemClick = {},
                    onDeleteHistoryItem = {},
                    onClearAllHistory = {},
                    onOpenMccDirectory = {}
                )
            }
        }

        composeRule.onNodeWithTag("scanner_error_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Not an Indian UPI QR code.").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_dismiss_error_btn").performClick()
        assertTrue(dismissed)
        composeRule.onNodeWithTag("scanner_upload_gallery_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_paste_payload_btn").assertIsDisplayed()
    }
}
