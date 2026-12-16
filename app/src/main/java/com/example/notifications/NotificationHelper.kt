package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.ReminderMilestone
import com.example.domain.util.Formatters

object NotificationHelper {
    const val CHANNEL_ID = "cardpay_due_reminders"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showBillDueNotification(
        context: Context,
        billId: Long,
        bankName: String,
        remainingAmount: Double,
        dueDateMillis: Long,
        milestone: ReminderMilestone
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val amountStr = Formatters.formatInr(remainingAmount)
        val dueDateStr = Formatters.formatFullDate(dueDateMillis)

        val title = when (milestone) {
            ReminderMilestone.OVERDUE -> "Overdue: $bankName Credit Card Bill"
            ReminderMilestone.DUE_TODAY -> "Due Today: $bankName Credit Card"
            ReminderMilestone.ONE_DAY_BEFORE -> "Due Tomorrow: $bankName Credit Card"
            ReminderMilestone.THREE_DAYS_BEFORE -> "3 Days Left: $bankName Credit Card"
            ReminderMilestone.FIVE_DAYS_BEFORE -> "Upcoming Bill: $bankName Credit Card"
        }

        val body = if (milestone == ReminderMilestone.OVERDUE) {
            "Your $bankName credit card has $amountStr overdue since $dueDateStr. Pay now!"
        } else {
            "Your $bankName credit card has $amountStr pending. Due date: $dueDateStr. Pay now!"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_bill_id", billId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            billId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                (billId * 10 + milestone.ordinal).toInt(),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showCardDueWindowNotification(
        context: Context,
        card: com.example.data.local.entity.CreditCardEntity,
        billingMonth: String
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val scheduleLabel = Formatters.formatCardDueSchedule(
            dueDayOfMonth = card.dueDayOfMonth,
            dueDayRangeStart = card.dueDayRangeStart,
            dueDayRangeEnd = card.dueDayRangeEnd
        )
        val monthLabel = Formatters.formatBillingMonth(billingMonth)
        val title = "Bill / Due Window Active: ${card.bankName} •••• ${card.lastFourDigits}"
        val body = "${card.cardName} ($scheduleLabel) is in its bill & due window for $monthLabel. Check your SMS/email or tap to import/update."

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_card_id", card.cardId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (10_000L + card.cardId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                (50_000L + card.cardId).toInt(),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showBillGenerationWindowNotification(
        context: Context,
        card: com.example.data.local.entity.CreditCardEntity,
        billingMonth: String
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val billGenLabel = Formatters.formatCardBillGenSchedule(
            billGenDayOfMonth = card.billGenDayOfMonth,
            billGenDayRangeStart = card.billGenDayRangeStart,
            billGenDayRangeEnd = card.billGenDayRangeEnd
        )
        val monthLabel = Formatters.formatBillingMonth(billingMonth)
        val title = "Bill Generation Window: ${card.bankName} •••• ${card.lastFourDigits}"
        val body = "${card.cardName} ($billGenLabel) is active for $monthLabel. Auto-detecting bill generation alerts or tap to import/update."

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_card_id", card.cardId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (20_000L + card.cardId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                (60_000L + card.cardId).toInt(),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showAutoRecordedPaymentNotification(
        context: Context,
        card: com.example.data.local.entity.CreditCardEntity,
        updatedBill: com.example.data.local.entity.CreditCardBillEntity,
        paymentApp: com.example.domain.model.PaymentApp,
        amount: Double,
        status: com.example.domain.model.TransactionStatus,
        wasSettledFromPending: Boolean = false
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val amountStr = Formatters.formatInr(amount)
        val remainingStr = Formatters.formatInr(updatedBill.remainingAmount)
        val title = when {
            status == com.example.domain.model.TransactionStatus.FAILED ->
                "Failed Payment Detected • ${card.bankName} •••• ${card.lastFourDigits}"
            status == com.example.domain.model.TransactionStatus.PENDING ->
                "Payment Processing via ${paymentApp.displayName}"
            wasSettledFromPending ->
                "Payment Confirmed by ${card.bankName}"
            else ->
                "Payment Auto-Updated via ${paymentApp.displayName}"
        }
        val body = when {
            status == com.example.domain.model.TransactionStatus.FAILED ->
                "$amountStr payment attempt via ${paymentApp.displayName} failed. Bill remains pending ($remainingStr left)."
            status == com.example.domain.model.TransactionStatus.PENDING ->
                "$amountStr paid via ${paymentApp.displayName} for ${card.bankName} ${card.cardName} (•••• ${card.lastFourDigits}). Marked Processing — will auto-confirm when bank SMS arrives."
            wasSettledFromPending ->
                "$amountStr paid via ${paymentApp.displayName} is now confirmed by ${card.bankName} (•••• ${card.lastFourDigits}). Remaining bill: $remainingStr (${updatedBill.paymentStatus.label})."
            else ->
                "$amountStr recorded for ${card.bankName} ${card.cardName} (•••• ${card.lastFourDigits}) via ${paymentApp.displayName}. Remaining bill: $remainingStr (${updatedBill.paymentStatus.label})."
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_card_id", card.cardId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (30_000L + updatedBill.billId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                (70_000L + updatedBill.billId).toInt(),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showDetectedStatementNotification(
        context: Context,
        card: com.example.data.local.entity.CreditCardEntity,
        amount: Double
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val amountStr = Formatters.formatInr(amount)
        val title = "Bill Statement Detected • ${card.bankName} •••• ${card.lastFourDigits}"
        val body = "Total Due $amountStr detected for ${card.bankName} ${card.cardName}. Open CardPay Home to update this bill in 1 tap."

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_card_id", card.cardId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            (40_000L + card.cardId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                (80_000L + card.cardId).toInt(),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
