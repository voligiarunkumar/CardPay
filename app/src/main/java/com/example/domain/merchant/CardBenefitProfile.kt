package com.example.domain.merchant

import org.json.JSONArray
import org.json.JSONObject

data class CardBenefitProfile(
    val isRupayUpiEnabled: Boolean = false,
    val baseRewardRatePercent: Double = 1.0,
    val upiRewardRatePercent: Double? = null,
    val categoryRates: Map<MerchantSpendCategory, Double> = emptyMap(),
    val excludedCategories: Set<MerchantSpendCategory> = emptySet(),
    val benefitSummary: String = "Standard retail rewards on eligible spends.",
    val officialSourceLabel: String = "Issuer Published Benefits"
) {
    fun toJson(): String {
        val obj = JSONObject()
        obj.put("rupayUpi", isRupayUpiEnabled)
        obj.put("baseRate", baseRewardRatePercent)
        if (upiRewardRatePercent != null) obj.put("upiRate", upiRewardRatePercent)
        val catObj = JSONObject()
        categoryRates.forEach { (cat, rate) ->
            catObj.put(cat.name, rate)
        }
        obj.put("categoryRates", catObj)
        val exclArr = JSONArray()
        excludedCategories.forEach { exclArr.put(it.name) }
        obj.put("excluded", exclArr)
        obj.put("summary", benefitSummary)
        obj.put("source", officialSourceLabel)
        return obj.toString()
    }

    companion object {
        fun fromJson(json: String?): CardBenefitProfile? {
            if (json.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(json)
                val rupay = obj.optBoolean("rupayUpi", false)
                val base = obj.optDouble("baseRate", 1.0).coerceIn(0.0, 50.0)
                val upiRate = if (obj.has("upiRate") && !obj.isNull("upiRate")) {
                    obj.optDouble("upiRate").takeIf { !it.isNaN() && it >= 0.0 }?.coerceIn(0.0, 50.0)
                } else null

                val rates = mutableMapOf<MerchantSpendCategory, Double>()
                val catObj = obj.optJSONObject("categoryRates")
                if (catObj != null) {
                    val keys = catObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val cat = MerchantSpendCategory.entries.firstOrNull { it.name == k }
                        val v = catObj.optDouble(k, -1.0)
                        if (cat != null && !v.isNaN() && v >= 0.0) {
                            rates[cat] = v.coerceIn(0.0, 50.0)
                        }
                    }
                }

                val excluded = mutableSetOf<MerchantSpendCategory>()
                val exclArr = obj.optJSONArray("excluded")
                if (exclArr != null) {
                    for (i in 0 until exclArr.length()) {
                        val name = exclArr.optString(i)
                        MerchantSpendCategory.entries.firstOrNull { it.name == name }?.let {
                            excluded.add(it)
                        }
                    }
                }

                CardBenefitProfile(
                    isRupayUpiEnabled = rupay,
                    baseRewardRatePercent = base,
                    upiRewardRatePercent = upiRate,
                    categoryRates = rates,
                    excludedCategories = excluded,
                    benefitSummary = obj.optString("summary", "Standard retail rewards on eligible spends."),
                    officialSourceLabel = obj.optString("source", "Issuer Published Benefits")
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
