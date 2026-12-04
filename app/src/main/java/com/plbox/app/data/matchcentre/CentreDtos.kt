package com.plbox.app.data.matchcentre

import com.plbox.app.data.pl.FlexInt
import com.plbox.app.data.pl.FlexString
import com.plbox.app.data.pl.LeadMediaDto
import com.plbox.app.data.pl.MatchDetailsDto
import com.plbox.app.data.pl.PredictionDto
import com.plbox.app.data.pl.ReferenceDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Wire shapes the Match centre reads beyond the foundation's DTOs (content.md Appendix A). Every field here was
// checked against live payloads on 3 Dec 2026 (2645324 Spurs v Fulham, 2645198 Hull v Man Utd).

// ---- COMMENTARY, with the A.4 team and player ids ---------------------------------------------

@Serializable
data class CommentaryPageDto(val pagination: CommentaryPaginationDto? = null, val data: List<CommentaryEntryDto> = emptyList())

@Serializable
data class CommentaryPaginationDto(@SerialName("_next") val next: String? = null)

@Serializable
data class CommentaryEntryDto(
    val comment: String = "",
    val type: String? = null,
    /** Already formatted: "21'", "45'+2'", " " for period lines. */
    @Serializable(FlexString::class) val time: String? = null,
    /** London local time, "2026-12-03 20:20:34". */
    val timestamp: String? = null,
    val team1: String? = null,
    val team2: String? = null,
    val player1: String? = null,
    val player2: String? = null,
)

// ---- MOMENTUM, the parts beyond predictions ---------------------------------------------------

@Serializable
data class MomentumCentreDto(val liveData: MomentumCentreLiveDto? = null)

@Serializable
data class MomentumCentreLiveDto(
    val matchDetails: MatchDetailsDto? = null,
    val predictions: List<PredictionDto> = emptyList(),
    val goal: List<MomentumGoalDto> = emptyList(),
    val card: List<MomentumCardDto> = emptyList(),
    val substitute: List<MomentumSubDto> = emptyList(),
    val matchDetailsExtra: MomentumExtraDto? = null,
)

@Serializable
data class MomentumGoalDto(
    val opContestantId: String? = null,
    @Serializable(FlexInt::class) val periodId: Int = 0,
    @Serializable(FlexInt::class) val timeMin: Int = 0,
    val timestamp: String? = null,
    /** "G", "PG", "OG". */
    val type: String? = null,
    val opScorerId: String? = null,
    val scorerName: String? = null,
    val opAssistPlayerId: String? = null,
    val assistPlayerName: String? = null,
)

@Serializable
data class MomentumCardDto(
    val opContestantId: String? = null,
    @Serializable(FlexInt::class) val periodId: Int = 0,
    @Serializable(FlexInt::class) val timeMin: Int = 0,
    val timestamp: String? = null,
    /** "YC", "Y2C", "RC". */
    val type: String? = null,
    val opPlayerId: String? = null,
    val playerName: String? = null,
    val cardReason: String? = null,
)

@Serializable
data class MomentumSubDto(
    val opContestantId: String? = null,
    @Serializable(FlexInt::class) val periodId: Int = 0,
    @Serializable(FlexInt::class) val timeMin: Int = 0,
    val timestamp: String? = null,
    val opPlayerOnId: String? = null,
    val playerOnName: String? = null,
    val opPlayerOffId: String? = null,
    val playerOffName: String? = null,
    /** "Injury", "Tactical". */
    val subReason: String? = null,
)

@Serializable
data class MomentumExtraDto(
    @Serializable(FlexInt::class) val attendance: Int? = null,
    val matchOfficial: List<MomentumOfficialDto> = emptyList(),
)

@Serializable
data class MomentumOfficialDto(val type: String? = null, val firstName: String? = null, val lastName: String? = null)

// ---- CONTENT, with tags, body and lastModified (A.3) ------------------------------------------

@Serializable
data class ContentFeedDto(val content: List<ContentEntryDto> = emptyList())

@Serializable
data class ContentEntryDto(
    val id: Long = 0,
    val type: String? = null,
    val title: String = "",
    val description: String? = null,
    val summary: String? = null,
    /** ISO instant. */
    val date: String? = null,
    val titleUrlSegment: String? = null,
    val hotlinkUrl: String? = null,
    val leadMedia: LeadMediaDto? = null,
    val references: List<ReferenceDto> = emptyList(),
    val tags: List<ContentTagDto> = emptyList(),
    val body: String? = null,
    /** Epoch millis; for the match report shell, when its body was filled. */
    val lastModified: Long? = null,
)

@Serializable
data class ContentTagDto(val label: String? = null)

// ---- FPL (A.1) --------------------------------------------------------------------------------

@Serializable
data class FplFixtureDto(
    val id: Int = 0,
    /** = PL matchId. */
    val code: Long = 0,
    val event: Int? = null,
    val finished: Boolean = false,
    @SerialName("finished_provisional") val finishedProvisional: Boolean = false,
    val stats: List<FplStatDto> = emptyList(),
)

@Serializable
data class FplStatDto(val identifier: String = "", val h: List<FplValueDto> = emptyList(), val a: List<FplValueDto> = emptyList())

@Serializable
data class FplValueDto(val value: Int = 0, val element: Int = 0)

@Serializable
data class FplBootstrapDto(val elements: List<FplElementDto> = emptyList(), val events: List<FplEventDto> = emptyList())

@Serializable
data class FplElementDto(
    val id: Int = 0,
    /** = PL player id. */
    val code: Long = 0,
    @SerialName("web_name") val webName: String = "",
    @SerialName("first_name") val firstName: String = "",
    @SerialName("second_name") val secondName: String = "",
    @SerialName("team_code") val teamCode: Int = 0,
    @SerialName("element_type") val elementType: Int = 0,
)

@Serializable
data class FplEventDto(val id: Int = 0, @SerialName("is_current") val isCurrent: Boolean = false, val finished: Boolean = false)
