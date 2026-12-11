package com.nikhil914.cashback.parser

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Template(
    val bank: String,
    val type: String,
    val channel: String? = null,
    val pattern: String,
    @SerialName("date_format") val dateFormat: String? = null,
    val sender: String? = null,
)

/** A template with its pattern converted to Java regex syntax. */
class CompiledTemplate(val template: Template, val regex: Regex, private val groupNames: Map<String, String>) {
    /** Value of a template group, by its name as written in templates.json (for example `last4`, `total_due`). */
    fun group(match: MatchResult, name: String): String? {
        val javaName = groupNames[name] ?: return null
        return runCatching { match.groups[javaName]?.value }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    val dateFormatPattern: String? get() = template.dateFormat?.substringBefore(" (")?.trim()?.ifBlank { null }
}

object Templates {
    private val json = Json { ignoreUnknownKeys = true }
    private val namedGroup = Regex("""\(\?P?<([A-Za-z_][A-Za-z0-9_]*)>""")

    fun decode(text: String): List<Template> = json.decodeFromString(text)

    fun encode(list: List<Template>): String = json.encodeToString(list)

    fun bundled(): List<Template> {
        val stream = Templates::class.java.classLoader.getResourceAsStream("templates.json")
            ?: error("templates.json missing")
        return decode(stream.bufferedReader().use { it.readText() })
    }

    /**
     * Converts Python `(?P<name>` groups to Java `(?<name>` and strips characters Java does not allow
     * in group names, keeping a map from the original names. Matching ignores case, since banks change
     * capitalisation between SMS and app alerts.
     */
    fun compile(t: Template): CompiledTemplate {
        val names = LinkedHashMap<String, String>()
        val used = HashSet<String>()
        val converted = namedGroup.replace(t.pattern) { m ->
            val original = m.groupValues[1]
            var javaName = original.filter { it.isLetterOrDigit() }
            if (javaName.isEmpty() || !javaName[0].isLetter()) javaName = "g$javaName"
            var n = javaName
            var k = 2
            while (n in used && names[original] != n) n = javaName + "x" + k++
            used += n
            names[original] = n
            "(?<$n>"
        }
        return CompiledTemplate(t, Regex(converted, setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), names)
    }
}
