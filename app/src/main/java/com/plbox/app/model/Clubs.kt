package com.plbox.app.model

/**
 * Club identities keyed by Premier League team id. Colours are hand-tuned so text stays legible on
 * them; a club not listed gets a neutral palette rather than failing.
 */
object Clubs {
    private const val WHITE = 0xFFFFFFFF
    private const val INK = 0xFF111111
    private const val NAVY = 0xFF0B1E3F

    private data class Spec(val name: String, val short: String, val palette: ClubPalette)

    /**
     * The curated identity table, keyed by TEAMS `abbr` (design.md 0.2.3). Panels fill with `field`
     * and carry `onField`; field equals primary except for the white-kit clubs (Spurs, Leeds,
     * Fulham). `clash` is the hand-tuned away panel for clubs whose darkened field would still sit
     * within ΔE76 25 of a home side (see ui/theme/ClubColors).
     */
    private val specs: Map<String, Spec> = mapOf(
        "ARS" to Spec("Arsenal", "Arsenal", ClubPalette(0xFFDB0007, WHITE, WHITE)),
        "AVL" to Spec("Aston Villa", "Aston Villa", ClubPalette(0xFF670E36, WHITE, 0xFF95BFE5)),
        "BOU" to Spec("Bournemouth", "Bournemouth", ClubPalette(0xFFDA291C, WHITE, INK, striped = true)),
        "BRE" to Spec("Brentford", "Brentford", ClubPalette(0xFFD20A11, WHITE, WHITE, striped = true)),
        "BHA" to Spec("Brighton and Hove Albion", "Brighton", ClubPalette(0xFF0057B8, WHITE, WHITE, striped = true, clash = 0xFF2E2E2E)),
        "CHE" to Spec("Chelsea", "Chelsea", ClubPalette(0xFF034694, WHITE, WHITE, clash = 0xFF1E1E24)),
        "COV" to Spec("Coventry City", "Coventry", ClubPalette(0xFF59CBE8, NAVY, NAVY, onField = NAVY)),
        "CRY" to Spec("Crystal Palace", "Palace", ClubPalette(0xFF1B458F, WHITE, 0xFFC4122E, striped = true, clash = 0xFFB11C2E)),
        "EVE" to Spec("Everton", "Everton", ClubPalette(0xFF003399, WHITE, WHITE, clash = 0xFF3A3A3A)),
        "FUL" to Spec("Fulham", "Fulham", ClubPalette(WHITE, INK, INK, field = 0xFF151515, clash = 0xFF7A0E1E)),
        "HUL" to Spec("Hull City", "Hull City", ClubPalette(0xFFF5A12D, INK, INK, striped = true, onField = INK)),
        "IPS" to Spec("Ipswich Town", "Ipswich", ClubPalette(0xFF0044A9, WHITE, WHITE, clash = 0xFFA3271F)),
        "LEE" to Spec("Leeds United", "Leeds", ClubPalette(WHITE, 0xFF1D428A, 0xFFFFCD00, field = 0xFF1D428A, clash = 0xFF8A6A00)),
        "LIV" to Spec("Liverpool", "Liverpool", ClubPalette(0xFFC8102E, WHITE, 0xFFF6EB61)),
        "MCI" to Spec("Manchester City", "Man City", ClubPalette(0xFF6CABDD, NAVY, 0xFF1C2C5B, onField = NAVY)),
        "MUN" to Spec("Manchester United", "Man Utd", ClubPalette(0xFFDA291C, WHITE, 0xFFFBE122)),
        "NEW" to Spec("Newcastle United", "Newcastle", ClubPalette(0xFF1A1A1A, WHITE, WHITE, striped = true)),
        "NFO" to Spec("Nottingham Forest", "Forest", ClubPalette(0xFFDD0000, WHITE, WHITE)),
        "SUN" to Spec("Sunderland", "Sunderland", ClubPalette(0xFFD5122A, WHITE, WHITE, striped = true)),
        "TOT" to Spec("Tottenham Hotspur", "Spurs", ClubPalette(WHITE, 0xFF132257, 0xFF132257, field = 0xFF132257, clash = 0xFF0E5E4E)),
        // Recent members, so older fixtures and careers still look right.
        "WHU" to Spec("West Ham United", "West Ham", ClubPalette(0xFF7A263A, WHITE, 0xFF1BB1E7)),
        "WOL" to Spec("Wolverhampton Wanderers", "Wolves", ClubPalette(0xFFFDB913, INK, INK, onField = INK)),
        "BUR" to Spec("Burnley", "Burnley", ClubPalette(0xFF6C1D45, WHITE, 0xFF99D6EA)),
        "LEI" to Spec("Leicester City", "Leicester", ClubPalette(0xFF003090, WHITE, 0xFFFDBE11)),
        "SOU" to Spec("Southampton", "Southampton", ClubPalette(0xFFD71920, WHITE, WHITE, striped = true)),
    )

    /** An unknown abbr gets this neutral palette (design.md 0.2.3). */
    val FALLBACK = ClubPalette(0xFF1C1A23, WHITE, 0xFFD8FF45)

    /**
     * PL team id → abbr. Seeded with the ids we know; [learn] adds what TEAMS reports at runtime,
     * so a promoted club with a known abbr picks up its palette without a code change.
     */
    private val abbrById = java.util.concurrent.ConcurrentHashMap(
        mapOf(
            "3" to "ARS", "7" to "AVL", "91" to "BOU", "94" to "BRE", "36" to "BHA", "8" to "CHE", "9" to "COV",
            "31" to "CRY", "11" to "EVE", "54" to "FUL", "88" to "HUL", "40" to "IPS", "2" to "LEE", "14" to "LIV",
            "43" to "MCI", "1" to "MUN", "4" to "NEW", "17" to "NFO", "56" to "SUN", "6" to "TOT",
            "21" to "WHU", "39" to "WOL", "90" to "BUR", "13" to "LEI", "20" to "SOU",
        ),
    )

    /** Record the abbr TEAMS gives for [id] (design.md 0.2.3: verify against TEAMS on first run). */
    fun learn(id: String, abbr: String) {
        if (id.isNotBlank() && abbr.isNotBlank()) abbrById[id] = abbr.uppercase()
    }

    /** True when [abbr] has a curated palette. */
    fun known(abbr: String): Boolean = abbr.uppercase() in specs

    /** The 2026/27 clubs, alphabetical. */
    val current: List<Club> = listOf("3", "7", "91", "94", "36", "8", "9", "31", "11", "54", "88", "40", "2", "14", "43", "1", "4", "17", "56", "6")
        .map { get(it) }

    fun get(id: String, name: String? = null, shortName: String? = null, abbr: String? = null): Club {
        val key = abbrById[id] ?: abbr?.uppercase()
        val spec = key?.let { specs[it] }
        // Never a placeholder word (quality bar 5): an unknown club falls back to its code.
        val code = key ?: name?.filter(Char::isLetter)?.take(3)?.uppercase()?.takeIf { it.isNotEmpty() } ?: "T$id"
        return Club(
            id = id,
            abbr = code,
            name = spec?.name ?: name?.takeIf { it.isNotBlank() } ?: shortName?.takeIf { it.isNotBlank() } ?: code,
            shortName = spec?.short ?: shortName?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: code,
            palette = spec?.palette ?: FALLBACK,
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
