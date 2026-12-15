package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.CardPayDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CardPayRepository
import com.example.domain.logic.BillingCalculator
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class BillReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPreferencesRepository(applicationContext)
        val settings = prefs.settingsFlow.first()
        if (!settings.notificationsEnabled) {
            return Result.success()
        }

        val db = CardPayDatabase.getInstance(applicationContext)
        val repo = CardPayRepository(db, applicationContext)
        val now = System.currentTimeMillis()
        repo.refreshAllBillStatuses(now)

        val sentKeys = prefs.getSentReminders()
        val bills = repo.getAllBillsWithDetailsOnce()
        for (item in bills) {
            val milestone = BillingCalculator.evaluateReminderMilestone(
                status = item.bill.paymentStatus,
                dueDateMillis = item.bill.dueDate,
                nowMillis = now
            ) ?: continue

            val key = "${item.bill.billId}_${item.bill.billingMonth}_${milestone.tag}"
            if (key !in sentKeys && item.bill.remainingAmount > 0.0) {
                val posted = NotificationHelper.showBillDueNotification(
                    context = applicationContext,
                    billId = item.bill.billId,
                    bankName = item.card.bankName,
                    remainingAmount = item.bill.remainingAmount,
                    dueDateMillis = item.bill.dueDate,
                    milestone = milestone
                )
                if (posted) {
                    prefs.markReminderSent(key)
                }
            }
        }

        val currentMonth = com.example.domain.util.Formatters.toYearMonth(now)
        val cards = repo.getAllCardsOnce()
        for (card in cards) {
            val hasCurrentBill = bills.any {
                it.bill.cardId == card.cardId && it.bill.billingMonth == currentMonth
            }

            // 1. Check Bill Generation Date / Date Range Window
            val hasBillGenSchedule = card.billGenDayOfMonth != null ||
                (card.billGenDayRangeStart != null && card.billGenDayRangeEnd != null)
            if (hasBillGenSchedule && !hasCurrentBill) {
                val inBillGenWindow = BillingCalculator.isWithinBillGenWindow(
                    card = card,
                    nowMillis = now,
                    leadDays = 0
                )
                if (inBillGenWindow) {
                    val genKey = "card_bill_gen_${card.cardId}_$currentMonth"
                    if (genKey !in sentKeys) {
                        val posted = NotificationHelper.showBillGenerationWindowNotification(
                            context = applicationContext,
                            card = card,
                            billingMonth = currentMonth
                        )
                        if (posted) {
                            prefs.markReminderSent(genKey)
                        }
                    }
                }
            }

            // 2. Check Optional Due Date Window
            val hasDueSchedule = card.dueDayOfMonth != null ||
                (card.dueDayRangeStart != null && card.dueDayRangeEnd != null)
            if (hasDueSchedule && !hasCurrentBill) {
                val inWindow = BillingCalculator.isWithinCardDueWindow(
                    card = card,
                    nowMillis = now,
                    leadDays = 2
                )
                if (inWindow) {
                    val windowKey = "card_due_window_${card.cardId}_$currentMonth"
                    if (windowKey !in sentKeys) {
                        val posted = NotificationHelper.showCardDueWindowNotification(
                            context = applicationContext,
                            card = card,
                            billingMonth = currentMonth
                        )
                        if (posted) {
                            prefs.markReminderSent(windowKey)
                        }
                    }
                }
            }
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "cardpay_bill_reminders_periodic"

        fun scheduleReminders(context: Context) {
            val periodicRequest = PeriodicWorkRequestBuilder<BillReminderWorker>(
                12, TimeUnit.HOURS
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }

        fun runImmediateCheck(context: Context) {
            val request = OneTimeWorkRequestBuilder<BillReminderWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
