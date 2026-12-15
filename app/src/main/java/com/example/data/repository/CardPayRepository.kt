package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.CardPayDatabase
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.dao.CardWithBills
import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentTransactionEntity
import com.example.domain.logic.BillingCalculator
import com.example.domain.logic.CardValidationResult
import com.example.domain.logic.PaymentValidationResult
import com.example.domain.logic.TransactionSummaryInput
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID

sealed interface RecordPaymentOutcome {
    data class Success(val transactionId: Long, val updatedBill: CreditCardBillEntity) : RecordPaymentOutcome
    data class Error(val message: String) : RecordPaymentOutcome
    data class Duplicate(val message: String) : RecordPaymentOutcome
}

sealed interface SaveCardOutcome {
    data class Success(val cardId: Long, val billId: Long?) : SaveCardOutcome
    data class Error(val message: String) : SaveCardOutcome
}

class CardPayRepository(
    private val database: CardPayDatabase,
    private val appContext: Context? = null
) {
    private val dao = database.cardPayDao()

    fun observeCardsWithBills(): Flow<List<CardWithBills>> = dao.observeCardsWithBills()

    fun observeAllBillsWithDetails(): Flow<List<BillWithDetails>> = dao.observeAllBillsWithDetails()

    fun observeBillWithDetails(billId: Long): Flow<BillWithDetails?> = dao.observeBillWithDetails(billId)

    fun observeAllCards(): Flow<List<CreditCardEntity>> = dao.observeAllCards()

    fun observeAllTransactions(): Flow<List<PaymentTransactionEntity>> = dao.observeAllTransactions()

    suspend fun getAllBillsWithDetailsOnce(): List<BillWithDetails> = dao.getAllBillsWithDetailsOnce()

    suspend fun getAllCardsOnce(): List<CreditCardEntity> = dao.getAllCardsOnce()

    suspend fun getAllBillsOnce(): List<CreditCardBillEntity> = dao.getAllBillsOnce()

    suspend fun getAllTransactionsOnce(): List<PaymentTransactionEntity> = dao.getAllTransactionsOnce()

    suspend fun seedSampleDataIfEmpty(nowMillis: Long = System.currentTimeMillis()) {
        if (dao.getCardCount() > 0) return

        database.withTransaction {
            if (dao.getCardCount() > 0) return@withTransaction

            // Anchor sample dates cleanly around the current month so dashboard & reminders look authentic
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) // 0-indexed
            val monthStr = String.format("%04d-%02d", year, month + 1)

            val prevCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            val prevMonthStr = String.format(
                "%04d-%02d",
                prevCal.get(Calendar.YEAR),
                prevCal.get(Calendar.MONTH) + 1
            )

            fun dateInCurrentMonth(dayOffsetFromToday: Int): Long {
                return (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffsetFromToday)
                }.timeInMillis
            }

            fun dateInPrevMonth(day: Int): Long {
                return (prevCal.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 28))
                }.timeInMillis
            }

            // Card 1: HDFC Bank Regalia Gold
            val hdfcId = dao.insertCard(
                CreditCardEntity(
                    bankName = "HDFC Bank",
                    cardName = "Regalia Gold",
                    lastFourDigits = "4821",
                    creditLimit = 300000.0,
                    cardColorIndex = 0,
                    billGenDayOfMonth = 2,
                    dueDayOfMonth = 20,
                    createdAt = nowMillis - 40_000L
                )
            )

            // HDFC Previous Month (PAID)
            val hdfcPrevBillId = dao.insertBill(
                CreditCardBillEntity(
                    cardId = hdfcId,
                    billingMonth = prevMonthStr,
                    totalAmount = 20000.0,
                    minimumDue = 1000.0,
                    statementDate = dateInPrevMonth(2),
                    dueDate = dateInPrevMonth(20)
                )
            )
            dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = hdfcPrevBillId,
                    paymentAmount = 20000.0,
                    paymentApp = PaymentApp.CRED,
                    transactionReference = "CRED9920118842",
                    paymentDate = dateInPrevMonth(18),
                    paymentStatus = TransactionStatus.SUCCESSFUL,
                    notes = "Full November statement cleared",
                    createdAt = dateInPrevMonth(18)
                )
            )
            recalculateBillInternal(hdfcPrevBillId, nowMillis)

            // HDFC Current Month: ₹25,000 bill, ₹15,000 paid (CRED ₹10k + GPay ₹5k), ₹10,000 pending, due in 5 days
            val hdfcCurrBillId = dao.insertBill(
                CreditCardBillEntity(
                    cardId = hdfcId,
                    billingMonth = monthStr,
                    totalAmount = 25000.0,
                    minimumDue = 1250.0,
                    statementDate = dateInCurrentMonth(-13),
                    dueDate = dateInCurrentMonth(5)
                )
            )
            dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = hdfcCurrBillId,
                    paymentAmount = 10000.0,
                    paymentApp = PaymentApp.CRED,
                    transactionReference = "CRED4821009123",
                    paymentDate = dateInCurrentMonth(-5),
                    paymentStatus = TransactionStatus.SUCCESSFUL,
                    notes = "Partial payment via CRED",
                    createdAt = nowMillis - 10_000L
                )
            )
            dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = hdfcCurrBillId,
                    paymentAmount = 5000.0,
                    paymentApp = PaymentApp.GOOGLE_PAY,
                    transactionReference = "GPAY634918274102",
                    paymentDate = dateInCurrentMonth(-3),
                    paymentStatus = TransactionStatus.SUCCESSFUL,
                    notes = "UPI transfer via Google Pay",
                    createdAt = nowMillis - 8_000L
                )
            )
            recalculateBillInternal(hdfcCurrBillId, nowMillis)

            // Card 2: SBI SimplyCLICK (₹18,000 PAID via PhonePe ₹10k + Google Pay ₹8k)
            val sbiId = dao.insertCard(
                CreditCardEntity(
                    bankName = "SBI Card",
                    cardName = "SimplyCLICK",
                    lastFourDigits = "9034",
                    creditLimit = 150000.0,
                    cardColorIndex = 1,
                    billGenDayRangeStart = 3,
                    billGenDayRangeEnd = 7,
                    dueDayRangeStart = 18,
                    dueDayRangeEnd = 22,
                    createdAt = nowMillis - 30_000L
                )
            )
            val sbiBillId = dao.insertBill(
                CreditCardBillEntity(
                    cardId = sbiId,
                    billingMonth = monthStr,
                    totalAmount = 18000.0,
                    minimumDue = 900.0,
                    statementDate = dateInCurrentMonth(-11),
                    dueDate = dateInCurrentMonth(7)
                )
            )
            dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = sbiBillId,
                    paymentAmount = 10000.0,
                    paymentApp = PaymentApp.PHONEPE,
                    transactionReference = "PPAY77182910451",
                    paymentDate = dateInCurrentMonth(-4),
                    paymentStatus = TransactionStatus.SUCCESSFUL,
                    notes = "First installment",
                    createdAt = nowMillis - 6_000L
                )
            )
            dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = sbiBillId,
                    paymentAmount = 8000.0,
                    paymentApp = PaymentApp.GOOGLE_PAY,
                    transactionReference = "GPAY88301928374",
                    paymentDate = dateInCurrentMonth(-2),
                    paymentStatus = TransactionStatus.SUCCESSFUL,
                    notes = "Final settlement",
                    createdAt = nowMillis - 5_000L
                )
            )
            recalculateBillInternal(sbiBillId, nowMillis)

            // Card 3: ICICI Bank Amazon Pay (₹12,000 bill, ₹5,000 paid via Paytm, ₹7,000 pending)
            val iciciId = dao.insertCard(
                CreditCardEntity(
                    bankName = "ICICI Bank",
                    cardName = "Amazon Pay ICICI",
                    lastFourDigits = "6172",
                    creditLimit = 220000.0,
                    cardColorIndex = 2,
                    billGenDayRangeStart = 5,
                    billGenDayRangeEnd = 9,
                    dueDayRangeStart = 24,
                    dueDayRangeEnd = 27,
                    createdAt = nowMillis - 20_000L
                )
            )
            val iciciBillId = dao.insertBill(
                CreditCardBillEntity(
                    cardId = iciciId,
                    billingMonth = monthStr,
                    totalAmount = 12000.0,
                    minimumDue = 600.0,
                    statementDate = dateInCurrentMonth(-10),
                    dueDate = dateInCurrentMonth(10)
                )
            )
            dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = iciciBillId,
                    paymentAmount = 5000.0,
                    paymentApp = PaymentApp.PAYTM,
                    transactionReference = "PTM5509123487",
                    paymentDate = dateInCurrentMonth(-1),
                    paymentStatus = TransactionStatus.SUCCESSFUL,
                    notes = "Part payment on Paytm",
                    createdAt = nowMillis - 4_000L
                )
            )
            recalculateBillInternal(iciciBillId, nowMillis)

            // Card 4: Axis Bank Ace (₹20,000 bill, ₹0 paid, due in 3 days -> UNPAID; makes current month Total ₹75k / Paid ₹38k / Remaining ₹37k)
            val axisId = dao.insertCard(
                CreditCardEntity(
                    bankName = "Axis Bank",
                    cardName = "Ace Credit Card",
                    lastFourDigits = "3349",
                    creditLimit = 180000.0,
                    cardColorIndex = 3,
                    billGenDayOfMonth = 1,
                    dueDayOfMonth = 15,
                    createdAt = nowMillis - 10_000L
                )
            )
            val axisBillId = dao.insertBill(
                CreditCardBillEntity(
                    cardId = axisId,
                    billingMonth = monthStr,
                    totalAmount = 20000.0,
                    minimumDue = 1000.0,
                    statementDate = dateInCurrentMonth(-14),
                    dueDate = dateInCurrentMonth(3)
                )
            )
            recalculateBillInternal(axisBillId, nowMillis)
        }
    }

    suspend fun addCardWithInitialBill(
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        creditLimit: Double?,
        cardColorIndex: Int,
        billingMonth: String,
        statementAmount: Double,
        minimumDue: Double,
        statementDate: Long,
        dueDate: Long,
        billGenDayOfMonth: Int? = null,
        billGenDayRangeStart: Int? = null,
        billGenDayRangeEnd: Int? = null,
        dueDayOfMonth: Int? = null,
        dueDayRangeStart: Int? = null,
        dueDayRangeEnd: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SaveCardOutcome {
        val validation = BillingCalculator.validateCardInput(bankName, cardName, lastFourDigits)
        if (validation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(validation.message)
        }
        val billGenValidation = BillingCalculator.validateBillGenSchedule(
            billGenDayOfMonth = billGenDayOfMonth,
            billGenDayRangeStart = billGenDayRangeStart,
            billGenDayRangeEnd = billGenDayRangeEnd
        )
        if (billGenValidation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(billGenValidation.message)
        }
        val scheduleValidation = BillingCalculator.validateDueSchedule(
            dueDayOfMonth = dueDayOfMonth,
            dueDayRangeStart = dueDayRangeStart,
            dueDayRangeEnd = dueDayRangeEnd
        )
        if (scheduleValidation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(scheduleValidation.message)
        }
        if (statementAmount < 0.0) {
            return SaveCardOutcome.Error("Statement amount cannot be negative.")
        }

        val cleanGenExact = billGenDayOfMonth?.coerceIn(1, 31)
        val cleanGenStart = if (cleanGenExact == null) billGenDayRangeStart?.coerceIn(1, 31) else null
        val cleanGenEnd = if (cleanGenExact == null) billGenDayRangeEnd?.coerceIn(1, 31) else null

        val cleanExactDay = dueDayOfMonth?.coerceIn(1, 31)
        val cleanStart = if (cleanExactDay == null) dueDayRangeStart?.coerceIn(1, 31) else null
        val cleanEnd = if (cleanExactDay == null) dueDayRangeEnd?.coerceIn(1, 31) else null

        return database.withTransaction {
            val cardId = dao.insertCard(
                CreditCardEntity(
                    bankName = bankName.trim(),
                    cardName = cardName.trim(),
                    lastFourDigits = lastFourDigits.trim(),
                    creditLimit = creditLimit?.takeIf { it > 0.0 },
                    cardColorIndex = cardColorIndex,
                    billGenDayOfMonth = cleanGenExact,
                    billGenDayRangeStart = cleanGenStart,
                    billGenDayRangeEnd = cleanGenEnd,
                    dueDayOfMonth = cleanExactDay,
                    dueDayRangeStart = cleanStart,
                    dueDayRangeEnd = cleanEnd,
                    createdAt = nowMillis
                )
            )
            var createdBillId: Long? = null
            if (statementAmount > 0.0) {
                val billId = dao.insertBill(
                    CreditCardBillEntity(
                        cardId = cardId,
                        billingMonth = billingMonth,
                        totalAmount = statementAmount,
                        minimumDue = minimumDue.coerceAtLeast(0.0),
                        statementDate = statementDate,
                        dueDate = dueDate
                    )
                )
                recalculateBillInternal(billId, nowMillis)
                createdBillId = billId
            }
            SaveCardOutcome.Success(cardId = cardId, billId = createdBillId)
        }
    }

    suspend fun updateCard(
        cardId: Long,
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        creditLimit: Double?,
        cardColorIndex: Int,
        billGenDayOfMonth: Int? = null,
        billGenDayRangeStart: Int? = null,
        billGenDayRangeEnd: Int? = null,
        dueDayOfMonth: Int? = null,
        dueDayRangeStart: Int? = null,
        dueDayRangeEnd: Int? = null
    ): SaveCardOutcome {
        val validation = BillingCalculator.validateCardInput(bankName, cardName, lastFourDigits)
        if (validation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(validation.message)
        }
        val billGenValidation = BillingCalculator.validateBillGenSchedule(
            billGenDayOfMonth = billGenDayOfMonth,
            billGenDayRangeStart = billGenDayRangeStart,
            billGenDayRangeEnd = billGenDayRangeEnd
        )
        if (billGenValidation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(billGenValidation.message)
        }
        val scheduleValidation = BillingCalculator.validateDueSchedule(
            dueDayOfMonth = dueDayOfMonth,
            dueDayRangeStart = dueDayRangeStart,
            dueDayRangeEnd = dueDayRangeEnd
        )
        if (scheduleValidation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(scheduleValidation.message)
        }
        val existing = dao.getCardById(cardId)
            ?: return SaveCardOutcome.Error("Credit card not found.")

        val cleanGenExact = billGenDayOfMonth?.coerceIn(1, 31)
        val cleanGenStart = if (cleanGenExact == null) billGenDayRangeStart?.coerceIn(1, 31) else null
        val cleanGenEnd = if (cleanGenExact == null) billGenDayRangeEnd?.coerceIn(1, 31) else null

        val cleanExactDay = dueDayOfMonth?.coerceIn(1, 31)
        val cleanStart = if (cleanExactDay == null) dueDayRangeStart?.coerceIn(1, 31) else null
        val cleanEnd = if (cleanExactDay == null) dueDayRangeEnd?.coerceIn(1, 31) else null

        dao.updateCard(
            existing.copy(
                bankName = bankName.trim(),
                cardName = cardName.trim(),
                lastFourDigits = lastFourDigits.trim(),
                creditLimit = creditLimit?.takeIf { it > 0.0 },
                cardColorIndex = cardColorIndex,
                billGenDayOfMonth = cleanGenExact,
                billGenDayRangeStart = cleanGenStart,
                billGenDayRangeEnd = cleanGenEnd,
                dueDayOfMonth = cleanExactDay,
                dueDayRangeStart = cleanStart,
                dueDayRangeEnd = cleanEnd
            )
        )
        return SaveCardOutcome.Success(cardId = cardId, billId = null)
    }

    suspend fun updateCardDueSchedule(
        cardId: Long,
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?,
        billGenDayOfMonth: Int? = null,
        billGenDayRangeStart: Int? = null,
        billGenDayRangeEnd: Int? = null
    ): SaveCardOutcome {
        val billGenValidation = BillingCalculator.validateBillGenSchedule(
            billGenDayOfMonth = billGenDayOfMonth,
            billGenDayRangeStart = billGenDayRangeStart,
            billGenDayRangeEnd = billGenDayRangeEnd
        )
        if (billGenValidation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(billGenValidation.message)
        }
        val scheduleValidation = BillingCalculator.validateDueSchedule(
            dueDayOfMonth = dueDayOfMonth,
            dueDayRangeStart = dueDayRangeStart,
            dueDayRangeEnd = dueDayRangeEnd
        )
        if (scheduleValidation is CardValidationResult.Invalid) {
            return SaveCardOutcome.Error(scheduleValidation.message)
        }
        val existing = dao.getCardById(cardId)
            ?: return SaveCardOutcome.Error("Credit card not found.")

        val cleanGenExact = billGenDayOfMonth?.coerceIn(1, 31)
        val cleanGenStart = if (cleanGenExact == null) billGenDayRangeStart?.coerceIn(1, 31) else null
        val cleanGenEnd = if (cleanGenExact == null) billGenDayRangeEnd?.coerceIn(1, 31) else null

        val cleanExactDay = dueDayOfMonth?.coerceIn(1, 31)
        val cleanStart = if (cleanExactDay == null) dueDayRangeStart?.coerceIn(1, 31) else null
        val cleanEnd = if (cleanExactDay == null) dueDayRangeEnd?.coerceIn(1, 31) else null

        dao.updateCard(
            existing.copy(
                billGenDayOfMonth = cleanGenExact,
                billGenDayRangeStart = cleanGenStart,
                billGenDayRangeEnd = cleanGenEnd,
                dueDayOfMonth = cleanExactDay,
                dueDayRangeStart = cleanStart,
                dueDayRangeEnd = cleanEnd
            )
        )
        return SaveCardOutcome.Success(cardId = cardId, billId = null)
    }

    suspend fun deleteCard(cardId: Long) {
        dao.deleteCardById(cardId)
    }

    suspend fun addOrUpdateMonthlyBill(
        cardId: Long,
        billingMonth: String,
        totalAmount: Double,
        minimumDue: Double,
        statementDate: Long,
        dueDate: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Long> {
        if (totalAmount < 0.0) {
            return Result.failure(IllegalArgumentException("Statement amount cannot be negative."))
        }
        return database.withTransaction {
            val existing = dao.getBillByCardAndMonth(cardId, billingMonth)
            val billId = if (existing != null) {
                dao.updateBill(
                    existing.copy(
                        totalAmount = totalAmount,
                        minimumDue = minimumDue.coerceAtLeast(0.0),
                        statementDate = statementDate,
                        dueDate = dueDate
                    )
                )
                existing.billId
            } else {
                dao.insertBill(
                    CreditCardBillEntity(
                        cardId = cardId,
                        billingMonth = billingMonth,
                        totalAmount = totalAmount,
                        minimumDue = minimumDue.coerceAtLeast(0.0),
                        statementDate = statementDate,
                        dueDate = dueDate
                    )
                )
            }
            recalculateBillInternal(billId, nowMillis)
            Result.success(billId)
        }
    }

    suspend fun deleteBill(billId: Long) {
        dao.deleteBillById(billId)
    }

    suspend fun recordPayment(
        billId: Long,
        amount: Double,
        paymentApp: PaymentApp,
        transactionReference: String,
        paymentDate: Long,
        paymentStatus: TransactionStatus,
        screenshotUriOrPath: String?,
        notes: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): RecordPaymentOutcome {
        val persistedScreenshotPath = persistScreenshotIfContentUri(screenshotUriOrPath)

        return database.withTransaction {
            val bill = dao.getBillById(billId)
                ?: return@withTransaction RecordPaymentOutcome.Error("Bill not found.")

            val existing = dao.getTransactionsForBill(billId)
            val inputs = existing.map {
                TransactionSummaryInput(
                    amount = it.paymentAmount,
                    status = it.paymentStatus,
                    paymentApp = it.paymentApp,
                    transactionReference = it.transactionReference,
                    paymentDate = it.paymentDate,
                    createdAt = it.createdAt
                )
            }

            when (val validation = BillingCalculator.validatePaymentAndCheckDuplicate(
                amount = amount,
                paymentApp = paymentApp,
                transactionReference = transactionReference,
                status = paymentStatus,
                existingTransactions = inputs,
                nowMillis = nowMillis
            )) {
                is PaymentValidationResult.Invalid -> {
                    return@withTransaction RecordPaymentOutcome.Error(validation.message)
                }
                is PaymentValidationResult.Duplicate -> {
                    return@withTransaction RecordPaymentOutcome.Duplicate(validation.message)
                }
                is PaymentValidationResult.Valid -> Unit
            }

            val txId = dao.insertTransaction(
                PaymentTransactionEntity(
                    billId = billId,
                    paymentAmount = amount,
                    paymentApp = paymentApp,
                    transactionReference = transactionReference.trim(),
                    paymentDate = paymentDate,
                    paymentStatus = paymentStatus,
                    screenshotPath = persistedScreenshotPath,
                    notes = notes.trim(),
                    createdAt = nowMillis
                )
            )
            val updatedBill = recalculateBillInternal(billId, nowMillis) ?: bill
            RecordPaymentOutcome.Success(transactionId = txId, updatedBill = updatedBill)
        }
    }

    suspend fun deleteTransaction(transactionId: Long, billId: Long, nowMillis: Long = System.currentTimeMillis()) {
        database.withTransaction {
            dao.deleteTransactionById(transactionId)
            recalculateBillInternal(billId, nowMillis)
        }
    }

    suspend fun refreshAllBillStatuses(nowMillis: Long = System.currentTimeMillis()) {
        database.withTransaction {
            val allBills = dao.getAllBillsOnce()
            for (bill in allBills) {
                recalculateBillInternal(bill.billId, nowMillis)
            }
        }
    }

    suspend fun replaceAllDataFromBackup(
        cards: List<CreditCardEntity>,
        bills: List<CreditCardBillEntity>,
        transactions: List<PaymentTransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        database.withTransaction {
            dao.clearAllTransactions()
            dao.clearAllBills()
            dao.clearAllCards()

            for (card in cards) {
                dao.insertCard(card)
            }
            for (bill in bills) {
                dao.insertBill(bill)
            }
            for (tx in transactions) {
                dao.insertTransaction(tx)
            }
            for (bill in dao.getAllBillsOnce()) {
                recalculateBillInternal(bill.billId, nowMillis)
            }
        }
    }

    private suspend fun recalculateBillInternal(
        billId: Long,
        nowMillis: Long
    ): CreditCardBillEntity? {
        val bill = dao.getBillById(billId) ?: return null
        val txs = dao.getTransactionsForBill(billId)
        val result = BillingCalculator.calculateBillBalance(
            totalAmount = bill.totalAmount,
            dueDateMillis = bill.dueDate,
            transactions = txs.map {
                TransactionSummaryInput(
                    amount = it.paymentAmount,
                    status = it.paymentStatus,
                    paymentApp = it.paymentApp,
                    transactionReference = it.transactionReference,
                    paymentDate = it.paymentDate,
                    createdAt = it.createdAt
                )
            },
            nowMillis = nowMillis
        )
        val updated = bill.copy(
            paidAmount = result.paidAmount,
            remainingAmount = result.remainingAmount,
            paymentStatus = result.status
        )
        if (updated != bill) {
            dao.updateBill(updated)
        }
        return updated
    }

    private suspend fun persistScreenshotIfContentUri(uriOrPath: String?): String? {
        if (uriOrPath.isNullOrBlank()) return null
        if (!uriOrPath.startsWith("content://")) return uriOrPath
        val context = appContext ?: return uriOrPath

        return withContext(Dispatchers.IO) {
            try {
                val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
                val destFile = File(receiptsDir, "receipt_${UUID.randomUUID()}.jpg")
                context.contentResolver.openInputStream(Uri.parse(uriOrPath))?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                destFile.absolutePath
            } catch (_: Exception) {
                uriOrPath
            }
        }
    }
}
