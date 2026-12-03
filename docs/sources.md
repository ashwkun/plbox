# Extra open data sources

Notes for plbox. These sources fill gaps that the official SDP API (`docs/api.md`) leaves open. Every source
here is **optional**: a screen never waits for one, and when one fails its block is simply absent
(`docs/conventions.md`). Personal use only. No keys, no logins, no paid tiers.

Everything below was checked with real `curl --compressed` calls on **3 Dec 2026**, around Spurs v Fulham
(PL 2645324, 20:00–21:52 UTC). The finished reference match is Hull v Man Utd (PL 2645198, 22 Aug). The last
re-check ran at 22:07–22:15 UTC. Sample payloads for mapper tests are in `app/src/test/resources/ext/<source>/`
(each file under 200 KB, trimmed where noted).

**Ground rules.** Plain GET with the default OkHttp User-Agent (`okhttp/4.12.0`) and `Accept: application/json`
works everywhere, except Wikimedia and MET Norway, which want a descriptive UA such as
`plbox/0.1 (personal app)` (no personal contact details). Let OkHttp send `Accept-Encoding: gzip` (its default).
Sites that answered with a bot challenge, a token scheme or a login are listed under Dead ends and were not
pursued.

---

## 0. Ids across sources

PL ids are Opta ids. FPL and every PL-family host (SDP, content API, CDN) use them directly. Third-party
sources need the tables below.

### Clubs

| PL id | Abbr | FPL `teams[].id` | ESPN | 365Scores | LiveScore | TheSportsDB team | TSDB venue |
|---|---|---|---|---|---|---|---|
| 3 | ARS | 1 | 359 | 104 | 2773 | 133604 | 15528 |
| 7 | AVL | 2 | 362 | 109 | 3863 | 133601 | 16122 |
| 91 | BOU | 3 | 349 | 50 | 3928 | 134301 | 16113 |
| 94 | BRE | 4 | 337 | 63 | 2865 | 134355 | 18406 |
| 36 | BHA | 5 | 331 | 38 | 2918 | 133619 | 28853 |
| 8 | CHE | 6 | 363 | 106 | 2881 | 133610 | 16126 |
| 9 | COV | 7 | 388 | 24 | 3039 | 133625 | 21614 |
| 31 | CRY | 8 | 384 | 10 | 2772 | 133632 | 16115 |
| 11 | EVE | 9 | 368 | 107 | 2917 | 133615 | 31237 |
| 54 | FUL | 10 | 370 | 120 | 2872 | 133600 | 16373 |
| 88 | HUL | 11 | 306 | 11 | 2871 | 133617 | 21620 |
| 40 | IPS | 12 | 373 | 9 | 2786 | 133622 | 16258 |
| 2 | LEE | 13 | 357 | 36 | 3143 | 133635 | 15534 |
| 14 | LIV | 14 | 364 | 108 | 3340 | 133602 | 15407 |
| 43 | MCI | 15 | 382 | 110 | 12633 | 133613 | 16119 |
| 1 | MUN | 16 | 360 | 105 | 2810 | 133612 | 18332 |
| 4 | NEW | 17 | 361 | 116 | 2986 | 134777 | 16294 |
| 17 | NFO | 18 | 393 | 29 | 3060 | 133720 | 18249 |
| 56 | SUN | 20 | 366 | 117 | 2949 | 133603 | 16251 |
| 6 | TOT | 19 | 367 | 114 | 3339 | 133616 | 16118 |

- **FPL**: never hardcode FPL team ids. They are reassigned every season. Map through `teams[].code`, which
  equals the PL id for all 20 clubs (checked by name against SDP `teams` at 22:07Z).
- **ESPN**: the same table is in the app as `Clubs.fromEspn` (`model/Clubs.kt`).
- **365Scores**: all 20 checked by name in `standings`. **LiveScore**: all 20 seen in the day lists of 22 Aug and
  3, 5 and 6 Dec. **TheSportsDB**: checked with `lookupteam`. Its own `idESPN` for Aston Villa is wrong (4328), so
  use this table, not `idESPN`. Full table with image URLs: `ext/thesportsdb/pl_to_tsdb_clubs_20261203.json`.

### Matches (third-party sources)

