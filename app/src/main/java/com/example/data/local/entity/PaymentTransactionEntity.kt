package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus

@Entity(
    tableName = "payment_transactions",
    foreignKeys = [
        ForeignKey(
            entity = CreditCardBillEntity::class,
            parentColumns = ["billId"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["billId"])]
)
data class PaymentTransactionEntity(
    @PrimaryKey(autoGenerate = true) val transactionId: Long = 0L,
    val billId: Long,
    val paymentAmount: Double,
    val paymentApp: PaymentApp,
    val transactionReference: String,
    val paymentDate: Long,
    val paymentStatus: TransactionStatus,
    val screenshotPath: String? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
