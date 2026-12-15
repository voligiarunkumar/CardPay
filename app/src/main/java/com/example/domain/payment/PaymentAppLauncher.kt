package com.example.domain.payment

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.domain.model.PaymentApp
import com.example.domain.util.Formatters
import java.util.Locale

data class PaymentAppAvailability(
    val app: PaymentApp,
    val isInstalled: Boolean,
    val resolvedPackageName: String?,
    val supportsDirectUpiIntent: Boolean
)

sealed interface PaymentLaunchOutcome {
    data class LaunchedViaDeepLink(
        val app: PaymentApp,
        val instructions: String
    ) : PaymentLaunchOutcome

    data class LaunchedAppManually(
        val app: PaymentApp,
        val instructions: String
    ) : PaymentLaunchOutcome

    data class AppNotInstalled(
        val app: PaymentApp,
        val playStoreIntent: Intent?
    ) : PaymentLaunchOutcome

    data class LaunchError(val message: String) : PaymentLaunchOutcome
}

object PaymentAppLauncher {

    private val knownBankPackages = mapOf(
        "hdfc" to listOf("com.snapwork.hdfc", "com.hdfcbank.payzapp", "com.enstage.wibmo.hdfc"),
        "sbi" to listOf("com.sbi.card.app", "com.sbicard.androidapp", "com.sbi.lotusintouch", "com.sbi.upi"),
        "icici" to listOf("com.csam.icici.bank.imobile"),
        "axis" to listOf("com.axis.mobile"),
        "kotak" to listOf("com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge", "com.msf.kbank.mobile")
    )

    fun checkAvailability(
        context: Context,
        bankNameHint: String = ""
    ): List<PaymentAppAvailability> {
        val pm = context.packageManager
        val upiHandlers = queryUpiHandlerPackages(pm)

        return PaymentApp.entries.map { app ->
            when (app) {
                PaymentApp.BANK_APP -> {
                    val matchedPkg = resolveInstalledBankPackage(pm, bankNameHint)
                    PaymentAppAvailability(
                        app = app,
                        isInstalled = matchedPkg != null,
                        resolvedPackageName = matchedPkg,
                        supportsDirectUpiIntent = false
                    )
                }
                PaymentApp.OTHER -> {
                    PaymentAppAvailability(
                        app = app,
                        isInstalled = upiHandlers.isNotEmpty(),
                        resolvedPackageName = upiHandlers.firstOrNull(),
                        supportsDirectUpiIntent = upiHandlers.isNotEmpty()
                    )
                }
                else -> {
                    val installedPkg = resolveInstalledAppPackage(pm, app)
                    val availableViaWeb = installedPkg == null && app.webPortalUrl != null
                    PaymentAppAvailability(
                        app = app,
                        isInstalled = installedPkg != null || availableViaWeb,
                        resolvedPackageName = installedPkg,
                        supportsDirectUpiIntent = app.supportsUpiDeepLink
                    )
                }
            }
        }
    }

