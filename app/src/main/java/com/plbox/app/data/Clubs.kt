package com.plbox.app.data

import com.plbox.app.data.espn.TeamDto
import com.plbox.app.data.model.Club
import com.plbox.app.data.model.ClubPalette

/**
 * Club identities keyed by ESPN team id. Colours are hand-tuned for legible
 * text; clubs not listed (e.g. newly promoted) fall back to ESPN's colours.
 */
object Clubs {
    private const val WHITE = 0xFFFFFFFF
    private const val INK = 0xFF111111

    private data class Spec(val short: String, val palette: ClubPalette)

    private val specs: Map<String, Spec> = mapOf(
        "359" to Spec("Arsenal", ClubPalette(0xFFDB0007, WHITE, WHITE)),
        "362" to Spec("Aston Villa", ClubPalette(0xFF670E36, WHITE, 0xFF95BFE5)),
        "349" to Spec("Bournemouth", ClubPalette(0xFFDA291C, WHITE, INK, striped = true)),
        "337" to Spec("Brentford", ClubPalette(0xFFD20A11, WHITE, WHITE, striped = true)),
        "331" to Spec("Brighton", ClubPalette(0xFF0057B8, WHITE, WHITE, striped = true)),
        "363" to Spec("Chelsea", ClubPalette(0xFF034694, WHITE, WHITE)),
        "388" to Spec("Coventry", ClubPalette(0xFF59CBE8, 0xFF0B1E3F, 0xFF0B1E3F, onField = 0xFF0B1E3F)),
        "384" to Spec("Palace", ClubPalette(0xFF1B458F, WHITE, 0xFFC4122E, striped = true)),
        "368" to Spec("Everton", ClubPalette(0xFF003399, WHITE, WHITE)),
        "370" to Spec("Fulham", ClubPalette(WHITE, INK, INK, field = 0xFF151515)),
        "306" to Spec("Hull City", ClubPalette(0xFFF5A12D, INK, INK, striped = true, onField = INK)),
        "373" to Spec("Ipswich", ClubPalette(0xFF0044A9, WHITE, WHITE)),
        "357" to Spec("Leeds", ClubPalette(WHITE, 0xFF1D428A, 0xFFFFCD00, field = 0xFF1D428A)),
        "364" to Spec("Liverpool", ClubPalette(0xFFC8102E, WHITE, 0xFFF6EB61)),
        "382" to Spec("Man City", ClubPalette(0xFF6CABDD, 0xFF0B1E3F, 0xFF1C2C5B, onField = 0xFF0B1E3F)),
        "360" to Spec("Man Utd", ClubPalette(0xFFDA291C, WHITE, 0xFFFBE122)),
        "361" to Spec("Newcastle", ClubPalette(0xFF1A1A1A, WHITE, WHITE, striped = true)),
        "393" to Spec("Forest", ClubPalette(0xFFDD0000, WHITE, WHITE)),
        "366" to Spec("Sunderland", ClubPalette(0xFFD5122A, WHITE, WHITE, striped = true)),
        "367" to Spec("Spurs", ClubPalette(WHITE, 0xFF132257, 0xFF132257, field = 0xFF132257)),
        // Recently relegated, kept so older fixtures still look right.
        "371" to Spec("West Ham", ClubPalette(0xFF7A263A, WHITE, 0xFF1BB1E7)),
        "380" to Spec("Wolves", ClubPalette(0xFFFDB913, INK, INK, onField = INK)),
        "379" to Spec("Burnley", ClubPalette(0xFF6C1D45, WHITE, 0xFF99D6EA)),
    )

    fun logoUrl(id: String) = "https://a.espncdn.com/i/teamlogos/soccer/500/$id.png"

    fun from(dto: TeamDto): Club {
        val spec = specs[dto.id]
        val palette = spec?.palette ?: fallbackPalette(dto.color, dto.alternateColor)
        val logo = dto.logo?.takeIf { it.isNotBlank() }
            ?: dto.logos.firstOrNull { "default" in it.rel }?.href
            ?: dto.logos.firstOrNull()?.href
            ?: logoUrl(dto.id)
        return Club(
            id = dto.id,
            abbr = dto.abbreviation ?: dto.shortDisplayName?.take(3)?.uppercase() ?: "?",
            name = dto.displayName ?: dto.shortDisplayName ?: dto.name ?: "Unknown",
            shortName = spec?.short ?: dto.shortDisplayName ?: dto.displayName ?: "Unknown",
            logoUrl = logo,
            palette = palette,
        )
    }

    private fun fallbackPalette(color: String?, alt: String?): ClubPalette {
        val primary = parseHex(color) ?: 0xFF5A2BD6
        val ring = parseHex(alt) ?: WHITE
        val light = luminance(primary) > 0.5
        return ClubPalette(
            primary = primary,
            onPrimary = if (light) INK else WHITE,
            ring = ring,
            field = if (light) 0xFF1C1A23 else primary,
        )
    }

    private fun parseHex(hex: String?): Long? {
        val clean = hex?.removePrefix("#") ?: return null
        if (clean.length != 6) return null
        return clean.toLongOrNull(16)?.let { 0xFF000000 or it }
    }

    fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
