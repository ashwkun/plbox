package com.plbox.app.model

/**
 * Club identities keyed by Premier League team id. Colours are hand-tuned so text stays legible on
 * them; a club not listed gets a neutral palette rather than failing.
 */
object Clubs {
    private const val WHITE = 0xFFFFFFFF
    private const val INK = 0xFF111111

    private data class Spec(val abbr: String, val name: String, val short: String, val palette: ClubPalette)

    private val specs: Map<String, Spec> = mapOf(
        "3" to Spec("ARS", "Arsenal", "Arsenal", ClubPalette(0xFFDB0007, WHITE, WHITE)),
        "7" to Spec("AVL", "Aston Villa", "Aston Villa", ClubPalette(0xFF670E36, WHITE, 0xFF95BFE5)),
        "91" to Spec("BOU", "Bournemouth", "Bournemouth", ClubPalette(0xFFDA291C, WHITE, INK, striped = true, field = 0xFFB50E12)),
        "94" to Spec("BRE", "Brentford", "Brentford", ClubPalette(0xFFD20A11, WHITE, WHITE, striped = true)),
        "36" to Spec("BHA", "Brighton and Hove Albion", "Brighton", ClubPalette(0xFF0057B8, WHITE, WHITE, striped = true)),
        "8" to Spec("CHE", "Chelsea", "Chelsea", ClubPalette(0xFF034694, WHITE, WHITE)),
        "9" to Spec("COV", "Coventry City", "Coventry", ClubPalette(0xFF59CBE8, 0xFF0B1E3F, 0xFF0B1E3F, field = 0xFF1B6E94)),
        "31" to Spec("CRY", "Crystal Palace", "Palace", ClubPalette(0xFF1B458F, WHITE, 0xFFC4122E, striped = true)),
        "11" to Spec("EVE", "Everton", "Everton", ClubPalette(0xFF003399, WHITE, WHITE)),
        "54" to Spec("FUL", "Fulham", "Fulham", ClubPalette(WHITE, INK, INK, field = 0xFF151515)),
        "88" to Spec("HUL", "Hull City", "Hull", ClubPalette(0xFFF5A12D, INK, INK, striped = true, field = 0xFFC46F00)),
        "40" to Spec("IPS", "Ipswich Town", "Ipswich", ClubPalette(0xFF0044A9, WHITE, WHITE)),
        "2" to Spec("LEE", "Leeds United", "Leeds", ClubPalette(WHITE, 0xFF1D428A, 0xFFFFCD00, field = 0xFF1D428A)),
        "14" to Spec("LIV", "Liverpool", "Liverpool", ClubPalette(0xFFC8102E, WHITE, 0xFFF6EB61)),
        "43" to Spec("MCI", "Manchester City", "Man City", ClubPalette(0xFF6CABDD, 0xFF0B1E3F, 0xFF1C2C5B, field = 0xFF1C5D99)),
        "1" to Spec("MUN", "Manchester United", "Man Utd", ClubPalette(0xFFDA291C, WHITE, 0xFFFBE122)),
        "4" to Spec("NEW", "Newcastle United", "Newcastle", ClubPalette(0xFF1A1A1A, WHITE, WHITE, striped = true)),
        "17" to Spec("NFO", "Nottingham Forest", "Forest", ClubPalette(0xFFDD0000, WHITE, WHITE)),
        "56" to Spec("SUN", "Sunderland", "Sunderland", ClubPalette(0xFFD5122A, WHITE, WHITE, striped = true)),
        "6" to Spec("TOT", "Tottenham Hotspur", "Spurs", ClubPalette(WHITE, 0xFF132257, 0xFF132257, field = 0xFF132257)),
        // Recent members, so older fixtures and careers still look right.
        "21" to Spec("WHU", "West Ham United", "West Ham", ClubPalette(0xFF7A263A, WHITE, 0xFF1BB1E7)),
        "39" to Spec("WOL", "Wolverhampton Wanderers", "Wolves", ClubPalette(0xFFFDB913, INK, INK, field = 0xFFB07A00)),
        "90" to Spec("BUR", "Burnley", "Burnley", ClubPalette(0xFF6C1D45, WHITE, 0xFF99D6EA)),
        "13" to Spec("LEI", "Leicester City", "Leicester", ClubPalette(0xFF003090, WHITE, 0xFFFDBE11)),
        "20" to Spec("SOU", "Southampton", "Southampton", ClubPalette(0xFFD71920, WHITE, WHITE, striped = true)),
    )

    /** The 2026/27 clubs, alphabetical. */
    val current: List<Club> = listOf("3", "7", "91", "94", "36", "8", "9", "31", "11", "54", "88", "40", "2", "14", "43", "1", "4", "17", "56", "6")
        .map { get(it) }

    fun get(id: String, name: String? = null, shortName: String? = null, abbr: String? = null): Club {
        val spec = specs[id]
        return Club(
            id = id,
            abbr = spec?.abbr ?: abbr ?: name?.take(3)?.uppercase() ?: "?",
            name = spec?.name ?: name ?: shortName ?: "Unknown",
            shortName = spec?.short ?: shortName ?: name ?: "Unknown",
            palette = spec?.palette ?: ClubPalette(0xFF3B2A6B, WHITE, 0xFFD8FF45),
        )
    }

    /** ESPN team ids used by plbox 0.1, for migrating saved preferences. */
    val fromEspn: Map<String, String> = mapOf(
        "359" to "3", "362" to "7", "349" to "91", "337" to "94", "331" to "36", "363" to "8", "388" to "9",
        "384" to "31", "368" to "11", "370" to "54", "306" to "88", "373" to "40", "357" to "2", "364" to "14",
        "382" to "43", "360" to "1", "361" to "4", "393" to "17", "366" to "56", "367" to "6",
    )

    /** Derbies and big rivalries, as unordered id pairs. */
    private val rivalries: Map<Set<String>, String> = mapOf(
        setOf("3", "6") to "North London derby",
        setOf("14", "11") to "Merseyside derby",
        setOf("43", "1") to "Manchester derby",
        setOf("4", "56") to "Tyne–Wear derby",
        setOf("14", "1") to "North-west derby",
        setOf("3", "8") to "London derby",
        setOf("8", "6") to "London derby",
        setOf("8", "54") to "West London derby",
        setOf("31", "36") to "M23 derby",
        setOf("40", "91") to "",
        setOf("2", "1") to "Roses rivalry",
        setOf("7", "9") to "Midlands derby",
        setOf("17", "2") to "",
    ).filterValues { it.isNotEmpty() }

    fun rivalry(a: String, b: String): String? = rivalries[setOf(a, b)]

    fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
