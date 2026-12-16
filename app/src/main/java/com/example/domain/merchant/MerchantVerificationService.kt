package com.example.domain.merchant

/**
 * Pluggable merchant verification boundary.
 *
 * Explicitly separates local QR payload decoding from authoritative merchant verification.
 * Never claims a merchant is officially registered solely because a QR code contains a
 * merchant name, VPA, or MCC. Future authorized acquiring-bank or PSP integrations can
 * implement [MerchantVerificationService] without modifying UI or parser layers.
 */
sealed interface MerchantVerificationResult {
    data class UnverifiedLocalOnly(
        val reason: String,
        val disclaimer: String
    ) : MerchantVerificationResult

    data class VerifiedByAuthority(
        val authorityName: String,
        val registeredLegalName: String,
        val verifiedMcc: String?,
        val verifiedAtMillis: Long
    ) : MerchantVerificationResult

    data class VerificationMismatch(
        val authorityName: String,
        val reason: String
    ) : MerchantVerificationResult

    data class VerificationUnavailable(
        val reason: String
    ) : MerchantVerificationResult
}

interface MerchantVerificationService {
    val providerName: String
    val isExternalProviderConfigured: Boolean

    suspend fun verifyMerchant(payload: ParsedUpiQrPayload): MerchantVerificationResult
}

/**
 * Default offline verification provider.
 * Does not invent NPCI endpoints, scrape payment apps, or falsely mark QRs as verified.
 */
class LocalOnlyMerchantVerificationProvider : MerchantVerificationService {
    override val providerName: String = "Local QR Inspector (No External Verifier)"
    override val isExternalProviderConfigured: Boolean = false

    override suspend fun verifyMerchant(payload: ParsedUpiQrPayload): MerchantVerificationResult {
        return if (!payload.hasMerchantIndicators) {
            MerchantVerificationResult.UnverifiedLocalOnly(
                reason = "This QR lacks merchant identifiers (MCC, MID, MSID, or OrgID) and appears to be a personal or unclassified UPI QR.",
                disclaimer = "Extracted locally from QR text only. No acquiring bank or NPCI registry was queried."
            )
        } else {
            MerchantVerificationResult.UnverifiedLocalOnly(
                reason = "Merchant details were decoded from the QR payload only. No authorized acquiring-bank or PSP verification service is currently connected.",
                disclaimer = "Presence of a merchant name, VPA, or MCC inside a QR code does not guarantee official registration."
            )
        }
    }
}
