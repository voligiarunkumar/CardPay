package com.example.domain.model

enum class PaymentAppCategory(val label: String) {
    BILL_PAY("Bill Pay"),
    UPI_APP("UPI"),
    BANK_APP("Bank Apps")
}

enum class PaymentApp(
    val displayName: String,
    val shortLabel: String,
    val packageName: String?,
    val alternatePackageNames: List<String> = emptyList(),
    val webPortalUrl: String? = null,
    val supportsUpiDeepLink: Boolean,
    val brandColorHex: Long,
    val category: PaymentAppCategory
) {
    CRED(
        displayName = "CRED",
        shortLabel = "CRED",
        packageName = "com.dreamplug.androidapp",
        supportsUpiDeepLink = false,
        brandColorHex = 0xFF1E293B,
        category = PaymentAppCategory.BILL_PAY
    ),
    CHEQ(
        displayName = "CheQ",
        shortLabel = "CheQ",
        packageName = "com.cheq.retail",
        alternatePackageNames = listOf("com.cheq.android"),
        supportsUpiDeepLink = false,
        brandColorHex = 0xFF6D28D9,
        category = PaymentAppCategory.BILL_PAY
    ),
    SUPER_MONEY(
        displayName = "super.money",
        shortLabel = "super.money",
        packageName = "money.super.payments",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF0F766E,
        category = PaymentAppCategory.UPI_APP
    ),
    POP_UPI(
        displayName = "POP (POP UPI)",
        shortLabel = "POP UPI",
        packageName = "com.popclub.android",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFFF43F5E,
        category = PaymentAppCategory.UPI_APP
    ),
    INDMONEY(
        displayName = "INDmoney",
        shortLabel = "INDmoney",
        packageName = "in.indwealth",
        alternatePackageNames = listOf("com.indmoney"),
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF0284C7,
        category = PaymentAppCategory.BILL_PAY
    ),
    PHONEPE(
        displayName = "PhonePe",
        shortLabel = "PhonePe",
        packageName = "com.phonepe.app",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF5F259F,
        category = PaymentAppCategory.UPI_APP
    ),
    GOOGLE_PAY(
        displayName = "Google Pay (GPay)",
        shortLabel = "GPay",
        packageName = "com.google.android.apps.nbu.paisa.user",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF1A73E8,
        category = PaymentAppCategory.UPI_APP
    ),
    PAYTM(
        displayName = "Paytm",
        shortLabel = "Paytm",
        packageName = "net.one97.paytm",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF009FE3,
        category = PaymentAppCategory.UPI_APP
    ),
    AMAZON_PAY(
        displayName = "Amazon Pay",
        shortLabel = "Amazon Pay",
        packageName = "in.amazon.mShop.android.shopping",
        supportsUpiDeepLink = false,
        brandColorHex = 0xFFEA580C,
        category = PaymentAppCategory.BILL_PAY
    ),
    MOBIKWIK(
        displayName = "MobiKwik",
        shortLabel = "MobiKwik",
        packageName = "com.mobikwik_new",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF0055A6,
        category = PaymentAppCategory.BILL_PAY
    ),
    FREECHARGE(
        displayName = "Freecharge",
        shortLabel = "Freecharge",
        packageName = "com.freecharge.android",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFFE65100,
        category = PaymentAppCategory.BILL_PAY
    ),
    BHIM(
        displayName = "BHIM",
        shortLabel = "BHIM",
        packageName = "in.org.npci.upiapp",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF0F9D58,
        category = PaymentAppCategory.UPI_APP
    ),
    KIWI(
        displayName = "Kiwi",
        shortLabel = "Kiwi",
        packageName = "in.gokiwi.kiwitpap",
        alternatePackageNames = listOf("in.gokiwi.kiwi"),
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF16A34A,
        category = PaymentAppCategory.UPI_APP
    ),
    JUPITER(
        displayName = "Jupiter",
        shortLabel = "Jupiter",
        packageName = "money.jupiter",
        alternatePackageNames = listOf("money.jupiter.app"),
        supportsUpiDeepLink = true,
        brandColorHex = 0xFFFF6B35,
        category = PaymentAppCategory.UPI_APP
    ),
    FI_MONEY(
        displayName = "Fi Money",
        shortLabel = "Fi Money",
        packageName = "com.epifi.paisa",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF059669,
        category = PaymentAppCategory.UPI_APP
    ),
    HDFC_PAYZAPP(
        displayName = "HDFC PayZapp",
        shortLabel = "PayZapp",
        packageName = "com.hdfcbank.payzapp",
        alternatePackageNames = listOf("com.enstage.wibmo.hdfc"),
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF004C8F,
        category = PaymentAppCategory.BANK_APP
    ),
    SBI_UNIPAY(
        displayName = "SBI Unipay",
        shortLabel = "SBI Unipay",
        packageName = "com.sbi.upi",
        alternatePackageNames = listOf("com.sbi.lotusintouch"),
        webPortalUrl = "https://www.sbiunipay.sbi",
        supportsUpiDeepLink = false,
        brandColorHex = 0xFF1E40AF,
        category = PaymentAppCategory.BANK_APP
    ),
    ICICI_IMOBILE(
        displayName = "ICICI iMobile",
        shortLabel = "iMobile",
        packageName = "com.csam.icici.bank.imobile",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFFB02A30,
        category = PaymentAppCategory.BANK_APP
    ),
    AXIS_MOBILE(
        displayName = "Axis Mobile",
        shortLabel = "Axis Mobile",
        packageName = "com.axis.mobile",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF97144D,
        category = PaymentAppCategory.BANK_APP
    ),
    KOTAK_811(
        displayName = "Kotak811",
        shortLabel = "Kotak811",
        packageName = "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge",
        alternatePackageNames = listOf("com.msf.kbank.mobile", "com.olive.kotak.upi"),
        supportsUpiDeepLink = true,
        brandColorHex = 0xFFED1C24,
        category = PaymentAppCategory.BANK_APP
    ),
    SBI_CARD(
        displayName = "SBI Card",
        shortLabel = "SBI Card",
        packageName = "com.sbi.card.app",
        alternatePackageNames = listOf("com.sbicard.androidapp"),
        supportsUpiDeepLink = false,
        brandColorHex = 0xFF0072BC,
        category = PaymentAppCategory.BANK_APP
    ),
    NAVI(
        displayName = "Navi",
        shortLabel = "Navi",
        packageName = "com.naviapp",
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF7C3AED,
        category = PaymentAppCategory.UPI_APP
    ),
    BANK_APP(
        displayName = "Other Bank App",
        shortLabel = "Bank App",
        packageName = null,
        supportsUpiDeepLink = false,
        brandColorHex = 0xFF0B1F3B,
        category = PaymentAppCategory.BANK_APP
    ),
    OTHER(
        displayName = "Other UPI App",
        shortLabel = "Other UPI",
        packageName = null,
        supportsUpiDeepLink = true,
        brandColorHex = 0xFF475569,
        category = PaymentAppCategory.UPI_APP
    );

    fun allPackageNames(): List<String> =
        listOfNotNull(packageName) + alternatePackageNames

    companion object {
        private val genericBankPackageTokens = listOf(
            "com.snapwork.hdfc",
            "com.hdfc",
            "com.sbi.",
            "com.sbicard",
            "com.csam.icici",
            "com.icicibank",
            "com.axis.",
            "com.kotak",
            "com.msf.kbank",
            "com.indusind",
            "com.idfcfirst",
            "com.rblbank",
            "com.yesbank",
            "com.americanexpress",
            "com.hsbc",
            "com.aubank",
            "com.federal",
            "com.bobcard",
            "com.fpl.onecard"
        )

        /**
         * Identifies the exact payment app from an Android notification's source package name.
         */
        fun fromPackageName(packageName: String?): PaymentApp? {
            val pkg = packageName?.trim()?.lowercase() ?: return null
            if (pkg.isEmpty()) return null

            entries.firstOrNull { app ->
                app.allPackageNames().any { it.equals(pkg, ignoreCase = true) }
            }?.let { return it }

            return when {
                pkg.contains("phonepe") -> PHONEPE
                pkg.contains("nbu.paisa") || pkg.contains("gpay") -> GOOGLE_PAY
                pkg.contains("paytm") -> PAYTM
                pkg.contains("dreamplug") -> CRED
                pkg.contains("cheq") -> CHEQ
                pkg.contains("npci.upiapp") || pkg.contains("bhim") -> BHIM
                pkg.contains("amazon") && pkg.contains("shop") -> AMAZON_PAY
                pkg.contains("mobikwik") -> MOBIKWIK
                pkg.contains("freecharge") -> FREECHARGE
                pkg.contains("gokiwi") -> KIWI
                pkg.contains("jupiter") -> JUPITER
                pkg.contains("epifi") -> FI_MONEY
                pkg.contains("super.payments") -> SUPER_MONEY
                pkg.contains("popclub") -> POP_UPI
                pkg.contains("indwealth") || pkg.contains("indmoney") -> INDMONEY
                pkg.contains("naviapp") -> NAVI
                pkg.contains("payzapp") -> HDFC_PAYZAPP
                genericBankPackageTokens.any { pkg.startsWith(it) } -> BANK_APP
                else -> null
            }
        }
    }
}

enum class BillStatus(val label: String) {
    UNPAID("UNPAID"),
    PARTIALLY_PAID("PARTIALLY PAID"),
    PAID("PAID"),
    OVERDUE("OVERDUE")
}

enum class TransactionStatus(val label: String) {
    SUCCESSFUL("Successful"),
    FAILED("Failed"),
    PENDING("Pending")
}

enum class ReminderMilestone(val daysRemaining: Int, val tag: String) {
    FIVE_DAYS_BEFORE(5, "5d"),
    THREE_DAYS_BEFORE(3, "3d"),
    ONE_DAY_BEFORE(1, "1d"),
    DUE_TODAY(0, "0d"),
    OVERDUE(-1, "overdue")
}