Join on **UTC kick-off + PL home id + PL away id** against SeasonIndex (the app's list of all 380 matches).
Verified examples:

| Source | Spurs v Fulham = PL 2645324 | Hull v Man Utd = PL 2645198 | Chelsea v Liverpool, 5 Dec = PL 2645328 |
|---|---|---|---|
| FPL `fixtures[].code` (direct) | fixture 130 → 2645324 | fixture 4 → 2645198 | – |
| ESPN event | 401878749 | 401879322 | – |
| 365Scores game | 4741972 | 4741713 | 4741968 |
| LiveScore `Eid` | 1793668 | 1793553 | 1793640 |
| TheSportsDB event | 2494123 | 2494001 | – |

### Players

- **FPL**: `elements[].code` = PL player id (Haaland FPL 411 → 223094, Saka 12 → 223340, Muniz 271 → 244042,
  Robinson 254 → 169528, Maddison 515 → 172780). One researcher checked 170 squad players: 0 mismatches.
  All 40 matchday-squad ids in 2645324's LINEUPS exist as FPL codes. FPL element ids change every season.
- **Third parties carry no Opta ids.** Within a match, map **(side, shirt number)** to PL LINEUPS `shirtNum`. For
  players who are not in the matchday squad (365Scores "Missing"), map to the SDP squad `shirtNum`. Verified:
  - ESPN 356379 Bergvall #15 → 570526, ESPN 324164 Charles #19 (FUL) → 463210, ESPN 124091 Bruno Fernandes #8 →
    141746, ESPN 356212 Nobel Mendy #32 → 606930.
  - 365Scores Bergvall #15 → 570526, Charles #19 → 463210, and missing Tel #11 → 511499, Xavi Simons #7 →
    493362.
  - Season-wide (ESPN only): date of birth + surname against the SDP squad. 594 of 609 players matched, e.g.
    Haaland 253989 (ESPN DOB 21/7/2000) → 223094 (SDP birth 2000-07-21).

---

## 1. Injuries, suspensions, doubtful players

### 1a. FPL bootstrap-static (FPL_BOOT): status, chance of playing, return date

- **URL** `https://fantasy.premierleague.com/api/bootstrap-static/`. The trailing slash is required (a 301
  otherwise).
- **Headers**: none needed. 180 KB gzipped, 1.8 MB raw.
- **Fields**: `elements[]`: `code` (PL id), `team_code` (PL club id), `web_name`, `element_type` (1 GKP, 2 DEF, 3
  MID, 4 FWD), `status`, `news`, `news_added` (ISO UTC), `chance_of_playing_this_round`,
  `chance_of_playing_next_round` (0/25/50/75/100 or null), `scout_risks[]` (`suspension_risk` "4 Premier League
  yellow cards…" and `loan_ineligible` with `gameweek`; 31 players carry one), `yellow_cards`, `red_cards`,
  `minutes`, `starts`, `penalties_order`, `direct_freekicks_order`, `corners_and_indirect_freekicks_order`,
  `has_temporary_code`. `events[]`: `id`, `is_current`, `finished`, `data_checked`, `deadline_time`.
- **Status** at 22:07Z: `a` available 478, `u` unavailable or left 106, `i` injured 68, `d` doubtful 20, `s`
  suspended 4, `n` not eligible (loan rule) 1. `u` is mostly transfer text ("Has joined X on loan…"). See
  `content.md` A.1 for the display filter.
- **News format** is regular. All 93 `d/i/n/s` items matched
  `^(.+) - (\d+% chance of playing|Expected back D Mon|Unknown return date)$` or `^Suspended until D Mon$`.
  For example, "Thigh injury - Expected back 20 Dec" (Saka) and "Suspended until 14 Dec" (McBurnie). Dates have
  no year, so take the next occurrence after `news_added`.
- **Freshness**: `cache-control: max-age=300, stale-while-revalidate=3600`. News is published in batches on the
  hour and half-hour (177 of the 180 `news_added` values since October end in :00 or :30).
- **Caveats**: covers only injuries, suspensions and loans. It missed a late tactical omission: Maddison was left
  out tonight and still showed `a`, 100 % at 22:07Z. After the gameweek deadline, new news fills only
  `…next_round` (`…this_round` stays null). `squad_number` is null for everyone, and `teams[]` played, points and
  strength are 0 this season. There are no managers in FPL this season. No rate-limit headers; about 200 calls in
  one evening all returned 200.
- **Samples**: `ext/fpl/bootstrap-static_trimmed.json`.

### 1b. PL editorial "club-by-club injury" playlists (late changes, injury type, club link)

- **URLs**
  1. `https://api.premierleague.com/content/premierleague/playlist/en/4750545?detail=DETAILED` returns the
     master list. Each of the 20 `items[].response` objects is a club playlist titled "Injury News - {Club}" with
     its own `items[]` (PROMO ids) embedded, so this one call gives every promo id.
  2. `https://api.premierleague.com/content/premierleague/promo/en/{promoId}` returns one player.
- **Headers**: none. `cache-control: max-age=30`.
- **Fields** (promo): `title` (player name), `description` (injury type such as "Hamstring" or "ACL", or "-"),
  `date`, `lastModified`, `references[]` (`SDP_FOOTBALL_PLAYER` and/or `SDP_FOOTBALL_TEAM`), `links[0].promoUrl`
  (the club's team-news article).
- **Ids**: `SDP_FOOTBALL_PLAYER` is the PL id. Promo 4782797 "James Maddison" → 172780, 4757866 "Mathys Tel" →
  511499. Some promos carry only the team reference ("Savio" 4740603 → team 6). Match those by name within the
  club's squad.
- **Freshness**: editorial, and faster than FPL for late changes. The Maddison promo was dated 19:52Z, 8 min
  before kick-off.
- **Caveats**: no return date and no percentage. It needs 1 + N requests (one master call plus one per promo).
  When entries are removed is unknown. Spurs listed 6 promos tonight. The same 5 injured players are `i` in FPL.
- **Samples**: `ext/pl-content-injuries/` (master list, Spurs playlist, Maddison, Tel, and a team-ref-only promo).

### 1c. 365Scores missing players (expected-return month, suspension type)

- **URL**: the match endpoint in §2d. The same data exists for any scheduled match days ahead (e.g. Chelsea v
  Liverpool, 5 Dec).
- **Fields**: `game.{home,away}Competitor.lineups.members[]` with `status` 3 = "Missing" plus
  `injury {reason, expectedReturn, categoryId}` or `suspension {name}` (e.g. "Red Card").
  `expectedReturn` is a coarse text like "Mid December 2026" or "Early January 2027", with the year.
- **Ids**: `members[].id` → `game.members[]` (`jerseyNumber`, `athleteId`, `name`) → SDP squad `shirtNum`.
  Tel #11 → 511499, Xavi Simons #7 → 493362.
- **Caveats**: suspensions lag. McBurnie and Delap, both FPL `s`, were not listed for their 5 Dec games. For a
  finished match the list shows the current state, not the state on match day. Undocumented API.
- **Samples**: `ext/365scores/game_4741968_che_liv_pre.json`, `game_4741967_eve_ful_pre_suspension.json`.

---

## 2. Player match performance: ratings, bonus, player of the match

### 2a. FPL fixtures (FPL_FIX): per-match bonus, BPS, goals, assists, cards, saves

- **URL** `https://fantasy.premierleague.com/api/fixtures/` (all 380, 35 KB gzipped) or `…/fixtures/?event={gw}`.
- **Fields**: `id`, `code` (= PL matchId), `event`, `kickoff_time`, `team_h`/`team_a` (FPL team ids; map through
  `teams[].code`), scores, `started`, `minutes`, `finished_provisional`, `finished`, `team_h_difficulty` and
  `team_a_difficulty` (FDR 1–5), and `stats[]` per `identifier` (`goals_scored`, `assists`, `own_goals`,
  `penalties_saved`, `penalties_missed`, `yellow_cards`, `red_cards`, `saves`, `bonus`, `bps`,
  `defensive_contribution`), each with `h[]` and `a[]` lists of `{element, value}`.
- **Ids**: fixture 130 → `code` 2645324, fixture 4 → 2645198. Elements map through FPL_BOOT `code`.
- **Verified tonight** (22:07Z): 2645324 finished 1-1, `finished_provisional` true, `finished` false. Bonus: away
  271 (Muniz) 3, 254 (Robinson) 2, 580 (Charles) 1; home 520 (Bergvall) 1. Tied BPS share the bonus.
- **Freshness**: no-store, but a CDN serves copies 0–50 s old. Goals reached FPL about 1–3.5 min after SDP.
  Provisional bonus shows during play. `finished_provisional` flipped about 5 min after SDP showed FullTime.
  `finished` waits for the gameweek data check (days).
- **Caveats**: no match clock or period field (it can't drive a live clock). FPL bonus is not an official player of
  the match.
- **Samples**: `ext/fpl/fixtures_trimmed.json`, `fixtures_event13_firsthalf_…`, `fixtures_event13_fulltime-provisional_…`.

### 2b. FPL event live (FPL_LIVE): per-player live stats

- **URL** `https://fantasy.premierleague.com/api/event/{gw}/live/` (12 KB gzipped).
- **Fields**: `elements[].id` (FPL) and `stats`: `minutes`, `goals_scored`, `assists`, `clean_sheets`,
  `goals_conceded`, `saves`, `yellow_cards`, `red_cards`, `bonus` (provisional), `bps`, `expected_goals`,
  `expected_assists`, `expected_goals_conceded`, `clearances_blocks_interceptions`, `recoveries`, `tackles`,
  `defensive_contribution`, `starts`, `total_points`. `explain[]` splits the stats per FPL fixture (needed for
  double gameweeks).
- **Ids**: through FPL_BOOT `code`. Live 271 = 244042 (Muniz, the SDP scorer). 254 = 169528 (Robinson, the SDP
  assist).
- **Freshness**: CDN age 0–95 s. Poll at most every 60 s. Minutes appeared at 20:04Z.
- **Caveats**: ICT fields are "0.0" until the data check. BPS can go down during a match. No passes or touches.
- **Samples**: `ext/fpl/event-13-live_TOT-FUL_firsthalf_…json`, `…fulltime-provisional_…json`.

### 2c. FPL element-summary, event-status, dream-team

- `https://fantasy.premierleague.com/api/element-summary/{fplId}/` (2.5 KB). `history[]` has one row per match,
  the one in progress included (minutes, goals, assists, bonus, bps, xG, xA, tackles, recoveries).
  `fixtures[]` holds the remaining matches with `code` (= PL matchId) and `difficulty`. `history_past[]` has
  totals per past season. Map fplId from the PL id through FPL_BOOT. Samples: `ext/fpl/element-summary_411.json`,
  `element-summary_271_muniz_…json`.
- `https://fantasy.premierleague.com/api/event-status/`: `status[] {date, event, points: ''|'l'|'p',
  bonus_added}`. Points went `l` (live) to `p` (provisional) about 7 min after full time. **`bonus_added` stayed
  false** for 1, 2 and 3 Dec (still false at 22:07Z). To know when bonus is final, use `events[].data_checked` or
  `fixtures[].finished` instead.
- `https://fantasy.premierleague.com/api/dream-team/{gw}/`: the FPL team of the week (11 elements plus
  `top_player`).

### 2d. 365Scores match (player ratings, highest-rated player, per-player stats)

The only open source of player ratings found.

- **URLs** (base `https://webws.365scores.com/web`; common params
  `appTypeId=5&langId=1&timezoneName=UTC&userCountryId=166`; 166 = UK):
  - Games list: `/games/?{common}&competitions=7&startDate=DD/MM/YYYY&endDate=DD/MM/YYYY`
  - Match: `/game/?{common}&gameId={id}`
  - Squad: `/squads/?appTypeId=5&langId=1&competitors={id}`. Table: `/standings/?appTypeId=5&langId=1&competitions=7`
  - Headshot: `https://imagecache.365scores.com/image/upload/f_png,w_400,h_400,c_limit,q_auto:eco,d_Athletes:default.png/v{imageVersion}/Athletes/{athleteId}`
    (300×300, not transparent)
- **Headers**: none.
- **Fields**: `game.statusGroup` (2 scheduled, 3 live, 4 ended), `lineups.members[]` (`status` 1 starting, 3
  missing, 4 management; `ranking`; `hasHighestRanking`; `stats[] {name, value}`, 24 for an outfielder:
  Minutes, Goals, Assists, Total Shots, Expected Assists, Key Passes, Passes Completed ("20/21 (95%)"), Touches,
  Successful Dribbles, Tackles Won, Interceptions, Clearances, Ball Recovery, Aerial/Ground Duels Won,
  Possession Lost…; keepers add Goalkeeper Saves), `game.members[]` (`id`, `athleteId`, `name`, `jerseyNumber`,
  `imageVersion`),
  `topPerformers`, `chartEvents.events[]` (see §5), `tvNetworks[]` (see §8), `venue` (capacity, attendance).
- **Ids**: see §0. Ratings tonight at full time: Spurs' best Bergvall 7.5 (#15 → 570526), Fulham's best Charles 7.9
  (#19 → 463210). `hasHighestRanking` marks the best player on each side.
- **Freshness**: `max-age=3` while live and 300 after full time. Ratings start at about 15' and update live.
- **Caveats**: a scheduled game (statusGroup 2) already has `ranking` values on its probable XI, which are not
  match ratings. Read ratings only when statusGroup is 3 or 4. Drop `promotedPredictions`, `hasBets*`,
  `bestOdds`. The API is unofficial and its shape may change. `content.md` Principle 10 currently rules out
  ratings, so using this is a product decision.
- **Samples**: `ext/365scores/game_4741713_hul_mun_ft.json`, `game_4741972_tot_ful_live15min_ratings.json`,
  `game_4741972_tot_ful_ft_20261203T2208Z.json`, `games_*`, `squads_114_tottenham.json`, `standings_comp7.json`.

**Player of the match**: no official source was found (FPL, SDP, the PL content API and the PL web bundle were
checked). The PL site embeds Monterosa fan-vote widgets, which are an iframe experience, not a data API. Usable
proxies: the higher `ranking` of the two `hasHighestRanking` players (365Scores, label it as theirs), or FPL bonus 3
(label "FPL bonus").

---

## 3. Player cut-outs (bigger than 220×280)

### PL CDN `premierleague25` 500×500

- **URL** `https://resources.premierleague.com/premierleague25/photos/players/{size}/{plPlayerId}.png`.
  Folder names are not pixel sizes:

  | Folder | Real pixels |
  |---|---|
  | `40x40` | 80×80 RGBA |
  | `110x140` (current app) | 220×280 RGBA |
  | `500x500` | **500×500 RGBA**, transparent corners, a head-and-torso square |

- **Fallback**: `…/500x500/placeholder.png` (520×520 palette PNG) or `…/110x140/placeholder.png`. Use the
  placeholder when `has_temporary_code` is set in FPL.
- **Headers**: none (S3 + CloudFront, ETag + Last-Modified, no cache-control). A missing file returns **403**
  (S3 XML), not 404.
- **Verified (22:08Z)**: Haaland 223094 and Saka 223340 at 500×500 (Last-Modified 2026-11-06). These folders
  return 403: `220x280`, `600x600`, `1000x1000`. Earlier sweeps also got 403 for 250x250, 300x300, 330x420,
  440x560, 512x512, 750x750, 800x800, 1024x1024, original/full/large, .webp, .jpg and @2x. **500×500 is the
  largest size that exists.**
- **Coverage**: a HEAD sweep of all 609 SDP squad players found 553 with 110x140 and 550 with 500x500. 500x500 is
  never present when 110x140 is missing. Youth players (e.g. Fulham's 605845 Kaiser, 616069 Zepa) have neither.
- **Caveats**: some 500×500 shots show an older kit. Haaland's has a 2023/24-style shirt despite the November
  upload date. The square framing differs from 220×280, so crop from the top.
- **Legacy** `https://resources.premierleague.com/premierleague/photos/players/250x250/p{id}.png` also serves
  500×500, but those are 2024 photos and cover only 320 of 609 players (606930 returns 403). Use it only as a last
  resort.
- TheSportsDB `strCutout` (500×500) and `strRender` (700×700 full body) exist for many players but have no Opta
  ids and lag on kits. They are not better than the PL 500×500.

---

## 4. Managers: names and photos

### SDP managers (names, ids, appointment dates)

- **URLs** (base `https://sdp-prem-prod.premier-league-prod.pulselive.com/api`; `Origin` is optional):
  - `v1/competitions/8/seasons/2026/managers?_limit=100` (31 rows this season)
  - `v1/managers/{managerId}` (`currentTeam`, `career`, `firstPremierLeagueFixtureId`)
  - `v3/matches/{id}/lineups` → `home_team.managers[]` / `away_team.managers[]` (`id`, `firstName`, `lastName`,
    `type`)
- **Rule**: a club's current manager is the row where **`activelyManaging == teamManaged.id`**. Some current
  managers have no `activelyManaging` at all, and clubs that changed manager list both, so never just take the
  first row.
- **Verified (22:08Z)**: the rule gives exactly one manager per club for all 20:

  | Club | Manager (id) | Club | Manager (id) |
  |---|---|---|---|
  | ARS 3 | Arteta 51018 | HUL 88 | Jakirović 50432 |
  | AVL 7 | Emery 37569 | IPS 40 | O'Neil 58884 |
  | BOU 91 | Rose 48664 | LEE 2 | Farke 42856 |
  | BRE 94 | Andrews 66206 | LIV 14 | Iraola 50428 |
  | BHA 36 | Hürzeler 53902 | MCI 43 | Maresca 48549 |
  | CHE 8 | Alonso 48314 | MUN 1 | Pochettino 38223 (from 18 Nov) |
  | COV 9 | Lampard 50167 | NEW 4 | Jaissle 53959 |
  | CRY 31 | Frank 42831 (from 16 Nov) | NFO 17 | Glasner 44410 |
  | EVE 11 | Moyes 85 | SUN 56 | Le Bris 58318 |
  | FUL 54 | Arbeloa 58906 | TOT 6 | De Zerbi 47376 |

  2645324 LINEUPS give 47376 (TOT) and 58906 (FUL), which agree with the list. Wikidata (current P286 coach) agrees
  for all 20.
- **Samples**: `ext/pl-managers/`.

### Manager photos (PL CDN)

1. `https://resources.premierleague.com/premierleague25/photos/players/{40x40|110x140|500x500}/{managerId}.png`.
   Managers live in the **players** folder. This works for 18 of 20 (De Zerbi and Arbeloa checked visually: 500×500
   RGBA in current club wear, Last-Modified 2026-11-06).
2. Otherwise use the legacy `https://resources.premierleague.com/premierleague/photos/managers/250x250/man{managerId}.png`
   (500×500). Pochettino 38223 is a 2020 suit photo. Frank 42831 is a 2024 Brentford-kit photo.
3. Otherwise use the players `placeholder.png`.

`premierleague25/photos/managers/…` exists only for Arteta. New appointments get a `premierleague25` photo
weeks later.

### Fallback: Wikidata + Wikipedia

- `https://query.wikidata.org/sparql?query={…}` with `Accept: application/sparql-results+json` and the
  descriptive UA. The saved query `ext/wikidata/sparql_clubs_coach_venue.rq` returns, for the 20 club QIDs, the
  current coach (P286 without an end date) and venue (P115), each with a P18 image. `P8737` is the PL club id
  (14 of 20 clubs have it; the rest are in the .rq `VALUES` list). Re-run at 22:12Z: 200, 20 rows, all 20 coaches
  match SDP.
- Use it only to cross-check. Its photos are arbitrary Commons images that need attribution, and Brentford's venue
  still resolves to Griffin Park.

---

## 5. Per-shot data and per-player match stats

SDP has team stats and events but no shot coordinates and no per-player passes or touches. Open options:

### 5a. ESPN core plays (every Opta event, shot xG and coordinates)

- **URL** `https://sports.core.api.espn.com/v2/sports/soccer/leagues/eng.1/events/{eid}/competitions/{eid}/plays?limit=1000&page={n}`
- **Fields**: `items[]`: `type {id,text,type}`, `period.number`, `clock.displayValue`, `team.$ref` (ESPN team id
  in the URL), `participants[] {athlete.$ref, jersey, type}`, `fieldPositionX/Y`, `fieldPosition2X/Y`,
  `goalPositionY/Z`. Shots add `expectedGoals`, `expectedGoalsOnTarget`, `contactType`, `shotInfo`,
  `targetZone`, `scoringPlay`, `ownGoal`, `penaltyKick`. Coordinates run 0–100 toward the attacking goal.
- **Verified (22:09Z)**: 401878749 (TOT v FUL) has 1542 plays on 2 pages, 17 with xG. Muniz's 21' goal: xG
  0.293, x 88.2, y 55.7, participants #9 and #33. The 8' King shot: xG 0.158, x 92.9, y 48.3.
- **Ids**: team from `$ref` → §0. Player = `participants[].jersey` → LINEUPS `shirtNum`.
- **Freshness**: `max-age=10`, live. 62 plays were already there at 4'.
- **Caveats**: about 75 KB gzipped per page. The `$ref` links use `http://`, so rewrite them to `https://`.
- **Samples**: `ext/espn/core_plays_401879322_page1_trimmed.json`, `core_plays_401878749_live4min.json`.

### 5b. ESPN core per-player match stats (touches, passes, shots, xG)

- **URL** `…/events/{eid}/competitions/{eid}/competitors/{espnTeamId}/roster` (the match roster with `jersey`,
  `starter`, `subbedIn/Out`, `formationPlace` and a `statistics` `$ref` per player), then
  `…/competitors/{espnTeamId}/roster/{espnAthleteId}/statistics/0`.
- **Fields**: `splits.categories[offensive|general|defensive|goalKeeping].stats[] {name,value}`: `minutes`,
  `touches`, `totalPasses`, `accuratePasses`, `passPct`, `totalShots`, `shotsOnTarget`, `expectedGoals`,
  `expectedAssists`, `shotAssists`, `duelsWon`, `ballRecovery`, `saves`, `goalsPrevented`. Bruno Fernandes in
  401879322 (re-checked): 90 min, 102 touches, 85 passes, xG 0.066.
- **Caveats**: one request per player (about 40 per match), so fetch on tap. `avgRating*` is always 0, so ESPN has
  no ratings.
- **Samples**: `ext/espn/core_player_stats_*`, `core_roster_401879322_306.json`, `core_team_stats_401879322_306.json`.

### 5c. ESPN site summary (one call: rosters, key events, light shot list, team stats)

- **URL** `https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/summary?event={eid}` (event ids from
  `…/eng.1/scoreboard?dates=YYYYMMDD`).
- **Fields**: `boxscore.teams[].statistics`, `rosters[].roster[]` (athlete id, jersey, starter, subs and
  per-player totals such as shots, goals, fouls and saves), `rosters[].formation`, `keyEvents[]`,
  `commentary[]` (every shot with coordinates, names only), `gameInfo` (venue, attendance, officials),
  `article` (match report, §7), `leaders`.
- **Freshness**: `max-age=7`. Line-ups about 1 h before kick-off. Re-checked at 22:09Z: STATUS_FULL_TIME 1-1.
- **Caveats**: ignore `odds`, `pickcenter`, `broadcasts` (US only). The app's first version used this host.
- **Samples**: `ext/espn/summary_*` and `team_roster_367.json` / `team_roster_370.json` (with DOBs).

### 5d. 365Scores: per-player stats for both teams in one call, plus a shot chart

The match endpoint in §2d returns every player's `stats[]` in a single request. Values are strings, e.g. Bergvall
tonight: Touches "28", Passes Completed "20/21 (95%)", Total Shots "1". This is the cheapest bulk source of
per-player touches and passes, at the cost of jersey mapping and an undocumented API.

`game.chartEvents.events[]` holds every shot: `xg`, `xgot`, `bodyPart`, `time`, `playerId` (→
`game.members[].id` → jersey), `line` and `side` coordinates, and `outcome {y, z, name}`. Tonight there were 21
shots. The 8' King shot matches ESPN (x 92.9, y 48.3).

### 5e. LiveScore statistics (team xG, shot map per half)

`https://prod-public-api.livescore.com/v1/api/app/statistics/soccer/{Eid}?locale=en` returns `Stat[]` per team
(`Tnb` 1 or 2, `Xg`, `Shon`, `Shof`, `Shbl`, `Pss`, `Cos`, `Ycs`), `shotsMap` per half per team `{ST, Aid, x, y}`
and `PStat` (the same per half). Spurs 0.44 xG, Fulham 0.83 tonight. `max-age=10`. Samples:
`ext/livescore/statistics_*`.

FPL_LIVE (§2b) is the only per-player live source keyed by PL ids (xG, xA, defensive actions, but no passes or
touches).

---

## 6. Stadium photos and club imagery

### 6a. TheSportsDB (free public key `123`)

- **URLs**: `https://www.thesportsdb.com/api/v1/json/123/lookupteam.php?id={tsdbTeamId}` and
  `…/lookupvenue.php?id={tsdbVenueId}`. Images are on `https://r2.thesportsdb.com/images/media/…`. Append
  `/tiny`, `/small` or `/medium` for smaller renditions (JPG 177×100, 444×250, 888×500).
- **Fields**: team: `strBadge` (512×512 RGBA), `strLogo`, `strFanart1-4` (1280×720), `strBanner` (1000×185),
  `strEquipment` (500×500 RGBA, the current 2026/27 home shirt), `strColour1/2`, `idVenue`. Venue: `strThumb`
  (1280×720 photo; the right stadium for all 20, checked on a contact sheet), `strFanart1-4`, `intCapacity`,
  `strMap` ("lat, lon"), `strDescriptionEN`.
- **Verified (22:08Z)**: Spurs 133616 → venue 16118 "Tottenham Hotspur Stadium", capacity 62850, map 51.604444,
  -0.066389. Ids are in §0.
- **Freshness**: static. `cache-control: max-age=14400`.
- **Caveats**: the documented limit is about 30 req/min (pacing at 2 s was fine). On the free key,
  `search_all_teams` and `lookup_all_players` stop at 10 rows, so always use `lookupteam` by id. The old key `3`
  returns 403. Images are community uploads with no licence (`strCreativeCommons` "No"), so personal use only.
  Fanart is often wallpaper-style and banners look dated, so the venue thumbs and the equipment image are the
  useful ones.
- **Samples**: `ext/thesportsdb/` (`pl_to_tsdb_clubs_20261203.json` holds every URL for all 20 clubs).

### 6b. PL content API match photos (match headers, live)

- **URL** `https://footballapi.pulselive.com/content/premierleague/photo/EN/?pageSize=N&references=SDP_FOOTBALL_MATCH:{matchId}`.
  Render with `{onDemandUrl}?width=1280` (optionally `&height=720` for a crop). Without a size it returns 400.
- **Freshness**: live. "Rodrigo Muniz scores for Fulham" was published about 2 min after the goal. At 22:09Z the
  newest were full-time photos (4783010 "Antonin Kinsky and Bernd Leno", 2078×1415).
- **Caveats**: Getty/Reuters editorial images, personal use only. Many per match, so pick the newest, or one with
  "scores"/"celebrates" in the title. Team-referenced "Club Page Header PL+" photos exist for club pages.
- **Samples**: `ext/plcontent/photo_list_ref_match_2645198_trimmed.json`.

### 6c. Wikipedia page images (stadiums; CC licences)

- **URL** (one call for up to 50 titles; use the descriptive UA):
  `https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&prop=pageimages|pageprops&piprop=thumbnail|original&pithumbsize=960&ppprop=wikibase_item&titles=A|B|…`
- **Fields**: `pages[].pageprops.wikibase_item`, `thumbnail {source,width,height}`, `original`. All 20 stadiums
  have a photo (e.g. Tottenham Hotspur Stadium Q55074091, 960×719; Craven Cottage Q318043, 960×640). MKM is only
  640×480. Only standard thumb widths work (330, 960, 1280, 3840; 1000 returns 400).
- **Caveats**: rate-limited per egress IP. This session got **429 at 22:12Z** after other agents' calls, so keep
  it to one batch call, cached for weeks. Attribution is needed (Commons `extmetadata` gives `LicenseShortName`
  and `Artist`). Titles must be curated (e.g. "Thomas Frank (football manager)").
- **Samples**: `ext/wikipedia/action_query_pageimages_20stadiums_20managers.json`.

### 6d. FPL kit icons

`https://fantasy.premierleague.com/dist/img/shirts/standard/shirt_{plClubId}{_1 for goalkeeper}-{66|110|220}.{png|webp}`.
`shirt_54-220.png` is 220×290 and `shirt_6_1-110.png` is 110×145 (transparent palette PNG). Home kit only;
`max-age=86400`. Good for line-up pitch markers.

---

## 7. Article bodies

### PL content API `body`

- **URLs**: `https://footballapi.pulselive.com/content/premierleague/text/EN/{id}` (the host in `api.md`) or
  `https://api.premierleague.com/content/premierleague/TEXT/en/{id}` (same payload). Lists already include
  `body`. `detail=DETAILED` changes nothing.
- **Which items have a body**: only PL-authored items (`hotlinkUrl` null), e.g. 4777333 with 23,348 chars and
  4527356 with 12,235. Club-produced items (tags `External`, `label:Club News`, `club-produced-content:*`) have
  `body: null` and a `hotlinkUrl`; 4782796 was re-checked on both hosts. Open those in a Custom Tab. The live-blog
  text item has no body either (see §9).
- **Match report**: `…/text/EN/?pageSize=5&tagNames=Match%20Report&references=SDP_FOOTBALL_MATCH:{matchId}`.
  - Every match has one item, titled "Report" and dated days before kick-off as an empty shell.
  - **Tonight's 4771167 for 2645324 had a 1,868-char body at 22:03:46Z, 11 min after full time** ("Lucas Bergvall's
    first Premier League goal since September 2025 salv…").
  - Earlier matches filled 25–50 min after full time (2645198 → 4689189, 3,467 chars).
  - A filled report still has no `summary`, `description`, `leadMedia` or `hotlinkUrl`. Detect it by a non-empty
    body (after stripping scripts) or a `lastModified` after kick-off. `content.md` A.3's "Shells" rule must test
    `body`, or it will drop real reports.
- **Sanitising**: the body starts with `<link rel=stylesheet>` and `<script>` blocks (`window.RESOURCE_VERSION…`).
  Strip them. Replace `<div data-widget="match-card/embeddable-match-card" data-match-reference="{PL matchId}">`,
  standings widgets and `photo-gallery` widgets (`data-media-id`) with native components or drop them.
- **Samples**: `ext/plcontent/text_4777333_body_with_widgets.json`, `text_4689189_match_report_hul_mun.json`,
  `text_list_tag_match_report_2645323.json`, `text_list_tag_match_report_2645324_filled_20261203T2210Z.json`,
  `text_body_vs_hotlink.json`.

### ESPN news (second source)

List with `https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/news?limit=N[&team={espnTeamId}]`, then
fetch the body from `https://content.core.api.espn.com/v1/sports/news/{articleId}` (`headlines[0].story`, HTML with
ESPN `<photo>` tags to strip). The match report is also in the summary's `article`. Tonight's was "Spurs held to
draw by Fulham after goal controversially ruled out". US editorial. Samples: `ext/espn/news_eng1.json`,
`content_news_50676913.json`.

---

## 8. UK TV broadcaster per match

`content.md` Principle 10 currently rules out TV channels. These sources make them possible.

| Source | URL | UK result for TOT v FUL | Caveats |
|---|---|---|---|
| **PL broadcasting** (official, PL ids) | `https://api.premierleague.com/broadcasting/match-events?sportDataId={matchId}[,{matchId}…]&pageSize=20` | From this US egress: USA Network, Universo and PL Radio only | **Filtered by the requester's country.** UK output is unverified and must be tested on the phone in the UK. `max-age=600`. `content[].contentReference.id` = PL matchId. Keep channels whose `channelTypes[].mediaType` is VIDEO. Logo: `https://resources.premierleague.com/premierleague25/broadcasters/large/{info.abbreviation lower}.png` (`usanet`, `universo`, `sky`, `tnt`, `bbc` return 200) |
| **365Scores** `tvNetworks` | match endpoint (§2d) with `userCountryId=166` | Sky Sports Main Event, Premier League, Football, Red Button (`countryId` 166) | JSON, PL mapping via §0. Patchy more than a few days ahead: Chelsea v Liverpool on 5 Dec had none yet |
| **LiveScore** `Media["112"]` | `https://prod-public-api.livescore.com/v1/api/app/scoreboard/soccer/{Eid}?locale=en` | "Sky Sports Premier League", `allowedCountries` [IE, GB] (still present at 22:08Z) | Only the primary channel. Items have `type` TV_CHANNEL and the channel name in `eventId`. About 10 days ahead. Dropped some time after the match. `max-age=10` |
| **live-footballontv.com** (HTML) | `https://www.live-footballontv.com/live-premier-league-football-on-tv.html` | Sky Sports Main Event, Sky Sports Premier League, Sky Sports Ultra HDR | The most complete (every simulcast, about 8 weeks ahead) but it is scraping: `.fixture-date`, `.fixture__time` (UK local), `.fixture__teams` ("Home v Away", HTML-escaped), `.channel-pill`. 89 KB. Map by UK date, time and a club-name alias table. Fetch once a day at most |
| **TheSportsDB** `lookuptv` | `https://www.thesportsdb.com/api/v1/json/123/lookuptv.php?id={tsdbEventId}` | "Sky Sports Premier League" (United Kingdom row) | Crowd-sourced and incomplete (Chelsea v Liverpool had no UK row) |

15:00 Saturday games correctly have no UK channel (blackout) in every source. Samples: `ext/pl-broadcasting/`,
`ext/livescore/scoreboard_*`, `ext/liveontv/…html`, `ext/thesportsdb/lookuptv_*`, `ext/365scores/game_*`.

---

## 9. Other useful sources

### PL live blog (Live tab, pundit and FPL posts)

- **Find the blog**: `https://api.premierleague.com/liveblog/premierleague/EN?references=SDP_FOOTBALL_SEASON:2026&tagNames=matchweek:{N}`
  returns one blog per **matchday** (tags `Matchday:Thursday` and `matchweek:13`) with
  `header.liveBlogId` (6211 tonight). Always filter: unfiltered, the list goes back to 1999, oldest first.
- **Entries**: `…/liveblog/premierleague/{liveBlogId}/EN` (20 newest), `…/EN/newerThan/{epochMs}` and
  `…/EN/below/{position}`. Each entry has `title` ("GOAL! Spurs 0-1 Fulham (MUNIZ, 21 mins)"), `comment` (HTML),
  `timestamp`, `tags` (`BlogEvent_Goal`) and `contentReferences` (SDP_FOOTBALL_TEAM).
- **Notes**: on a multi-match day, filter by team references. Entries arrive every 1–3 min. Re-checked at 22:09Z:
  20 post-match entries.
- **Samples**: `ext/pl-liveblog/`.

### PL videos with playable HLS

`https://footballapi.pulselive.com/content/premierleague/video/EN/?pageSize=N&references=SDP_FOOTBALL_MATCH:{id}`
(or SDP_FOOTBALL_TEAM). `additionalInfo.mediaKindStreamingUrl` is an unencrypted CMAF HLS master on
`uksouth-2.av.mk.io`. Re-checked: 200, 5 variants from 320×180 to 1920×1080, no `#EXT-X-KEY`, so it plays in
Media3. The content is press conferences, reaction clips and compilations. Rights-holder highlights stay YouTube
hotlinks. Tested from the US only. Sample: `ext/plcontent/video_list_ref_match_2645198.json`.

### SDP metadata (club facts and socials)

`https://sdp-prem-prod.premier-league-prod.pulselive.com/api/v1/metadata/SDP_FOOTBALL_TEAM/{clubId}` returns
`club_established` (Spurs 1882), `club_stadium`, `club_website`, `club_x_handle`, `club_instagram_handle`,
`club_tiktok_handle` or `club_facebook_handle` (strip the `?utm_…` suffixes), `shirt_url`. For a player,
`…/SDP_FOOTBALL_PLAYER/{id}` returns `web_profile_url`. These are missing from `api.md`. Samples:
`ext/pl-sdp-metadata/`.

### FPL extras

Set-piece takers (`penalties_order`, e.g. Spurs: Solanke 1, Marmoush 2, Kudus 3, Xavi 4), FDR per fixture,
`scout_risks` (one booking from a ban), `selected_by_percent`. The FPL `team/set-piece-notes/` endpoint only has
placeholders.

### Weather at kick-off: MET Norway (new, verified 22:11Z)

- **URL** `https://api.met.no/weatherapi/locationforecast/2.0/compact?lat={lat}&lon={lon}` (at most 4 decimals).
  Stadium coordinates come from TheSportsDB venue `strMap` (§6a).
- **Headers**: a descriptive UA (`plbox/0.1 (personal app)` was accepted). Honour `Expires` and send
  `If-Modified-Since`.
- **Fields**: `properties.timeseries[]`: `time`, `data.instant.details` (`air_temperature`, `wind_speed`,
  `relative_humidity`, `cloud_area_fraction`), `next_1_hours`/`next_6_hours` (`summary.symbol_code`,
  `precipitation_amount`).
- **Example**: Tottenham Hotspur Stadium at 6 Dec 18:00Z: 7.8 °C, cloudy, 0.0 mm. The forecast is hourly for about
  60 h, then in 6 h steps, out to 10 days.
- **Licence**: CC BY 4.0, credit "MET Norway".
- **Sample**: `ext/metno/locationforecast_compact_tottenham-hotspur-stadium_20261203T2210Z_trimmed.json`.
- Open-Meteo returned 429 "Daily API request limit exceeded" from this shared egress (a per-IP limit), so it is
  unverified here.

### TheSportsDB highlights links

`…/eventshighlights.php?d=YYYY-MM-DD&l=4328` returns `strVideo` (a YouTube link) per event after the match.
Sample: `ext/thesportsdb/eventshighlights_2026-08-22_4328.json`.

---

## Dead ends

- **ESPN injuries, coaches, venue images and UK TV**: injuries are always empty, roster `coach` is historic,
  venue images are empty, and `broadcasts` with `region=gb` returns nothing. Only 38 of 609 players have an ESPN
  headshot, and `avgRating*` fields are always 0.
- **Blocked or token-gated, not pursued**:
  - Sofascore and WhoScored return 403.
  - FotMob returns 401 (it needs a generated `x-mas` token).
  - FBref and premierinjuries.com serve a Cloudflare challenge.
  - Transfermarkt returns 405 (bot protection).
  - Understat shows a maintenance page.
- **PL CDN sizes above 500×500**: none exist (§3). The per-club placeholders `placeholder-{teamId}-{gk|outfield}.png`
  return 403, and `premierleague25/photos/managers/…` exists only for Arteta.
- **PL legacy** `footballapi.pulselive.com/football/broadcasting-schedule/fixtures`: geolocated, ignores
  `countryCode`, and its newest data is from March 2022.
- **PL content**:
  - No "Match Preview" tag exists.
  - Club-produced items have no body.
  - `/content/premierleague/EN/?references=…` (all types) returns 400.
  - `pageInfo.numEntries` can read 0 even when content is returned.
  - Calling `/liveblog/…/{contentApiTextId}/EN` returns an empty body; use `liveBlogId` instead.
- **FPL**:
  - No managers this season.
  - `set-piece-notes` holds only placeholders.
  - `squad_number` is null for everyone.
  - The `teams[]` table and strength fields are 0.
  - ICT is 0 for the live gameweek.
  - `event-status.bonus_added` never flipped in the observed window.
  - There is no match clock.
- **TheSportsDB**: free-tier lists stop at 10 rows, `eventstv` is empty, `lookupeventhighlights.php` returns 404,
  team records have no manager, and event images are generated badge graphics.
- **LiveScore player images**: no working path was found.
- **Monterosa** (PL site fan-vote widgets): an embedded iframe experience, not a data feed.
- **Open-Meteo**: 429 daily limit from this egress (unverified rather than dead).

---

## Recommended for plbox

### Per gap

| Gap | Use | Fallback / extra | Cache |
|---|---|---|---|
| 1 Injuries / suspensions | **FPL_BOOT** status, `chance_of_playing_next_round`, parsed return date, `news_added` | **PL injury playlists** (late omissions, injury type, club link), merged by PL id. **365Scores Missing** only to add "Mid Jan 2027" when FPL says "Unknown return date" | FPL 1–6 h by state (`content.md` §7). Playlists 30 min on match day, else 6 h |
| 2 Bonus / performance | **FPL_FIX** (bonus, BPS, per-match stats) and **FPL_LIVE** (per-player live), labelled "FPL bonus" | Ratings: **365Scores** `ranking`, only if Principle 10 is relaxed. Label "365Scores rating" and read it only when statusGroup ≥ 3 | Live: 60 s while the match centre is open. FT: every 15 min until `finished` |
| Player of the match | No official source | Label any proxy for what it is: "Highest rated (365Scores)" or "FPL bonus 3" | – |
| 3 Cut-outs | **PL `premierleague25/…/500x500/{id}.png`** for player and manager hero images; keep 110x140 for lists | 403 → 110x140 → `placeholder.png` | Coil disk cache, revalidate by ETag weekly |
| 4 Managers | **SDP managers list** (rule: `activelyManaging == teamManaged.id`) and LINEUPS `managers` | Photo: `premierleague25/photos/players/{size}/{managerId}.png` → legacy `managers/250x250/man{id}.png` → placeholder | Daily |
| 5 Shots / per-player stats | **ESPN core plays** for the shot map (xG, coordinates); **365Scores game** `stats[]` for every player's touches and passes in one call; **FPL_LIVE** for per-player xG/xA with PL ids | ESPN per-player stats on tap; 365Scores `chartEvents`; LiveScore team xG | Plays: 60 s live while the shot map is visible; cache forever after FT + 30 min |
| 6 Stadium / club imagery | **TheSportsDB venue `strThumb`** for club pages and pre-match headers; **PL match photos** for live/post-match headers | Wikipedia stadium photo (with attribution); TSDB `strEquipment` for kits | TSDB monthly. Match photos 2 min live, then once |
| 7 Article bodies | **PL content `body`** (sanitised), with the match report by tag + reference | Club items: Custom Tab on `hotlinkUrl`. ESPN story as an optional second report | 10 min; report every 10 min from FT until the body is filled |
| 8 UK TV | **PL broadcasting** on the device (official, PL ids; check UK output first) | 365Scores `tvNetworks` (countryId 166), then LiveScore GB | Daily; on match day every 3 h |
| 9 Extras | Live blog (Live tab), HLS videos (Media3), SDP metadata (club About), FPL kits and set pieces, MET Norway weather | TSDB highlight links | Live blog `newerThan` every 60 s live. Weather by `Expires` |

### How to fetch

- **One optional-source layer.** Put it in new files under `data/` (e.g. `data/ext/FplApi.kt`, `Ext365.kt`,
  `ExtIds.kt`), per `conventions.md`. Every call returns `null` or empty on any error, timeout or parse failure. No
  exception ever reaches a screen.
- **Separate OkHttp client.** Connect timeout 5 s, read timeout 10 s, a 20 MB disk `Cache`, and a per-host circuit
  breaker: after 3 failures in a row, skip that host for 30 min.
- **Never await on first paint.** Screens render from SDP and cached data first. Optional blocks fill in their own
  slots (`content.md` Principle 8) or stay absent.
- **Keep ids in code.** Hardcode the §0 club table in `ExtIds.kt`. Build the match map (third-party id → PL
  matchId) from SeasonIndex with the UTC kick-off + home + away key. Build player maps per match from LINEUPS
  shirt numbers. Never trust a third-party id that maps to nothing; drop that row instead.
- **Parse leniently.** kotlinx.serialization with `ignoreUnknownKeys = true` and every field nullable. Undocumented
  APIs (365Scores, LiveScore, ESPN core) change shape without notice.
- **Be gentle.** Live polling only for matches on screen or followed. At most one request per source per 60 s per
  match, and `fixtures/` is shared across matches. TheSportsDB and Wikimedia data are static, so refresh them
  rarely.
- **Attribution and licences.** Show "Data: FPL" and "Ratings: 365Scores" where used. Wikipedia and Commons images
  need author and licence on screen. MET Norway needs "Weather: MET Norway". TheSportsDB and PL agency photos are
  personal use only.

---

## Still unfilled

1. **An official Player of the Match.** Only proxies exist (365Scores rating, FPL bonus).
2. **UK TV from an official or JSON source, verified in the UK.** PL broadcasting is geo-filtered (US results
   here), so it must be tested on the phone. The third-party JSON sources list only the main channel or are patchy
   far ahead.
3. **Injury details.**
   - No source gives exact return dates with a year: FPL gives "20 Dec", 365Scores "Mid December 2026".
   - Tactical or late omissions have player ids only some of the time (the PL promos sometimes carry just the club).
   - Youth and unregistered players have no FPL entry.
4. **Cut-outs above 500 px.** None exist. About 10 % of squad players (youth) have no photo at all, and some 500×500
   shots show an old kit.
5. **Current photos of newly appointed managers.** Pochettino and Frank have only 2020/2024 legacy photos until the
   PL uploads new ones.
6. **Per-player match stats keyed by PL ids.** Passes and touches come only from third parties: 365Scores in one
   call, or ESPN in about 40 calls, both needing jersey mapping. FPL_LIVE has PL ids but no passes or touches.
7. **Official shot data.** SDP has no shot coordinates. Shot maps rely on ESPN or 365Scores (third-party ids,
   undocumented).
8. **Clearly licensed club imagery.** TheSportsDB has no licence, Wikipedia needs attribution, and PL agency photos
   are editorial.
9. **Bodies for club-produced news.** These are hotlinks only.
10. **Not researched:**
    - Referee season stats.
    - Historical attendance.
    - Transfers and rumours (Transfermarkt is blocked).
    - Pre-match predicted line-ups. 365Scores has probable XIs (status "NotConfirmed"), but `content.md` rules
      out predicted XIs.
11. **Conflicts with `content.md` to settle:**
    - Principle 10 bans ratings and TV channels, though sourced data now exists.
    - The A.3 "Shells" rule would drop filled match reports (they have only a `body`).
    - A.1 "Bonus is final when `bonus_added`" never fired; use `fixtures[].finished` or `events[].data_checked`.
