package com.nikhil914.cashback.parser.smart

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.Merchants

/** Where a category came from, strongest first. */
enum class GuessSource { USER, USER_SIMILAR, AI, RULE, LEARNED, NONE }

data class CategoryGuess(
    val category: Category,
    val confidence: Double,
    val source: GuessSource,
    /** Up to three likely categories, best first, for one-tap correction chips. */
    val alternatives: List<Category>,
) {
    /** Sure enough to file the spend without asking. */
    val confident: Boolean get() = category != Category.OTHER && confidence >= CONFIDENT
    companion object { const val CONFIDENT = 0.6 }
}

/**
 * Picks a category for a merchant name in this order: the user's own correction, a correction for
 * the same merchant under another spelling, an model label, the keyword table, then the learner.
 */
class CategorySuggester(
    userLabels: Map<String, Category>,
    aiLabels: Map<String, Category> = emptyMap(),
    history: List<LabelledMerchant> = emptyList(),
) {
    private val user = userLabels.mapKeys { it.key.uppercase() }
    private val userByKey = userLabels.entries.groupBy({ MerchantKey.of(it.key) }, { it.value })
        .filterKeys { it.isNotBlank() }
        .mapValues { (_, cats) -> cats.groupingBy { it }.eachCount().maxBy { it.value }.key }
    private val ai = aiLabels.mapKeys { it.key.uppercase() }
    private val aiByKey = aiLabels.entries.associate { MerchantKey.of(it.key) to it.value }.filterKeys { it.isNotBlank() }

    val learner: CategoryLearner = CategoryLearner.train(
        SeedMerchants.all +
            history +
            userLabels.map { LabelledMerchant(it.key, it.value, USER_WEIGHT) } +
            aiLabels.map { LabelledMerchant(it.key, it.value, AI_WEIGHT) },
    )

    fun guess(rawOrNormalised: String): CategoryGuess {
        val name = Merchants.normalise(rawOrNormalised).name
        val ranked = learner.rank(name)
        val alts = ranked.take(3).map { it.category }

        user[name]?.let { return CategoryGuess(it, 1.0, GuessSource.USER, withFirst(it, alts)) }
        val key = MerchantKey.of(name)
        userByKey[key]?.let { return CategoryGuess(it, 0.95, GuessSource.USER_SIMILAR, withFirst(it, alts)) }
        (ai[name] ?: aiByKey[key])?.let { return CategoryGuess(it, 0.85, GuessSource.AI, withFirst(it, alts)) }

        val rule = Merchants.categoryFor(name)
        if (rule != Category.OTHER) return CategoryGuess(rule, 0.8, GuessSource.RULE, withFirst(rule, alts))

        val top = ranked.firstOrNull() ?: return CategoryGuess(Category.OTHER, 0.0, GuessSource.NONE, emptyList())
        // A merchant made only of words the learner has never seen gets a near-flat score: don't trust it.
        val known = CategoryLearner.features(name).count { it.startsWith("w:") && learnerKnows(it) }
        val conf = if (known == 0) top.probability * 0.5 else top.probability
        return if (conf >= CategoryGuess.CONFIDENT) {
            CategoryGuess(top.category, conf, GuessSource.LEARNED, alts)
        } else {
            CategoryGuess(Category.OTHER, conf, GuessSource.NONE, alts)
        }
    }

    private fun learnerKnows(feature: String): Boolean = learner.knows(feature)

    private fun withFirst(c: Category, alts: List<Category>) = (listOf(c) + alts).distinct().take(3)

    companion object {
        const val USER_WEIGHT = 6.0
        const val AI_WEIGHT = 2.0
    }
}
