package com.example.domain.merchant

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Pure Kotlin Indian UPI QR payload validator and parser.
 * Treats all scanned QR payloads as untrusted input: enforces size limits,
 * strips control characters, detects duplicate/malformed parameters safely,
 * and never triggers any external intent or payment initiation.
 */
object UpiQrParser {
    private const val MAX_PAYLOAD_LENGTH = 2048
    private val VPA_REGEX = Regex("""^[A-Za-z0-9._\-+]{2,128}@[A-Za-z0-9.\-]{2,64}$""")
    private val FOUR_DIGIT_MCC_REGEX = Regex("""^\d{4}$""")
    private val CURRENCY_REGEX = Regex("""^[A-Z]{3}$""")
    private val MERCHANT_MODES = setOf("01", "02", "04", "15", "22")

    fun parse(rawInput: String?): UpiQrParseOutcome {
        if (rawInput.isNullOrBlank()) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.EMPTY_PAYLOAD,
                message = "The scanned QR code is empty or unreadable."
            )
        }

        val sanitizedRaw = stripControlChars(rawInput).trim()
        if (sanitizedRaw.isEmpty()) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.EMPTY_PAYLOAD,
                message = "The scanned QR code contains no readable characters."
            )
        }

        if (sanitizedRaw.length > MAX_PAYLOAD_LENGTH) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.PAYLOAD_TOO_LARGE,
                message = "QR payload exceeds the safe size limit ($MAX_PAYLOAD_LENGTH characters)."
            )
        }

        // Detect EMVCo / BharatQR raw TLV payloads clearly rather than misparsing
        if (sanitizedRaw.startsWith("000201")) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.UNSUPPORTED_BHARAT_QR_RAW,
                message = "This looks like a BharatQR / EMVCo TLV code rather than a standard upi://pay QR."
            )
        }

        val lower = sanitizedRaw.lowercase(Locale.US)
        if (!lower.startsWith("upi://")) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.NON_UPI_QR,
                message = "Not an Indian UPI QR code. Expected a upi://pay payload."
            )
        }

        val afterScheme = sanitizedRaw.substring(6) // strip "upi://"
        val qMarkIndex = afterScheme.indexOf('?')
        val authority = (if (qMarkIndex >= 0) afterScheme.substring(0, qMarkIndex) else afterScheme)
            .trim()
            .trimEnd('/')
            .lowercase(Locale.US)

        if (authority != "pay" && authority != "mandate") {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.MALFORMED_URI,
                message = "Unsupported UPI URI action '$authority'. Expected upi://pay."
            )
        }

        if (qMarkIndex < 0 || qMarkIndex == afterScheme.lastIndex) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.MALFORMED_URI,
                message = "UPI QR code is missing query parameters."
            )
        }

        val queryPart = afterScheme.substring(qMarkIndex + 1)
        val warnings = mutableListOf<String>()
        val params = LinkedHashMap<String, String>()
        val duplicateKeys = linkedSetOf<String>()

        val pairs = queryPart.split('&')
        for (pair in pairs) {
            if (pair.isBlank()) continue
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) {
                warnings.add("Ignored malformed parameter fragment in QR payload.")
                continue
            }
            val rawKey = safeUrlDecode(pair.substring(0, eqIdx)).trim().lowercase(Locale.US)
            val rawVal = safeUrlDecode(pair.substring(eqIdx + 1)).trim()
            if (rawKey.isEmpty()) continue

            if (params.containsKey(rawKey)) {
                duplicateKeys.add(rawKey)
                // Keep first valid non-empty value for security against parameter pollution
                if (params[rawKey].isNullOrBlank() && rawVal.isNotBlank()) {
                    params[rawKey] = rawVal
                }
            } else {
                params[rawKey] = rawVal
            }
        }

        if (duplicateKeys.isNotEmpty()) {
            warnings.add("Duplicate QR parameters detected (${duplicateKeys.joinToString(", ")}); kept first valid value.")
        }

        val pa = params["pa"]?.trim().orEmpty()
        if (pa.isEmpty()) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.MISSING_VPA,
                message = "UPI QR code is missing the mandatory Merchant/Payee UPI ID (pa)."
            )
        }
        if (!VPA_REGEX.matches(pa)) {
            return UpiQrParseOutcome.Invalid(
                errorCode = UpiQrErrorCode.INVALID_VPA,
                message = "Payee UPI ID '$pa' is not a valid UPI VPA format."
            )
        }

        val pn = params["pn"]?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
        val rawMc = params["mc"]?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedMc: String? = when {
            rawMc == null -> null
            rawMc == "0000" -> {
                warnings.add("MCC is 0000 (Personal / Unclassified — no merchant category assigned).")
                null
            }
            FOUR_DIGIT_MCC_REGEX.matches(rawMc) -> rawMc
            else -> {
                warnings.add("QR contains a non-standard MCC value '$rawMc'.")
                null
            }
        }

        val mid = params["mid"]?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        val msid = params["msid"]?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        val tr = params["tr"]?.trim()?.takeIf { it.isNotEmpty() }?.take(80)
        val tid = params["tid"]?.trim()?.takeIf { it.isNotEmpty() }?.take(80)
        val orgid = params["orgid"]?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        val tn = params["tn"]?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
        val mode = params["mode"]?.trim()?.takeIf { it.isNotEmpty() }?.take(16)
        val purpose = params["purpose"]?.trim()?.takeIf { it.isNotEmpty() }?.take(16)

        val rawAm = params["am"]?.trim()?.takeIf { it.isNotEmpty() }
        val parsedAmount = rawAm?.replace(",", "")?.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
        if (rawAm != null && parsedAmount == null) {
            warnings.add("QR contains an invalid amount value '$rawAm' and was ignored.")
        }

        val rawCu = params["cu"]?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val currencyProvided = rawCu != null && CURRENCY_REGEX.matches(rawCu)
        val currency = if (currencyProvided) rawCu!! else "INR"
        if (rawCu != null && !currencyProvided) {
            warnings.add("Unrecognized currency code '$rawCu'; defaulting display to INR.")
        }

        val hasMerchantIndicators = normalizedMc != null ||
            mid != null ||
            msid != null ||
            orgid != null ||
            (mode != null && mode in MERCHANT_MODES)

        val qrCodeType = when {
            !hasMerchantIndicators -> UpiQrCodeType.PERSONAL_OR_UNCLASSIFIED_QR
            parsedAmount != null || tr != null -> UpiQrCodeType.DYNAMIC_MERCHANT_QR
            else -> UpiQrCodeType.STATIC_MERCHANT_QR
        }

        if (!hasMerchantIndicators) {
            warnings.add("No merchant identifiers (MCC, MID, MSID, or OrgID) found. This may be a personal UPI QR.")
        }

        return UpiQrParseOutcome.Success(
            ParsedUpiQrPayload(
                rawPayload = sanitizedRaw,
                payeeVpa = pa,
                payeeName = pn,
                merchantCategoryCode = normalizedMc,
                rawMerchantCategoryCode = rawMc,
                merchantId = mid,
                merchantStoreId = msid,
                transactionRef = tr,
                transactionId = tid,
                amount = parsedAmount,
                rawAmount = rawAm,
                currency = currency,
                currencyProvidedInQr = currencyProvided,
                organizationId = orgid,
                transactionNote = tn,
                mode = mode,
                purpose = purpose,
                qrCodeType = qrCodeType,
                hasMerchantIndicators = hasMerchantIndicators,
                warnings = warnings
            )
        )
    }

    private fun stripControlChars(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) {
                if (ch != '\u007F') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun safeUrlDecode(value: String): String {
        if (!value.contains('%') && !value.contains('+')) return value
        return try {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            // Safely replace malformed % escapes without throwing
            val escaped = value.replace(Regex("""%(?![0-9A-Fa-f]{2})"""), "%25")
            try {
                URLDecoder.decode(escaped, StandardCharsets.UTF_8.name())
            } catch (_: Exception) {
                value
            }
        }
    }
}
