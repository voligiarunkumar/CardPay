package com.example.domain.merchant

import com.example.data.local.entity.CreditCardEntity
import com.example.domain.model.PaymentApp
import com.example.domain.util.Formatters
import java.util.Calendar
import kotlin.math.roundToInt

data class CardRecommendationItem(
    val card: CreditCardEntity,
    val profile: CardBenefitProfile,
    val effectiveRewardRatePercent: Double,
    val estimatedRewardInr: Double?,
    val isCategoryExcluded: Boolean,
    val estimatedInterestFreeDays: Int?,
    val nextBillGenLabel: String?,
    val isRupayUpiReady: Boolean,
    val score: Double,
    val reasons: List<String>
)

data class AdvisoryPaymentAppSuggestion(
    val app: PaymentApp,
    val note: String
)

data class MerchantIdentificationReport(
    val payload: ParsedUpiQrPayload,
    val mccLookup: MccLookupResult,
    val verificationResult: MerchantVerificationResult,
    val identificationStatus: MerchantIdentificationStatus,
    val recommendations: List<CardRecommendationItem>,
    val advisoryPaymentApps: List<AdvisoryPaymentAppSuggestion>,
    val scannedAtMillis: Long
)

/**
 * Advisory-only credit card and payment app recommendation engine.
 * Ranks saved cards by combining category reward benefits (from stored official/custom
 * profiles) with interest-free credit float derived from each card's bill generation date.
 * Strictly informational: never launches UPI intents or initiates money transfers.
 */
object BestCardRecommendationEngine {

    fun buildReport(
        payload: ParsedUpiQrPayload,
        mccCatalog: Map<String, MccMapping>,
        verificationResult: MerchantVerificationResult,
        savedCards: List<CreditCardEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): MerchantIdentificationReport {
        val mccLookup = MccCatalog.lookup(
            mccCode = payload.merchantCategoryCode,
            rawMccCode = payload.rawMerchantCategoryCode,
            catalog = mccCatalog
        )

        val status = when (verificationResult) {
            is MerchantVerificationResult.VerifiedByAuthority -> MerchantIdentificationStatus.EXTERNALLY_VERIFIED
            is MerchantVerificationResult.VerificationMismatch -> MerchantIdentificationStatus.VERIFICATION_MISMATCH
            is MerchantVerificationResult.UnverifiedLocalOnly,
            is MerchantVerificationResult.VerificationUnavailable -> {
                if (!payload.hasMerchantIndicators) {
                    MerchantIdentificationStatus.PERSONAL_QR_NOT_MERCHANT
                } else {
                    MerchantIdentificationStatus.QR_EXTRACTED_UNVERIFIED
                }
            }
        }

        val spendCategory = when (mccLookup) {
            is MccLookupResult.Matched -> mccLookup.mapping.spendCategory
            else -> MerchantSpendCategory.GENERAL
        }

        val recommendations = rankCards(
            cards = savedCards,
            spendCategory = spendCategory,
            mccKnown = mccLookup is MccLookupResult.Matched,
            payload = payload,
            nowMillis = nowMillis
        )

        val advisoryApps = suggestAdvisoryPaymentApps(
            topCard = recommendations.firstOrNull(),
            spendCategory = spendCategory,
            isMerchantQr = payload.hasMerchantIndicators
        )

        return MerchantIdentificationReport(
            payload = payload,
            mccLookup = mccLookup,
            verificationResult = verificationResult,
            identificationStatus = status,
            recommendations = recommendations,
            advisoryPaymentApps = advisoryApps,
            scannedAtMillis = nowMillis
        )
    }

