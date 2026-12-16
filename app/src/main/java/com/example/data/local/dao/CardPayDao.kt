package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Update
import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.MccReferenceEntity
import com.example.data.local.entity.PaymentTransactionEntity
import com.example.data.local.entity.QrScanHistoryEntity
import kotlinx.coroutines.flow.Flow

data class BillWithDetails(
    @Embedded val bill: CreditCardBillEntity,
    @Relation(
        parentColumn = "cardId",
        entityColumn = "cardId"
    )
    val card: CreditCardEntity,
    @Relation(
        parentColumn = "billId",
        entityColumn = "billId"
    )
    val transactions: List<PaymentTransactionEntity>
)

data class CardWithBills(
    @Embedded val card: CreditCardEntity,
    @Relation(
        entity = CreditCardBillEntity::class,
        parentColumn = "cardId",
        entityColumn = "cardId"
    )
    val bills: List<BillWithDetails>
)

data class TransactionWithBillAndCard(
    @Embedded val transaction: PaymentTransactionEntity,
    @Relation(
        parentColumn = "billId",
        entityColumn = "billId"
    )
    val bill: CreditCardBillEntity,
    val bankName: String,
    val cardName: String,
    val lastFourDigits: String
)

@Dao
interface CardPayDao {
    @androidx.room.Transaction
    @Query("SELECT * FROM credit_cards ORDER BY createdAt ASC")
    fun observeCardsWithBills(): Flow<List<CardWithBills>>

    @Query("SELECT * FROM credit_cards ORDER BY createdAt ASC")
    fun observeAllCards(): Flow<List<CreditCardEntity>>

    @Query("SELECT * FROM credit_cards ORDER BY createdAt ASC")
    suspend fun getAllCardsOnce(): List<CreditCardEntity>

    @Query("SELECT * FROM credit_cards WHERE cardId = :cardId")
    suspend fun getCardById(cardId: Long): CreditCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CreditCardEntity): Long

    @Update
    suspend fun updateCard(card: CreditCardEntity)

    @Delete
    suspend fun deleteCard(card: CreditCardEntity)

    @Query("DELETE FROM credit_cards WHERE cardId = :cardId")
    suspend fun deleteCardById(cardId: Long)

    @androidx.room.Transaction
    @Query("SELECT * FROM credit_card_bills ORDER BY billingMonth DESC, dueDate ASC")
    fun observeAllBillsWithDetails(): Flow<List<BillWithDetails>>

    @androidx.room.Transaction
    @Query("SELECT * FROM credit_card_bills ORDER BY billingMonth DESC, dueDate ASC")
    suspend fun getAllBillsWithDetailsOnce(): List<BillWithDetails>

    @androidx.room.Transaction
    @Query("SELECT * FROM credit_card_bills WHERE billId = :billId")
    fun observeBillWithDetails(billId: Long): Flow<BillWithDetails?>

    @Query("SELECT * FROM credit_card_bills WHERE billId = :billId")
    suspend fun getBillById(billId: Long): CreditCardBillEntity?

    @Query("SELECT * FROM credit_card_bills WHERE cardId = :cardId AND billingMonth = :billingMonth LIMIT 1")
    suspend fun getBillByCardAndMonth(cardId: Long, billingMonth: String): CreditCardBillEntity?

    @Query("SELECT * FROM credit_card_bills ORDER BY billingMonth DESC, dueDate ASC")
    suspend fun getAllBillsOnce(): List<CreditCardBillEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBill(bill: CreditCardBillEntity): Long

    @Update
    suspend fun updateBill(bill: CreditCardBillEntity)

    @Query("DELETE FROM credit_card_bills WHERE billId = :billId")
    suspend fun deleteBillById(billId: Long)

    @Query("SELECT * FROM payment_transactions WHERE billId = :billId ORDER BY paymentDate DESC, createdAt DESC")
    suspend fun getTransactionsForBill(billId: Long): List<PaymentTransactionEntity>

    @Query("SELECT * FROM payment_transactions ORDER BY paymentDate DESC, createdAt DESC")
    fun observeAllTransactions(): Flow<List<PaymentTransactionEntity>>

    @Query("SELECT * FROM payment_transactions ORDER BY paymentDate DESC, createdAt DESC")
    suspend fun getAllTransactionsOnce(): List<PaymentTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: PaymentTransactionEntity): Long

    @Update
    suspend fun updateTransaction(tx: PaymentTransactionEntity)

    @Query("DELETE FROM payment_transactions WHERE transactionId = :transactionId")
    suspend fun deleteTransactionById(transactionId: Long)

    @Query("SELECT COUNT(*) FROM credit_cards")
    suspend fun getCardCount(): Int

    @Query("DELETE FROM payment_transactions")
    suspend fun clearAllTransactions()

    @Query("DELETE FROM credit_card_bills")
    suspend fun clearAllBills()

    @Query("DELETE FROM credit_cards")
    suspend fun clearAllCards()

    // MCC Reference Catalog (Configurable & Updateable)
    @Query("SELECT * FROM mcc_reference ORDER BY mccCode ASC")
    fun observeAllMccReferences(): Flow<List<MccReferenceEntity>>

    @Query("SELECT * FROM mcc_reference ORDER BY mccCode ASC")
    suspend fun getAllMccReferencesOnce(): List<MccReferenceEntity>

    @Query("SELECT COUNT(*) FROM mcc_reference")
    suspend fun getMccCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMccReferences(entries: List<MccReferenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMccReference(entry: MccReferenceEntity)

    @Query("DELETE FROM mcc_reference WHERE mccCode = :mccCode")
    suspend fun deleteMccReference(mccCode: String)

    // Local UPI QR Scan History
    @Query("SELECT * FROM qr_scan_history ORDER BY scannedAt DESC LIMIT 100")
    fun observeQrScanHistory(): Flow<List<QrScanHistoryEntity>>

    @Query("SELECT * FROM qr_scan_history ORDER BY scannedAt DESC LIMIT 100")
    suspend fun getQrScanHistoryOnce(): List<QrScanHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQrScanHistory(entry: QrScanHistoryEntity): Long

    @Query("DELETE FROM qr_scan_history WHERE scanId = :scanId")
    suspend fun deleteQrScanHistoryById(scanId: Long)

    @Query("DELETE FROM qr_scan_history")
    suspend fun clearQrScanHistory()
}
