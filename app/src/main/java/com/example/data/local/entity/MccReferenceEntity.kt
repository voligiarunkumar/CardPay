package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mcc_reference")
data class MccReferenceEntity(
    @PrimaryKey val mccCode: String,
    val categoryName: String,
    val spendCategoryKey: String,
    val isCustom: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
