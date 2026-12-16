package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentTransactionEntity
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSnapshot(
    val exportedAtMillis: Long,
    val cards: List<CreditCardEntity>,
    val bills: List<CreditCardBillEntity>,
    val transactions: List<PaymentTransactionEntity>
)

class EncryptedBackupManager(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "cardpay_local_vault_key"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val LOCAL_VAULT_FILE = "cardpay_encrypted_vault.cpbak"
    }

    private fun getOrCreateKeystoreSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun hasLocalEncryptedVault(): Boolean = File(context.filesDir, LOCAL_VAULT_FILE).exists()

    fun saveToLocalKeystoreVault(snapshot: BackupSnapshot): Result<Long> {
        return try {
            val jsonBytes = serializeSnapshot(snapshot).toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(jsonBytes)

            val envelope = JSONObject().apply {
                put("mode", "keystore_aes_gcm")
                put("version", 1)
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("payload", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }
            File(context.filesDir, LOCAL_VAULT_FILE).writeText(envelope.toString(), Charsets.UTF_8)
            Result.success(snapshot.exportedAtMillis)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun restoreFromLocalKeystoreVault(): Result<BackupSnapshot> {
        return try {
            val file = File(context.filesDir, LOCAL_VAULT_FILE)
            if (!file.exists()) {
                return Result.failure(IllegalStateException("No local encrypted vault backup found."))
            }
            val envelope = JSONObject(file.readText(Charsets.UTF_8))
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val payload = Base64.decode(envelope.getString("payload"), Base64.NO_WRAP)

            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = String(cipher.doFinal(payload), Charsets.UTF_8)
            Result.success(deserializeSnapshot(plain))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun encryptWithPassphrase(snapshot: BackupSnapshot, passphrase: String): Result<String> {
        if (passphrase.length < 4) {
            return Result.failure(IllegalArgumentException("Passphrase must be at least 4 characters."))
        }
        return try {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val key = deriveKeyFromPassphrase(passphrase, salt)

            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val encrypted = cipher.doFinal(serializeSnapshot(snapshot).toByteArray(Charsets.UTF_8))

            val envelope = JSONObject().apply {
                put("mode", "passphrase_pbkdf2_aes_gcm")
                put("version", 1)
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("payload", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }
            Result.success(envelope.toString())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decryptWithPassphrase(encryptedJson: String, passphrase: String): Result<BackupSnapshot> {
        return try {
            val envelope = JSONObject(encryptedJson)
            val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val payload = Base64.decode(envelope.getString("payload"), Base64.NO_WRAP)

            val key = deriveKeyFromPassphrase(passphrase, salt)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = String(cipher.doFinal(payload), Charsets.UTF_8)
            Result.success(deserializeSnapshot(plain))
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid passphrase or corrupted backup file.", e))
        }
    }

    private fun deriveKeyFromPassphrase(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65536, 256)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    fun serializeSnapshot(snapshot: BackupSnapshot): String {
        val root = JSONObject()
        root.put("exportedAtMillis", snapshot.exportedAtMillis)

        val cardsArray = JSONArray()
        snapshot.cards.forEach { c ->
            cardsArray.put(JSONObject().apply {
                put("cardId", c.cardId)
                put("bankName", c.bankName)
                put("cardName", c.cardName)
                put("lastFourDigits", c.lastFourDigits)
                if (c.creditLimit != null) put("creditLimit", c.creditLimit)
                put("cardColorIndex", c.cardColorIndex)
                if (c.billGenDayOfMonth != null) put("billGenDayOfMonth", c.billGenDayOfMonth)
                if (c.billGenDayRangeStart != null) put("billGenDayRangeStart", c.billGenDayRangeStart)
                if (c.billGenDayRangeEnd != null) put("billGenDayRangeEnd", c.billGenDayRangeEnd)
                if (c.dueDayOfMonth != null) put("dueDayOfMonth", c.dueDayOfMonth)
                if (c.dueDayRangeStart != null) put("dueDayRangeStart", c.dueDayRangeStart)
                if (c.dueDayRangeEnd != null) put("dueDayRangeEnd", c.dueDayRangeEnd)
                if (!c.benefitProfileJson.isNullOrBlank()) put("benefitProfileJson", c.benefitProfileJson)
                put("createdAt", c.createdAt)
            })
        }
        root.put("cards", cardsArray)

        val billsArray = JSONArray()
        snapshot.bills.forEach { b ->
            billsArray.put(JSONObject().apply {
                put("billId", b.billId)
                put("cardId", b.cardId)
                put("billingMonth", b.billingMonth)
                put("totalAmount", b.totalAmount)
                put("minimumDue", b.minimumDue)
                put("statementDate", b.statementDate)
                put("dueDate", b.dueDate)
                put("paidAmount", b.paidAmount)
                put("remainingAmount", b.remainingAmount)
                put("paymentStatus", b.paymentStatus.name)
            })
        }
        root.put("bills", billsArray)

        val txArray = JSONArray()
        snapshot.transactions.forEach { t ->
            txArray.put(JSONObject().apply {
                put("transactionId", t.transactionId)
                put("billId", t.billId)
                put("paymentAmount", t.paymentAmount)
                put("paymentApp", t.paymentApp.name)
                put("transactionReference", t.transactionReference)
                put("paymentDate", t.paymentDate)
                put("paymentStatus", t.paymentStatus.name)
                if (t.screenshotPath != null) put("screenshotPath", t.screenshotPath)
                put("notes", t.notes)
                put("createdAt", t.createdAt)
            })
        }
        root.put("transactions", txArray)

        return root.toString()
    }

    fun deserializeSnapshot(json: String): BackupSnapshot {
        val root = JSONObject(json)
        val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())

        val cards = mutableListOf<CreditCardEntity>()
        val cardsArray = root.getJSONArray("cards")
        for (i in 0 until cardsArray.length()) {
            val obj = cardsArray.getJSONObject(i)
            cards.add(
                CreditCardEntity(
                    cardId = obj.getLong("cardId"),
                    bankName = obj.getString("bankName"),
                    cardName = obj.getString("cardName"),
                    lastFourDigits = obj.getString("lastFourDigits"),
                    creditLimit = if (obj.has("creditLimit") && !obj.isNull("creditLimit")) obj.getDouble("creditLimit") else null,
                    cardColorIndex = obj.optInt("cardColorIndex", 0),
                    billGenDayOfMonth = if (obj.has("billGenDayOfMonth") && !obj.isNull("billGenDayOfMonth")) obj.getInt("billGenDayOfMonth") else null,
                    billGenDayRangeStart = if (obj.has("billGenDayRangeStart") && !obj.isNull("billGenDayRangeStart")) obj.getInt("billGenDayRangeStart") else null,
                    billGenDayRangeEnd = if (obj.has("billGenDayRangeEnd") && !obj.isNull("billGenDayRangeEnd")) obj.getInt("billGenDayRangeEnd") else null,
                    dueDayOfMonth = if (obj.has("dueDayOfMonth") && !obj.isNull("dueDayOfMonth")) obj.getInt("dueDayOfMonth") else null,
                    dueDayRangeStart = if (obj.has("dueDayRangeStart") && !obj.isNull("dueDayRangeStart")) obj.getInt("dueDayRangeStart") else null,
                    dueDayRangeEnd = if (obj.has("dueDayRangeEnd") && !obj.isNull("dueDayRangeEnd")) obj.getInt("dueDayRangeEnd") else null,
                    benefitProfileJson = if (obj.has("benefitProfileJson") && !obj.isNull("benefitProfileJson")) obj.getString("benefitProfileJson") else null,
                    createdAt = obj.optLong("createdAt", exportedAt)
                )
            )
        }

        val bills = mutableListOf<CreditCardBillEntity>()
        val billsArray = root.getJSONArray("bills")
        for (i in 0 until billsArray.length()) {
            val obj = billsArray.getJSONObject(i)
            val status = BillStatus.entries.firstOrNull { it.name == obj.optString("paymentStatus") }
                ?: BillStatus.UNPAID
            bills.add(
                CreditCardBillEntity(
                    billId = obj.getLong("billId"),
                    cardId = obj.getLong("cardId"),
                    billingMonth = obj.getString("billingMonth"),
                    totalAmount = obj.getDouble("totalAmount"),
                    minimumDue = obj.optDouble("minimumDue", 0.0),
                    statementDate = obj.optLong("statementDate", exportedAt),
                    dueDate = obj.optLong("dueDate", exportedAt),
                    paidAmount = obj.optDouble("paidAmount", 0.0),
                    remainingAmount = obj.optDouble("remainingAmount", 0.0),
                    paymentStatus = status
                )
            )
        }

        val transactions = mutableListOf<PaymentTransactionEntity>()
        val txArray = root.getJSONArray("transactions")
        for (i in 0 until txArray.length()) {
            val obj = txArray.getJSONObject(i)
            val app = PaymentApp.entries.firstOrNull { it.name == obj.optString("paymentApp") }
                ?: PaymentApp.OTHER
            val txStatus = TransactionStatus.entries.firstOrNull { it.name == obj.optString("paymentStatus") }
                ?: TransactionStatus.SUCCESSFUL
            transactions.add(
                PaymentTransactionEntity(
                    transactionId = obj.getLong("transactionId"),
                    billId = obj.getLong("billId"),
                    paymentAmount = obj.getDouble("paymentAmount"),
                    paymentApp = app,
                    transactionReference = obj.optString("transactionReference", ""),
                    paymentDate = obj.optLong("paymentDate", exportedAt),
                    paymentStatus = txStatus,
                    screenshotPath = if (obj.has("screenshotPath")) obj.getString("screenshotPath") else null,
                    notes = obj.optString("notes", ""),
                    createdAt = obj.optLong("createdAt", exportedAt)
                )
            )
        }

        return BackupSnapshot(
            exportedAtMillis = exportedAt,
            cards = cards,
            bills = bills,
            transactions = transactions
        )
    }
}
