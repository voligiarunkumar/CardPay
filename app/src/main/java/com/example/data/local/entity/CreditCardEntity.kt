package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey(autoGenerate = true) val cardId: Long = 0L,
    val bankName: String,
    val cardName: String,
    val lastFourDigits: String,
    val creditLimit: Double? = null,
    val cardColorIndex: Int = 0,
    val billGenDayOfMonth: Int? = null,
    val billGenDayRangeStart: Int? = null,
    val billGenDayRangeEnd: Int? = null,
    val dueDayOfMonth: Int? = null,
    val dueDayRangeStart: Int? = null,
    val dueDayRangeEnd: Int? = null,
    val benefitProfileJson: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
