package com.example.domain.merchant

import java.util.Locale

/**
 * Preloaded official Indian credit card benefit profiles referenced from published issuer
 * product schedules. Stored per card when added and fully editable by the user anytime.
 */
object OfficialCardBenefitsCatalog {

    private val exactCardProfiles: Map<String, CardBenefitProfile> = mapOf(
        // HDFC Bank
        "regalia gold" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.25,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 5.0,
                MerchantSpendCategory.TRAVEL to 5.0,
                MerchantSpendCategory.ELECTRONICS to 3.5
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "4 RP/₹200 (~1.25%) base; 5X RP on Myntra, Nykaa, Reliance Digital, M&S & SmartBuy travel.",
            officialSourceLabel = "HDFC Bank Official Schedule"
        ),
        "millennia" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 5.0,
                MerchantSpendCategory.FOOD_DELIVERY to 5.0,
                MerchantSpendCategory.ENTERTAINMENT to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "5% CashPoints on Amazon, Flipkart, Swiggy, Zomato, Myntra, Uber & BookMyShow (cap 1,000/mo); 1% base.",
            officialSourceLabel = "HDFC Bank Official Schedule"
        ),
        "infinia metal" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 3.3,
            categoryRates = mapOf(
                MerchantSpendCategory.TRAVEL to 10.0,
                MerchantSpendCategory.SHOPPING to 5.0,
                MerchantSpendCategory.DINING to 3.3
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "3.3% reward rate (5 RP/₹150) on retail spends; up to 10X via HDFC SmartBuy travel/vouchers.",
            officialSourceLabel = "HDFC Bank Official Schedule"
        ),
        "diners club black" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 3.3,
            categoryRates = mapOf(
                MerchantSpendCategory.TRAVEL to 10.0,
                MerchantSpendCategory.DINING to 3.3,
                MerchantSpendCategory.SHOPPING to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "3.3% base rewards (5 RP/₹150); up to 10X on SmartBuy & weekend dining perks.",
            officialSourceLabel = "HDFC Bank Official Schedule"
        ),
        "tata neu infinity hdfc" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 1.5,
            upiRewardRatePercent = 1.5,
            categoryRates = mapOf(
                MerchantSpendCategory.GROCERY to 5.0,
                MerchantSpendCategory.PHARMACY to 5.0,
                MerchantSpendCategory.ELECTRONICS to 5.0,
                MerchantSpendCategory.TRAVEL to 5.0,
                MerchantSpendCategory.UTILITIES to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "5% NeuCoins on Tata brands (BigBasket, 1mg, Croma, Air India) & utilities via Tata Neu; 1.5% on RuPay UPI QR & general spends.",
            officialSourceLabel = "HDFC Bank & Tata Neu Official"
        ),
        "tata neu plus hdfc" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 1.0,
            upiRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.GROCERY to 2.0,
                MerchantSpendCategory.PHARMACY to 2.0,
                MerchantSpendCategory.ELECTRONICS to 2.0,
                MerchantSpendCategory.UTILITIES to 2.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "2% NeuCoins on Tata ecosystem partners & bills; 1% on RuPay UPI merchant QR & retail spends.",
            officialSourceLabel = "HDFC Bank & Tata Neu Official"
        ),
        "swiggy hdfc" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.FOOD_DELIVERY to 10.0,
                MerchantSpendCategory.DINING to 5.0,
                MerchantSpendCategory.GROCERY to 5.0,
                MerchantSpendCategory.SHOPPING to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.UTILITIES, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "10% cashback on Swiggy (Food, Instamart, Dineout); 5% on top online shopping merchants; 1% base.",
            officialSourceLabel = "HDFC Bank & Swiggy Official"
        ),
        "indianoil hdfc" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.5,
            upiRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.FUEL to 5.0,
                MerchantSpendCategory.GROCERY to 5.0,
                MerchantSpendCategory.UTILITIES to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "5% Fuel Points at IndianOil outlets, groceries & bill payments; RuPay UPI variant supported.",
            officialSourceLabel = "HDFC Bank Official Schedule"
        ),

        // SBI Card
        "cashback sbi card" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 5.0,
                MerchantSpendCategory.ELECTRONICS to 5.0,
                MerchantSpendCategory.TRAVEL to 5.0,
                MerchantSpendCategory.FOOD_DELIVERY to 5.0,
                MerchantSpendCategory.ENTERTAINMENT to 5.0
            ),
            excludedCategories = setOf(
                MerchantSpendCategory.FUEL,
                MerchantSpendCategory.UTILITIES,
                MerchantSpendCategory.INSURANCE,
                MerchantSpendCategory.EDUCATION,
                MerchantSpendCategory.GOVERNMENT
            ),
            benefitSummary = "Flat 5% cashback on eligible online merchants (cap ₹5,000/cycle); 1% offline; excludes utilities, fuel, education & insurance.",
            officialSourceLabel = "SBI Card Official Schedule"
        ),
        "simplyclick" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 0.25,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 2.5,
                MerchantSpendCategory.FOOD_DELIVERY to 2.5,
                MerchantSpendCategory.ENTERTAINMENT to 2.5,
                MerchantSpendCategory.PHARMACY to 2.5
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "10X RP (~2.5%) on Apollo 24x7, BookMyShow, Cleartrip, Dominos, Myntra & Swiggy; 5X on other online spends.",
            officialSourceLabel = "SBI Card Official Schedule"
        ),
        "simplysave" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.25,
            upiRewardRatePercent = 0.5,
            categoryRates = mapOf(
                MerchantSpendCategory.DINING to 2.5,
                MerchantSpendCategory.GROCERY to 2.5,
                MerchantSpendCategory.ENTERTAINMENT to 2.5,
                MerchantSpendCategory.SHOPPING to 2.5
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL),
            benefitSummary = "10X RP (~2.5%) on dining, movies, departmental stores & groceries; RuPay variant works on UPI.",
            officialSourceLabel = "SBI Card Official Schedule"
        ),
        "bpcl sbi octane" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.25,
            categoryRates = mapOf(
                MerchantSpendCategory.FUEL to 7.25,
                MerchantSpendCategory.DINING to 2.5,
                MerchantSpendCategory.GROCERY to 2.5,
                MerchantSpendCategory.ENTERTAINMENT to 2.5
            ),
            excludedCategories = setOf(MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "Up to 7.25% value back (25X RP + 1% surcharge waiver) at BPCL fuel pumps; 10X on dining, movies & groceries.",
            officialSourceLabel = "SBI Card Official Schedule"
        ),

        // ICICI Bank
        "amazon pay icici" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 5.0,
                MerchantSpendCategory.UTILITIES to 2.0,
                MerchantSpendCategory.TELECOM to 2.0,
                MerchantSpendCategory.FOOD_DELIVERY to 2.0,
                MerchantSpendCategory.TRAVEL to 2.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL),
            benefitSummary = "5% unlimited cashback on Amazon (Prime) / 3% non-Prime; 2% on Amazon Pay partner bills/merchants; 1% flat everywhere else.",
            officialSourceLabel = "ICICI Bank & Amazon Pay Official"
        ),
        "coral" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.5,
            upiRewardRatePercent = 0.5,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 0.5,
                MerchantSpendCategory.UTILITIES to 0.25,
                MerchantSpendCategory.INSURANCE to 0.25
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL),
            benefitSummary = "2 RP/₹100 (~0.5%) on retail & RuPay UPI spends; 1 RP/₹100 on utilities & insurance; movie & lounge perks.",
            officialSourceLabel = "ICICI Bank Official Schedule"
        ),
        "hpcl super saver" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.5,
            categoryRates = mapOf(
                MerchantSpendCategory.FUEL to 5.0,
                MerchantSpendCategory.GROCERY to 5.0,
                MerchantSpendCategory.UTILITIES to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "Up to 5% savings on HPCL fuel, departmental stores, groceries & utility payments.",
            officialSourceLabel = "ICICI Bank Official Schedule"
        ),

        // Axis Bank
        "ace credit card" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.5,
            categoryRates = mapOf(
                MerchantSpendCategory.UTILITIES to 5.0,
                MerchantSpendCategory.TELECOM to 5.0,
                MerchantSpendCategory.FOOD_DELIVERY to 4.0,
                MerchantSpendCategory.TRAVEL to 4.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT, MerchantSpendCategory.INSURANCE),
            benefitSummary = "5% cashback on utility/DTH/mobile bills via Google Pay; 4% on Swiggy, Zomato & Ola; 1.5% unlimited base cashback.",
            officialSourceLabel = "Axis Bank Official Schedule"
        ),
        "airtel axis bank" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 1.0,
            upiRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.TELECOM to 25.0,
                MerchantSpendCategory.UTILITIES to 10.0,
                MerchantSpendCategory.FOOD_DELIVERY to 10.0,
                MerchantSpendCategory.GROCERY to 10.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "25% on Airtel bills; 10% on utility bills via Airtel Thanks; 10% on Swiggy, Zomato & BigBasket; 1% base (RuPay variant supports UPI).",
            officialSourceLabel = "Axis Bank & Airtel Official"
        ),
        "flipkart axis bank" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 5.0,
                MerchantSpendCategory.TRAVEL to 4.0,
                MerchantSpendCategory.FOOD_DELIVERY to 4.0,
                MerchantSpendCategory.ENTERTAINMENT to 4.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.UTILITIES, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "5% unlimited cashback on Flipkart & Cleartrip; 4% on preferred partners (Swiggy, PVR, Uber); 1% base.",
            officialSourceLabel = "Axis Bank Official Schedule"
        ),
        "axis atlas" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 4.0,
            categoryRates = mapOf(
                MerchantSpendCategory.TRAVEL to 10.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.UTILITIES, MerchantSpendCategory.INSURANCE, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "5 EDGE Miles/₹100 (~10% partner value) on direct airlines & hotels; 2 EDGE Miles/₹100 (~4% partner value) on general spends.",
            officialSourceLabel = "Axis Bank Official Schedule"
        ),
        "indianoil axis" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.4,
            upiRewardRatePercent = 0.5,
            categoryRates = mapOf(
                MerchantSpendCategory.FUEL to 4.0,
                MerchantSpendCategory.SHOPPING to 1.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "4% value back (20X EDGE RP) on IndianOil fuel spends; RuPay variant works on merchant UPI QR.",
            officialSourceLabel = "Axis Bank Official Schedule"
        ),

        // HSBC, YES, IDFC, Amex, Federal, Co-Branded
        "hsbc live+ cashback" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.5,
            categoryRates = mapOf(
                MerchantSpendCategory.DINING to 10.0,
                MerchantSpendCategory.FOOD_DELIVERY to 10.0,
                MerchantSpendCategory.GROCERY to 10.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT, MerchantSpendCategory.EDUCATION),
            benefitSummary = "10% cashback on dining, food delivery & grocery (cap ₹1,000/cycle); 1.5% unlimited cashback on other eligible spends.",
            officialSourceLabel = "HSBC India Official Schedule"
        ),
        "kiwi rupay yes bank" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 1.0,
            upiRewardRatePercent = 2.0,
            categoryRates = mapOf(
                MerchantSpendCategory.GROCERY to 2.0,
                MerchantSpendCategory.DINING to 2.0,
                MerchantSpendCategory.SHOPPING to 2.0,
                MerchantSpendCategory.PHARMACY to 2.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "2% cashback on Scan & Pay UPI merchant QR transactions via Kiwi app (up to 5% with Neon milestones); RuPay Credit-on-UPI native.",
            officialSourceLabel = "YES Bank & Kiwi Official"
        ),
        "jupiter edge csb rupay" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 1.0,
            upiRewardRatePercent = 2.0,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 2.0,
                MerchantSpendCategory.TRAVEL to 2.0,
                MerchantSpendCategory.DINING to 2.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "2% Jewels cashback on chosen category (Shopping/Travel/Dining) & RuPay UPI merchant QR scans.",
            officialSourceLabel = "CSB Bank & Jupiter Official"
        ),
        "first power+" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 0.75,
            upiRewardRatePercent = 0.75,
            categoryRates = mapOf(
                MerchantSpendCategory.FUEL to 6.5,
                MerchantSpendCategory.GROCERY to 5.0,
                MerchantSpendCategory.UTILITIES to 5.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "Up to 6.5% savings on HPCL fuel; 5% savings on groceries & utility bills; RuPay UPI supported.",
            officialSourceLabel = "IDFC FIRST Bank Official"
        ),
        "scapia federal" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 2.0,
            categoryRates = mapOf(
                MerchantSpendCategory.TRAVEL to 4.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.UTILITIES, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "10% Scapia Coins (~2% value) on eligible retail spends; 20% (~4%) on Scapia travel bookings; zero forex markup.",
            officialSourceLabel = "Federal Bank & Scapia Official"
        ),
        "membership rewards (mrcc)" to CardBenefitProfile(
            isRupayUpiEnabled = false,
            baseRewardRatePercent = 1.0,
            categoryRates = mapOf(
                MerchantSpendCategory.SHOPPING to 3.0,
                MerchantSpendCategory.TRAVEL to 3.0,
                MerchantSpendCategory.DINING to 2.0
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "1 MR/₹50 base + 1,000 bonus MR on 4x ₹1,500 monthly transactions & 1,000 bonus MR at ₹20,000 spend (~4–5% effective).",
            officialSourceLabel = "American Express India Official"
        ),
        "ixigo au credit card" to CardBenefitProfile(
            isRupayUpiEnabled = true,
            baseRewardRatePercent = 1.25,
            categoryRates = mapOf(
                MerchantSpendCategory.TRAVEL to 2.5,
                MerchantSpendCategory.SHOPPING to 2.5
            ),
            excludedCategories = setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = "10 RP/₹200 on online spends, 20 RP/₹200 on train/travel bookings via ixigo, zero forex & RuPay UPI option.",
            officialSourceLabel = "AU Small Finance Bank Official"
        )
    )

    fun resolveDefault(bankName: String, cardName: String): CardBenefitProfile {
        val normalizedCard = cardName.trim().lowercase(Locale.US)
        val combined = "$bankName $cardName".trim().lowercase(Locale.US)

        if (normalizedCard.isNotEmpty()) {
            exactCardProfiles[normalizedCard]?.let { return it }
            exactCardProfiles[combined]?.let { return it }
        }

        // Partial match on known flagship cards (guard against empty/short strings)
        if (normalizedCard.length >= 3) {
            exactCardProfiles.entries.firstOrNull { (key, _) ->
                normalizedCard.contains(key) ||
                    combined.contains(key) ||
                    (normalizedCard.length >= 5 && key.contains(normalizedCard))
            }?.let { return it.value }

            // Keyword aliases for common variant names
            when {
                combined.contains("live+") && combined.contains("hsbc") ->
                    exactCardProfiles["hsbc live+ cashback"]?.let { return it }
                combined.contains("kiwi") ->
                    exactCardProfiles["kiwi rupay yes bank"]?.let { return it }
                combined.contains("jupiter") ->
                    exactCardProfiles["jupiter edge csb rupay"]?.let { return it }
                combined.contains("scapia") ->
                    exactCardProfiles["scapia federal"]?.let { return it }
                combined.contains("ixigo") ->
                    exactCardProfiles["ixigo au credit card"]?.let { return it }
            }
        }
        val isRupay = combined.contains("rupay") || combined.contains("upi") || combined.contains("kiwi") || combined.contains("neu")
        val isFuelCard = combined.contains("hpcl") || combined.contains("bpcl") || combined.contains("indianoil") || combined.contains("fuel")
        val isTravelCard = combined.contains("travel") || combined.contains("makemytrip") || combined.contains("vistara") || combined.contains("air india") || combined.contains("irctc")

        val rates = mutableMapOf<MerchantSpendCategory, Double>()
        if (isFuelCard) rates[MerchantSpendCategory.FUEL] = 4.0
        if (isTravelCard) rates[MerchantSpendCategory.TRAVEL] = 3.0
        if (combined.contains("cashback")) rates[MerchantSpendCategory.SHOPPING] = 2.0

        val summary = buildString {
            if (isFuelCard) append("Accelerated ~4% fuel benefits; ")
            if (isTravelCard) append("Accelerated ~3% travel rewards; ")
            if (isRupay) append("RuPay Credit-on-UPI compatible for merchant QR scans; ")
            append("1% baseline retail reward rate (editable per card).")
        }

        return CardBenefitProfile(
            isRupayUpiEnabled = isRupay,
            baseRewardRatePercent = 1.0,
            upiRewardRatePercent = if (isRupay) 1.0 else null,
            categoryRates = rates,
            excludedCategories = if (isFuelCard) setOf(MerchantSpendCategory.GOVERNMENT) else setOf(MerchantSpendCategory.FUEL, MerchantSpendCategory.GOVERNMENT),
            benefitSummary = summary,
            officialSourceLabel = if (bankName.isNotBlank()) "${bankName.trim()} Baseline Profile" else "Default Profile"
        )
    }
}
