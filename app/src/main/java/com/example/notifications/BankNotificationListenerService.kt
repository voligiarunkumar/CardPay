package com.example.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.CardPayApplication
import com.example.data.preferences.DetectedAlertDraft
import com.example.domain.logic.StatementTextParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

class BankNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return // Ignore CardPay's own reminders

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val combined = listOf(title, bigText.ifBlank { text }).filter { it.isNotBlank() }.joinToString(" ")
        if (combined.length < 12) return

        val app = application as? CardPayApplication ?: return
        serviceScope.launch {
            val savedCards = app.repository.getAllCardsOnce()
            if (savedCards.isEmpty()) return@launch

            val now = System.currentTimeMillis()
            val parsed = StatementTextParser.parse(combined, savedCards, now) ?: return@launch
            val matchedCardId = parsed.matchedCardId ?: return@launch
            val amount = parsed.amount ?: return@launch
            val matchedCard = savedCards.firstOrNull { it.cardId == matchedCardId } ?: return@launch

            val inBillGenWindow = parsed.messageType == com.example.domain.logic.ParsedMessageType.BILL_STATEMENT &&
                com.example.domain.logic.BillingCalculator.isWithinBillGenWindow(
                    card = matchedCard,
                    nowMillis = now,
                    leadDays = 1
                )
            val inDueWindow = com.example.domain.logic.BillingCalculator.isWithinCardDueWindow(
                card = matchedCard,
                nowMillis = now,
                leadDays = 3
            )
            val resolvedDueDate = parsed.dueDateMillis
                ?: com.example.domain.logic.BillingCalculator.resolveScheduledDueDateMillis(matchedCard, now)

            val baseSourceLabel = when {
                pkg.contains("gm") || pkg.contains("mail") || pkg.contains("outlook") -> "Email Notification"
                pkg.contains("messaging") || pkg.contains("sms") -> "SMS Notification"
                else -> title.ifBlank { "Bank Notification" }
            }
            val sourceLabel = when {
                inBillGenWindow -> "Bill Gen Window • $baseSourceLabel"
                inDueWindow -> "Due Window • $baseSourceLabel"
                else -> baseSourceLabel
            }

            app.preferencesRepository.addDetectedAlertDraft(
                DetectedAlertDraft(
                    id = UUID.randomUUID().toString(),
                    sourceLabel = sourceLabel,
                    messageType = parsed.messageType,
                    matchedCardId = matchedCard.cardId,
                    bankName = matchedCard.bankName,
                    lastFourDigits = matchedCard.lastFourDigits,
                    amount = amount,
                    minimumDue = parsed.minimumDue,
                    dueDateMillis = resolvedDueDate,
                    billingMonth = parsed.billingMonth,
                    paymentApp = parsed.detectedPaymentApp,
                    transactionRef = parsed.transactionRef,
                    rawSnippet = combined.take(280),
                    detectedAtMillis = now
                )
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, BankNotificationListenerService::class.java).flattenToString()
            return flat.split(":").any { it.equals(component, ignoreCase = true) }
        }
    }
}
