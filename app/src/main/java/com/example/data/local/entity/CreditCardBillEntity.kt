package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.BillStatus

@Entity(
    tableName = "credit_card_bills",
    foreignKeys = [
        ForeignKey(
            entity = CreditCardEntity::class,
            parentColumns = ["cardId"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["cardId"]),
        Index(value = ["cardId", "billingMonth"], unique = true)
    ]
)
data class CreditCardBillEntity(
    @PrimaryKey(autoGenerate = true) val billId: Long = 0L,
    val cardId: Long,
    val billingMonth: String, // YYYY-MM format, e.g. "2026-12"
    val totalAmount: Double,
    val minimumDue: Double,
    val statementDate: Long,
    val dueDate: Long,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double = totalAmount,
    val paymentStatus: BillStatus = BillStatus.UNPAID
)