    fun launchPaymentApp(
        context: Context,
        app: PaymentApp,
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        amountToPay: Double,
        optionalUpiVpa: String = ""
    ): PaymentLaunchOutcome {
        val pm = context.packageManager
        val amountFormatted = Formatters.formatInr(amountToPay)
        val cleanVpa = optionalUpiVpa.trim()

        val targetPackage = when (app) {
            PaymentApp.BANK_APP -> resolveInstalledBankPackage(pm, bankName)
            PaymentApp.OTHER -> null
            else -> resolveInstalledAppPackage(pm, app)
        }

        // Check availability first
        if (app == PaymentApp.OTHER) {
            val handlers = queryUpiHandlerPackages(pm)
            if (handlers.isEmpty() && cleanVpa.isEmpty()) {
                return PaymentLaunchOutcome.AppNotInstalled(app, null)
            }
        } else if (targetPackage == null) {
            val portalUrl = app.webPortalUrl
            if (portalUrl != null) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(portalUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return try {
                    context.startActivity(webIntent)
                    val guide = buildManualGuide(app, bankName, cardName, lastFourDigits, amountFormatted)
                    PaymentLaunchOutcome.LaunchedAppManually(app = app, instructions = guide)
                } catch (_: Exception) {
                    PaymentLaunchOutcome.AppNotInstalled(app, null)
                }
            }

            val playIntent = app.packageName?.let { pkg ->
                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            return PaymentLaunchOutcome.AppNotInstalled(app, playIntent)
        }

        // Only launch UPI deep link if app supports it AND user provided a biller UPI VPA
        if (app.supportsUpiDeepLink && cleanVpa.contains("@")) {
            val upiUri = buildUpiPaymentUri(
                payeeVpa = cleanVpa,
                payeeName = "$bankName Credit Card",
                amount = amountToPay,
                transactionNote = "CardPay $bankName ****$lastFourDigits"
            )
            val upiIntent = Intent(Intent.ACTION_VIEW, upiUri).apply {
                if (targetPackage != null) {
                    setPackage(targetPackage)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val canResolve = upiIntent.resolveActivity(pm) != null
            if (canResolve) {
                return try {
                    if (app == PaymentApp.OTHER) {
                        val chooser = Intent.createChooser(upiIntent, "Pay $amountFormatted using")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(chooser)
                    } else {
                        context.startActivity(upiIntent)
                    }
                    PaymentLaunchOutcome.LaunchedViaDeepLink(
                        app = app,
                        instructions = "Complete the $amountFormatted transfer in ${app.displayName}, then return to CardPay to confirm."
                    )
                } catch (e: Exception) {
                    PaymentLaunchOutcome.LaunchError("Unable to start ${app.displayName}: ${e.localizedMessage ?: "Unknown error"}")
                }
            }
        }

        // Standard app launch with manual guided instructions
        val launchIntent = if (app == PaymentApp.OTHER) {
            val genericUpi = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (genericUpi.resolveActivity(pm) != null) {
                Intent.createChooser(genericUpi, "Open Payment App").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } else null
        } else {
            targetPackage?.let { pm.getLaunchIntentForPackage(it) }?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        if (launchIntent == null) {
            return PaymentLaunchOutcome.AppNotInstalled(app, null)
        }

        return try {
            context.startActivity(launchIntent)
            val guide = buildManualGuide(app, bankName, cardName, lastFourDigits, amountFormatted)
            PaymentLaunchOutcome.LaunchedAppManually(app = app, instructions = guide)
        } catch (e: Exception) {
            PaymentLaunchOutcome.LaunchError("Could not open ${app.displayName}: ${e.localizedMessage ?: "App unavailable"}")
        }
    }

    fun buildUpiPaymentUri(
        payeeVpa: String,
        payeeName: String,
        amount: Double,
        transactionNote: String
    ): Uri {
        val amountStr = String.format(Locale.US, "%.2f", amount.coerceAtLeast(0.01))
        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", payeeVpa.trim())
            .appendQueryParameter("pn", payeeName.trim())
            .appendQueryParameter("am", amountStr)
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", transactionNote.trim())
            .build()
    }

    private fun buildManualGuide(
        app: PaymentApp,
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        amountFormatted: String
    ): String {
        return when (app) {
            PaymentApp.CRED ->
                "In CRED, go to Cards -> $bankName ($cardName •••• $lastFourDigits) and pay $amountFormatted. Return here to confirm."
            PaymentApp.CHEQ ->
                "In CheQ, select Credit Card Bill -> $bankName •••• $lastFourDigits and pay $amountFormatted. Return here to confirm."
            PaymentApp.AMAZON_PAY ->
                "In Amazon Pay, select Credit Card Bill -> $bankName •••• $lastFourDigits -> enter $amountFormatted. Return here to confirm."
            PaymentApp.HDFC_PAYZAPP ->
                "In HDFC PayZapp, go to Bills & Recharges -> Credit Card -> $bankName •••• $lastFourDigits and pay $amountFormatted. Return here to confirm."
            PaymentApp.SBI_UNIPAY ->
                "In SBI Unipay, choose Credit Card / Bill Pay -> $bankName •••• $lastFourDigits and pay $amountFormatted. Return here to confirm."
            PaymentApp.SBI_CARD ->
                "In the SBI Card app, select your card •••• $lastFourDigits -> Pay Now -> enter $amountFormatted. Return here to confirm."
            PaymentApp.ICICI_IMOBILE ->
                "In ICICI iMobile, open Cards / Bill Pay -> •••• $lastFourDigits -> Pay $amountFormatted. Return here to confirm."
            PaymentApp.AXIS_MOBILE ->
                "In Axis Mobile, open Credit Cards -> •••• $lastFourDigits -> Pay Bill ($amountFormatted). Return here to confirm."
            PaymentApp.KOTAK_811 ->
                "In Kotak811, go to Credit Card / Bill Pay -> •••• $lastFourDigits -> Pay $amountFormatted. Return here to confirm."
            PaymentApp.BANK_APP ->
                "In your $bankName app, navigate to Credit Cards -> •••• $lastFourDigits -> Pay Bill ($amountFormatted). Return here to confirm."
            else ->
                "In ${app.displayName}, select Credit Card Bill Payment -> $bankName •••• $lastFourDigits -> pay $amountFormatted, then return here to confirm."
        }
    }

    private fun resolveInstalledAppPackage(pm: PackageManager, app: PaymentApp): String? =
        app.allPackageNames().firstOrNull { isPackageInstalled(pm, it) }

    private fun resolveInstalledBankPackage(pm: PackageManager, bankNameHint: String): String? {
        val lower = bankNameHint.lowercase(Locale.US)
        val prioritized = knownBankPackages.entries
            .sortedByDescending { (key, _) -> if (lower.contains(key)) 1 else 0 }
            .flatMap { it.value }
        return prioritized.firstOrNull { isPackageInstalled(pm, it) }
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun queryUpiHandlerPackages(pm: PackageManager): List<String> {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay"))
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolveInfos.mapNotNull { it.activityInfo?.packageName }.distinct()
    }
}
