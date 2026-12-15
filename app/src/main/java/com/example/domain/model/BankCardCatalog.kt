package com.example.domain.model

data class BankCatalogEntry(
    val bankName: String,
    val defaultColorIndex: Int,
    val cards: List<String>
)

object BankCardCatalog {
    const val CUSTOM_BANK_OPTION = "Other Bank (Type Custom)"
    const val CUSTOM_CARD_OPTION = "Other Card (Type Custom)"

    val banks: List<BankCatalogEntry> = listOf(
        BankCatalogEntry(
            bankName = "HDFC Bank",
            defaultColorIndex = 0,
            cards = listOf(
                "Regalia Gold",
                "Millennia",
                "Infinia Metal",
                "Diners Club Black",
                "MoneyBack+",
                "Tata Neu Plus HDFC",
                "Tata Neu Infinity HDFC",
                "Swiggy HDFC",
                "Freedom",
                "IndianOil HDFC",
                "Marriott Bonvoy HDFC",
                "Pixel Play",
                "BizPower",
                "Regalia First"
            )
        ),
        BankCatalogEntry(
            bankName = "SBI Card",
            defaultColorIndex = 1,
            cards = listOf(
                "SimplyCLICK",
                "SimplySAVE",
                "Cashback SBI Card",
                "SBI Card PRIME",
                "SBI Card ELITE",
                "BPCL SBI Card",
                "BPCL SBI Octane",
                "IRCTC SBI Platinum",
                "SBI Card PULSE",
                "AURUM",
                "Air India SBI Signature",
                "Tata Card",
                "Paytm SBI Card"
            )
        ),
        BankCatalogEntry(
            bankName = "ICICI Bank",
            defaultColorIndex = 2,
            cards = listOf(
                "Amazon Pay ICICI",
                "Coral",
                "Rubyx",
                "Sapphiro",
                "Emeralde Private Metal",
                "Platinum Chip",
                "MakeMyTrip ICICI",
                "HPCL Super Saver",
                "Manchester United Platinum",
                "Times Black ICICI"
            )
        ),
        BankCatalogEntry(
            bankName = "Axis Bank",
            defaultColorIndex = 3,
            cards = listOf(
                "Ace Credit Card",
                "Flipkart Axis Bank",
                "Airtel Axis Bank",
                "Axis Magnus",
                "Axis Atlas",
                "Axis Rewards",
                "Axis Neo",
                "Axis My Zone",
                "Axis Select",
                "IndianOil Axis",
                "Axis Reserve",
                "Axis Horizon",
                "LIC Axis Signature"
            )
        ),
        BankCatalogEntry(
            bankName = "Kotak Mahindra Bank",
            defaultColorIndex = 4,
            cards = listOf(
                "League Platinum",
                "Zen Signature",
                "Royale Signature",
                "811 #DreamDifferent",
                "Mojo Platinum",
                "White Reserve",
                "IndianOil Kotak",
                "Myntra Kotak",
                "PVR Kotak Platinum",
                "Solitaire"
            )
        ),
        BankCatalogEntry(
            bankName = "IndusInd Bank",
            defaultColorIndex = 0,
            cards = listOf(
                "IndusInd Legend",
                "IndusInd Tiger",
                "IndusInd Pinnacle",
                "Platinum Aura Edge",
                "EazyDiner IndusInd",
                "IndusInd Nexxt",
                "IndusInd Iconia",
                "Avios Visa Infinite",
                "Celesta"
            )
        ),
        BankCatalogEntry(
            bankName = "IDFC FIRST Bank",
            defaultColorIndex = 3,
            cards = listOf(
                "FIRST Millennia",
                "FIRST Classic",
                "FIRST Select",
                "FIRST Wealth",
                "FIRST Power+",
                "FIRST SWYP",
                "FIRST WOW!",
                "Mayura",
                "Ashva",
                "Club Vistara IDFC"
            )
        ),
        BankCatalogEntry(
            bankName = "YES Bank",
            defaultColorIndex = 1,
            cards = listOf(
                "YES ACE",
                "YES Prosperity Cashback",
                "YES Marquee",
                "YES Reserv",
                "YES Elite+",
                "YES Wellness Plus",
                "Paisabazaar Finbooster",
                "Kiwi RuPay YES Bank"
            )
        ),
        BankCatalogEntry(
            bankName = "RBL Bank",
            defaultColorIndex = 4,
            cards = listOf(
                "ShopRite",
                "Platinum Maxima",
                "BankBazaar SaveMax",
                "IndianOil XTRA RBL",
                "RBL Icon",
                "World Safari",
                "RBL Cookies",
                "Play BookMyShow"
            )
        ),
        BankCatalogEntry(
            bankName = "American Express",
            defaultColorIndex = 5,
            cards = listOf(
                "SmartEarn",
                "Membership Rewards (MRCC)",
                "Platinum Travel",
                "Gold Charge",
                "Platinum Reserve",
                "Platinum Charge"
            )
        ),
        BankCatalogEntry(
            bankName = "HSBC Bank",
            defaultColorIndex = 3,
            cards = listOf(
                "HSBC Live+ Cashback",
                "HSBC Visa Platinum",
                "HSBC TravelOne",
                "HSBC Premier"
            )
        ),
        BankCatalogEntry(
            bankName = "Standard Chartered",
            defaultColorIndex = 5,
            cards = listOf(
                "Smart Credit Card",
                "Platinum Rewards",
                "DigiSmart",
                "EaseMyTrip Standard Chartered",
                "Ultimate Credit Card"
            )
        ),
        BankCatalogEntry(
            bankName = "AU Small Finance Bank",
            defaultColorIndex = 2,
            cards = listOf(
                "AU LIT",
                "AU Altura",
                "AU Altura Plus",
                "AU Vetta",
                "AU Zenith",
                "AU Zenith+",
                "ixigo AU Credit Card"
            )
        ),
        BankCatalogEntry(
            bankName = "Federal Bank",
            defaultColorIndex = 0,
            cards = listOf(
                "Federal Signet",
                "Federal Imperio",
                "Federal Celesta",
                "Scapia Federal",
                "OneCard Federal"
            )
        ),
        BankCatalogEntry(
            bankName = "Bank of Baroda (BOBCARD)",
            defaultColorIndex = 2,
            cards = listOf(
                "BOB Easy",
                "BOB Select",
                "BOB Premier",
                "BOB Eterna",
                "HPCL Energie BOB",
                "BOB TIARA",
                "Snapdeal BOB"
            )
        ),
        BankCatalogEntry(
            bankName = "Punjab National Bank (PNB)",
            defaultColorIndex = 3,
            cards = listOf(
                "PNB RuPay Platinum",
                "PNB RuPay Select",
                "PNB Visa Classic",
                "PNB Rakshak RuPay",
                "PNB Millennial"
            )
        ),
        BankCatalogEntry(
            bankName = "Canara Bank",
            defaultColorIndex = 1,
            cards = listOf(
                "Canara Visa Classic",
                "Canara Visa Gold",
                "Canara RuPay Platinum",
                "Canara RuPay Select",
                "Canara Mastercard World"
            )
        ),
        BankCatalogEntry(
            bankName = "Union Bank of India",
            defaultColorIndex = 0,
            cards = listOf(
                "Union RuPay Platinum",
                "Union RuPay Select",
                "Union Visa Signature",
                "Union JCB Wellness"
            )
        ),
        BankCatalogEntry(
            bankName = "Bank of India",
            defaultColorIndex = 1,
            cards = listOf(
                "BOI RuPay Platinum",
                "BOI Visa Gold",
                "BOI Mastercard Titanium"
            )
        ),
        BankCatalogEntry(
            bankName = "Indian Bank",
            defaultColorIndex = 0,
            cards = listOf(
                "Indian Bank RuPay Select",
                "Indian Bank Bharat Platinum",
                "Indian Bank Visa Gold"
            )
        ),
        BankCatalogEntry(
            bankName = "DBS Bank India",
            defaultColorIndex = 3,
            cards = listOf(
                "Bajaj Finserv DBS 5X Plus",
                "DBS Spark",
                "DBS Vantage"
            )
        ),
        BankCatalogEntry(
            bankName = "South Indian Bank",
            defaultColorIndex = 4,
            cards = listOf(
                "SIB OneCard",
                "SIB RuPay Platinum",
                "SIB Visa Simply"
            )
        ),
        BankCatalogEntry(
            bankName = "Karur Vysya Bank",
            defaultColorIndex = 5,
            cards = listOf(
                "KVB SBI Platinum",
                "KVB RuPay Credit Card"
            )
        ),
        BankCatalogEntry(
            bankName = "Karnataka Bank",
            defaultColorIndex = 4,
            cards = listOf(
                "KBL SBI Platinum",
                "KBL RuPay Select"
            )
        ),
        BankCatalogEntry(
            bankName = "OneCard / Co-Branded",
            defaultColorIndex = 0,
            cards = listOf(
                "OneCard Metal",
                "Jupiter Edge CSB RuPay",
                "Fi-Federal Co-Branded",
                "Slice Credit Card",
                "Tata Neu RuPay"
            )
        )
    )

    fun getCardsForBank(bankName: String): List<String> {
        val trimmed = bankName.trim()
        if (trimmed.isEmpty()) {
            return banks.flatMap { it.cards }.distinct()
        }
        val exact = banks.firstOrNull { it.bankName.equals(trimmed, ignoreCase = true) }
        if (exact != null) return exact.cards

        val partial = banks.firstOrNull {
            it.bankName.contains(trimmed, ignoreCase = true) ||
                trimmed.contains(it.bankName.substringBefore(" "), ignoreCase = true)
        }
        return partial?.cards ?: emptyList()
    }

    fun getDefaultColorIndex(bankName: String): Int {
        val trimmed = bankName.trim()
        return banks.firstOrNull {
            it.bankName.equals(trimmed, ignoreCase = true) ||
                it.bankName.contains(trimmed, ignoreCase = true)
        }?.defaultColorIndex ?: 0
    }
}
