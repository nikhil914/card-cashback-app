package com.nikhil914.cashback.data.repo

import android.content.Context
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.db.RuleOverrideEntity
import com.nikhil914.cashback.engine.CatalogJson
import com.nikhil914.cashback.engine.model.CardStatus
import com.nikhil914.cashback.engine.model.Catalog
import com.nikhil914.cashback.engine.model.CatalogCard
import com.nikhil914.cashback.engine.model.RuleVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CatalogUpdate {
    data class Updated(val version: Int, val changedCards: List<String>) : CatalogUpdate
    data object NotNewer : CatalogUpdate
    data class Failed(val reason: String) : CatalogUpdate
}

@Singleton
class CatalogRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
) {
    private val mutex = Mutex()
    private val _catalog = MutableStateFlow(Catalog(0, "", cards = emptyList()))
    val catalog: StateFlow<Catalog> = _catalog.asStateFlow()

    /** Catalog before user rule overrides, for comparing with downloads. */
    private var base: Catalog = Catalog(0, "", cards = emptyList())
    private val localFile get() = File(context.filesDir, "catalog.json")

    suspend fun load(): Catalog = mutex.withLock {
        withContext(Dispatchers.IO) {
            val bundled = runCatching {
                context.assets.open("catalog.json").bufferedReader().use { CatalogJson.decode(it.readText()) }
            }.getOrNull()
            val local = runCatching { if (localFile.exists()) CatalogJson.decode(localFile.readText()) else null }.getOrNull()
            base = listOfNotNull(bundled, local).maxWithOrNull(compareBy<Catalog> { it.version }.thenBy { it.generatedAt })
                ?: Catalog(0, "", cards = emptyList())
            applyOverrides()
        }
    }

    private suspend fun applyOverrides(): Catalog {
        val overrides = db.misc().ruleOverrides().associateBy { it.catalogCardId }
        val merged = base.copy(
            cards = base.cards.map { card ->
                val o = overrides[card.id] ?: return@map card
                val rule = runCatching { CatalogJson.decodeRule(o.ruleJson) }.getOrNull() ?: return@map card
                card.copy(status = o.status, ruleVersions = listOf(rule))
            },
        )
        _catalog.value = merged
        return merged
    }

    fun card(id: String?): CatalogCard? = id?.let { i -> catalog.value.cards.firstOrNull { it.id == i } }

    fun baseCard(id: String): CatalogCard? = base.cards.firstOrNull { it.id == id }

    /** Saves the user's checked rules and marks the card as user-verified. */
    suspend fun confirmRules(cardId: String, rule: RuleVersion) {
        db.misc().upsertRuleOverride(
            RuleOverrideEntity(cardId, CatalogJson.encodeRule(rule), CardStatus.USER_VERIFIED, System.currentTimeMillis()),
        )
        mutex.withLock { applyOverrides() }
    }

    suspend fun resetRules(cardId: String) {
        db.misc().deleteRuleOverride(cardId)
        mutex.withLock { applyOverrides() }
    }

    /** Imports a catalog file chosen by the user; kept if it parses. */
    suspend fun import(text: String): CatalogUpdate = withContext(Dispatchers.IO) {
        val parsed = runCatching { CatalogJson.decode(text) }.getOrElse { return@withContext CatalogUpdate.Failed("not a catalog file") }
        val changed = changedCards(parsed)
        localFile.writeText(text)
        load()
        CatalogUpdate.Updated(parsed.version, changed)
    }

    /** Downloads the catalog from [url]; replaces the current one only if its version is newer. */
    suspend fun download(url: String): CatalogUpdate = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext CatalogUpdate.Failed("no catalog URL set")
        val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()
        val text = runCatching {
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body?.string() ?: error("empty")
            }
        }.getOrElse { return@withContext CatalogUpdate.Failed(it.message ?: "download failed") }
        val parsed = runCatching { CatalogJson.decode(text) }.getOrElse { return@withContext CatalogUpdate.Failed("not a catalog file") }
        if (parsed.version <= base.version) return@withContext CatalogUpdate.NotNewer
        val changed = changedCards(parsed)
        localFile.writeText(text)
        load()
        CatalogUpdate.Updated(parsed.version, changed)
    }

    private fun changedCards(newer: Catalog): List<String> {
        val old = base.cards.associateBy { it.id }
        return newer.cards.filter { c -> old[c.id]?.let { it.ruleVersions != c.ruleVersions || it.status != c.status } ?: false }
            .map { it.id }
    }
}
