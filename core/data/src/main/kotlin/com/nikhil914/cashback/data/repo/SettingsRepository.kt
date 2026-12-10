package com.nikhil914.cashback.data.repo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class Settings(
    val onboarded: Boolean = false,
    val appLock: Boolean = true,
    val catalogUrl: String = "",
    val senderAllowlist: Set<String> = DEFAULT_SENDERS,
    val packageAllowlist: Set<String> = DEFAULT_PACKAGES,
    val creditTargetPct: Int = 30,
    val lastScanAt: Long = 0,
    val lastCatalogCheck: Long = 0,
    val alertMinSpend: Boolean = true,
    val alertCapReached: Boolean = true,
    val alertBills: Boolean = true,
    val alertStatementDate: Boolean = true,
    val alertOffers: Boolean = true,
    val alertRulesChanged: Boolean = true,
    val alertAnnualFee: Boolean = true,
) {
    companion object {
        val DEFAULT_SENDERS = setOf("FAB", "ADCB", "ADCBAlert", "EmiratesNBD", "ENBD", "RAKBANK", "AlHilal", "AHB")
        val DEFAULT_PACKAGES = setOf("ae.alhilalbank.mobile", "com.alhilalbank.mobilebanking")
    }
}

@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val appLock = booleanPreferencesKey("app_lock")
        val catalogUrl = stringPreferencesKey("catalog_url")
        val senders = stringSetPreferencesKey("senders")
        val packages = stringSetPreferencesKey("packages")
        val target = intPreferencesKey("credit_target")
        val lastScan = longPreferencesKey("last_scan")
        val lastCatalog = longPreferencesKey("last_catalog")
        val aMin = booleanPreferencesKey("alert_min")
        val aCap = booleanPreferencesKey("alert_cap")
        val aBills = booleanPreferencesKey("alert_bills")
        val aStmt = booleanPreferencesKey("alert_stmt")
        val aOffers = booleanPreferencesKey("alert_offers")
        val aRules = booleanPreferencesKey("alert_rules")
        val aFee = booleanPreferencesKey("alert_fee")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            onboarded = p[K.onboarded] ?: false,
            appLock = p[K.appLock] ?: true,
            catalogUrl = p[K.catalogUrl] ?: "",
            senderAllowlist = p[K.senders] ?: Settings.DEFAULT_SENDERS,
            packageAllowlist = p[K.packages] ?: Settings.DEFAULT_PACKAGES,
            creditTargetPct = p[K.target] ?: 30,
            lastScanAt = p[K.lastScan] ?: 0,
            lastCatalogCheck = p[K.lastCatalog] ?: 0,
            alertMinSpend = p[K.aMin] ?: true,
            alertCapReached = p[K.aCap] ?: true,
            alertBills = p[K.aBills] ?: true,
            alertStatementDate = p[K.aStmt] ?: true,
            alertOffers = p[K.aOffers] ?: true,
            alertRulesChanged = p[K.aRules] ?: true,
            alertAnnualFee = p[K.aFee] ?: true,
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setOnboarded(v: Boolean) = store.edit { it[K.onboarded] = v }
    suspend fun setAppLock(v: Boolean) = store.edit { it[K.appLock] = v }
    suspend fun setCatalogUrl(v: String) = store.edit { it[K.catalogUrl] = v.trim() }
    suspend fun setSenders(v: Set<String>) = store.edit { it[K.senders] = v }
    suspend fun setPackages(v: Set<String>) = store.edit { it[K.packages] = v }
    suspend fun setCreditTarget(v: Int) = store.edit { it[K.target] = v.coerceIn(1, 100) }
    suspend fun setLastScan(v: Long) = store.edit { it[K.lastScan] = v }
    suspend fun setLastCatalogCheck(v: Long) = store.edit { it[K.lastCatalog] = v }

    suspend fun setAlert(name: String, on: Boolean) = store.edit {
        val key = when (name) {
            "min" -> K.aMin
            "cap" -> K.aCap
            "bills" -> K.aBills
            "statement" -> K.aStmt
            "offers" -> K.aOffers
            "rules" -> K.aRules
            else -> K.aFee
        }
        it[key] = on
    }
}