    fun rankCards(
        cards: List<CreditCardEntity>,
        spendCategory: MerchantSpendCategory,
        mccKnown: Boolean,
        payload: ParsedUpiQrPayload,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CardRecommendationItem> {
        if (cards.isEmpty()) return emptyList()

        return cards.map { card ->
            val profile = CardBenefitProfile.fromJson(card.benefitProfileJson)
                ?: OfficialCardBenefitsCatalog.resolveDefault(card.bankName, card.cardName)

            val isExcluded = mccKnown && spendCategory in profile.excludedCategories
            val categoryRate = if (mccKnown) profile.categoryRates[spendCategory] else null
            val effectiveRate = when {
                isExcluded -> 0.0
                categoryRate != null -> maxOf(categoryRate, profile.baseRewardRatePercent)
                profile.isRupayUpiEnabled && profile.upiRewardRatePercent != null ->
                    maxOf(profile.upiRewardRatePercent, profile.baseRewardRatePercent)
                else -> profile.baseRewardRatePercent
            }

            val estimatedRewardInr = payload.amount?.let { amt ->
                ((amt * effectiveRate) / 100.0 * 100.0).roundToInt() / 100.0
            }

            val floatInfo = computeInterestFreeFloat(card, nowMillis)
            val interestFreeDays = floatInfo?.first
            val nextBillGenLabel = floatInfo?.second

            val reasons = mutableListOf<String>()
            when {
                isExcluded -> reasons.add("0% rewards — ${spendCategory.label} is typically excluded on this card")
                categoryRate != null -> reasons.add("${formatRate(effectiveRate)}% reward rate on ${spendCategory.label}")
                profile.isRupayUpiEnabled && profile.upiRewardRatePercent != null ->
                    reasons.add("${formatRate(effectiveRate)}% on RuPay UPI merchant scans")
                else -> reasons.add("${formatRate(effectiveRate)}% baseline reward rate")
            }

            if (interestFreeDays != null && nextBillGenLabel != null) {
                reasons.add("~$interestFreeDays days interest-free credit ($nextBillGenLabel)")
            } else {
                reasons.add("Add bill generation date to factor interest-free cycle")
            }

            if (payload.hasMerchantIndicators) {
                if (profile.isRupayUpiEnabled) {
                    reasons.add("RuPay Credit-on-UPI ready for UPI merchant QR")
                } else {
                    reasons.add("Non-RuPay card — best for tap/POS swipe at merchant counter")
                }
            } else {
                reasons.add("Personal UPI QR — credit cards cannot pay P2P UPI QRs")
            }

            // Composite advisory score:
            // Rewards lead (10 pts per 1% reward), billing float adds up to 6 pts (~50d),
            // RuPay UPI readiness adds 2.5 pts on merchant QRs.
            val rewardScore = effectiveRate * 10.0
            val floatScore = ((interestFreeDays ?: 25).coerceIn(15, 55) / 55.0) * 6.0
            val rupayBonus = if (payload.hasMerchantIndicators && profile.isRupayUpiEnabled) 2.5 else 0.0
            val totalScore = rewardScore + floatScore + rupayBonus

            CardRecommendationItem(
                card = card,
                profile = profile,
                effectiveRewardRatePercent = effectiveRate,
                estimatedRewardInr = estimatedRewardInr,
                isCategoryExcluded = isExcluded,
                estimatedInterestFreeDays = interestFreeDays,
                nextBillGenLabel = nextBillGenLabel,
                isRupayUpiReady = profile.isRupayUpiEnabled,
                score = totalScore,
                reasons = reasons
            )
        }.sortedWith(
            compareByDescending<CardRecommendationItem> { it.score }
                .thenByDescending { it.effectiveRewardRatePercent }
                .thenByDescending { it.estimatedInterestFreeDays ?: 0 }
        )
    }

    /**
     * Computes approximate interest-free credit days from the card's bill generation date.
     * Spending right AFTER bill generation yields the maximum (~45–50 days) interest-free period;
     * spending right BEFORE bill generation yields the shortest (~18–22 days).
     */
    fun computeInterestFreeFloat(card: CreditCardEntity, nowMillis: Long): Pair<Int, String>? {
        val genDay = card.billGenDayOfMonth ?: card.billGenDayRangeStart ?: return null
        val todayCal = Calendar.getInstance().apply {
            timeInMillis = Formatters.startOfDayMillis(nowMillis)
        }
        val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

        val nextGenCal = (todayCal.clone() as Calendar).apply {
            val maxDayThisMonth = getActualMaximum(Calendar.DAY_OF_MONTH)
            val clampedThisMonth = genDay.coerceIn(1, maxDayThisMonth)
            if (clampedThisMonth > todayDay) {
                set(Calendar.DAY_OF_MONTH, clampedThisMonth)
            } else {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, 1)
                val maxNext = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, genDay.coerceIn(1, maxNext))
            }
        }

