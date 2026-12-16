package com.example.domain.merchant

data class MccMapping(
    val code: String,
    val categoryName: String,
    val spendCategory: MerchantSpendCategory,
    val isCustom: Boolean = false
)

sealed interface MccLookupResult {
    data class Matched(val mapping: MccMapping) : MccLookupResult
    data object MissingInQr : MccLookupResult
    data object PersonalUnclassifiedZero : MccLookupResult
    data class UnknownCode(val code: String) : MccLookupResult
}

/**
 * Structured ISO 18245 / NPCI Merchant Category Code reference dataset.
 * Stored and editable in Room (`mcc_reference`); never guesses a missing MCC.
 */
object MccCatalog {
    val defaultMappings: List<MccMapping> = listOf(
        // Grocery, Food & Daily Needs
        MccMapping("5411", "Grocery Stores and Supermarkets", MerchantSpendCategory.GROCERY),
        MccMapping("5422", "Meat, Seafood & Provision Stores", MerchantSpendCategory.GROCERY),
        MccMapping("5441", "Candy, Nut & Confectionery Stores", MerchantSpendCategory.GROCERY),
        MccMapping("5451", "Dairy Products Stores", MerchantSpendCategory.GROCERY),
        MccMapping("5462", "Bakeries", MerchantSpendCategory.DINING),
        MccMapping("5499", "Miscellaneous Food Stores & Convenience Markets", MerchantSpendCategory.GROCERY),

        // Dining, Restaurants & Food Delivery
        MccMapping("5811", "Caterers", MerchantSpendCategory.DINING),
        MccMapping("5812", "Eating Places and Restaurants", MerchantSpendCategory.DINING),
        MccMapping("5813", "Drinking Places, Bars & Lounges", MerchantSpendCategory.DINING),
        MccMapping("5814", "Fast Food Restaurants & Quick Service", MerchantSpendCategory.FOOD_DELIVERY),

        // Pharmacy, Health & Medical
        MccMapping("5912", "Drug Stores and Pharmacies", MerchantSpendCategory.PHARMACY),
        MccMapping("5975", "Hearing Aids & Medical Devices", MerchantSpendCategory.HEALTHCARE),
        MccMapping("5976", "Orthopedic Goods & Prosthetic Devices", MerchantSpendCategory.HEALTHCARE),
        MccMapping("8011", "Doctors and Physicians", MerchantSpendCategory.HEALTHCARE),
        MccMapping("8021", "Dentists and Orthodontists", MerchantSpendCategory.HEALTHCARE),
        MccMapping("8043", "Opticians and Eyeglasses", MerchantSpendCategory.HEALTHCARE),
        MccMapping("8062", "Hospitals", MerchantSpendCategory.HEALTHCARE),
        MccMapping("8071", "Medical and Dental Laboratories", MerchantSpendCategory.HEALTHCARE),
        MccMapping("8099", "Medical Services and Health Practitioners", MerchantSpendCategory.HEALTHCARE),

        // Fuel & Automotive
        MccMapping("5541", "Service Stations & Petrol Pumps", MerchantSpendCategory.FUEL),
        MccMapping("5542", "Automated Fuel Dispensers", MerchantSpendCategory.FUEL),
        MccMapping("5983", "Fuel Dealers (LPG, CNG, Oil)", MerchantSpendCategory.FUEL),
        MccMapping("5533", "Automotive Parts and Accessories", MerchantSpendCategory.FUEL),
        MccMapping("7538", "Automotive Service Shops", MerchantSpendCategory.FUEL),

        // Utilities & Telecom
        MccMapping("4900", "Utilities – Electric, Gas, Water & Sanitary", MerchantSpendCategory.UTILITIES),
        MccMapping("4812", "Telecommunication Equipment & Mobile Phones", MerchantSpendCategory.TELECOM),
        MccMapping("4814", "Telecommunication Services & Mobile Recharges", MerchantSpendCategory.TELECOM),
        MccMapping("4816", "Computer Network & Broadband Internet Services", MerchantSpendCategory.TELECOM),
        MccMapping("4899", "Cable, Satellite & DTH Television Services", MerchantSpendCategory.UTILITIES),

        // Travel, Transit & Hospitality
        MccMapping("4111", "Local & Suburban Commuter Passenger Transport", MerchantSpendCategory.TRAVEL),
        MccMapping("4112", "Passenger Railways (IRCTC & Rail)", MerchantSpendCategory.TRAVEL),
        MccMapping("4121", "Taxicabs, Ride-Hailing & Limousines", MerchantSpendCategory.TRAVEL),
        MccMapping("4131", "Bus Lines & Intercity Coaches", MerchantSpendCategory.TRAVEL),
        MccMapping("4511", "Airlines and Air Carriers", MerchantSpendCategory.TRAVEL),
        MccMapping("4722", "Travel Agencies and Tour Operators", MerchantSpendCategory.TRAVEL),
        MccMapping("4784", "Tolls and Bridge Fees (FASTag)", MerchantSpendCategory.TRAVEL),
        MccMapping("7011", "Hotels, Motels and Resorts", MerchantSpendCategory.TRAVEL),

        // Retail, Apparel & Department Stores
        MccMapping("5200", "Home Supply Warehouse Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5251", "Hardware Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5300", "Wholesale Clubs", MerchantSpendCategory.SHOPPING),
        MccMapping("5310", "Discount Stores & Hypermarkets", MerchantSpendCategory.SHOPPING),
        MccMapping("5311", "Department Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5331", "Variety Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5399", "Miscellaneous General Merchandise", MerchantSpendCategory.SHOPPING),
        MccMapping("5611", "Men's and Boys' Clothing Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5621", "Women's Ready-to-Wear Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5651", "Family Clothing Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5661", "Shoe & Footwear Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5691", "Men's and Women's Apparel Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5712", "Furniture, Home Furnishings & Equipment", MerchantSpendCategory.SHOPPING),
        MccMapping("5941", "Sporting Goods Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5942", "Book Stores & Stationery", MerchantSpendCategory.SHOPPING),
        MccMapping("5944", "Jewelry, Watch and Silverware Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5945", "Hobby, Toy and Game Shops", MerchantSpendCategory.SHOPPING),
        MccMapping("5964", "Direct Marketing & E-Commerce Merchants", MerchantSpendCategory.SHOPPING),
        MccMapping("5977", "Cosmetic & Personal Care Stores", MerchantSpendCategory.SHOPPING),
        MccMapping("5999", "Miscellaneous and Specialty Retail Stores", MerchantSpendCategory.GENERAL),

        // Electronics & Digital Goods
        MccMapping("5722", "Household Appliance Stores", MerchantSpendCategory.ELECTRONICS),
        MccMapping("5732", "Electronics Stores", MerchantSpendCategory.ELECTRONICS),
        MccMapping("5734", "Computer Software Stores", MerchantSpendCategory.ELECTRONICS),
        MccMapping("5815", "Digital Goods – Media, Books, Movies & Music", MerchantSpendCategory.ELECTRONICS),
        MccMapping("5816", "Digital Goods – Games", MerchantSpendCategory.ENTERTAINMENT),
        MccMapping("5817", "Digital Goods – Applications & Subscriptions", MerchantSpendCategory.ELECTRONICS),
        MccMapping("5818", "Large Digital Goods Merchants", MerchantSpendCategory.ELECTRONICS),

        // Entertainment & Lifestyle
        MccMapping("7832", "Motion Picture Theaters & Cinemas", MerchantSpendCategory.ENTERTAINMENT),
        MccMapping("7922", "Theatrical Ticket Agencies & Live Events", MerchantSpendCategory.ENTERTAINMENT),
        MccMapping("7997", "Membership Clubs, Gyms & Fitness Centers", MerchantSpendCategory.ENTERTAINMENT),
        MccMapping("7230", "Beauty and Barber Shops & Salons", MerchantSpendCategory.GENERAL),

        // Education, Insurance, Government & Logistics
        MccMapping("8211", "Elementary and Secondary Schools", MerchantSpendCategory.EDUCATION),
        MccMapping("8220", "Colleges, Universities & Professional Schools", MerchantSpendCategory.EDUCATION),
        MccMapping("8299", "Schools, Coaching & Educational Services", MerchantSpendCategory.EDUCATION),
        MccMapping("6300", "Insurance Sales, Underwriting & Premiums", MerchantSpendCategory.INSURANCE),
        MccMapping("6513", "Real Estate Agents & Rent Payments", MerchantSpendCategory.GENERAL),
        MccMapping("4215", "Courier & Delivery Services", MerchantSpendCategory.GENERAL),
        MccMapping("9311", "Tax Payments", MerchantSpendCategory.GOVERNMENT),
        MccMapping("9399", "Government Services (Municipal & Public)", MerchantSpendCategory.GOVERNMENT),
        MccMapping("9402", "Postal Services – Government Only", MerchantSpendCategory.GOVERNMENT)
    )

    fun lookup(
        mccCode: String?,
        rawMccCode: String?,
        catalog: Map<String, MccMapping>
    ): MccLookupResult {
        if (rawMccCode == "0000") {
            return MccLookupResult.PersonalUnclassifiedZero
        }
        val clean = mccCode?.trim()
        if (clean.isNullOrEmpty()) {
            return MccLookupResult.MissingInQr
        }
        val match = catalog[clean]
        return if (match != null) {
            MccLookupResult.Matched(match)
        } else {
            MccLookupResult.UnknownCode(clean)
        }
    }
}
