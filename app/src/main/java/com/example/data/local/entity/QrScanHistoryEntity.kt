package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "qr_scan_history")
data class QrScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val scanId: Long = 0L,
    val rawPayload: String,
    val payeeVpa: String,
    val payeeName: String? = null,
    val mccCode: String? = null,
    val resolvedCategoryName: String,
    val merchantId: String? = null,
    val merchantStoreId: String? = null,
    val amount: Double? = null,
    val currency: String = "INR",
    val qrCodeTypeKey: String,
    val identificationStatusKey: String,
    val scannedAt: Long = System.currentTimeMillis()
)
