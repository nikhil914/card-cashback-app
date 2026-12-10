package com.nikhil914.cashback.app.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nikhil914.cashback.app.ui.ThemeMode
import com.nikhil914.cashback.engine.model.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class UiPrefsState(
    val theme: ThemeMode = ThemeMode.DARK,
    val reduceMotion: Boolean = false,
    val payWith: List<Category> = DEFAULT_PAY_WITH,
    val postPurchaseNote: Boolean = true,
    val tileOffered: Boolean = false,
    /** Best card id per category the last time the user opened that category. */
    val seenBest: Map<Category, Long> = emptyMap(),
) {
    companion object {
        val DEFAULT_PAY_WITH = listOf(
            Category.DINING, Category.GROCERY, Category.FUEL,
            Category.ONLINE, Category.INTERNATIONAL, Category.OTHER,
        )
    }
}

/** Appearance and home-screen choices. Stored next to the app settings, under ui_ keys. */
@Singleton
class UiPrefs @Inject constructor(private val store: DataStore<Preferences>) {
    private object K {
        val theme = stringPreferencesKey("ui_theme")
        val reduceMotion = booleanPreferencesKey("ui_reduce_motion")
        val payWith = stringPreferencesKey("ui_pay_with")
        val postPurchase = booleanPreferencesKey("ui_post_purchase_note")
        val tileOffered = booleanPreferencesKey("ui_tile_offered")
        val seenBest = stringPreferencesKey("ui_seen_best")
    }

    val prefs: Flow<UiPrefsState> = store.data.map { p ->
        UiPrefsState(
            theme = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            reduceMotion = p[K.reduceMotion] ?: false,
            payWith = p[K.payWith]?.let(::decodeCategories)?.takeIf { it.size == 6 } ?: UiPrefsState.DEFAULT_PAY_WITH,
            postPurchaseNote = p[K.postPurchase] ?: true,
            tileOffered = p[K.tileOffered] ?: false,
            seenBest = p[K.seenBest]?.let(::decodeSeen) ?: emptyMap(),
        )
    }

    suspend fun current(): UiPrefsState = prefs.first()

    suspend fun setTheme(v: ThemeMode) = store.edit { it[K.theme] = v.name }
    suspend fun setReduceMotion(v: Boolean) = store.edit { it[K.reduceMotion] = v }
    suspend fun setPayWith(v: List<Category>) = store.edit { it[K.payWith] = v.joinToString(",") { c -> c.name } }
    suspend fun setPostPurchaseNote(v: Boolean) = store.edit { it[K.postPurchase] = v }
    suspend fun setTileOffered() = store.edit { it[K.tileOffered] = true }

    suspend fun markSeen(category: Category, cardId: Long) = store.edit {
        val map = it[K.seenBest]?.let(::decodeSeen).orEmpty() + (category to cardId)
        it[K.seenBest] = map.entries.joinToString(",") { e -> "${e.key.name}=${e.value}" }
    }

    private fun decodeCategories(s: String): List<Category> =
        s.split(',').mapNotNull { runCatching { Category.valueOf(it.trim()) }.getOrNull() }.distinct()

    private fun decodeSeen(s: String): Map<Category, Long> = s.split(',').mapNotNull { part ->
        val (k, v) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
        val c = runCatching { Category.valueOf(k) }.getOrNull() ?: return@mapNotNull null
        v.toLongOrNull()?.let { c to it }
    }.toMap()
}
