package com.nikhil914.cashback.parser

import com.nikhil914.cashback.engine.Fx
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region

object Merchants {
    private val aggregatorPrefix = Regex("""^(?:[A-Z0-9 .]*\*)+\s*""")
    private val localSuffixes = listOf("ABU DHABI", "DUBAI", "SHARJAH", "AJMAN", "AL AIN", "RAS AL KHAIMAH", "FUJAIRAH", "UMM AL QUWAIN", "ARE", "UAE", "AE")
    private val trailingCode = Regex("""[\s,\-]+([A-Z]{2,3})$""")

    private val euCodes = setOf(
        "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT", "LV", "LT", "LU",
        "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE",
        "AUT", "BEL", "BGR", "HRV", "CYP", "CZE", "DNK", "EST", "FIN", "FRA", "DEU", "GRC", "HUN", "IRL", "ITA", "LVA",
        "LTU", "LUX", "MLT", "NLD", "POL", "PRT", "ROU", "SVK", "SVN", "ESP", "SWE",
    )
    private val otherCodes = setOf(
        "US", "USA", "GB", "GBR", "UK", "IN", "IND", "PK", "PAK", "SA", "SAU", "QA", "QAT", "OM", "OMN", "BH", "BHR",
        "KW", "KWT", "EG", "EGY", "TR", "TUR", "GE", "GEO", "AM", "ARM", "AZ", "AZE", "TH", "THA", "SG", "SGP", "MY",
        "MYS", "ID", "IDN", "PH", "PHL", "JP", "JPN", "CN", "CHN", "HK", "HKG", "LK", "LKA", "NP", "NPL", "CH", "CHE",
        "NO", "NOR", "IS", "ISL", "AU", "AUS", "CA", "CAN", "SC", "SYC", "MV", "MDV", "JO", "JOR", "LB", "LBN",
        "KE", "KEN", "ZA", "ZAF", "MA", "MAR", "IE", "RU", "RUS", "UA", "UKR", "KZ", "KAZ", "UZ", "UZB",
    )

    data class Normalised(val name: String, val countryCode: String?)

    /** Uppercases, strips aggregator prefixes (GOOGLE*, LTD KEEPZ.ME*) and city or country suffixes. */
    fun normalise(raw: String): Normalised {
        var s = raw.uppercase().replace(Regex("""\s+"""), " ").trim()
        var country: String? = null
        val code = trailingCode.find(s)
        if (code != null) {
            val c = code.groupValues[1]
            if (c in euCodes || c in otherCodes || c == "AE" || c == "ARE") {
                country = c
                s = s.substring(0, code.range.first).trim()
            }
        }
        var changed = true
        while (changed) {
            changed = false
            for (suffix in localSuffixes) {
                if (s.endsWith(" $suffix") || s.endsWith(",$suffix") || s.endsWith("-$suffix")) {
                    s = s.dropLast(suffix.length).trimEnd(' ', ',', '-')
                    changed = true
                }
            }
        }
        val stripped = aggregatorPrefix.replace(s, "").trim()
        val name = if (stripped.length >= 2) stripped else s
        return Normalised(name.trimEnd(' ', ',', '-', '.'), country)
    }

    fun region(currency: String, countryCode: String?): Region {
        val cur = currency.uppercase()
        val code = countryCode?.uppercase()
        return when {
            code != null && code in euCodes -> Region.EU
            cur in Fx.euCurrencies -> Region.EU
            cur != "AED" -> Region.INTERNATIONAL
            code != null && code != "AE" && code != "ARE" -> Region.INTERNATIONAL
            else -> Region.LOCAL
        }
    }

