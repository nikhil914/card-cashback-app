package com.nikhil914.cashback.parser.smart

import com.nikhil914.cashback.engine.model.Category
import kotlin.math.exp
import kotlin.math.ln

data class LabelledMerchant(val name: String, val category: Category, val weight: Double = 1.0)

data class Scored(val category: Category, val probability: Double)

/**
 * Naive Bayes over merchant words and letter trigrams. It learns from the seed list, the user's
 * corrections and past transactions, so "BESTO GROCERY" teaches it that "BESTO" leans Grocery and
 * "AL MADINA HYPERMARKET" lands near other hypermarkets. Training a few thousand rows takes milliseconds.
 */
class CategoryLearner private constructor(
    private val logPrior: Map<Category, Double>,
    private val featureCounts: Map<Category, Map<String, Double>>,
    private val totals: Map<Category, Double>,
    private val vocabulary: Int,
) {
    val categories: Set<Category> get() = logPrior.keys

    fun knows(feature: String): Boolean = featureCounts.values.any { feature in it }

    fun rank(name: String): List<Scored> {
        if (logPrior.isEmpty()) return emptyList()
        val feats = features(name)
        if (feats.isEmpty()) return emptyList()
        val scores = logPrior.mapValues { (cat, prior) ->
            val counts = featureCounts[cat].orEmpty()
            val denom = ln(totals.getValue(cat) + ALPHA * vocabulary)
            prior + feats.sumOf { f -> ln((counts[f] ?: 0.0) + ALPHA) - denom }
        }
        val max = scores.values.max()
        val exps = scores.mapValues { exp(it.value - max) }
        val sum = exps.values.sum()
        return exps.map { Scored(it.key, it.value / sum) }.sortedByDescending { it.probability }
    }

    companion object {
        private const val ALPHA = 0.3

        fun train(examples: List<LabelledMerchant>): CategoryLearner {
            val counts = HashMap<Category, HashMap<String, Double>>()
            val docs = HashMap<Category, Double>()
            val vocab = HashSet<String>()
            for (e in examples) {
                if (e.category == Category.OTHER) continue
                val feats = features(e.name)
                if (feats.isEmpty()) continue
                docs.merge(e.category, e.weight, Double::plus)
                val m = counts.getOrPut(e.category) { HashMap() }
                for (f in feats) {
                    m.merge(f, e.weight, Double::plus)
                    vocab += f
                }
            }
            val n = docs.values.sum()
            // Flattened priors: a big category should not swallow every unknown merchant.
            val prior = docs.mapValues { ln((it.value + 1.0) / (n + docs.size)) * 0.5 }
            val totals = counts.mapValues { it.value.values.sum() }
            return CategoryLearner(prior, counts, totals, vocab.size.coerceAtLeast(1))
        }

        internal fun features(name: String): List<String> {
            val words = MerchantKey.words(name)
            if (words.isEmpty()) return emptyList()
            val out = ArrayList<String>()
            words.forEachIndexed { i, w ->
                out += "w:$w"
                if (i == 0) out += "first:$w"
                val padded = "^$w$"
                for (j in 0..padded.length - 3) out += "g:" + padded.substring(j, j + 3)
            }
            for (i in 0 until words.size - 1) out += "b:${words[i]}_${words[i + 1]}"
            return out
        }
    }
}
