package com.example

import android.app.Notification
import android.content.Context
import android.os.Bundle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.notifications.BankNotificationListenerService
import com.example.data.local.CardPayDatabase
import com.example.data.preferences.PendingPayNowSession
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CardPayRepository
import com.example.data.repository.SaveCardOutcome
import com.example.domain.logic.AutoPaymentProcessor
import com.example.domain.logic.MessageClassification
import com.example.domain.logic.NotificationProcessResult
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoPaymentDetectionTest {

    private lateinit var context: Context
    private lateinit var db: CardPayDatabase
    private lateinit var repository: CardPayRepository
    private lateinit var prefs: UserPreferencesRepository
    private var cardId: Long = 0L
    private var billId: Long = 0L

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CardPayDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CardPayRepository(db, context)
        prefs = UserPreferencesRepository(context)
        prefs.setAutoRecordPaymentsEnabled(true)
        prefs.clearPendingPayNowSession()
        prefs.clearNotificationActivityLog()
        prefs.detectedAlertsFlow.first().forEach { prefs.removeDetectedAlertDraft(it.id) }

        val now = 1_765_800_000_000L
        val saved = repository.addCardWithInitialBill(
            bankName = "HDFC Bank",
            cardName = "Regalia Gold",
            lastFourDigits = "4821",
            creditLimit = 300000.0,
            cardColorIndex = 0,
            billingMonth = "2026-12",
            statementAmount = 25000.0,
            minimumDue = 1250.0,
            statementDate = now - 5L * 86_400_000L,
            dueDate = now + 10L * 86_400_000L,
            nowMillis = now
        ) as SaveCardOutcome.Success
        cardId = saved.cardId
        billId = saved.billId!!
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `two-stage flow records PhonePe gateway alert as PENDING then confirms on delayed HDFC Bank SMS 18 hours later`() = runTest {
        val now = 1_765_800_000_000L
        prefs.savePendingPayNowSession(
            PendingPayNowSession(
                billId = billId,
                bankName = "HDFC Bank",
                cardName = "Regalia Gold",
                remainingAmount = 25000.0,
                selectedApp = PaymentApp.PHONEPE,
                launchedAtMillis = now - 30_000L
            )
        )

        // Stage 1: Immediate PhonePe gateway notification arrives right after paying
        val gatewayResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.phonepe.app",
            title = "Payment Successful",
            bodyText = "Paid ₹25,000 to HDFC Bank Credit Card ending 4821. Ref: PPAY123456",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )

        assertTrue(gatewayResult is NotificationProcessResult.PaymentAutoRecorded)
        val pending = gatewayResult as NotificationProcessResult.PaymentAutoRecorded
        assertEquals(PaymentApp.PHONEPE, pending.paymentApp)
        assertEquals(TransactionStatus.PENDING, pending.status)
        assertEquals(25000.0, pending.amount, 0.01)
        // Confirmed balance remains 25,000 until card bank confirms settlement
        assertEquals(25000.0, pending.updatedBill.remainingAmount, 0.01)
        assertNull("Pending manual prompt should be cleared once gateway payment is tracked", prefs.pendingPayNowSessionFlow.first())

        // Stage 2: 18 hours later, HDFC Bank sends official credit card confirmation SMS (without mentioning PhonePe)
        val eighteenHoursLater = now + 18L * 60L * 60L * 1000L
        val bankResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = "VM-HDFCBK",
            bodyText = "Thank you for your payment of Rs. 25,000 received towards HDFC Bank Credit Card XX4821. Ref: UTR99887766",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = eighteenHoursLater
        )

        assertTrue(bankResult is NotificationProcessResult.PaymentAutoRecorded)
        val settled = bankResult as NotificationProcessResult.PaymentAutoRecorded
        assertTrue(settled.wasSettledFromPending)
        assertEquals(TransactionStatus.SUCCESSFUL, settled.status)
        assertEquals(PaymentApp.PHONEPE, settled.paymentApp) // Preserves PhonePe!
        assertEquals(BillStatus.PAID, settled.updatedBill.paymentStatus)
        assertEquals(0.0, settled.updatedBill.remainingAmount, 0.01)

        // Must be exactly ONE transaction (upgraded in-place, never duplicated!)
        val txs = repository.getAllTransactionsOnce()
        assertEquals(1, txs.size)
        assertEquals(TransactionStatus.SUCCESSFUL, txs.first().paymentStatus)
        assertEquals(PaymentApp.PHONEPE, txs.first().paymentApp)
        assertEquals("UTR99887766", txs.first().transactionReference)
    }

    @Test
    fun `deduplicates bank SMS arriving first and late Google Pay alert without double counting`() = runTest {
        val now = 1_765_800_000_000L

        // 1. Bank SMS arrives first without mentioning which UPI app was used
        val smsResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = "VM-HDFCBK",
            bodyText = "Thank you for your payment of Rs. 10,000 towards HDFC Credit Card ending 4821. Ref: UTR11223344",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )
        assertTrue(smsResult is NotificationProcessResult.PaymentAutoRecorded)
        val first = smsResult as NotificationProcessResult.PaymentAutoRecorded
        assertEquals(PaymentApp.OTHER, first.paymentApp)
        assertEquals(TransactionStatus.SUCCESSFUL, first.status)
        assertEquals(15000.0, first.updatedBill.remainingAmount, 0.01)

        // 2. Google Pay gateway notification arrives 4 seconds later for the same ₹10,000 payment
        val gpayResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Google Pay",
            bodyText = "Credit card bill payment of ₹10,000 for HDFC Credit Card XX4821 successful",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now + 4_000L
        )
        assertTrue(gpayResult is NotificationProcessResult.PaymentAutoRecorded)
        val enriched = gpayResult as NotificationProcessResult.PaymentAutoRecorded
        assertTrue(enriched.wasEnrichedExisting)
        assertEquals(PaymentApp.GOOGLE_PAY, enriched.paymentApp)
        assertEquals(15000.0, enriched.updatedBill.remainingAmount, 0.01)

        val txs = repository.getAllTransactionsOnce()
        assertEquals(1, txs.size)
        assertEquals(PaymentApp.GOOGLE_PAY, txs.first().paymentApp)
        assertEquals(TransactionStatus.SUCCESSFUL, txs.first().paymentStatus)
        assertEquals("UTR11223344", txs.first().transactionReference)
    }

    @Test
    fun `correlates short CRED partial payment notification without card digits using active Pay Now session`() = runTest {
        val now = 1_765_800_000_000L
        prefs.savePendingPayNowSession(
            PendingPayNowSession(
                billId = billId,
                bankName = "HDFC Bank",
                cardName = "Regalia Gold",
                remainingAmount = 25000.0,
                selectedApp = PaymentApp.CRED,
                launchedAtMillis = now - 60_000L
            )
        )

        // Partial ₹8,000 payment via CRED with short notification
        val result = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.dreamplug.androidapp",
            title = "CRED",
            bodyText = "Bill payment processing! ₹8,000 submitted.",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )

        assertTrue(result is NotificationProcessResult.PaymentAutoRecorded)
        val recorded = result as NotificationProcessResult.PaymentAutoRecorded
        assertEquals(PaymentApp.CRED, recorded.paymentApp)
        assertEquals(TransactionStatus.PENDING, recorded.status)
        assertEquals(8000.0, recorded.amount, 0.01)
        assertNull(prefs.pendingPayNowSessionFlow.first())
    }

    @Test
    fun `always ignores HDFC Bank savings account debit SMS even with existing HDFC card and active Pay Now session`() = runTest {
        val now = 1_765_800_000_000L
        prefs.savePendingPayNowSession(
            PendingPayNowSession(
                billId = billId,
                bankName = "HDFC Bank",
                cardName = "Regalia Gold",
                remainingAmount = 25000.0,
                selectedApp = PaymentApp.PHONEPE,
                launchedAtMillis = now - 20_000L
            )
        )

        val hdfcDebitResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = "VK-HDFCBK",
            bodyText = "Sent Rs.5000.00 From HDFC Bank A/C *9876 To CRED On 16/12/26 Ref 412345678901",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )

        assertEquals(NotificationProcessResult.Ignored, hdfcDebitResult)
        assertTrue("Must NOT create false bill drafts from savings debit SMS", prefs.detectedAlertsFlow.first().isEmpty())
        assertTrue("Must NOT record payment from savings debit SMS", repository.getAllTransactionsOnce().isEmpty())

        // Must be recorded cleanly in the Notification Activity log
        val activity = prefs.notificationActivityFlow.first()
        assertFalse(activity.isEmpty())
        assertEquals(MessageClassification.IGNORED_BANK_ACCOUNT_DEBIT, activity.first().classification)
    }

    @Test
    fun `ignores bank account credit, retail card spend, and OTP alerts`() = runTest {
        val now = 1_765_800_000_000L

        val creditResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = "HDFC Bank",
            bodyText = "Rs. 45,000.00 credited to HDFC Bank A/c XX9876 via NEFT Salary.",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )
        assertEquals(NotificationProcessResult.Ignored, creditResult)

        val spendResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = "HDFC Bank",
            bodyText = "Spent Rs. 2,500 on HDFC Bank Credit Card ending 4821 at SWIGGY on 16-Dec-2026.",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now + 6_000L
        )
        assertEquals(NotificationProcessResult.Ignored, spendResult)

        val otpResult = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = "HDFC Bank",
            bodyText = "Your OTP is 458912 for credit card payment of Rs. 10,000 on card 4821.",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now + 12_000L
        )
        assertEquals(NotificationProcessResult.Ignored, otpResult)

        assertTrue(repository.getAllTransactionsOnce().isEmpty())
        assertTrue(prefs.detectedAlertsFlow.first().isEmpty())

        val activity = prefs.notificationActivityFlow.first()
        assertTrue(activity.any { it.classification == MessageClassification.IGNORED_BANK_ACCOUNT_CREDIT })
        assertTrue(activity.any { it.classification == MessageClassification.IGNORED_CARD_SPEND })

        // Clearing log empties diagnostic entries cleanly
        prefs.clearNotificationActivityLog()
        assertTrue(prefs.notificationActivityFlow.first().isEmpty())
    }

    @Test
    fun `records failed UPI payment notification without reducing remaining bill balance`() = runTest {
        val now = 1_765_800_000_000L

        val result = AutoPaymentProcessor.processIncomingNotification(
            packageName = "net.one97.paytm",
            title = "Paytm",
            bodyText = "Payment of ₹10,000 to HDFC Credit Card ending 4821 failed.",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )

        assertTrue(result is NotificationProcessResult.PaymentAutoRecorded)
        val recorded = result as NotificationProcessResult.PaymentAutoRecorded
        assertEquals(PaymentApp.PAYTM, recorded.paymentApp)
        assertEquals(TransactionStatus.FAILED, recorded.status)
        assertEquals(25000.0, recorded.updatedBill.remainingAmount, 0.01)
        assertEquals(BillStatus.UNPAID, recorded.updatedBill.paymentStatus)
    }

    @Test
    fun `respects manual review mode when autoRecordPaymentsEnabled is disabled`() = runTest {
        prefs.setAutoRecordPaymentsEnabled(false)
        val now = 1_765_800_000_000L

        val result = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.phonepe.app",
            title = "PhonePe",
            bodyText = "Paid ₹5,000 to HDFC Bank Credit Card ending 4821",
            repository = repository,
            preferencesRepository = prefs,
            nowMillis = now
        )

        assertTrue(result is NotificationProcessResult.PaymentDraftSaved)
        assertTrue(repository.getAllTransactionsOnce().isEmpty())
        val drafts = prefs.detectedAlertsFlow.first()
        assertTrue(drafts.any { it.paymentApp == PaymentApp.PHONEPE && it.amount == 5000.0 })
    }

    @Test
    fun yesBankStatementSms_viaMessagingStyleNotification_extractsAndCreatesBillDraft() = runTest {
        val now = 1_765_800_000_000L
        val yesCardOutcome = repository.addCardWithInitialBill(
            bankName = "YES Bank",
            cardName = "Klick",
            lastFourDigits = "3981",
            creditLimit = 150_000.0,
            cardColorIndex = 1,
            billingMonth = "2026-12",
            statementAmount = 0.0,
            minimumDue = 0.0,
            statementDate = now - 5L * 86_400_000L,
            dueDate = now + 10L * 86_400_000L,
            nowMillis = now
        )
        assertTrue(yesCardOutcome is SaveCardOutcome.Success)

        val fullSms = "YES BANK Credit Card XX3981 DEC-26 statement: Total due INR 18450.50 " +
            "Min due INR 922.53 Due by 06-JAN-2027. Pay full outstanding including decimal value " +
            "to avoid any penal charges. Pay at https://example.com/yesbank View/download: " +
            "https://example.com/statement Password: DOB in DDMMYYYY"

        val msgBundle = Bundle().apply {
            putCharSequence("sender", "56161")
            putCharSequence("text", fullSms)
        }
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_TITLE, "56161")
            putCharSequence(Notification.EXTRA_TEXT, "2 new messages")
            putParcelableArray(Notification.EXTRA_MESSAGES, arrayOf(msgBundle))
        }

        val extracted = BankNotificationListenerService.extractFromExtras(extras)
        assertFalse(extracted.isRedactedSensitive)
        assertEquals(fullSms, extracted.body)

        val result = AutoPaymentProcessor.processIncomingNotification(
            packageName = "com.google.android.apps.messaging",
            title = extracted.title,
            bodyText = extracted.body,
            repository = repository,
            preferencesRepository = prefs
        )

        assertTrue(result is NotificationProcessResult.StatementDraftSaved)
        val saved = result as NotificationProcessResult.StatementDraftSaved
        assertEquals("3981", saved.card.lastFourDigits)
        assertEquals(18450.50, saved.amount, 0.01)

        val drafts = prefs.detectedAlertsFlow.first()
        val yesDraft = drafts.firstOrNull { it.lastFourDigits == "3981" }
        assertTrue(yesDraft != null)
        assertEquals(18450.50, yesDraft!!.amount, 0.01)
        assertEquals(922.53, yesDraft.minimumDue ?: 0.0, 0.01)
        assertEquals("2027-01", yesDraft.billingMonth)
    }

    @Test
    fun android15RedactedNotification_isDetectedAsRedactedSensitive() {
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_TITLE, "56161")
            putCharSequence(Notification.EXTRA_TEXT, "Sensitive notification content hidden")
        }

        val extracted = BankNotificationListenerService.extractFromExtras(extras)
        assertTrue(extracted.isRedactedSensitive)
    }
}
