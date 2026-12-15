package com.example.data.local

import androidx.room.TypeConverter
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus

class CardPayConverters {
    @TypeConverter
    fun fromPaymentApp(value: PaymentApp): String = value.name

    @TypeConverter
    fun toPaymentApp(value: String): PaymentApp =
        PaymentApp.entries.firstOrNull { it.name == value } ?: PaymentApp.OTHER

    @TypeConverter
    fun fromBillStatus(value: BillStatus): String = value.name

    @TypeConverter
    fun toBillStatus(value: String): BillStatus =
        BillStatus.entries.firstOrNull { it.name == value } ?: BillStatus.UNPAID

    @TypeConverter
    fun fromTransactionStatus(value: TransactionStatus): String = value.name

    @TypeConverter
    fun toTransactionStatus(value: String): TransactionStatus =
        TransactionStatus.entries.firstOrNull { it.name == value } ?: TransactionStatus.SUCCESSFUL
}
