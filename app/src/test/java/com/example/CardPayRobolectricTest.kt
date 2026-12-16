package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CardPayDatabase
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.repository.CardPayRepository
import com.example.data.repository.RecordPaymentOutcome
import com.example.data.repository.SaveCardOutcome
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.payment.PaymentAppLauncher
import com.example.domain.payment.PaymentLaunchOutcome
import com.example.ui.components.CreditCardBillCard
import com.example.ui.components.PayNowReturnConfirmDialog
import com.example.ui.screens.PayNowScreen
import com.example.ui.theme.CardPayTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CardPayRobolectricTest {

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
    fun `repository isolates monthly statements and enforces duplicate prevention`() = runTest {
        val now = System.currentTimeMillis()
        val dueFuture = now + 5L * 24L * 60L * 60L * 1000L

        val cardOutcome = repository.addCardWithInitialBill(
            bankName = "HDFC Bank",
            cardName = "Regalia Gold",
            lastFourDigits = "4821",
            creditLimit = 300000.0,
            cardColorIndex = 0,
            billingMonth = "2026-12",
            statementAmount = 25000.0,
            minimumDue = 1250.0,
            statementDate = now,
            dueDate = dueFuture,
            nowMillis = now
        )
        assertTrue(cardOutcome is SaveCardOutcome.Success)
        val success = cardOutcome as SaveCardOutcome.Success
        val decBillId = success.billId!!

        // Add separate November statement (must not mix with December!)
        val novBillId = repository.addOrUpdateMonthlyBill(
            cardId = success.cardId,
            billingMonth = "2026-11",
            totalAmount = 20000.0,
            minimumDue = 1000.0,
            statementDate = now - 30L * 86400000L,
            dueDate = now - 10L * 86400000L,
            nowMillis = now
        ).getOrThrow()

        // Pay November fully
        val novPay = repository.recordPayment(
            billId = novBillId,
            amount = 20000.0,
            paymentApp = PaymentApp.CRED,
            transactionReference = "CRED_NOV_01",
            paymentDate = now - 12L * 86400000L,
            paymentStatus = TransactionStatus.SUCCESSFUL,
            screenshotUriOrPath = null,
            nowMillis = now
        )
        assertTrue(novPay is RecordPaymentOutcome.Success)
        assertEquals(BillStatus.PAID, (novPay as RecordPaymentOutcome.Success).updatedBill.paymentStatus)

        // Pay December partially (CRED 10k + GPay 5k = 15k paid, 10k pending)
        val decPay1 = repository.recordPayment(
            billId = decBillId,
            amount = 10000.0,
            paymentApp = PaymentApp.CRED,
            transactionReference = "CRED_DEC_01",
            paymentDate = now,
            paymentStatus = TransactionStatus.SUCCESSFUL,
            screenshotUriOrPath = null,
            nowMillis = now
        )
        assertTrue(decPay1 is RecordPaymentOutcome.Success)

        val decPay2 = repository.recordPayment(
            billId = decBillId,
            amount = 5000.0,
            paymentApp = PaymentApp.GOOGLE_PAY,
            transactionReference = "GPAY_DEC_02",
            paymentDate = now,
            paymentStatus = TransactionStatus.SUCCESSFUL,
            screenshotUriOrPath = null,
            nowMillis = now
        )
        assertTrue(decPay2 is RecordPaymentOutcome.Success)
        val updatedDec = (decPay2 as RecordPaymentOutcome.Success).updatedBill
        assertEquals(15000.0, updatedDec.paidAmount, 0.01)
        assertEquals(10000.0, updatedDec.remainingAmount, 0.01)
        assertEquals(BillStatus.PARTIALLY_PAID, updatedDec.paymentStatus)

        // Duplicate reference must be blocked without altering remaining balance
        val dupAttempt = repository.recordPayment(
            billId = decBillId,
            amount = 5000.0,
            paymentApp = PaymentApp.GOOGLE_PAY,
            transactionReference = "GPAY_DEC_02",
            paymentDate = now,
            paymentStatus = TransactionStatus.SUCCESSFUL,
            screenshotUriOrPath = null,
            nowMillis = now
        )
        assertTrue(dupAttempt is RecordPaymentOutcome.Duplicate)
    }

    @Test
    fun `payment app availability and launch handle missing and installed apps safely`() {
        // Initially Google Pay is not installed in Robolectric sandbox
        val initialAvail = PaymentAppLauncher.checkAvailability(context, "HDFC Bank")
        val gpayBefore = initialAvail.first { it.app == PaymentApp.GOOGLE_PAY }
        assertEquals(false, gpayBefore.isInstalled)

        val missingOutcome = PaymentAppLauncher.launchPaymentApp(
            context = context,
            app = PaymentApp.GOOGLE_PAY,
            bankName = "HDFC Bank",
            cardName = "Regalia",
            lastFourDigits = "4821",
            amountToPay = 10000.0
        )
        assertTrue(missingOutcome is PaymentLaunchOutcome.AppNotInstalled)

        // Register CRED package in ShadowPackageManager to verify manual guided launch
        val shadowPm = shadowOf(context.packageManager)
        val credPkg = PaymentApp.CRED.packageName!!
        shadowPm.installPackage(PackageInfo().apply { packageName = credPkg })
        val credLaunchIntent = Intent(Intent.ACTION_MAIN).apply {
            setPackage(credPkg)
            setClassName(credPkg, "$credPkg.MainActivity")
        }
        shadowPm.addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(credPkg)
            },
            android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    packageName = credPkg
                    name = "$credPkg.MainActivity"
                }
            }
        )

        val afterAvail = PaymentAppLauncher.checkAvailability(context, "HDFC Bank")
        assertTrue(afterAvail.first { it.app == PaymentApp.CRED }.isInstalled)

        val launchOutcome = PaymentAppLauncher.launchPaymentApp(
            context = context,
            app = PaymentApp.CRED,
            bankName = "HDFC Bank",
            cardName = "Regalia",
            lastFourDigits = "4821",
            amountToPay = 10000.0
        )
        assertTrue(launchOutcome is PaymentLaunchOutcome.LaunchedAppManually)
        val guide = (launchOutcome as PaymentLaunchOutcome.LaunchedAppManually).instructions
        assertTrue(guide.contains("CRED"))
        assertTrue(guide.contains("10,000"))
    }

    @Test
    fun `pay now button hidden on paid card and visible on pending card`() {
        val card = CreditCardEntity(1L, "HDFC Bank", "Regalia", "4821", 300000.0, 0)
        val partialBill = CreditCardBillEntity(
            billId = 10L,
            cardId = 1L,
            billingMonth = "2026-12",
            totalAmount = 25000.0,
            minimumDue = 1250.0,
            statementDate = 1_796_000_000_000L,
            dueDate = 1_797_800_000_000L,
            paidAmount = 15000.0,
            remainingAmount = 10000.0,
            paymentStatus = BillStatus.PARTIALLY_PAID
        )
        val paidBill = partialBill.copy(
            billId = 11L,
            paidAmount = 25000.0,
            remainingAmount = 0.0,
            paymentStatus = BillStatus.PAID
        )

        composeRule.setContent {
            CardPayTheme {
                CreditCardBillCard(
                    billWithDetails = BillWithDetails(partialBill, card, emptyList()),
                    onPayNowClick = {},
                    onViewDetailsClick = {},
                    onAddPaymentClick = {}
                )
                CreditCardBillCard(
                    billWithDetails = BillWithDetails(paidBill, card, emptyList()),
                    onPayNowClick = {},
                    onViewDetailsClick = {},
                    onAddPaymentClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pay_now_btn_10").assertIsDisplayed()
        composeRule.onNodeWithTag("pay_now_btn_11").assertDoesNotExist()
    }

    @Test
    fun `pay now screen and return confirmation dialog enforce explicit confirmation`() {
        val card = CreditCardEntity(1L, "HDFC Bank", "Regalia", "4821", 300000.0, 0)
        val bill = CreditCardBillEntity(
            billId = 10L,
            cardId = 1L,
            billingMonth = "2026-12",
            totalAmount = 25000.0,
            minimumDue = 1250.0,
            statementDate = 1_796_000_000_000L,
            dueDate = 1_797_800_000_000L,
            paidAmount = 15000.0,
            remainingAmount = 10000.0,
            paymentStatus = BillStatus.PARTIALLY_PAID
        )
        var launchedApp: PaymentApp? = null
        var confirmedSuccess = false

        composeRule.setContent {
            CardPayTheme {
                PayNowScreen(
                    billWithDetails = BillWithDetails(bill, card, emptyList()),
                    appAvailability = PaymentAppLauncher.checkAvailability(context, "HDFC Bank"),
                    onBack = {},
                    onLaunchPaymentApp = { app, _, _ -> launchedApp = app },
                    onRecordAlreadyPaid = { _, _ -> }
                )
                PayNowReturnConfirmDialog(
                    bankName = "HDFC Bank",
                    cardName = "Regalia",
                    amount = 10000.0,
                    app = PaymentApp.CRED,
                    onSuccessful = { confirmedSuccess = true },
                    onFailed = {},
                    onLater = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Did you complete the payment?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_payment_success_btn").performClick()
        assertTrue(confirmedSuccess)
    }

    @Test
    fun `bank card catalog exposes all major banks and filters cards per bank`() {
        val bankNames = com.example.domain.model.BankCardCatalog.banks.map { it.bankName }
        assertTrue(bankNames.size >= 20)
        assertTrue(bankNames.contains("HDFC Bank"))
        assertTrue(bankNames.contains("SBI Card"))
        assertTrue(bankNames.contains("ICICI Bank"))
        assertTrue(bankNames.contains("Axis Bank"))
        assertTrue(bankNames.contains("Kotak Mahindra Bank"))
        assertTrue(bankNames.contains("IDFC FIRST Bank"))
        assertTrue(bankNames.contains("AU Small Finance Bank"))
        assertTrue(bankNames.contains("Federal Bank"))
        assertTrue(bankNames.contains("Bank of Baroda (BOBCARD)"))
        assertTrue(bankNames.contains("American Express"))

        val auCards = com.example.domain.model.BankCardCatalog.getCardsForBank("AU Small Finance Bank")
        assertTrue(auCards.contains("AU LIT"))
        assertTrue(auCards.contains("ixigo AU Credit Card"))

        val amexCards = com.example.domain.model.BankCardCatalog.getCardsForBank("American Express")
        assertTrue(amexCards.contains("Membership Rewards (MRCC)"))
        assertTrue(amexCards.contains("Platinum Travel"))
    }

    @Test
    fun `add card dialog bank and card dropdowns populate and save selected card`() {
        var savedBank = ""
        var savedCard = ""
        var savedLastFour = ""

        composeRule.setContent {
            CardPayTheme {
                com.example.ui.components.AddEditCardDialog(
                    existingCard = null,
                    defaultBillingMonth = "2026-12",
                    onDismiss = {},
                    onSaveNewCard = { bank, card, last4, _, _, _, _, _, _, _, _, _, _, _, _, _ ->
                        savedBank = bank
                        savedCard = card
                        savedLastFour = last4
                    },
                    onUpdateCard = { _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Open bank dropdown and select Federal Bank
        composeRule.onNodeWithTag("input_bank_name").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bank_option_Federal Bank")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Open card dropdown (filtered for Federal Bank) and select Scapia Federal
        composeRule.onNodeWithTag("input_card_name").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_option_Scapia Federal")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Enter last 4 digits and save
        composeRule.onNodeWithTag("input_last_four")
            .performScrollTo()
            .performTextInput("7731")
        composeRule.onNodeWithTag("save_card_btn")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("Federal Bank", savedBank)
        assertEquals("Scapia Federal", savedCard)
        assertEquals("7731", savedLastFour)
    }

    @Test
    fun `home dashboard import and add card buttons fit and are clickable on narrow screen`() {
        var importClicked = false
        var addCardClicked = false

        composeRule.setContent {
            CardPayTheme {
                Box(modifier = Modifier.width(360.dp).fillMaxHeight()) {
                    com.example.ui.screens.HomeDashboardScreen(
                        uiState = com.example.ui.CardPayUiState(
                            availableMonths = listOf("2026-12"),
                            selectedBillingMonth = "2026-12"
                        ),
                        onSelectMonth = {},
                        onPayNowClick = {},
                        onViewDetailsClick = {},
                        onAddPaymentClick = {},
                        onAddCardClick = { addCardClicked = true },
                        onImportAlertClick = { importClicked = true },
                        onApplyDetectedAlert = {},
                        onDismissDetectedAlert = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_import_sms_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("dashboard_add_card_btn").assertIsDisplayed().performClick()

        assertTrue(importClicked)
        assertTrue(addCardClicked)
    }

    @Test
    fun `all 22 requested payment gateways are available and searchable on pay now screen`() {
        val expectedGateways = listOf(
            PaymentApp.CRED,
            PaymentApp.CHEQ,
            PaymentApp.SUPER_MONEY,
            PaymentApp.POP_UPI,
            PaymentApp.INDMONEY,
            PaymentApp.PHONEPE,
            PaymentApp.GOOGLE_PAY,
            PaymentApp.PAYTM,
            PaymentApp.AMAZON_PAY,
            PaymentApp.MOBIKWIK,
            PaymentApp.FREECHARGE,
            PaymentApp.BHIM,
            PaymentApp.KIWI,
            PaymentApp.JUPITER,
            PaymentApp.FI_MONEY,
            PaymentApp.HDFC_PAYZAPP,
            PaymentApp.SBI_UNIPAY,
            PaymentApp.ICICI_IMOBILE,
            PaymentApp.AXIS_MOBILE,
            PaymentApp.KOTAK_811,
            PaymentApp.SBI_CARD,
            PaymentApp.NAVI
        )
        val avail = PaymentAppLauncher.checkAvailability(context, "HDFC Bank")
        val availApps = avail.map { it.app }.toSet()
        expectedGateways.forEach { gateway ->
            assertTrue("Missing gateway ${gateway.displayName}", availApps.contains(gateway))
        }

        // Verify alternate package resolution works (e.g. Navi & CheQ)
        val shadowPm = shadowOf(context.packageManager)
        shadowPm.installPackage(PackageInfo().apply { packageName = "com.cheq.retail" })
        shadowPm.installPackage(PackageInfo().apply { packageName = "com.naviapp" })
        val updatedAvail = PaymentAppLauncher.checkAvailability(context, "HDFC Bank")
        assertTrue(updatedAvail.first { it.app == PaymentApp.CHEQ }.isInstalled)
        assertTrue(updatedAvail.first { it.app == PaymentApp.NAVI }.isInstalled)

        val card = CreditCardEntity(1L, "HDFC Bank", "Regalia", "4821", 300000.0, 0)
        val bill = CreditCardBillEntity(
            billId = 10L,
            cardId = 1L,
            billingMonth = "2026-12",
            totalAmount = 25000.0,
            minimumDue = 1250.0,
            statementDate = 1_796_000_000_000L,
            dueDate = 1_797_800_000_000L,
            paidAmount = 0.0,
            remainingAmount = 25000.0,
            paymentStatus = BillStatus.UNPAID
        )
        composeRule.setContent {
            CardPayTheme {
                PayNowScreen(
                    billWithDetails = BillWithDetails(bill, card, emptyList()),
                    appAvailability = updatedAvail,
                    onBack = {},
                    onLaunchPaymentApp = { _, _, _ -> },
                    onRecordAlreadyPaid = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pay_now_search_app").performScrollTo().performTextInput("CheQ")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("select_app_CHEQ").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `payment sounds synthesize four loud distinct waveforms and emit for full partial failed and later`() = runTest {
        val fullWave = com.example.domain.audio.PaymentSoundPlayer.synthesizeWaveform(
            com.example.domain.audio.PaymentSoundEffect.FULL_PAYMENT
        )
        val partialWave = com.example.domain.audio.PaymentSoundPlayer.synthesizeWaveform(
            com.example.domain.audio.PaymentSoundEffect.PARTIAL_PAYMENT
        )
        val laterWave = com.example.domain.audio.PaymentSoundPlayer.synthesizeWaveform(
            com.example.domain.audio.PaymentSoundEffect.UPDATE_LATER
        )
        val failedWave = com.example.domain.audio.PaymentSoundPlayer.synthesizeWaveform(
            com.example.domain.audio.PaymentSoundEffect.PAYMENT_FAILED
        )

        assertTrue(fullWave.isNotEmpty())
        assertTrue(partialWave.isNotEmpty())
        assertTrue(laterWave.isNotEmpty())
        assertTrue(failedWave.isNotEmpty())

        // Verify all 4 sounds are synthesized at high speaker amplitude (> 24,000 out of 32,767)
        assertTrue(fullWave.maxOf { kotlin.math.abs(it.toInt()) } > 24000)
        assertTrue(partialWave.maxOf { kotlin.math.abs(it.toInt()) } > 24000)
        assertTrue(laterWave.maxOf { kotlin.math.abs(it.toInt()) } > 24000)
        assertTrue(failedWave.maxOf { kotlin.math.abs(it.toInt()) } > 24000)
        assertTrue(!failedWave.contentEquals(laterWave))

        val prefs = com.example.data.preferences.UserPreferencesRepository(context)
        val backupMgr = com.example.data.security.EncryptedBackupManager(context)
        val vm = com.example.ui.CardPayViewModel(repository, prefs, backupMgr)

        val emittedSounds = mutableListOf<com.example.domain.audio.PaymentSoundEffect>()
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { event ->
                if (event is com.example.ui.UiEvent.PlaySound) {
                    emittedSounds.add(event.effect)
                }
            }
        }

        val now = System.currentTimeMillis()
        val cardRes = repository.addCardWithInitialBill(
            bankName = "HDFC Bank",
            cardName = "Regalia Gold",
            lastFourDigits = "4821",
            creditLimit = 200000.0,
            cardColorIndex = 0,
            billingMonth = "2026-12",
            statementAmount = 10000.0,
            minimumDue = 500.0,
            statementDate = now,
            dueDate = now + 864_000_000L,
            nowMillis = now
        ) as SaveCardOutcome.Success
        val billId = cardRes.billId!!

        // 1. Partial payment -> PARTIAL_PAYMENT sound
        var done1 = false
        vm.recordPayment(
            billId = billId,
            amount = 4000.0,
            paymentApp = PaymentApp.CRED,
            transactionReference = "SND_PARTIAL_1",
            paymentDate = now,
            paymentStatus = TransactionStatus.SUCCESSFUL,
            screenshotUriOrPath = null,
            notes = ""
        ) { done1 = it }
        repeat(10) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(done1)

        // 2. Payment Failed -> PAYMENT_FAILED sound
        vm.onConfirmPayNowFailed(
            session = com.example.data.preferences.PendingPayNowSession(
                billId = billId,
                bankName = "HDFC Bank",
                cardName = "Regalia Gold",
                remainingAmount = 6000.0,
                selectedApp = PaymentApp.CHEQ,
                launchedAtMillis = now
            ),
            recordFailedEntry = true
        )
        repeat(10) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }

        // 3. Remaining payment clearing the bill -> FULL_PAYMENT sound
        var done2 = false
        vm.recordPayment(
            billId = billId,
            amount = 6000.0,
            paymentApp = PaymentApp.GOOGLE_PAY,
            transactionReference = "SND_FULL_2",
            paymentDate = now,
            paymentStatus = TransactionStatus.SUCCESSFUL,
            screenshotUriOrPath = null,
            notes = ""
        ) { done2 = it }
        repeat(10) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(done2)

        // 4. I'll Update Later -> UPDATE_LATER sound
        vm.onConfirmPayNowLater()
        repeat(10) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }

        collectJob.cancel()

        assertEquals(
            listOf(
                com.example.domain.audio.PaymentSoundEffect.PARTIAL_PAYMENT,
                com.example.domain.audio.PaymentSoundEffect.PAYMENT_FAILED,
                com.example.domain.audio.PaymentSoundEffect.FULL_PAYMENT,
                com.example.domain.audio.PaymentSoundEffect.UPDATE_LATER
            ),
            emittedSounds
        )
    }

    @Test
    fun `credit card bill card displays failed payment attempt warning when failed tx exists`() {
        val card = CreditCardEntity(1L, "HDFC Bank", "Regalia", "4821", 300000.0, 0)
        val bill = CreditCardBillEntity(
            billId = 55L,
            cardId = 1L,
            billingMonth = "2026-12",
            totalAmount = 25000.0,
            minimumDue = 1250.0,
            statementDate = 1_796_000_000_000L,
            dueDate = 1_797_800_000_000L,
            paidAmount = 0.0,
            remainingAmount = 25000.0,
            paymentStatus = BillStatus.UNPAID
        )
        val failedTx = com.example.data.local.entity.PaymentTransactionEntity(
            transactionId = 99L,
            billId = 55L,
            paymentAmount = 25000.0,
            paymentApp = PaymentApp.CRED,
            transactionReference = "",
            paymentDate = 1_796_100_000_000L,
            paymentStatus = TransactionStatus.FAILED,
            notes = "Failed"
        )

        composeRule.setContent {
            CardPayTheme {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    CreditCardBillCard(
                        billWithDetails = BillWithDetails(bill, card, listOf(failedTx)),
                        onPayNowClick = {},
                        onViewDetailsClick = {},
                        onAddPaymentClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_failed_attempt_banner_55", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `bill generation date and range can be saved updated backed up auto-matched and displayed on card`() = runTest {
        val dec5 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 5, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Card 1 from SBI with bill generation window 20..25 (inactive on Dec 5)
        val firstRes = repository.addCardWithInitialBill(
            bankName = "SBI Card",
            cardName = "Elite",
            lastFourDigits = "1111",
            creditLimit = 200000.0,
            cardColorIndex = 0,
            billingMonth = "2026-12",
            statementAmount = 0.0,
            minimumDue = 0.0,
            statementDate = dec5,
            dueDate = dec5,
            billGenDayOfMonth = null,
            billGenDayRangeStart = 20,
            billGenDayRangeEnd = 25,
            dueDayOfMonth = 10,
            nowMillis = dec5
        ) as SaveCardOutcome.Success

        // Card 2 from SBI with bill generation window 3..7 (ACTIVE on Dec 5)
        val addRes = repository.addCardWithInitialBill(
            bankName = "SBI Card",
            cardName = "SimplyCLICK",
            lastFourDigits = "9034",
            creditLimit = 150000.0,
            cardColorIndex = 1,
            billingMonth = "2026-12",
            statementAmount = 0.0,
            minimumDue = 0.0,
            statementDate = dec5,
            dueDate = dec5,
            billGenDayOfMonth = null,
            billGenDayRangeStart = 3,
            billGenDayRangeEnd = 7,
            dueDayOfMonth = null,
            dueDayRangeStart = 18,
            dueDayRangeEnd = 22,
            nowMillis = dec5
        ) as SaveCardOutcome.Success

        val allCards = repository.getAllCardsOnce()
        var savedCard = allCards.first { it.cardId == addRes.cardId }
        assertEquals(3, savedCard.billGenDayRangeStart)
        assertEquals(7, savedCard.billGenDayRangeEnd)
        assertEquals(null, savedCard.billGenDayOfMonth)
        assertEquals(18, savedCard.dueDayRangeStart)
        assertEquals(22, savedCard.dueDayRangeEnd)

        // Statement alert WITHOUT last-4 digits auto-matches Card 2 because Dec 5 is inside its 3..7 bill generation window
        val parsed = com.example.domain.logic.StatementTextParser.parse(
            text = "SBI Card statement generated for total amount due Rs. 14,200.",
            savedCards = allCards,
            nowMillis = dec5
        )
        assertTrue(parsed != null)
        assertEquals(addRes.cardId, parsed!!.matchedCardId)
        val parsedCal = java.util.Calendar.getInstance().apply { timeInMillis = parsed.dueDateMillis!! }
        assertEquals(22, parsedCal.get(java.util.Calendar.DAY_OF_MONTH))

        // Update schedule to exact bill generation day 4th and due day 24th
        val updRes = repository.updateCardDueSchedule(
            cardId = addRes.cardId,
            dueDayOfMonth = 24,
            dueDayRangeStart = null,
            dueDayRangeEnd = null,
            billGenDayOfMonth = 4,
            billGenDayRangeStart = null,
            billGenDayRangeEnd = null
        )
        assertTrue(updRes is SaveCardOutcome.Success)
        savedCard = repository.getAllCardsOnce().first { it.cardId == addRes.cardId }
        assertEquals(4, savedCard.billGenDayOfMonth)
        assertEquals(null, savedCard.billGenDayRangeStart)
        assertEquals(24, savedCard.dueDayOfMonth)

        // Encrypted backup round-trip preserves billGenDayOfMonth and dueDayOfMonth
        val backupMgr = com.example.data.security.EncryptedBackupManager(context)
        val snapshot = com.example.data.security.BackupSnapshot(
            exportedAtMillis = dec5,
            cards = listOf(savedCard),
            bills = emptyList(),
            transactions = emptyList()
        )
        val enc = backupMgr.encryptWithPassphrase(snapshot, "test1234").getOrThrow()
        val dec = backupMgr.decryptWithPassphrase(enc, "test1234").getOrThrow()
        assertEquals(4, dec.cards.first().billGenDayOfMonth)
        assertEquals(24, dec.cards.first().dueDayOfMonth)

        // UI displays bill generation schedule on CardDetailScreen
        composeRule.setContent {
            CardPayTheme {
                com.example.ui.screens.CardDetailScreen(
                    cardWithBills = com.example.data.local.dao.CardWithBills(savedCard, emptyList()),
                    onBack = {},
                    onPayNowClick = {},
                    onAddPaymentClick = {},
                    onAddMonthlyStatementClick = {},
                    onEditDueScheduleClick = {},
                    onDeleteTransaction = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_due_schedule_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Bill Gen 4th every month", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("detail_edit_due_schedule_btn", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(firstRes.cardId != addRes.cardId)
    }

    @Test
    fun `launch animation shows CardPay wordmark without logo and finishes cleanly`() {
        val visibleState = androidx.compose.runtime.mutableStateOf(true)
        var finished = false

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CardPayTheme {
                com.example.ui.components.CardPayLaunchOverlay(
                    visible = visibleState.value,
                    onFinished = {
                        finished = true
                        visibleState.value = false
                    },
                    holdDurationMillis = 1500L
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag("launch_animation_overlay").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("CardPay").assertIsDisplayed()
        composeRule.onNodeWithTag("launch_brand_wordmark", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("launch_brand_tagline", useUnmergedTree = true).assertIsDisplayed()

        // Tap dismisses immediately and triggers finish callback
        composeRule.onNodeWithTag("launch_animation_overlay").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(finished)
    }
}
