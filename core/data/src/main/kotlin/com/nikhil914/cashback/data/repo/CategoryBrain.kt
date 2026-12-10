package com.nikhil914.cashback.data.repo

import com.nikhil914.cashback.data.db.AiLabelEntity
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.Merchants
import com.nikhil914.cashback.parser.smart.CategoryGuess
import com.nikhil914.cashback.parser.smart.CategorySuggester
import com.nikhil914.cashback.parser.smart.LabelledMerchant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the category suggester built from the user's corrections, model labels and past spend.
 * Built once on first use and rebuilt only after a correction or new model labels, so it costs nothing per SMS.
 */
@Singleton
class CategoryBrain @Inject constructor(private val db: AppDatabase) {
    @Volatile private var cached: CategorySuggester? = null
    private val lock = Mutex()

    suspend fun suggester(): CategorySuggester = cached ?: lock.withLock { cached ?: build().also { cached = it } }

    fun invalidate() {
        cached = null
    }

    suspend fun guess(merchant: String): CategoryGuess = suggester().guess(merchant)

    /** For typing in a text field: uses the built suggester when ready, else the keyword table alone. */
    fun guessNow(merchant: String): CategoryGuess = (cached ?: fallback).guess(merchant)

    private val fallback by lazy { CategorySuggester(emptyMap()) }

    /** Category to file a new spend under: the guess when sure, otherwise OTHER for the user or a model to fill in. */
    suspend fun categoryFor(normalisedName: String): Category = guess(normalisedName).let { if (it.confident) it.category else Category.OTHER }

    /** Stores model labels and files existing uncategorised spends at those merchants. */
    suspend fun saveAiLabels(labels: Map<String, Category>, source: String) {
        if (labels.isEmpty()) return
        val now = System.currentTimeMillis()
        db.misc().upsertAiLabels(labels.map { AiLabelEntity(it.key, it.value.name, source, now) })
        labels.filterValues { it != Category.OTHER }.forEach { (name, cat) -> db.misc().fillCategory(name, cat.name) }
        invalidate()
    }

    private suspend fun build(): CategorySuggester {
        val user = db.misc().overrides().mapNotNull { o -> cat(o.category)?.let { o.normalisedName to it } }.toMap()
        val ai = db.misc().aiLabels().mapNotNull { a -> cat(a.category)?.let { a.normalisedName to it } }
            .filter { it.second != Category.OTHER }.toMap()
        val history = db.misc().merchantCategoryCounts().mapNotNull { r ->
            cat(r.category)?.let { LabelledMerchant(r.name, it, r.n.coerceAtMost(3).toDouble()) }
        }
        return CategorySuggester(user, ai, history)
    }

    private fun cat(name: String): Category? = runCatching { Category.valueOf(name) }.getOrNull()

    companion object {
        fun normalise(raw: String): String = Merchants.normalise(raw).name
    }
}
