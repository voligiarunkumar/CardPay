package com.example.domain.merchant

enum class UpiQrCodeType(val label: String) {
    DYNAMIC_MERCHANT_QR("Dynamic Merchant QR"),
    STATIC_MERCHANT_QR("Static Merchant QR"),
    PERSONAL_OR_UNCLASSIFIED_QR("Personal / Unclassified UPI QR")
}

enum class MerchantIdentificationStatus(val label: String) {
    QR_EXTRACTED_UNVERIFIED("QR Extracted (Unverified)"),
    PERSONAL_QR_NOT_MERCHANT("Personal UPI QR (Not a Verified Merchant)"),
    EXTERNALLY_VERIFIED("Verified by Authorized Provider"),
    VERIFICATION_MISMATCH("Verification Mismatch")
}

enum class UpiQrErrorCode {
    EMPTY_PAYLOAD,
    PAYLOAD_TOO_LARGE,
    NON_UPI_QR,
    UNSUPPORTED_BHARAT_QR_RAW,
    MISSING_VPA,
    INVALID_VPA,
    MALFORMED_URI
}

data class ParsedUpiQrPayload(
    val rawPayload: String,
    val payeeVpa: String,
    val payeeName: String?,
    val merchantCategoryCode: String?,
    val rawMerchantCategoryCode: String?,
    val merchantId: String?,
    val merchantStoreId: String?,
    val transactionRef: String?,
    val transactionId: String?,
    val amount: Double?,
    val rawAmount: String?,
    val currency: String,
    val currencyProvidedInQr: Boolean,
    val organizationId: String?,
    val transactionNote: String?,
    val mode: String?,
    val purpose: String?,
    val qrCodeType: UpiQrCodeType,
    val hasMerchantIndicators: Boolean,
    val warnings: List<String> = emptyList()
)

sealed interface UpiQrParseOutcome {
    data class Success(val payload: ParsedUpiQrPayload) : UpiQrParseOutcome
    data class Invalid(val errorCode: UpiQrErrorCode, val message: String) : UpiQrParseOutcome
}
