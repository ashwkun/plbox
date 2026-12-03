package com.plbox.app.data

import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.SquadDto
import com.plbox.app.data.pl.StoredName
import com.plbox.app.data.pl.StoredSquad
import com.plbox.app.model.Lineup
import com.plbox.app.model.PersonName
import com.plbox.app.model.Player
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Player-name resolution (design.md 0.2.2). EVENTS, TIMELINE and awards give ids; this turns them
 * into a [PlayerRef] (name, shirt number, club), in this order:
 * 1. LINEUPS of the same match (pass them in);
 * 2. SQUAD of the player's club (pass the clubs involved; squads are cached a day);
 * 3. PLAYER_BASIC.
 *
 * Results are cached on disk per id. When all three fail the id stays unresolved and the UI shows
 * the club crest and short name with no player name. "Goal", "Player", "Unknown" or "null" are
 * never names.
 */
class PlayerNames(
    private val api: PlApi,
    private val clock: () -> Instant,
    private val store: DiskStore? = null,
) {
    private val names = ConcurrentHashMap<String, PlayerRef>()
    private val squads = ConcurrentHashMap<String, Pair<Instant, SquadDto>>()
    private val squadLocks = ConcurrentHashMap<String, Mutex>()
    private val failed = ConcurrentHashMap<String, Instant>()
    private val diskLock = Any()

    init {
        store?.read(NAMES_KEY)?.let { text ->
            runCatching { PlApi.json.decodeFromString(MapSerializer(String.serializer(), StoredName.serializer()), text) }
                .getOrNull()?.forEach { (id, n) -> names[id] = n.toRef(id) }
        }
    }

    /** A name already known, without any network. */
    fun peek(id: String?): PlayerRef? = id?.let { names[it] }

    /** Teach the cache players the caller already has (line-ups, squads, leaderboards). */
    fun learn(refs: Iterable<PlayerRef>) {
        var changed = false
        refs.forEach { r ->
            if (!usable(r.name)) return@forEach
            val old = names[r.id]
            val merged = if (old == null) r else r.copy(shirt = r.shirt ?: old.shirt, clubId = r.clubId ?: old.clubId, country = r.country ?: old.country)
            if (old != merged) {
                names[r.id] = merged
                changed = true
            }
        }
        if (changed) persist()
    }

    /**
     * Resolve [ids]: line-ups first, then the squads of [clubIds], then PLAYER_BASIC one by one.
     * Ids that cannot be resolved are absent from the result.
     */
    suspend fun resolve(ids: Collection<String>, lineups: List<Lineup> = emptyList(), clubIds: Collection<String> = emptyList()): Map<String, PlayerRef> {
        learn(lineups.flatMap { l -> (l.starters + l.bench).map { it.ref } })
        val wanted = ids.filter { it.isNotBlank() }.toSet()
        var missing = wanted.filter { !names.containsKey(it) }
        if (missing.isNotEmpty() && clubIds.isNotEmpty()) {
            coroutineScope { clubIds.distinct().map { c -> async { runCatching { squad(c) }.getOrNull() } }.awaitAll() }
            missing = wanted.filter { !names.containsKey(it) }
        }
        if (missing.isNotEmpty()) {
            coroutineScope {
                missing.filter { recentlyFailed(it).not() }.map { id ->
                    async {
                        runCatching { LeagueMappers.playerBasic(api.playerBasic(id), id) }
                            .onSuccess { learn(listOf(it)) }
                            .onFailure { failed[id] = clock() }
                    }
                }.awaitAll()
            }
        }
        return wanted.mapNotNull { id -> names[id]?.let { id to it } }.toMap()
    }

    /** SQUAD(t), cached for a day (and on disk). Also teaches the name cache. */
    suspend fun squad(clubId: String, force: Boolean = false): List<Player> {
        val dto = squadDto(clubId, force)
        val players = dto.players.map { PlMappers.player(it, clubId = clubId) }
        learn(players.map { it.ref })
        return players
    }

    private suspend fun squadDto(clubId: String, force: Boolean): SquadDto {
        fun fresh() = squads[clubId]?.takeIf { !force && Duration.between(it.first, clock()) < SQUAD_TTL }?.second
        fresh()?.let { return it }
        return squadLocks.getOrPut(clubId) { Mutex() }.withLock {
            fresh()?.let { return@withLock it }
            if (squads[clubId] == null) {
                store?.read(squadKey(clubId))?.let { text ->
                    runCatching { PlApi.json.decodeFromString(StoredSquad.serializer(), text) }.getOrNull()?.let {
                        squads[clubId] = Instant.ofEpochMilli(it.fetchedAt) to it.squad
                    }
                }
                fresh()?.let { return@withLock it }
            }
            val dto = try {
                api.squad(clubId)
            } catch (e: Exception) {
                squads[clubId]?.second?.let { return@withLock it }
                throw e
            }
            val now = clock()
            squads[clubId] = now to dto
            store?.write(squadKey(clubId), PlApi.json.encodeToString(StoredSquad.serializer(), StoredSquad(now.toEpochMilli(), dto)))
            dto
        }
    }

    private fun recentlyFailed(id: String) = failed[id]?.let { Duration.between(it, clock()) < Duration.ofMinutes(10) } ?: false

    private fun persist() {
        val s = store ?: return
        synchronized(diskLock) {
            val map = names.mapValues { (_, r) -> StoredName(r.name.first, r.name.last, r.name.display, r.shirt, r.clubId, r.position.name) }
            s.write(NAMES_KEY, PlApi.json.encodeToString(MapSerializer(String.serializer(), StoredName.serializer()), map))
        }
    }

    private fun StoredName.toRef(id: String) = PlayerRef(
        id = id,
        name = PersonName(first, last, display),
        position = runCatching { Position.valueOf(position.orEmpty()) }.getOrDefault(Position.Unknown),
        clubId = clubId,
        shirt = shirt,
    )

    companion object {
        private const val NAMES_KEY = "player-names"
        private val SQUAD_TTL: Duration = Duration.ofDays(1)
        private fun squadKey(clubId: String) = "squad-$clubId"

        private val placeholders = setOf("goal", "player", "unknown", "null", "")

        /** A name the UI may show: never "Goal", "Player", "Unknown" or "null". */
        fun usable(n: PersonName?): Boolean = n != null && n.display.trim().lowercase() !in placeholders
    }
}
