package com.example.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.CardPayApplication
import com.example.data.preferences.NotificationActivityEntry
import com.example.domain.audio.PaymentSoundEffect
import com.example.domain.audio.PaymentSoundPlayer
import com.example.domain.logic.AutoPaymentProcessor
import com.example.domain.logic.MessageClassification
import com.example.domain.logic.NotificationProcessResult
import com.example.domain.model.BillStatus
import com.example.domain.model.TransactionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class ExtractedNotificationText(
    val title: String,
    val body: String,
    val isRedactedSensitive: Boolean = false
)

class BankNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebindIfEnabled(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return // Ignore CardPay's own notifications

        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val extracted = extractNotificationText(notification)
        // Skip empty/generic group summary wrappers (e.g., Google Messages "2 new messages")
        if (isGroupSummary && extracted.body.length < 15 && !extracted.isRedactedSensitive) return
        if (extracted.title.isBlank() && extracted.body.length < 10 && !extracted.isRedactedSensitive) return

        val app = application as? CardPayApplication ?: return
        serviceScope.launch {
            if (extracted.isRedactedSensitive) {
                app.preferencesRepository.addNotificationActivityEntry(
                    NotificationActivityEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMillis = System.currentTimeMillis(),
                        sourceLabel = extracted.title.ifBlank { "SMS / Bank Alert" }.take(48),
                        classification = MessageClassification.IGNORED_UNCLASSIFIED,
                        matchedCardLabel = null,
                        paymentAppName = null,
                        amount = null,
                        reason = "Android hid sensitive content (e.g., Password/OTP filter). Tap Import Bill on Home to paste it."
                    )
                )
                return@launch
            }

            val result = AutoPaymentProcessor.processIncomingNotification(
                packageName = pkg,
                title = extracted.title,
                bodyText = extracted.body,
                repository = app.repository,
                preferencesRepository = app.preferencesRepository
            )

            val settings = app.preferencesRepository.settingsFlow.first()
            when (result) {
                is NotificationProcessResult.PaymentAutoRecorded -> {
                    if (!result.wasEnrichedExisting) {
                        if (settings.notificationsEnabled) {
                            NotificationHelper.showAutoRecordedPaymentNotification(
                                context = applicationContext,
                                card = result.card,
                                updatedBill = result.updatedBill,
                                paymentApp = result.paymentApp,
                                amount = result.amount,
                                status = result.status,
                                wasSettledFromPending = result.wasSettledFromPending
                            )
                        }
                        if (settings.soundEffectsEnabled) {
                            val effect = when {
                                result.status == TransactionStatus.FAILED -> PaymentSoundEffect.PAYMENT_FAILED
                                result.status == TransactionStatus.PENDING -> PaymentSoundEffect.PARTIAL_PAYMENT
                                result.updatedBill.paymentStatus == BillStatus.PAID -> PaymentSoundEffect.FULL_PAYMENT
                                else -> PaymentSoundEffect.PARTIAL_PAYMENT
                            }
                            PaymentSoundPlayer.play(applicationContext, effect)
                        }
                    }
                }
                is NotificationProcessResult.StatementDraftSaved -> {
                    if (settings.notificationsEnabled) {
                        NotificationHelper.showDetectedStatementNotification(
                            context = applicationContext,
                            card = result.card,
                            amount = result.amount
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val REDACTED_PHRASE_1 = "sensitive notification content hidden"
        private const val REDACTED_PHRASE_2 = "contents hidden"

        /**
         * Extracts the complete message text from standard, BigText, InboxStyle, and
         * MessagingStyle (Google Messages / AOSP SMS / WhatsApp) notifications.
         */
        fun extractNotificationText(notification: Notification): ExtractedNotificationText {
            val extras = notification.extras
            val ticker = notification.tickerText?.toString().orEmpty().trim()
            if (extras == null) {
                val redacted = isRedactedPlaceholder(ticker)
                return ExtractedNotificationText(title = "", body = ticker, isRedactedSensitive = redacted)
            }
            return extractFromExtras(extras, ticker)
        }

        fun extractFromExtras(extras: Bundle, tickerText: String = ""): ExtractedNotificationText {
            val baseTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
            val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty().trim()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()

            // 1. MessagingStyle (used by Google Messages & AOSP Messaging for SMS notifications)
            var latestMsgSender = ""
            var latestMsgText = ""
            val rawMessages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            }
            if (!rawMessages.isNullOrEmpty()) {
                val lastBundle = rawMessages.lastOrNull() as? Bundle
                if (lastBundle != null) {
                    latestMsgText = lastBundle.getCharSequence("text")?.toString().orEmpty().trim()
                    latestMsgSender = lastBundle.getCharSequence("sender")?.toString().orEmpty().trim()
                }
            }

            // 2. InboxStyle lines (used by Gmail and grouped SMS alerts)
            val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { line -> line.isNotBlank() } }
                .orEmpty()
            val latestInboxLine = textLines.lastOrNull().orEmpty()

            val resolvedTitle = listOf(baseTitle, conversationTitle, latestMsgSender, subText)
                .firstOrNull { it.isNotBlank() }
                .orEmpty()

            // Choose the richest non-redacted body candidate
            val candidates = listOf(latestMsgText, bigText, text, latestInboxLine, tickerText)
                .filter { it.isNotBlank() }

            val nonRedacted = candidates.filterNot { isRedactedPlaceholder(it) }
            val bestBody = nonRedacted.maxByOrNull { it.length }.orEmpty()
            val isRedacted = nonRedacted.isEmpty() && candidates.any { isRedactedPlaceholder(it) }

            return ExtractedNotificationText(
                title = resolvedTitle,
                body = bestBody,
                isRedactedSensitive = isRedacted
            )
        }

        private fun isRedactedPlaceholder(value: String): Boolean {
            val lower = value.lowercase(Locale.US)
            return lower.contains(REDACTED_PHRASE_1) || lower == REDACTED_PHRASE_2
        }

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, BankNotificationListenerService::class.java).flattenToString()
            return flat.split(":").any { it.equals(component, ignoreCase = true) }
        }

        fun requestRebindIfEnabled(context: Context) {
            if (!isEnabled(context)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    requestRebind(ComponentName(context, BankNotificationListenerService::class.java))
                } catch (_: Exception) {
                    // Ignore if system refuses rebind while service is already bound
                }
            }
        }
    }
}
