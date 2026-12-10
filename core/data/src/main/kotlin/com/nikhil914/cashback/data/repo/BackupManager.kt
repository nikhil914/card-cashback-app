package com.nikhil914.cashback.data.repo

import androidx.room.withTransaction
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.db.CashbackPostedEntity
import com.nikhil914.cashback.data.db.MerchantOverrideEntity
import com.nikhil914.cashback.data.db.OfferEntity
import com.nikhil914.cashback.data.db.PaymentEntity
import com.nikhil914.cashback.data.db.RuleOverrideEntity
import com.nikhil914.cashback.data.db.StatementEntity
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.data.db.UserCardEntity
import com.nikhil914.cashback.data.db.UserTemplateEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupData(
    val version: Int = 1,
    val cards: List<UserCardEntity>,
    val transactions: List<TransactionEntity>,
    val statements: List<StatementEntity>,
    val payments: List<PaymentEntity>,
    val posted: List<CashbackPostedEntity>,
    val offers: List<OfferEntity>,
    val merchantOverrides: List<MerchantOverrideEntity>,
    val templates: List<UserTemplateEntity>,
    val ruleOverrides: List<RuleOverrideEntity>,
)

/** Backup file: "CBK1", 16-byte salt, 12-byte IV, AES-256-GCM ciphertext of the JSON. Key from PBKDF2-SHA256. */
@Singleton
class BackupManager @Inject constructor(private val db: AppDatabase) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun export(passphrase: CharArray): ByteArray {
        val data = BackupData(
            cards = db.cards().all(),
            transactions = db.transactions().all(),
            statements = db.bills().allStatements(),
            payments = db.bills().allPayments(),
            posted = db.bills().allPosted(),
            offers = db.offers().all(),
            merchantOverrides = db.misc().overrides(),
            templates = db.misc().templates(),
            ruleOverrides = db.misc().ruleOverrides(),
        )
        return encrypt(json.encodeToString(BackupData.serializer(), data).toByteArray(), passphrase)
    }

    suspend fun import(bytes: ByteArray, passphrase: CharArray) {
        val data = json.decodeFromString(BackupData.serializer(), String(decrypt(bytes, passphrase)))
        db.withTransaction {
            db.transactions().clear(); db.cards().clear()
            db.bills().clearStatements(); db.bills().clearPayments(); db.bills().clearPosted()
            db.offers().clear(); db.misc().clearOverrides(); db.misc().clearTemplates(); db.misc().clearRuleOverrides()
            db.cards().insertAll(data.cards)
            db.transactions().insertAll(data.transactions)
            db.bills().insertStatements(data.statements)
            db.bills().insertPayments(data.payments)
            db.bills().insertPosted(data.posted)
            db.offers().insertAll(data.offers)
            db.misc().insertOverrides(data.merchantOverrides)
            db.misc().insertTemplates(data.templates)
            db.misc().insertRuleOverrides(data.ruleOverrides)
        }
    }

    companion object {
        private val MAGIC = "CBK1".toByteArray()
        private const val ITERATIONS = 210_000

        private fun key(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
            val spec = PBEKeySpec(passphrase, salt, ITERATIONS, 256)
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            spec.clearPassword()
            return SecretKeySpec(raw, "AES")
        }

        fun encrypt(plain: ByteArray, passphrase: CharArray): ByteArray {
            val rnd = SecureRandom()
            val salt = ByteArray(16).also(rnd::nextBytes)
            val iv = ByteArray(12).also(rnd::nextBytes)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
            c.updateAAD(MAGIC)
            return MAGIC + salt + iv + c.doFinal(plain)
        }

        fun decrypt(blob: ByteArray, passphrase: CharArray): ByteArray {
            require(blob.size > 32 && blob.copyOfRange(0, 4).contentEquals(MAGIC)) { "not a backup file" }
            val salt = blob.copyOfRange(4, 20)
            val iv = blob.copyOfRange(20, 32)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
            c.updateAAD(MAGIC)
            return c.doFinal(blob, 32, blob.size - 32)
        }
    }
}
