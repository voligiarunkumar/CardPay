package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.logic.MessageClassification
import com.example.domain.logic.ParsedMessageType
import com.example.domain.model.PaymentApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cardPayDataStore by preferencesDataStore(name = "cardpay_prefs")

data class PendingPayNowSession(
    val billId: Long,
    val bankName: String,
    val cardName: String,
    val remainingAmount: Double,
    val selectedApp: PaymentApp,
    val launchedAtMillis: Long
)

data class DetectedAlertDraft(
    val id: String,
    val sourceLabel: String,
    val messageType: ParsedMessageType,
    val matchedCardId: Long,
    val bankName: String,
    val lastFourDigits: String,
    val amount: Double,
    val minimumDue: Double?,
    val dueDateMillis: Long?,
    val billingMonth: String,
    val paymentApp: PaymentApp?,
    val transactionRef: String?,
    val rawSnippet: String,
    val detectedAtMillis: Long
)

data class NotificationActivityEntry(
    val id: String,
    val timestampMillis: Long,
    val sourceLabel: String,
    val classification: MessageClassification,
    val matchedCardLabel: String?,
    val paymentAppName: String?,
    val amount: Double?,
    val reason: String
)

data class AppSettingsState(
    val darkModeEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val autoRecordPaymentsEnabled: Boolean = true,
    val lastVaultBackupMillis: Long = 0L
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val AUTO_RECORD_PAYMENTS = booleanPreferencesKey("auto_record_payments_enabled")
        val SENT_REMINDERS = stringSetPreferencesKey("sent_reminders")
        val LAST_VAULT_BACKUP = longPreferencesKey("last_vault_backup")
        val DETECTED_ALERTS_JSON = stringPreferencesKey("detected_alerts_json")
        val NOTIFICATION_ACTIVITY_JSON = stringPreferencesKey("notification_activity_json")

        val PENDING_BILL_ID = longPreferencesKey("pending_pay_bill_id")
        val PENDING_BANK_NAME = stringPreferencesKey("pending_pay_bank_name")
        val PENDING_CARD_NAME = stringPreferencesKey("pending_pay_card_name")
        val PENDING_AMOUNT = doublePreferencesKey("pending_pay_amount")
        val PENDING_APP = stringPreferencesKey("pending_pay_app")
        val PENDING_LAUNCHED_AT = longPreferencesKey("pending_pay_launched_at")
    }

    val settingsFlow: Flow<AppSettingsState> = context.cardPayDataStore.data.map { prefs ->
        AppSettingsState(
            darkModeEnabled = prefs[Keys.DARK_MODE] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true,
            autoRecordPaymentsEnabled = prefs[Keys.AUTO_RECORD_PAYMENTS] ?: true,
            lastVaultBackupMillis = prefs[Keys.LAST_VAULT_BACKUP] ?: 0L
        )
    }

    val pendingPayNowSessionFlow: Flow<PendingPayNowSession?> = context.cardPayDataStore.data.map { prefs ->
        val billId = prefs[Keys.PENDING_BILL_ID] ?: return@map null
        val appName = prefs[Keys.PENDING_APP] ?: return@map null
        val app = PaymentApp.entries.firstOrNull { it.name == appName } ?: PaymentApp.OTHER
        PendingPayNowSession(
            billId = billId,
            bankName = prefs[Keys.PENDING_BANK_NAME] ?: "",
            cardName = prefs[Keys.PENDING_CARD_NAME] ?: "",
            remainingAmount = prefs[Keys.PENDING_AMOUNT] ?: 0.0,
            selectedApp = app,
            launchedAtMillis = prefs[Keys.PENDING_LAUNCHED_AT] ?: 0L
        )
    }

    val detectedAlertsFlow: Flow<List<DetectedAlertDraft>> = context.cardPayDataStore.data.map { prefs ->
        parseDetectedAlerts(prefs[Keys.DETECTED_ALERTS_JSON])
    }

    val notificationActivityFlow: Flow<List<NotificationActivityEntry>> = context.cardPayDataStore.data.map { prefs ->
        parseNotificationActivity(prefs[Keys.NOTIFICATION_ACTIVITY_JSON])
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.cardPayDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.cardPayDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.cardPayDataStore.edit { it[Keys.SOUND_EFFECTS_ENABLED] = enabled }
    }

    suspend fun setAutoRecordPaymentsEnabled(enabled: Boolean) {
        context.cardPayDataStore.edit { it[Keys.AUTO_RECORD_PAYMENTS] = enabled }
    }

    suspend fun setLastVaultBackupMillis(timestamp: Long) {
        context.cardPayDataStore.edit { it[Keys.LAST_VAULT_BACKUP] = timestamp }
    }

    suspend fun savePendingPayNowSession(session: PendingPayNowSession) {
        context.cardPayDataStore.edit { prefs ->
            prefs[Keys.PENDING_BILL_ID] = session.billId
            prefs[Keys.PENDING_BANK_NAME] = session.bankName
            prefs[Keys.PENDING_CARD_NAME] = session.cardName
            prefs[Keys.PENDING_AMOUNT] = session.remainingAmount
            prefs[Keys.PENDING_APP] = session.selectedApp.name
            prefs[Keys.PENDING_LAUNCHED_AT] = session.launchedAtMillis
        }
    }

    suspend fun clearPendingPayNowSession() {
        context.cardPayDataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_BILL_ID)
            prefs.remove(Keys.PENDING_BANK_NAME)
            prefs.remove(Keys.PENDING_CARD_NAME)
            prefs.remove(Keys.PENDING_AMOUNT)
            prefs.remove(Keys.PENDING_APP)
            prefs.remove(Keys.PENDING_LAUNCHED_AT)
        }
    }

    suspend fun addDetectedAlertDraft(draft: DetectedAlertDraft) {
        context.cardPayDataStore.edit { prefs ->
            val current = parseDetectedAlerts(prefs[Keys.DETECTED_ALERTS_JSON]).toMutableList()
            val duplicateExists = current.any {
                it.matchedCardId == draft.matchedCardId &&
                    it.messageType == draft.messageType &&
                    kotlin.math.abs(it.amount - draft.amount) < 0.01 &&
                    it.billingMonth == draft.billingMonth
            }
            if (!duplicateExists) {
                current.add(0, draft)
                prefs[Keys.DETECTED_ALERTS_JSON] = serializeDetectedAlerts(current.take(15))
            }
        }
    }

    suspend fun removeDetectedAlertDraft(id: String) {
        context.cardPayDataStore.edit { prefs ->
            val filtered = parseDetectedAlerts(prefs[Keys.DETECTED_ALERTS_JSON])
                .filterNot { it.id == id }
            prefs[Keys.DETECTED_ALERTS_JSON] = serializeDetectedAlerts(filtered)
        }
    }

    suspend fun addNotificationActivityEntry(entry: NotificationActivityEntry) {
        context.cardPayDataStore.edit { prefs ->
            val current = parseNotificationActivity(prefs[Keys.NOTIFICATION_ACTIVITY_JSON]).toMutableList()
            // Avoid flooding the log with identical back-to-back updates within 5 seconds
            val recentDup = current.firstOrNull()?.let { latest ->
                latest.classification == entry.classification &&
                    latest.sourceLabel == entry.sourceLabel &&
                    latest.reason == entry.reason &&
                    kotlin.math.abs(entry.timestampMillis - latest.timestampMillis) < 5_000L
            } == true
            if (!recentDup) {
                current.add(0, entry)
                prefs[Keys.NOTIFICATION_ACTIVITY_JSON] = serializeNotificationActivity(current.take(20))
            }
        }
    }

    suspend fun clearNotificationActivityLog() {
        context.cardPayDataStore.edit { prefs ->
            prefs.remove(Keys.NOTIFICATION_ACTIVITY_JSON)
        }
    }

    suspend fun getSentReminders(): Set<String> {
        return context.cardPayDataStore.data.first()[Keys.SENT_REMINDERS] ?: emptySet()
    }

    suspend fun markReminderSent(key: String) {
        context.cardPayDataStore.edit { prefs ->
            val current = prefs[Keys.SENT_REMINDERS] ?: emptySet()
            prefs[Keys.SENT_REMINDERS] = current + key
        }
    }

    private fun parseDetectedAlerts(json: String?): List<DetectedAlertDraft> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                val type = ParsedMessageType.entries.firstOrNull {
                    it.name == obj.optString("messageType")
                } ?: ParsedMessageType.BILL_STATEMENT
                val app = obj.optString("paymentApp").takeIf { it.isNotBlank() }?.let { name ->
                    PaymentApp.entries.firstOrNull { it.name == name }
                }
                DetectedAlertDraft(
                    id = obj.getString("id"),
                    sourceLabel = obj.optString("sourceLabel", "Notification"),
                    messageType = type,
                    matchedCardId = obj.getLong("matchedCardId"),
                    bankName = obj.optString("bankName", ""),
                    lastFourDigits = obj.optString("lastFourDigits", ""),
                    amount = obj.getDouble("amount"),
                    minimumDue = if (obj.has("minimumDue")) obj.getDouble("minimumDue") else null,
                    dueDateMillis = if (obj.has("dueDateMillis")) obj.getLong("dueDateMillis") else null,
                    billingMonth = obj.optString("billingMonth", ""),
                    paymentApp = app,
                    transactionRef = obj.optString("transactionRef").takeIf { it.isNotBlank() },
                    rawSnippet = obj.optString("rawSnippet", ""),
                    detectedAtMillis = obj.optLong("detectedAtMillis", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeDetectedAlerts(list: List<DetectedAlertDraft>): String {
        val array = JSONArray()
        list.forEach { d ->
            array.put(JSONObject().apply {
                put("id", d.id)
                put("sourceLabel", d.sourceLabel)
                put("messageType", d.messageType.name)
                put("matchedCardId", d.matchedCardId)
                put("bankName", d.bankName)
                put("lastFourDigits", d.lastFourDigits)
                put("amount", d.amount)
                if (d.minimumDue != null) put("minimumDue", d.minimumDue)
                if (d.dueDateMillis != null) put("dueDateMillis", d.dueDateMillis)
                put("billingMonth", d.billingMonth)
                if (d.paymentApp != null) put("paymentApp", d.paymentApp.name)
                if (d.transactionRef != null) put("transactionRef", d.transactionRef)
                put("rawSnippet", d.rawSnippet)
                put("detectedAtMillis", d.detectedAtMillis)
            })
        }
        return array.toString()
    }

    private fun parseNotificationActivity(json: String?): List<NotificationActivityEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                val cls = MessageClassification.entries.firstOrNull {
                    it.name == obj.optString("classification")
                } ?: MessageClassification.IGNORED_UNCLASSIFIED
                NotificationActivityEntry(
                    id = obj.getString("id"),
                    timestampMillis = obj.optLong("timestampMillis", 0L),
                    sourceLabel = obj.optString("sourceLabel", "Notification"),
                    classification = cls,
                    matchedCardLabel = obj.optString("matchedCardLabel").takeIf { it.isNotBlank() },
                    paymentAppName = obj.optString("paymentAppName").takeIf { it.isNotBlank() },
                    amount = if (obj.has("amount")) obj.getDouble("amount") else null,
                    reason = obj.optString("reason", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeNotificationActivity(list: List<NotificationActivityEntry>): String {
        val array = JSONArray()
        list.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.id)
                put("timestampMillis", entry.timestampMillis)
                put("sourceLabel", entry.sourceLabel)
                put("classification", entry.classification.name)
                if (!entry.matchedCardLabel.isNullOrBlank()) put("matchedCardLabel", entry.matchedCardLabel)
                if (!entry.paymentAppName.isNullOrBlank()) put("paymentAppName", entry.paymentAppName)
                if (entry.amount != null) put("amount", entry.amount)
                put("reason", entry.reason)
            })
        }
        return array.toString()
    }
}
