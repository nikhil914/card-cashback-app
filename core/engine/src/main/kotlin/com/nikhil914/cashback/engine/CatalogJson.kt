package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Catalog
import com.nikhil914.cashback.engine.model.RuleVersion
import kotlinx.serialization.json.Json

object CatalogJson {
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
        coerceInputValues = true
    }

    fun decode(text: String): Catalog = json.decodeFromString(Catalog.serializer(), text)

    fun encode(catalog: Catalog): String = json.encodeToString(Catalog.serializer(), catalog)

    fun decodeRule(text: String): RuleVersion = json.decodeFromString(RuleVersion.serializer(), text)

    fun encodeRule(rule: RuleVersion): String = json.encodeToString(RuleVersion.serializer(), rule)
}
