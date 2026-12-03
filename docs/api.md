# Premier League data sources

Notes for plbox. Everything here is public and needs no key. Personal use only.

## Premier League SDP API

Base: `https://sdp-prem-prod.premier-league-prod.pulselive.com/api`. Send
`Origin: https://www.premierleague.com`. Competition `8`, season `2026` (2026/27). Ids are Opta ids, the
same ones the PL image CDN uses.

### League

| Path | What it gives |
|---|---|
| `v1/competitions/8/seasons/2026/teams?_limit=30` | The 20 clubs: id, name, shortName, abbr |
| `v5/competitions/8/seasons/2026/standings` | `matchweek`; `tables[0].entries[]` with `overall`, `home`, `away` (played, won, drawn, lost, goalsFor, goalsAgainst, points, position) and `overall.startingPosition` |
| `v2/matches?competition=8&season=2026&matchweek=N&_limit=20` | One matchweek: matchId, kickoff (`Europe/London` local time), period (`PreMatch`, `FirstHalf`, `HalfTime`, `SecondHalf`, `FullTime`…), clock, scores, halfTimeScore, redCards, ground, attendance, resultType |
| `v1/competitions/8/seasons/2026/matchweeks/N/matches` | Same, older shape |
| `v3/competitions/8/seasons/2026/players/stats/leaderboard?_sort=goals:desc&_limit=N` | Player leaderboard. Sort keys seen: `goals`, `goal_assists`, `clean_sheets`, `yellow_cards`, `total_red_cards`. Each row: `playerMetadata` (id, name, position, currentTeam, country) and the full `stats` map |
| `v1/competitions/8/seasons/2026/awards` | Player and manager of the month (`player_awards`, `manager_awards`, `date` like `2026-9`) |
| `v1/competitions/8/seasons/2026/teamform` | Every club at once: `form[]` (recent matches, newest first) and `next` fixture. Ideal for the table's form column |
| `v5/competitions/8/seasons/2026/matchweeks/N/standings` | The table as it stood after matchweek N |
| `v2/competitions/8/teams/stats/leaderboard?season=2026&_sort=goals:desc` | Club leaderboard with `teamMetadata` and the full stats map |
| `https://resources.premierleague.com/premierleague25/config/current-gameweek.json` | `{"matchweek": 13}`: the matchweek the PL site treats as current |

### Clubs

| Path | What it gives |
|---|---|
| `v2/competitions/8/seasons/2026/teams/{teamId}/squad` | Players: id, name (first, last, display), shirtNum, position, country (isoCode, demonym), dates (birth, joinedClub), height, weight, preferredFoot, loan |
| `v1/competitions/8/seasons/2026/teams/{teamId}/form` | Recent matches (newest first) with scores |
| `v1/competitions/8/seasons/2026/teams/{teamId}/nextfixture` | The club's next match |
| `v2/competitions/8/teams/{teamA}/headtohead/{teamB}` | All-time PL record: wins, draws, goals, clean sheets, home wins |
| `v2/competitions/8/seasons/2026/teams/{teamId}/stats` | Season totals incl. `expectedGoals`, `possessionPercentage`, `passingAccuracy`, `cleanSheets`, `goalsConceded`, `totalShots`… |

### One match

| Path | What it gives |
|---|---|
| `v2/matches/{matchId}` | Header: teams with abbr, score, halfTimeScore, redCards; period, clock, ground, attendance, matchWeek |
| `v1/matches/{id}/events` | Per side: `goals[]` (playerId, assistId, time, period, goalType), `cards[]`, `subs[]` |
| `v3/matches/{id}/lineups` | `home_team` / `away_team`: `players[]` (id, names, shirtNum, position, isCaptain), formation, subs |
| `v3/matches/{id}/stats` | Per side: a big stats map incl. `expectedGoals`, `possessionPercentage`, `totalScoringAtt`, `ontargetScoringAtt`, `wonCorners`, `totalPass`, `accuratePass`, `fkFoulLost`, `saves`, `totalOffside`, cards |
| `v1/matches/{id}/momentum` | Opta feed: `liveData.predictions[]` (minute-by-minute momentum: Home/Away/Combined), `goal[]`, `card[]`, `substitute[]`, `lineUp[]` with `formationUsed` and `formationPlace`, `matchDetails.period[]` (start, end, injury time), `matchDetailsExtra` (attendance, officials) |
| `v1/matches/{id}/officials` | Referee and assistants |
| `v1/matches/{id}/timeline` | Ordered events with exact seconds: `FIRST_HALF_START`, `GOAL`, `YELLOW_CARD`, `PLAYER_SUBSTITUTE_ON/OFF`, … with teamId and playerId |
| `v2/matches/{id}/preview` | Before a match: `previousMeetings[]`, all-time `headToHead`, and `seasonPerformance` for both sides (position, points, xG, clean sheets) |
| `v2/matches/{id}/commentary?lang=en&_limit=N` | English text commentary (paginated with `_next`). Without `lang` every language is interleaved |

### Players

| Path | What it gives |
|---|---|
| `v2/players/{playerId}` | Profile list (newest first): name, position, `extendedPosition.realPosition`, shirtNum, country, birth date, height, weight, preferredFoot, current team |
| `v2/competitions/8/seasons/2026/players/{playerId}/stats` | Season stats map (goals, goalAssists, appearances, expectedGoals, expectedAssists, cleanSheets, savesMade, minutes as `timePlayed`…) |
| `v1/players/{playerId}/basic` | Name, position, country, current team |
| `v1/players/{playerId}/career` | Career by club and competition (Opta feed) |
| `v1/competitions/8/seasons/2026/players/{playerId}/matches/all` | The player's matches this season |

Not available: `v1/players/{id}/stats`, a matchweek list, broadcasters.

The PL website's own bundle (`/resources/v*/scripts/bundle-es.min.js`) lists every path it calls; grep it for
`` `/v[0-9]/ `` to find more.

## Content API (news and video)

`https://footballapi.pulselive.com/content/premierleague/{type}/EN/?pageSize=N` with type `text` (articles),
`video`, `photo`. Optional `tagNames=News`, `references=SDP_FOOTBALL_TEAM:{teamId}` or
`SDP_FOOTBALL_MATCH:{matchId}`. Items carry `title`, `date`, `summary`/`description`, `leadMedia` (a photo
with `onDemandUrl`/`imageUrl` and `variants`), `tags`, `references`, `hotlinkUrl`. Images on `resources.premierleague.pulselive.com` need a
size: append `?width=640` (or `height`).

## Images

| What | URL |
|---|---|
| Player photo, 110×140 cut-out | `https://resources.premierleague.com/premierleague25/photos/players/110x140/{playerId}.png` |
| Player photo, 40×40 | `https://resources.premierleague.com/premierleague25/photos/players/40x40/{playerId}.png` |
| Club badge, SVG | `https://resources.premierleague.com/premierleague25/badges/{teamId}.svg` |
| Club badge, 100px PNG | `https://resources.premierleague.com/premierleague/badges/100/t{teamId}.png` |
| Country flag, SVG | `https://resources.premierleague.com/premierleague25/flags/{iso, lower case}.svg` (fallback `globe.svg`) |
| Other folders | `premierleague25/badges-alt`, `/broadcasters`, `/competitions`, `/partners` |

## ESPN

`site.api.espn.com/apis/site/v2/sports/soccer/eng.1/` `scoreboard?dates=YYYYMMDD`, `summary?event=ID`,
`standings`. Used by the first version of the app; ESPN ids differ from PL ids and ESPN headshots are
mostly missing.
