package com.nikhil914.cashback.app.ai

import com.nikhil914.cashback.app.prefs.UiPrefs
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.repo.AiRead
import com.nikhil914.cashback.data.repo.CategoryBrain
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.Portfolio
import com.nikhil914.cashback.data.repo.PortfolioSnapshot
import com.nikhil914.cashback.engine.Advice
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.CashbackEngine
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Purchase
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.smart.AiPrompts
import com.nikhil914.cashback.parser.smart.CategoryGuess
import com.nikhil914.cashback.parser.smart.SmsRead
import kotlinx.coroutines.sync.Mutex
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

data class Answer(
    val text: String,
    val merchant: String?,
    val category: Category,
    val amount: BigDecimal,
    val ranked: List<Advice>,
    /** True when the on-device model helped read the question. */
    val usedModel: Boolean,
)

/**
 * The app's model work, done only while the app is on screen and in small batches:
 * files merchants nothing else could place, reads bank SMS the templates missed, and answers questions.
 */
@Singleton
class SmartAssist @Inject constructor(
    private val db: AppDatabase,
    private val brain: CategoryBrain,
    private val ingest: Ingest,
    private val portfolio: Portfolio,
    private val nano: OnDeviceAi,
    private val cloud: CloudCategorizer,
    private val prefs: UiPrefs,
) {
    private val running = Mutex()
    @Volatile private var lastRun = 0L

    /** Called when the app comes to the foreground; does nothing if it ran in the last 10 minutes. */
    suspend fun onForeground(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if ((!force && now - lastRun < MIN_GAP_MS) || !running.tryLock()) return
        try {
            lastRun = now
            val p = prefs.current()
            if (p.onDeviceAi) {
                when (nano.refreshStatus()) {
                    AiStatus.DOWNLOADABLE -> nano.download()
                    else -> Unit
                }
            }
            categoriseUnknown(p.onDeviceAi, p.cloudAi && p.cloudApiKey.isNotBlank(), p.cloudApiKey)
            if (p.onDeviceAi) readMissedSms()
        } finally {
            running.unlock()
        }
    }

    suspend fun guess(merchant: String): CategoryGuess = brain.guess(merchant)

    private suspend fun categoriseUnknown(useNano: Boolean, useCloud: Boolean, apiKey: String) {
        var unknown = db.misc().uncategorisedMerchants(BATCH * 3)
        if (unknown.isEmpty()) return
        // First let the learner try: it may already be sure now that it has seen more corrections.
        val s = brain.suggester()
        val learned = unknown.associateWith { s.guess(it) }.filterValues { it.confident }.mapValues { it.value.category }
        learned.forEach { (name, cat) -> db.misc().fillCategory(name, cat.name) }
        unknown = unknown - learned.keys

        if (useNano && nano.ready) {
            for (batch in unknown.chunked(BATCH)) {
                val labels = AiPrompts.parseCategories(nano.ask(AiPrompts.categoryPrompt(batch), maxTokens = 12 * batch.size), batch)
                // OTHER from the model means "don't know": keep it so the merchant is not asked about again,
                // unless the cloud is on, which gets a second try.
                val keep = if (useCloud) labels.filterValues { it != Category.OTHER } else labels
                brain.saveAiLabels(keep, "NANO")
                unknown = unknown - keep.keys
                if (!nano.ready) break
            }
        }
        if (useCloud && unknown.isNotEmpty()) {
            brain.saveAiLabels(cloud.categorise(unknown.take(BATCH * 2), apiKey), "CLOUD")
        }
    }

    private suspend fun readMissedSms() {
        if (!nano.ready) return
        val since = System.currentTimeMillis() - 30L * 24 * 3600_000
        for (raw in db.misc().unparsedSince(since, SMS_PER_RUN)) {
            val body = raw.body ?: continue
            val reply = nano.ask(AiPrompts.smsPrompt(raw.sender, body.take(600)), maxTokens = 200) ?: break
            val read = AiPrompts.parseSms(reply)
            val ai = when (read?.kind) {
                SmsRead.Kind.PURCHASE, SmsRead.Kind.REFUND ->
                    AiRead.Spend(read.amount!!, read.currency, read.merchant, read.last4, read.kind == SmsRead.Kind.REFUND)
                SmsRead.Kind.OFFER ->
                    AiRead.Offer(read.merchant, read.offerType!!, read.offerValue, read.bank, read.promoCode, read.minSpend, read.endDate)
                else -> AiRead.Nothing
            }
            // Marked as handled either way, so the same message is never sent to the model twice.
            ingest.storeAiRead(raw, ai)
            if (!nano.ready) break
        }
    }

    /** Answers "which card for noon 250?" The model only reads the question; the engine does the maths. */
    suspend fun answer(question: String, snap: PortfolioSnapshot? = null): Answer? {
        val q = question.trim()
        if (q.isEmpty()) return null
        val plain = AiPrompts.parseQuestion(q)
        val useModel = prefs.current().onDeviceAi && nano.ready && (plain.merchant == null || plain.merchant.split(' ').size > 3)
        val fromModel = if (useModel) AiPrompts.parseQuestionAnswer(nano.ask(AiPrompts.questionPrompt(q), 80)) else null
        val merchant = fromModel?.merchant ?: plain.merchant
        val amount = plain.amount ?: fromModel?.amount ?: DEFAULT_AMOUNT
        val guess = merchant?.let { brain.guess(it) }
        val category = plain.category
            ?: guess?.takeIf { it.confident }?.category
            ?: fromModel?.category
            ?: guess?.alternatives?.firstOrNull()
            ?: Category.OTHER

        val s = snap ?: portfolio.snapshot()
        val held = s.usableHeld
        if (held.isEmpty()) return Answer(NO_CARDS, merchant, category, amount, emptyList(), fromModel != null)
        val ranked = Advisor.rank(Purchase(amount, category, merchant = merchant?.uppercase()), held, s.offers).filter { it.usable }
        val best = ranked.firstOrNull() ?: return Answer(NO_CARDS, merchant, category, amount, emptyList(), fromModel != null)
        val where = merchant?.let { "at $it" } ?: "on ${CashbackEngine.label(category)}"
        val text = buildString {
            append("Use ${best.cardName} for ${Money.formatShort(amount)} $where: earns ${Money.formatShort(best.deltaAed)} (${best.reason}).")
            ranked.getOrNull(1)?.let { append(" Next best: ${it.cardName}, ${Money.formatShort(it.deltaAed)}.") }
            if (merchant != null) append(" Filed as ${CashbackEngine.label(category)}.")
        }
        return Answer(text, merchant, category, amount, ranked, fromModel != null)
    }

    companion object {
        private const val MIN_GAP_MS = 10 * 60_000L
        private const val BATCH = 10
        private const val SMS_PER_RUN = 8
        private val DEFAULT_AMOUNT = Money.of(100.0)
        private const val NO_CARDS = "Add a card with confirmed rules first, then ask again."
    }
}