        val daysUntilNextBillGen = ((nextGenCal.timeInMillis - todayCal.timeInMillis) / 86_400_000L)
            .toInt()
            .coerceIn(1, 31)

        // Compute grace period between bill gen day and configured due day (default 18 days in India)
        val dueDay = card.dueDayOfMonth ?: card.dueDayRangeEnd
        val graceDays = if (dueDay != null) {
            val diff = dueDay - genDay
            val normalized = if (diff > 0) diff else diff + 30
            normalized.coerceIn(12, 22)
        } else {
            18
        }

        val totalFloatDays = daysUntilNextBillGen + graceDays
        val label = "Next bill ~${Formatters.ordinalDay(genDay)}"
        return totalFloatDays to label
    }

    private fun suggestAdvisoryPaymentApps(
        topCard: CardRecommendationItem?,
        spendCategory: MerchantSpendCategory,
        isMerchantQr: Boolean
    ): List<AdvisoryPaymentAppSuggestion> {
        val suggestions = mutableListOf<AdvisoryPaymentAppSuggestion>()
        val bankLower = topCard?.card?.bankName?.lowercase().orEmpty()
        val cardLower = topCard?.card?.cardName?.lowercase().orEmpty()

        if (!isMerchantQr) {
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.BHIM, "Standard bank-account UPI app (P2P transfers)"))
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.GOOGLE_PAY, "Bank-linked UPI transfer"))
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.PHONEPE, "Bank-linked UPI transfer"))
            return suggestions
        }

        // Card-specific advisory hints (informational only — no auto-launch)
        if (cardLower.contains("kiwi")) {
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.KIWI, "Earn 2%+ cashback on RuPay Scan & Pay via Kiwi"))
        }
        if (cardLower.contains("jupiter")) {
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.JUPITER, "RuPay Edge rewards via Jupiter UPI"))
        }
        if (cardLower.contains("ace") && (spendCategory == MerchantSpendCategory.UTILITIES || spendCategory == MerchantSpendCategory.TELECOM)) {
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.GOOGLE_PAY, "5% Axis Ace cashback on utility bills via GPay"))
        }
        if (bankLower.contains("hdfc")) {
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.HDFC_PAYZAPP, "HDFC PayZapp supports HDFC RuPay UPI & PayZapp offers"))
        }
        if (bankLower.contains("icici")) {
            suggestions.add(AdvisoryPaymentAppSuggestion(PaymentApp.ICICI_IMOBILE, "ICICI iMobile supports ICICI RuPay UPI"))
        }

        val defaults = listOf(
            AdvisoryPaymentAppSuggestion(PaymentApp.BHIM, "Official NPCI app supporting RuPay Credit-on-UPI"),
            AdvisoryPaymentAppSuggestion(PaymentApp.GOOGLE_PAY, "Supports RuPay Credit-on-UPI & standard merchant UPI"),
            AdvisoryPaymentAppSuggestion(PaymentApp.PHONEPE, "Supports RuPay Credit-on-UPI & wide merchant acceptance"),
            AdvisoryPaymentAppSuggestion(PaymentApp.PAYTM, "Supports RuPay Credit-on-UPI & merchant QR payments"),
            AdvisoryPaymentAppSuggestion(PaymentApp.SUPER_MONEY, "UPI cashback app supporting RuPay Credit-on-UPI"),
            AdvisoryPaymentAppSuggestion(PaymentApp.CRED, "CRED Scan & Pay with RuPay Credit-on-UPI")
        )

        for (item in defaults) {
            if (suggestions.none { it.app == item.app } && suggestions.size < 5) {
                suggestions.add(item)
            }
        }
        return suggestions
    }

    private fun formatRate(rate: Double): String {
        return if (rate % 1.0 == 0.0) {
            rate.toInt().toString()
        } else {
            String.format("%.2f", rate).trimEnd('0').trimEnd('.')
        }
    }
}