    private val keywords: List<Pair<Regex, Category>> = listOf(
        "NOON FOOD|TALABAT|DELIVEROO|CAREEM ?FOOD|ZOMATO|RESTAU|CAFE|COFFEE|BIRIYANI|BIRYANI|SHAWARMA|PIZZA|BURGER|KFC|MCDONALD|STARBUCKS|TIM HORTONS|BAKERY|GRILL|KITCHEN" to Category.DINING,
        "NOON MINUTES|NOWNOW|INSTASHOP|CARREFOUR|LULU|SPINNEYS|UNION ?COOP|GROCERY|FOODSTUFF|SUPERMARKET|HYPERMARKET|WAITROSE|CHOITHRAMS|KIBSONS|AMAZON FRESH|GRANDIOSE|VIVA|WEST ZONE|NESTO|AL MAYA" to Category.GROCERY,
        "ENOC|ADNOC|EPPCO|EMARAT|PETROL|FUEL" to Category.FUEL,
        "SALIK|\\bRTA\\b|\\bNOL\\b|DARB|CAREEM(?! ?FOOD)|UBER|PARKIN|MAWAQIF|DUBAI TAXI" to Category.SALIK_TRANSPORT,
        "ETISALAT|\\bE&|\\bDU\\b|VIRGIN MOBILE" to Category.TELECOM,
        "DEWA|ADDC|SEWA|FEWA|AADC|EMPOWER|ETIHAD WE" to Category.UTILITIES,
        "NETFLIX|SPOTIFY|\\bOSN\\b|SHAHID|ANGHAMI|YOUTUBE|DISNEY|APPLE\\.COM|OPENAI|CHATGPT|ANTHROPIC|CLAUDE|GEMINI|PERPLEXITY|GOOGLE ?\\*?PLAY|GOOGLE ONE" to Category.STREAMING_AI,
        "EMIRATES AIRLINE|EMIRATES\\.COM|ETIHAD AIR|FLYDUBAI|AIR ?ARABIA|QATAR AIRWAYS|AIRLINE|AIRWAYS" to Category.TRAVEL_AIR,
        "HOTEL|BOOKING\\.COM|AGODA|AIRBNB|MARRIOTT|HILTON|ROTANA|JUMEIRAH" to Category.TRAVEL_HOTEL,
        "\\bVOX\\b|CINEMA|REEL CINEMA|NOVO CINEMA|ROXY|PLAYSTATION|STEAM" to Category.ENTERTAINMENT,
        "SCHOOL|UNIVERSITY|COLLEGE|ACADEMY" to Category.EDUCATION,
        "INSURANCE|TAKAFUL" to Category.INSURANCE,
        "DUBAI POLICE|\\bAMER\\b|TASHEEL|\\bICP\\b|GDRFA|\\bMOI\\b|MUNICIPALITY|\\bDED\\b|\\bTAMM\\b|GOVT|GOVERNMENT" to Category.GOVERNMENT,
        "EJARI|\\bRENT\\b|PROPERTY" to Category.RENT,
        "RED CRESCENT|CHARITY|DONATION" to Category.CHARITY,
        "SHARAF DG|EMAX|JUMBO|VIRGIN MEGA|APPLE STORE|SAMSUNG|ELECTRONICS" to Category.ELECTRONICS,
        "H&M|ZARA|CENTREPOINT|MAX FASHION|SPLASH|SHOE|FASHION|NAMSHI|SHEIN|6TH STREET" to Category.FASHION,
        "NOON|AMAZON|AMZN|ALIEXPRESS|TEMU" to Category.ONLINE,
        "PAYBY|APPLE CASH|BOTIM|WALLET" to Category.EWALLET,
        "TOYOTA|NISSAN|AL FUTTAIM MOTORS|\\bAUTO\\b|GARAGE|TYRE" to Category.AUTO,
    ).map { (rx, cat) -> Regex(rx) to cat }

    /** Category from the bundled keyword table, or OTHER. */
    fun categoryFor(normalisedName: String, overrides: Map<String, Category> = emptyMap()): Category {
        overrides[normalisedName]?.let { return it }
        val upper = normalisedName.uppercase()
        return keywords.firstOrNull { it.first.containsMatchIn(upper) }?.second ?: Category.OTHER
    }
}
