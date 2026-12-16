package com.example.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.CardPayApplication
import com.example.domain.audio.PaymentSoundEffect
import com.example.domain.audio.PaymentSoundPlayer
import com.example.domain.logic.AutoPaymentProcessor
import com.example.domain.logic.NotificationProcessResult
import com.example.domain.model.BillStatus
import com.example.domain.model.TransactionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BankNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return // Ignore CardPay's own notifications

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = bigText.ifBlank { text }
        if (title.isBlank() && body.length < 10) return

        val app = application as? CardPayApplication ?: return
        serviceScope.launch {
            val result = AutoPaymentProcessor.processIncomingNotification(
                packageName = pkg,
                title = title,
                bodyText = body,
                repository = app.repository,
                preferencesRepository = app.preferencesRepository
            )

            if (result is NotificationProcessResult.PaymentAutoRecorded && !result.wasEnrichedExisting) {
                val settings = app.preferencesRepository.settingsFlow.first()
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
