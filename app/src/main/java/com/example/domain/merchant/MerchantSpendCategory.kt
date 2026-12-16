package com.example.domain.merchant

enum class MerchantSpendCategory(val label: String) {
    GROCERY("Grocery & Supermarkets"),
    DINING("Dining & Restaurants"),
    FOOD_DELIVERY("Food & Quick Commerce"),
    PHARMACY("Pharmacy & Wellness"),
    FUEL("Fuel & Auto"),
    UTILITIES("Utilities & Bills"),
    TELECOM("Telecom & Broadband"),
    TRAVEL("Travel & Hotels"),
    SHOPPING("Retail & Shopping"),
    ELECTRONICS("Electronics & Digital"),
    HEALTHCARE("Healthcare & Hospitals"),
    EDUCATION("Education"),
    ENTERTAINMENT("Movies & Entertainment"),
    INSURANCE("Insurance & Finance"),
    GOVERNMENT("Government & Taxes"),
    GENERAL("General Retail");

    companion object {
        fun fromKey(key: String?): MerchantSpendCategory {
            if (key.isNullOrBlank()) return GENERAL
            return entries.firstOrNull { it.name.equals(key.trim(), ignoreCase = true) } ?: GENERAL
        }
    }
}
