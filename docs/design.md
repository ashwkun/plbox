# plbox design spec: "Matchday broadcast"

Implementable design spec for plbox, checked against `docs/api.md`, the single source of truth for data. Target: Kotlin, Jetpack Compose, `androidx.compose.material3:material3:1.5.0` (`MaterialExpressiveTheme`, `MotionScheme.expressive()`), Coil 3 with the SVG decoder, Google Sans Flex. One phone form factor: portrait, about 412 dp wide, Android 16/17. Light and dark themes are both first-class.

**The idea in one line.** Every screen reads like a match-day TV graphic, built from four materials:
- **Club-colour panels** carry identity, with real players cut out and standing on them.
- **Ink** (deep purple-black) is the league's voice: score bugs, live cards, the pitch, toolbars.
- **Volt** means "yours" or "act here": the followed club's markers, the selected nav item, the main action.
- **Condensed tabular numerals** carry every number.

Everything else stays quiet: white or tonal cards, refined sentence-case Google Sans Flex, no dead space inside any card.

---

## 0. Ground rules

### 0.1 Data aliases

Every on-screen element names one of these aliases. Paths are relative to the SDP base `https://sdp-prem-prod.premier-league-prod.pulselive.com/api` (send `Origin: https://www.premierleague.com`), competition `8`, season `2026`, unless a full host is given. Fields listed are the only ones the UI reads.

| Alias | Endpoint | Fields used | Cache |
|---|---|---|---|
| TEAMS | `v1/competitions/8/seasons/2026/teams?_limit=30` | id, name, shortName, abbr | 7 d |
| STANDINGS | `v5/competitions/8/seasons/2026/standings` | `matchweek`; `tables[0].entries[]`: `overall`, `home`, `away` → played, won, drawn, lost, goalsFor, goalsAgainst, points, position | 10 min; 2 min while any match is live |
| MW_STANDINGS(N) | `v5/competitions/8/seasons/2026/matchweeks/N/standings` | same shape, as it stood after matchweek N | forever for N < current |
| CURRENT_MW | `https://resources.premierleague.com/premierleague25/config/current-gameweek.json` | `matchweek` | 10 min |
| MATCHES(N) | `v2/matches?competition=8&season=2026&matchweek=N&_limit=20` | matchId, kickoff (+ `kickoffTimezoneString`, `Europe/London`), period, clock, home/away score, halfTimeScore, redCards, ground, attendance, resultType | see SeasonIndex (0.2) |
| TEAMFORM | `v1/competitions/8/seasons/2026/teamform` | per club: `form[]` (recent matches, newest first, with scores) and `next` (kickoff, teams, ground, matchId) | 10 min |
| CLUB_FORM(t) | `v1/competitions/8/seasons/2026/teams/{t}/form` | recent matches, newest first, with scores | 1 h |
| NEXT(t) | `v1/competitions/8/seasons/2026/teams/{t}/nextfixture` | next match | 1 h |
| H2H(a,b) | `v2/competitions/8/teams/{a}/headtohead/{b}` | all-time PL wins, draws, goals, clean sheets, home wins | 7 d |
| CLUB_STATS(t) | `v2/competitions/8/seasons/2026/teams/{t}/stats` | expectedGoals, possessionPercentage, passingAccuracy, cleanSheets, goalsConceded, totalShots | 6 h |
| CLUB_LB | `v2/competitions/8/teams/stats/leaderboard?season=2026&_sort=goals:desc&_limit=20` | teamMetadata; stats: goals plus the CLUB_STATS keys above. All 20 clubs, re-sorted on the client | 6 h |
| SQUAD(t) | `v2/competitions/8/seasons/2026/teams/{t}/squad` | id, name (first, last, display), shirtNum, position, country (isoCode, demonym), dates (birth, joinedClub), height, preferredFoot, loan | 1 d |
| PLAYER_LB(k, n) | `v3/competitions/8/seasons/2026/players/stats/leaderboard?_sort={k}:desc&_limit={n}` | k ∈ `goals`, `goal_assists`, `clean_sheets`, `yellow_cards`, `total_red_cards`; playerMetadata (id, name, position, currentTeam, country); stats: the sorted stat, appearances, timePlayed | 6 h |
| AWARDS | `v1/competitions/8/seasons/2026/awards` | `player_awards[]`, `manager_awards[]` (person, currentTeam, `date` like `2026-9`) | 1 d |
| MATCH(id) | `v2/matches/{id}` | teams (abbr, score, halfTimeScore, redCards), period, clock, ground, attendance, matchWeek | 20 s live; forever after FT |
| EVENTS(id) | `v1/matches/{id}/events` | per side: `goals[]` (playerId, assistId, time, period, goalType), `cards[]`, `subs[]` | 20 s live; forever after FT |
| LINEUPS(id) | `v3/matches/{id}/lineups` | `home_team` / `away_team`: `players[]` (id, names, shirtNum, position, isCaptain), formation, subs | 5 min until found; forever after |
| MSTATS(id) | `v3/matches/{id}/stats` | per side: expectedGoals, possessionPercentage, totalScoringAtt, ontargetScoringAtt, wonCorners, totalPass, accuratePass, fkFoulLost, saves, totalOffside, cards | 60 s live; forever after FT |
| MOMENTUM(id) | `v1/matches/{id}/momentum` | `liveData.predictions[]` (Home, Away per minute), `lineUp[]` (formationUsed, formationPlace), `matchDetails.period[]` (start, end, injury time) | 60 s live; forever after FT |
| OFFICIALS(id) | `v1/matches/{id}/officials` | referee, assistants | 1 h; forever after FT |
| TIMELINE(id) | `v1/matches/{id}/timeline` | ordered events with exact seconds, teamId, playerId (`FIRST_HALF_START`, `GOAL`, `YELLOW_CARD`, `PLAYER_SUBSTITUTE_ON/OFF`…) | as EVENTS |
| PREVIEW(id) | `v2/matches/{id}/preview` | `previousMeetings[]`, `headToHead`, `seasonPerformance` (position, points, xG, clean sheets) | 1 h |
| COMMENTARY(id) | `v2/matches/{id}/commentary?lang=en&_limit=60`, paged with `_next` | entry text and timestamp | 30 s live |
| PLAYER(p) | `v2/players/{p}` (newest profile first) | name, position, `extendedPosition.realPosition`, shirtNum, country, birth date, height, weight, preferredFoot, current team | 1 d |
| PLAYER_BASIC(p) | `v1/players/{p}/basic` | name, position, country, current team | 7 d |
| PSTATS(p) | `v2/competitions/8/seasons/2026/players/{p}/stats` | goals, goalAssists, appearances, expectedGoals, expectedAssists, cleanSheets, savesMade, timePlayed | 6 h |
| CAREER(p) | `v1/players/{p}/career` | career by club and competition | 7 d |
| PMATCHES(p) | `v1/competitions/8/seasons/2026/players/{p}/matches/all` | the player's matches this season | 6 h |
| CONTENT | `https://footballapi.pulselive.com/content/premierleague/{text\|video}/EN/?pageSize=N[&tagNames=News][&references=SDP_FOOTBALL_TEAM:{t}\|SDP_FOOTBALL_MATCH:{id}]` | title, date, summary/description, leadMedia (`onDemandUrl`/`imageUrl`, variants), tags, references, hotlinkUrl | 10 min |
| IMG_CUTOUT(p) | `https://resources.premierleague.com/premierleague25/photos/players/110x140/{p}.png` | transparent head-and-shoulders cut-out | Coil disk, 30 d |
| IMG_40(p) | `…/photos/players/40x40/{p}.png` | fallback only | Coil disk |
| BADGE(t) | `…/premierleague25/badges/{t}.svg` | crest | Coil disk |
| BADGE_PNG(t) | `https://resources.premierleague.com/premierleague/badges/100/t{t}.png` | crest bitmaps for notifications | Coil disk |
| FLAG(iso) | `…/premierleague25/flags/{iso lower case}.svg`, fallback `globe.svg` | flags (`gb-eng` style codes work) | Coil disk |

No other data provider is used.

### 0.2 Shared plumbing (affects every screen)

1. **SeasonIndex.** Holds MATCHES(1…38) on disk.
   - First run: fetch all 38 with concurrency 4.
   - A matchweek whose matches are all `FullTime` (or postponed) is never fetched again.
   - Future matchweeks refresh once a day.
   - The current matchweek refreshes every 10 min. While any of its matches is live and the app is in the foreground, it refreshes every 30 s.
   - SeasonIndex is the only source of **kickoff times** (MATCH does not carry kickoff). It also gives club fixtures and results, a club's home ground (the `ground` of any home match), and matchweek date ranges.
   - Kickoff strings are London local time (`kickoffTimezoneString`). Convert to the device zone before display.
2. **Player-name resolution.** EVENTS, TIMELINE and awards give ids. Resolve them in this order, and cache the result on disk per id (name, shirt number, club):
   1. LINEUPS of the same match (starters and subs);
   2. SQUAD of the player's club;
   3. PLAYER_BASIC.

   If all three fail, the row shows the club crest and short name with no player name ("Palace · 49'"). The words "Goal", "Player", "Unknown" or "null" are never rendered in place of a name.

   Name forms:
   - full = SQUAD `name.display`, else "first last";
   - short = last name (mononyms stay whole);
   - initialled = "B. Saka" (used only where a slot is narrow; mononyms stay whole).
3. **Club identity.** The curated `ClubPalette` table and app short names are **keyed by TEAMS `abbr`** and resolved to PL team ids at runtime. The table is in `data/Clubs.kt`.
   - Expected abbr: ARS, AVL, BOU, BRE, BHA, CHE, COV, CRY, EVE, FUL, HUL, IPS, LEE, LIV, MCI, MUN, NEW, NFO, TOT, SUN. Verify them against TEAMS on first run.
   - An unknown abbr gets a fallback palette (field = #1C1A23, onField = white).
   - Short names (max 11 characters): Arsenal, Aston Villa, Bournemouth, Brentford, Brighton, Chelsea, Coventry, Palace, Everton, Fulham, Hull City, Ipswich, Leeds, Liverpool, Man City, Man Utd, Newcastle, Forest, Spurs, Sunderland.
   - The full TEAMS `name` appears only in the Club header and the Match info line.
4. **Foreground live polling.** MATCH and EVENTS every 20 s. MSTATS and MOMENTUM every 60 s. COMMENTARY every 30 s while its section is visible. `LiveMatchService` keeps its own background cadence. Otherwise data refreshes on pull-to-refresh and on resume when older than its cache TTL.
5. **Offline.** Keep the last good payload per request. When a refresh fails, show the cached data under a StaleBanner reading "Offline · showing 14:02".

### 0.3 Derived values (computed, never typed in)

| Value | How it is computed |
|---|---|
| Age | From the birth date |
| W/D/L of a match for a club | From the scores |
| Gap to leader, goal difference, minutes per goal | Arithmetic on the fields above |
| Pass accuracy | accuratePass ÷ totalPass |
| Rank among 20 clubs | Sorting CLUB_LB |
| Table movement | position after MW_STANDINGS(N−1) − position now |
| Matchweek date range, goals, biggest win and red-card totals | From MATCHES |
| Followed club's position change after full time | STANDINGS snapshot cached at kick-off vs STANDINGS once `played` has gone up |
| xG per game | seasonPerformance xG ÷ STANDINGS played |
| League average | Mean over CLUB_LB rows |
| Match minute of a commentary entry | Its timestamp minus the period start in MOMENTUM `matchDetails.period[]` |

`overall.startingPosition` is not used: its meaning is not documented.

League constants live in one `LeagueRules` object: 38 matchweeks; Champions League places 1–4; relegation 18–20. There is **no Europa zone**, because 5th place's European spot depends on cup results the API does not give.

### 0.4 Deliberately absent (no endpoint in api.md)

TV channel and broadcasters, player ratings, player of the match, manager names and photos (only Manager of the Month names appear), injuries and suspensions, predicted line-ups, odds, video playback and durations, article bodies, shot maps and per-shot xG, a league-wide player xG board, VAR flags, card or substitution reasons, fourth official, commentary event types, per-90 and percentile boards. Appendix A lists the payload fields that would unlock some of these if they are added to `docs/api.md`.

---

## 1. Visual language

### 1.1 Colour tokens

Contrast figures are WCAG ratios, computed. Map the M3 roles in a `lightColorScheme`/`darkColorScheme` and keep the brand extras in `PlColors` (in `ui/theme/Theme.kt`).

| Token (M3 role) | Light | Dark | Use |
|---|---|---|---|
| surface / background | #F6F2FB | #131118 | Page |
| card (`surfaceContainerLowest`) | #FFFFFF | #221F2A | Cards, grouped rows |
| well (`surfaceContainerLow`) | #F1ECF7 | #2C2934 | Tiles inside cards, minute bubbles, skeletons |
| chip (`surfaceContainerHigh`) | #E8E2F0 | #36323F | Unselected chips and toggles, upcoming-time bug |
| navBar (`surfaceContainer`) | #EBE6F3 | #1B1921 | ShortNavigationBar, collapsed root bars |
| onSurface | #1C1A23 | #E7E1EE | Primary text |
| onSurfaceVariant | #4A4656 (9.1:1 on card) | #CBC4D6 (9.6:1) | Secondary text |
| caption (PlColors) | #6E6A7A (5.2:1 card, 4.75:1 surface) | #A39DAE (6.2:1 card, 5.4:1 well) | Captions, P column. Never on followTint (4.3:1): use onSurfaceVariant there |
| outlineVariant | #E2DCEC | #3A3644 | Chart grids, flag outlines. Never between rows |
| primary | #5A2BD6 (7.6:1) | #CDBDFF (9.5:1) | Text buttons, links, leader row fill (light), focus ring |
| onPrimary | #FFFFFF | #2F0A8A | |
| primaryContainer / on | #E7DEFF / #22005D | #4416BE / #E7DEFF | Leader row (dark), selected filter chips |
| followTint (PlColors) | #EDE5FF | #2C2150 | Rows involving a followed club, always with a 3 dp edge bar |
| volt (`secondaryContainer`) | #D8FF45 | #D8FF45 | Selected nav pill, primary CTA, current matchweek, followed markers, numerals on ink (16.3:1) |
| onVolt (`onSecondaryContainer`) | #1A2200 (14.4:1) | #1A2200 | The only colour allowed on volt |
| voltDeep | #C4EE2C | #C4EE2C | Shapes and wells on volt, pressed volt |
| ink | #160A33 | #2B1868 (ΔL* 10.9 vs surface) | Score bugs, live cards, strips, pitch, toolbars, scrims |
| inkRaised | #241250 | #3A2384 | Chips and wells on ink |
| onInk / onInkVariant | #FFFFFF / #BFB3E6 (9.6:1) | #FFFFFF / #BFB3E6 (7.5:1) | Text on ink |
| live / onLive | #D7103F / #FFFFFF (5.2:1) | #FF5C7A / #2B0010 (6.4:1) | **Live only**: chip, minute, dot, live rail |
| liveContainer / on | #FFDADF / #5C0019 | #5C0019 / #FFDADF | Live count badge, live row tint (50%) |
| win / draw / loss | #1A7A42 / #6E6878 / #A8123A with #FFFFFF letters (5.4 / 5.4 / 7.5:1) | #6BD49A / #B0A9BC / #FF8A9E with #13111A letters (10.3 / 8.2 / 8.4:1) | Form pills, movement arrows, W/D/L bars. Loss is deliberately not the live red |
| zoneUcl | #2E6BFF | #8DB0FF | Table rows 1–4 |
| zoneRelegation | = loss | = loss | Table rows 18–20 |
| yellowCard / redCard | #F5C400 with a 1 dp #8A6E00 stroke / #E0182D | same | Card glyphs |
| pitch | vertical gradient #241250 → #160A33; lines white 22% at 1.5 dp; 12 mow bands white 3% | #33207A → #1E0F4A, same lines | Line-up pitch |
| scrim | ink #160A33, 0 → 88% bottom-up over the lower 60% | same | Photo captions |
| error / errorContainer | M3 baseline #BA1A1A / #FFDAD6 | #FFB4AB / #93000A | ErrorCard |

**Volt discipline**
- Volt is never text or an icon on a light surface (1.2:1).
- Every volt fill carries onVolt content only.
- One volt-filled **card** per screen at most (the Big game card). The volt nav pill and volt buttons don't count.

### 1.2 Club colour system

**Lift on dark.** On the dark theme a panel fill that is near-black and colourless (contrast under 1.3:1 against the page, C*ab under 12) — Fulham's and Newcastle's black, a black clash fill — is drawn in the club's light kit colour instead (its primary when that is white, else its onPrimary; white is drawn as the soft off-white #E6E3EC), with dark text from `onPanel`. Coloured darks such as Spurs navy keep their colour; the light theme is unchanged. `ClubColors.lift`, applied by `ClubPanel` and `liftedFill` (club and player headers, compact bars, squad tiles); the header's back button and Follow toggle turn ink on a lifted header.

`ClubPalette(primary, onPrimary, ring, striped, field, onField, clash: Long? = null)`. `clash` is an optional hand-tuned away-panel colour.

**Panels**
- Fill is `field`; text and icons are `onField`. Field equals primary except for white-kit clubs: Spurs #132257, Leeds #1D428A, Fulham #151515.
- Club colours are identity, not theme: panels are identical in light and dark.
- Club colour is never text on a neutral surface, never a page background (except immersive headers), and never a button fill.

**Stripes** (striped clubs: Bournemouth, Brentford, Brighton, Palace, Hull City, Newcastle, Sunderland)
- Only on panels at least 160 dp tall.
- Vertical bands 16 dp wide every 32 dp, onField at 7%.
- Masked by a vertical gradient from 100% at the top to 0% at 65% of the panel height, so the text and plate zone stays clean.

**Clash rule.** Applies when two clubs share a composition (hero, match header, stat bars, momentum, H2H bar):
- If their fields are closer than ΔE76 25, the away side uses `clash` if set.
- Otherwise it uses `lerp(field, #000000, 0.45)`. Measured: Man Utd away becomes #78170F, ΔE 39, white text 10.9:1.
- If the away field's luminance is below 0.03 (Fulham v Newcastle), use `lerp(field, #FFFFFF, 0.22)` instead (#4C4C4C, ΔE 25.5).
- Caught by 25: Arsenal v Bournemouth (9.0), Arsenal v Liverpool (23.0), Chelsea v Everton (19.5), Palace v Leeds (1.7), Everton v Ipswich (7.9), Spurs v Leeds (17.3), Brighton v Chelsea (12.4).

**Data colour** (bars, momentum, lines, markers)
- Start from `field`. Step its L* toward black (light theme) or white (dark theme) in 4-point steps until it reaches 3:1 against the surface it is drawn on.
- Light examples: Coventry (1.9:1), Hull (2.1:1) and Man City (2.5:1) darken.
- Dark examples (card #221F2A): Villa 1.3, Chelsea 1.8, Palace 1.8, Everton 1.5, Ipswich 1.9, Leeds 1.7, Spurs 1.1, Fulham 1.1 and Newcastle 1.1 lighten.
- Then apply the clash rule to the two data colours (ΔE76 ≥ 25). If it fails, the away side uses its `ring`, adjusted the same way. If that also fails, it uses onSurfaceVariant.

**Dark separation.** A panel whose contrast against the surface is below 1.5:1 (Spurs, Newcastle, Fulham) gets a 1 dp inside stroke of onField at 14%.

**Status bar.** Light icons over panels with luminance below 0.5. A 40 dp top scrim (ink 30% → 0%) sits under the status bar on every immersive header, so mixed halves (Man City | Spurs) stay legible.

### 1.3 Typography (Google Sans Flex)

Rules:
- Sentence case everywhere. Upper case only for 3-letter club codes, FT and HT.
- At most 3 text sizes and 2 weights per card, digits excluded.
- Minimum 12 sp. The only exception is pitch names (11 sp, floor 10).

| Token | Size / line | Weight | Tracking | Use |
|---|---|---|---|---|
| displaySmall | 36/40 | Medium | −0.02em | Not used (root titles use headlineMedium, 2.2) |
| headlineLarge | 32/38 | SemiBold | −0.02em | Player surname (Player header) |
| headlineMedium | 28/34 | SemiBold | −0.015em | Club name (Club header), expanded root titles |
| headlineSmall | 24/30 | SemiBold | −0.01em | News hero title, story sheet title |
| titleLarge | 22/28 | SemiBold | −0.01em | Section headers, hero club names |
| titleMedium | 18/24 | SemiBold | −0.005em | Card titles, club names in headers and feature cards, goal-banner scorer |
| titleSmall | 15/20 | SemiBold | 0 | Player names in rows, news row titles |
| bodyLarge | 16/22 | Regular (Medium for club names in rows) | 0 | Row names, story summary |
| bodyMedium | 15/21 | Regular | 0 | Commentary, secondary lines |
| bodySmall | 13/18 | Regular | 0 | Meta, scorer lines |
| labelLarge | 15/20 | SemiBold | 0 | Buttons, chips, lower-third plates |
| labelMedium | 13/16 | Medium | 0 | Eyebrows, column heads, toolbar labels |
| labelSmall | 12/16 | Medium | +0.01em | Captions, chart axis words |
| pitchName | 11/13 | SemiBold | 0 | Pitch tokens only |

**Score scale.** Uses `ScoreFamily` (condensed SemiBold), `fontFeatureSettings = "tnum"`, line height equal to size, `LineHeightStyle.Trim.Both`, tracking −0.02em (0 at 20 sp and below). It extends the `score(size)` helper.

| Token | Size | Use |
|---|---|---|
| scoreHero | 64 | Match header score (autoSize 64 → 48) |
| scoreXL | 48 | Today hero score or kickoff, podium #1 value, player headline stats, H2H totals |
| scoreL | 36 | Result-card scores, stat tiles, header positions |
| scoreM | 26 | Table points, leaderboard values, podium #2/#3 values |
| scoreS | 20 | Row scores and times, bug times, clocks |
| scoreXS | 15 | Table P/GD, minutes, positions, shirt numbers in lists |
| score2XS | 12 | Form letters, shirt badges, chart axis numerals |
| watermark | 168 | Shirt number behind the player cut-out, onField at 12% |

**Condensed is for data only:** digits, score en dashes, minute marks, W/D/L letters and 3-letter codes. Never for names or sentences.

**Wordmark.** The app is called **ninety**; its wordmark is "ninety" followed by a minute mark, the way football writes 90′. The word is set in `BrandFamily`: Archivo SemiExpanded ExtraBold Italic (OFL; a static instance cut to letters and digits, `res/font/archivo_semiexpanded_extrabold_italic.ttf`), tracking −0.03em, line height equal to size, onSurface. The minute mark is drawn, not typed: a parallelogram 0.1em wide and 0.3em tall, slanted 16° to match the italic, 0.05em after the word, its foot 0.42em above the baseline; volt on dark, primary on light (volt is never text on a light surface). `BrandFamily` is for the wordmark only: never for names, titles or data. TalkBack reads it as the heading "Ninety" (`NinetyWordmark`).

**Names never ellipsize.**
- Single-line club or player names use `Text(autoSize = TextAutoSize.StepBased(minFontSize, maxFontSize, 1.sp))` with these floors: 16 sp in heroes, 13 sp in rows, 11 sp on plates, 10 sp on the pitch.
- Where a slot allows 2 lines, wrap before shrinking.
- Only venue names may ellipsize. In compact slots, show `ground` up to its first comma ("Tottenham Hotspur Stadium").

### 1.4 Shapes (each MaterialShape has exactly one meaning)

All shapes are `MaterialShapes.X.toShape()`. Morphs use `androidx.graphics.shapes.Morph` driven by a `MotionScheme` spec.

| Shape | Meaning | Where |
|---|---|---|
| Cookie9Sided | "Club" plate | White plate behind any crest on colour or ink; plate = crest × 1.3 |
| Circle | Plate (dark), avatar, rank 2+ | #F3EEF7 plate behind crests ≤ 40 dp on dark neutral surfaces (crest × 1.25); avatars; podium #2/#3 rank badge (white) |
| Arch | "Player spotlight" | Halo behind every cut-out: `lerp(field, white, 0.14)`, width = cut-out × 1.2, bottom-anchored |
| Sunny | "Number one" | Table leader, podium #1, leader row on Today |
| SoftBurst | "Goal" | Momentum markers, goal banner badge, pitch goal badge |
| SoftBoom | "Goal just happened" | Only as the morph target Cookie9Sided → SoftBoom → Cookie9Sided on a crest plate |
| Burst | "Big game" | The single decoration on BigGameCard |
| Gem | "Captain" | 16 dp volt, "C" in score2XS onVolt |
| Clover4Leaf | "Award" | Player or Manager of the Month badge |
| Cookie4Sided | "On" | Bell and Follow toggles when on (morph from Circle); selected ClubTile check badge |
| Cookie12Sided | "Nothing here yet" | 96 dp backplate in empty and error states |
| Pill | Neutral container | Chips, status, score bugs, plates, minute bubbles |
| RoundedCornerShape(5 dp) | "Result" | Form pills |

**Radii**
- Immersive header bottom corners 32; hero card 32; card 28.
- Grouped list: outer 24, inner 6, 2 dp gaps.
- Tile or well inside a card 20; small tile 12; thumbnail 16; chips and buttons full; flags 2.
- Concentric rule: an inner radius is the outer radius minus the inset, ±2 dp.
- Theme `Shapes`: extraSmall 6, small 12, medium 20, large 28, extraLarge 32.

### 1.5 Spacing and layering

**Spacing**
- 4 dp grid. Screen margin 16, so content is 380 dp.
- Card padding 16; hero and header padding 20.
- SectionHeader is 40 dp tall, with 20 dp above it and 8 dp below; cards in a section are 8 dp apart. It is the title only, with no line under it; a header that leads somewhere is itself the link, with a chevron right after the title ("Table ›", "News ›"); the title names the destination, so there is never a second action label.
- Gaps: 8 dp between cards and between carousel items, 2 dp between grouped rows.
- Lists end with the navigation inset plus 24 dp.
- No fixed card heights except carousel items, which all take the tallest item's height. No card may contain more than 24 dp of contiguous unused space.

**Layering**
- Flat: surface → card → well → chip. Colour panels and ink read as raised.
- Shadows only on:
  - the HorizontalFloatingToolbar (level 3);
  - the "N new" commentary pill (level 3);
  - the story sheet scrim.

### 1.6 Imagery

**Player cut-out** (IMG_CUTOUT; measured 220×280 px RGBA, transparent, head-and-shoulders in kit)
- Request it with Coil at `size(220, 280)`, `FilterQuality.High`, 160 ms crossfade.
- Sizes:

  | Size | dp |
  |---|---|
  | S | 44×56 |
  | M | 66×84 |
  | L | 88×112 |
  | XL | 96×122 (cap: 1.14× upscale at 2.625 density) |

- **Always bottom-flush on a club-colour or ink panel**: the panel edge cuts the shoulders. Never on a white or neutral surface.
- Only in the Player header may the head break the panel top, by up to 12 dp (the panel clips, the cut-out doesn't).
- An Arch halo sits behind it.
- The slot is reserved at its final size. Placeholder: the shirt number in scoreL, onField at 40%, centred.
- Fallback chain: IMG_40 inside a 48 dp Circle at the slot's bottom centre, then the shirt number.

**PlayerAvatar** (24 / 28 / 32 / 40 / 48 dp)
- A head crop of the same cut-out: draw the image at width 1.7 × D (height 2.16 × D), horizontally centred, top-aligned, clipped to a Circle, over the club `field`.
- At 40 dp this downsamples, so it is always sharp. The 40×40 file (really 80×80 px with a small head) is the fallback only.
- After that: the shirt number in scoreXS onField, then initials.

**Crests** (BADGE SVG via `SvgDecoder`; sizes 16, 20, 24, 28, 32, 40, 48, 56, 72)
- On colour or ink: white Cookie9Sided plate.
- On light neutral surfaces: bare.
- On dark neutral surfaces: #F3EEF7 Circle plate (≤ 40 dp crests).
- Placeholder: a field-colour Circle with the abbr in score2XS onField.
- Club header watermark: the crest at 280 dp, tinted onField at 8% (`ColorFilter.tint`, SrcIn), rotated −8°, bleeding 30% off the right and bottom edges.

**Flags** (FLAG)
- 3:2, at 18×12 dp in rows and 24×16 dp in headers.
- 2 dp corners and a 0.5 dp outline of onSurface at 12%, so white flags read.
- Lower-case iso (`gb-eng`); fallback `globe.svg`.

**News photos** (CONTENT `leadMedia.onDemandUrl`, else `imageUrl`)
- Append `?width=` at the rendered pixel width, rounded up to 480, 640, 960 or 1280.
- 16:9 in cards and rows, 16:10 in the hero.
- Text sits on a photo only over the scrim.

### 1.7 Motion (`MotionScheme.expressive()`)

| What | Behaviour | Spec |
|---|---|---|
| Score change (screen visible) | Changed digits roll up 24 dp (`AnimatedContent` per digit). The scoring side's crest plate morphs Cookie9Sided → SoftBoom → Cookie9Sided and scales 1 → 1.12 → 1. One `HapticFeedbackType.Confirm` | digits: fastSpatial; morph: slowSpatial, ≤ 600 ms |
| Live dot | 8 dp dot, ring scale 1 → 1.8 and alpha 1 → 0 | 1600 ms loop, only while visible |
| Live progress | `LinearWavyProgressIndicator`. The amplitude lambda returns 0 at HT and FT. In the Match centre bug it is `lerp(0.25, 1, mean \|Home−Away\| over the last 5 minutes ÷ the match maximum)` (MOMENTUM) | built in |
| Bell / Follow | Circle ↔ Cookie4Sided morph, icon swap, `ToggleOn`/`ToggleOff` haptic | fastSpatial |
| ButtonGroup, ToggleButton, SplitButton | Built-in press-width and shape morphs | built in |
| Matchweek token | Selected token widens 44 → 56 dp and morphs corners | fastSpatial |
| Root tab switch | Cross-fade: out 90 ms, in 150 ms, no delay and no scale; scroll positions restored. The floating nav never moves | tween |
| Push to detail | The new page slides in from 1/8 of the width (300 ms, emphasized decelerate) as it fades in (180 ms); the covered page fades under the 32 % scrim. Pop and predictive back: the page shrinks to 90 % as a rounded card (250 ms, emphasized accelerate) and fades. Shared elements (crests, score, cut-outs, news photos) fly in `SharedTransitionLayout` | tween |
| Table reorder (time machine, Home/Away) | `Modifier.animateItem()`, points count | defaultSpatial |
| Row expand | `animateContentSize`; bottom corners 6 → 24 dp | defaultSpatial |
| Momentum bars | Grow from the axis, 4 ms stagger per minute, first reveal only | ≤ 500 ms |
| Stat bars | Fill from the centre, 30 ms stagger, once per screen visit | defaultSpatial |
| Stat tiles | Count up from 0 on first reveal | 500 ms |
| Podium | Panels rise 24 dp and fade in the order 2nd, 1st, 3rd, 60 ms apart | slowSpatial |
| Carousels | Built-in mask morph | built in |
| Pull to refresh | `PullToRefreshBox` with `PullToRefreshDefaults.LoadingIndicator` | built in |
| Decorative rotation | Only the Burst on BigGameCard, scroll-linked at 0.12° per px, never on a timer | — |

- **No first-load entrances:** content is on screen with the page's first frame. There is no staggered rise-and-fade; `Modifier.entrance` and `pageEntrance` are no-ops.
- Nothing except loops lasts longer than 600 ms.
- With the animator duration scale at 0: no rotation, pulse or celebration; wavy indicators draw flat; transitions become cuts.

### 1.8 Iconography

- **Material Symbols Rounded**, weight 400, grade 0. 24 dp in bars, 20 dp inline. FILL 1 for selected nav items and active toggles.
- Names: `today`, `sports_soccer`, `format_list_numbered`, `leaderboard`, `newspaper`, `notifications`, `notifications_active`, `notifications_off`, `search`, `stadium`, `groups`, `sports` (referee), `schedule`, `emoji_events`, `play_arrow`, `open_in_new`, `arrow_back`, `share`, `history`, `dashboard`, `info`, `bolt`, `bar_chart`, `chat`, `summarize`.
- **Custom vectors** on the same 24 dp grid with 2 dp strokes:
  - ball (goal);
  - yellow card and red card (10×14 dp, 2 dp corners);
  - second yellow (yellow behind red, offset 3 dp);
  - sub on (win-coloured up arrow) and sub off (loss-coloured down arrow);
  - gloves (clean sheet);
  - boot (assist).
- No emoji anywhere.

### 1.9 Copy and formats

- Scores use an en dash ("2–1"), always home–away. Minutes read "67'" and "90+4'". GD uses a true minus ("−3", U+2212) and a plus ("+10").
- 24-hour local time. Dates read "Sat 5 Dec". Relative days: Today, Tomorrow, Yesterday. Relative times: "in 3 days", "in 42 min".
- Ordinals ("1st"). Thousands separators ("60,187"). xG to 2 decimals in match stats ("1.84"), 1 decimal in season figures ("24.1"). Percentages are integers.
- "Matchweek N". The word "Round" appears nowhere.
- No exclamation marks.

---

## 2. Navigation and information architecture

### 2.1 Floating nav

One floating nav for the whole app: the ink `HorizontalFloatingToolbar` the detail pages already use for their sections (2.3), drawn **once by the shell over the NavHost**, 16 dp above the gesture inset. A tab switch never redraws, fades or scales it.

| Item | Icon (Material Symbols Rounded) | Route | Badge |
|---|---|---|---|
| Today | `home` | `today` | 6 dp live-red dot (ink ring) while a followed club is live |
| Matches | `scoreboard` | `matches/{mw?}` | the same dot while any match is live |
| Table | `leaderboard` | `table?after={mw}&board={board}` | — |
| News | `newspaper` | `news` | — |

- Connected 48 dp ToggleButtons: the selected tab volt with its filled icon and its label (labelMedium), the others icon only in onInkVariant (long-press shows the name). Tagged `nav-<tab>`.
- Stats is not a tab: it is the Players and Clubs views of Table (3.3). `plbox://stats/<board>` and `openStats` open Table on that board.
- The nav slides away (with a fade) while a detail page is on top, where that page's own section toolbar takes the same place; it keeps its selection while hidden. Root lists leave 80 dp + the gesture inset at the bottom.
- Alerts is the pushed route `alerts`.

### 2.2 Top bars

**Settings.** The trailing gear (Material Symbols `settings`) on every root page opens Settings (route `alerts`): "Will alerts arrive?" (notifications, on-time start, battery: no restrictions, Autostart on Xiaomi, the live score pin — each with its Fix), your clubs, Alerts, Live score, Appearance, the test alert. A 6 dp dot on the gear while something stops alerts arriving.

**Root tabs**
- A compact top bar (`RootTopBar`) with `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`. No empty row: the title and the actions share one row.
- One height on every root tab: 72 dp expanded, on surface, the title in headlineMedium on the left and the actions on the right. **No subtitle or eyebrow line** on any root bar.
- Collapsing: the title eases to titleLarge and the fill moves to navBar. Collapsed: 64 dp.
- The bar's nested-scroll connection sits between the pull to refresh and the list (`LocalRootBarScroll`, applied by `PlPullToRefresh`), so scrolling back up re-expands the bar before a pull starts. It does not sit on the Scaffold, outside the pull to refresh: there the refresh takes the scroll first and a collapsed bar never re-expands.
- **Today** has no title and no subtitle: the bar carries the wordmark (1.3), 1.1 × the title size, so it shrinks with the bar.

| Tab | Title | Actions |
|---|---|---|
| Today | the wordmark | `search`, `notifications` |
| Matches | "Matchweek 14" (rolls with the pager) | `notifications` |
| Table | "Table" | `history` (Standings only), `search`, `notifications` |
| News | "News" | `search`, `notifications` |

**Detail screens with immersive headers** (Match, Club, Player). Alerts and Search use standard top bars with a back button.
- The immersive header draws under the status bar.
- A floating back button (40 dp Circle, 48 dp target, 12 dp below the status inset):
  - on colour: ink at 24% with a white arrow;
  - on neutral: well with an onSurface arrow.
- When 70% of the header has scrolled away, a pinned 64 dp **compact bar** fades in (defaultEffects):

  | Screen | Compact bar |
  |---|---|
  | Match | ink fill: crest 24, abbr (scoreXS), score (scoreS), abbr, crest 24, minute chip |
  | Club | field fill: crest plate 28 + short name |
  | Player | field fill: avatar 32 + full name |

### 2.3 Detail-screen sections

Section switching is a `HorizontalFloatingToolbar`:
- vibrant ink container, 16 dp above the navigation inset, centred;
- `expanded` while scrolling up; it collapses (hides) on scroll down.

Inside it are connected `ToggleButton`s:
- Selected: volt fill, icon + labelMedium label. When the bar with its longest label, the FAB and a 16 dp margin on each side is wider than the window (a 369 dp phone with the bell), every item is icon only and the selected one keeps its volt fill; a long press names any item.
- Unselected: icon only, 48 dp, onInkVariant.
- At most four sections (content.md §4.2): the Match centre has no Table tab and no Info tab outside S9.
- The toolbar's FAB slot is used only by the Match centre (BellToggle).

Sections are pages of a `HorizontalPager` (swipe also switches) and never add back-stack entries.

### 2.4 Routes and reachability

**Routes:** `today`, `matches/{mw?}`, `table?after={mw}`, `stats/{board?}`, `news`, `alerts`, `search`, `match/{id}?section=`, `club/{teamId}?section=`, `player/{playerId}`.

**Deep links:** `plbox://match/{id}?section=live|lineups|preview`, `plbox://club/{teamId}`.

| Tap | Goes to |
|---|---|
| Any match card, row, tile, result, previous meeting, player match row, notification or Live Update | Match centre. Starting section: Live (live), Summary (FT), Preview (pre-match), or the `section` argument |
| Any crest or club name: headers, table expansion, leader rows, H2H, story chips | Club page |
| Any face, cut-out or player name: events, pitch tokens, bench, leaderboards, podium, squad, awards, key men | Player page |
| News card or row | Story sheet (3.9) |
| Long-press on a match row | Menu: "Alert me for this match" / "Stop alerts for this match", "Open match" |

### 2.5 Back behaviour

- Each tab keeps its own back stack (`saveState` / `restoreState`).
- Reselecting the current tab scrolls to the top; a second reselect pops to the tab root. On Matches, it also returns to the current matchweek.
- Tab roots other than Today go back to Today. Today exits.
- Navigating to a Club, Player or Match already in the stack pops back to it (single-top by id), so there are no loops.
- Opening from a notification builds the synthetic stack [Today, Match], so back lands on Today.
- Predictive back is enabled (`android:enableOnBackInvokedCallback="true"`) and drives the shared-element return.

---

## 3. Screens

Notation: element → alias.field. "Hidden when" means the element leaves the layout entirely; no empty placeholder stays behind.

Every screen has four states:
- **Loading:** skeletons at final size; well colour, alpha 0.55 ↔ 1 over 1000 ms.
- **Section error:** an inline ErrorCard (56 dp: "Couldn't load results", tonal Retry). Other sections keep rendering.
- **Offline:** cached content under a StaleBanner.
- **Empty:** EmptyState: Cookie12Sided 96 dp backplate + icon + one sentence naming what comes next (with a date where one exists) + an optional action.

A bare `CircularProgressIndicator` never appears. `ContainedLoadingIndicator` is used only when a detail screen has no cached header.

### 3.1 Today

**Purpose.** Within three seconds: when or how is my club playing, what's live, what just happened, what's next, where do we stand, what's new.

**Top bar.** The ninety wordmark (1.3, 2.2), Search and the Alerts bell. No title, date or subtitle.

**Games row** (`GamesRow`, content.md §3.1). Directly under the top bar, the first list item (8 dp above, 4 dp below, so the hero sits the usual 12 dp under it). A `LazyRow` of **mini hero cards**, 16 dp side padding, 8 dp gaps: each card is a small copy of the hero under it, so the row reads as part of the same family rather than a widget of its own.
- **Match card**, 120 × 90 dp, Radii.tile, no shadow. A 24 dp ink strip on top: before kick-off the time in labelSmall onInk ("Sat 18:00", "15:00" today, "Sat 21 Nov" beyond six days, "Sat · TBC"); once started the score in scoreXS onInk, then the status in labelSmall onInkVariant ("FT", "Abandoned"; live: a 6 dp live dot and "67'", "HT", "Stopped 67'"). Below, the two clubs' halves (`ClubColors.panels`, so the away side takes its clash colour; no stripes), 2 dp apart, each with the crest 19 on its white Cookie9Sided plate and the code in scoreXS onField. When either half is below the panel-stroke contrast against the page (Fulham, Spurs, Newcastle on dark) the card gets a 1 dp outlineVariant edge. Called off: 60 %. Press scale and ripple; tap → Match centre.
- **Notice card**, same height, width to fit (min 120): the eyebrow in the ink strip (labelSmall onInk), the message on card below it in titleSmall onSurface. Not tappable.
- **Matchweek card** at the end, on card: "Matchweek 14" labelLarge onSurfaceVariant and an 18 dp chevron; tap → Matches on that matchweek.
- Opens with the anchor (content.md §3.1) as the first card, flush with the 16 dp margin; the scroll position is kept per matchweek. On a 369 dp phone about 2.8 cards show.
- The row is an index of the matchweek, so it is exempt from the no-repeat rule below: the hero's match also has its card.

**Section order** (content.md §3.3). Games row, the focus card ("Next for Man City", every state, below), your other clubs, **Must watch** (this matchweek's big games, `BigGameCard`, below), **Today's matches ›** (only when matches fall on today's date: one connected block of ScoreLineRows in kick-off order, nothing already shown above), As it stands while a day is live, **News ›**, **Table ›**, footer. The games row already lists the matchweek's results, live games and fixtures, so Today has no separate Matchweek, Results or Live now section; Golden Boot and Player of the Month live in Table › Players. One heading per thing: no "Today" or "Later today" day labels on this screen.

**Matchweek N, Results and Table: built from shared parts.** They add no shapes or colours of their own; every list is a connected block (`groupShape`: 24 dp outer corners, 6 dp inner, 2 dp apart):
- **Big game** (`BigGameCard`): the pre-match card's form. An ink strip (32/32/8/8) with "Big game · 8th v 1st" in labelMedium volt over "Sun 7 Dec · 22:00" in titleMedium onInk and the bell; under it, 4 dp apart, the two clubs' panels (`ClubColors.panels`, home bottom-start and away bottom-end corners 32), each with the crest 32 on its plate, the short name in titleMedium, "8th · 19 pts" and the last five. The card carries no all-time H2H bar.
- **Fixtures and results: one row for both** (`MirrorRow`; the colour lives in the games row). On card, each day one connected block in kick-off order. A row: the home club's short name (bodyLarge Medium, autosized to 12 sp, right-aligned) and crest 24 on the left; a 64 dp middle column with the score in scoreS (the shared score bug) or the kick-off on a well chip in scoreXS ("18:00", "TBC", "P–P"); the away crest and name on the right. Results add a second line: each side's scorers under its name (bodySmall onSurfaceVariant, wrapping, aligned with the name) and, under the score, a 28 dp well play button when highlights exist; while live the minute in live red; "Abandoned" when it applies. After FT the loser's name drops to Normal onSurfaceVariant. A followed club's row is followTint with a 3 dp edge bar in its data colour. In S1 the next match day is open and "n more this matchweek" expands the rest.
- **Table** (`RaceRow`, A and T): one connected block, the leader as its first row. Each row: position in scoreS, crest 24, short name in titleSmall with "Leader" / "4 behind" (title race) or "13 played · GD +3" in labelMedium caption and the ▲▼ move, a live chip while that club plays, the points in scoreM. In the title race a 5 dp bar under the name shows the points from 3 below the lowest to the leader's: primary for the leader, the club's data colour for a followed club, onSurfaceVariant 55 % otherwise. A followed club's row is followTint. No P / GD / Pts column header. **No match appears twice on the screen:** the hero match is excluded from every later section, and the Big game match is excluded from the row list.

**Lean card, every state.** One structure: the top block (the ink strip before kick-off, the scoreboard from kick-off), the two colour panels (before kick-off), then **one fact**. S0 and S1: the last-5 form row. S2: the stakes tile, else form. S3: one row "Man City XI · 2 changes ›" (→ Line-ups). Postponed: the reason row. Live and half-time: the scoreboard, its bar (the wave and the Now line; "Back about 02:31") and the As it stands tile. Full time (S7, S8): the scoreboard with no result bar, then one pair of equal-height tiles with their content centred — Highlights (volt play button, "Highlights", "Watch") and Table (position with its move, "26 pts · after Wed 3 Dec") — or the one that exists, full width as a row. Abandoned: the scoreboard and its bar. Folded (the strip and the live compact forms): the ScoreLineRow, 24 dp corners; tap opens the match. Not on the card: top scorer, referee, line-ups time, team news, last met, last game, gap to the top, momentum, half-time stats, top performer, xG, next match, ban and injury rows (all in the Match centre).

#### 1. YourClubHero

Width 380, wraps its height (about 364 dp pre-match).

**Header** (`FocusHeader`). Every focus card sits under a `SectionHeader` that names whose match it is: "Next for Man City" (S0–S3, called off), "Man City live" (S4–S6), "Latest for Man City" (S7, S8), "Big game" on the no-club hero; no action (the card itself opens the match; the games row's last card opens the matchweek). 20 dp above the first card's header (24 for later cards), so the card stands clearly apart from the games row.

**S1 on a followed club's card: feature + pair** (`PreMatchUi`). The strip and the facts are drawn from parts, not sentences:
- **Strip** (ink, 32/32/8/8): the kick-off in titleMedium onInk ("Sun 6 Dec · 01:30", "Tomorrow · 01:30"), the channel under it in labelMedium onInkVariant with a 14 dp `tv` icon, and the countdown "in 2 days" as a volt pill (labelLarge onVolt, 12 × 5 padding) on the right, only from two days out. No "v Brentford (A) · Matchweek 14" line: the panels and the header say it.
- **Panels** (crest plate, name, "6th · 21 pts").
- **Facts card** (card, 8/8/32/32, 12 dp sides, 14 top): both clubs' last five as 18 dp pills, home left and away right, "Last 5" in labelSmall caption between them; then, 8 dp apart on well tiles (20 dp corners, 14 dp padding):
  - the **top scorer** as one wide tile: his 48 dp face with a 13 dp club crest on a circle at its corner, "Top scorer" (labelSmall caption) over the surname (titleMedium), "Doubtful 75%" / "Out" under it when FPL flags him; the goals in scoreM with "goals" under it on the right;
  - **last met** and **last game** side by side, equal heights, each centred: label (labelSmall caption), crest 18 · score in scoreM · crest 18, then "May 2026" or "Won · Thu 3 Dec" (the result word in win/draw/loss, SemiBold). "Reverse fixture" when it was this season; "Head to head · First Premier League meeting" when they never met. One tile alone takes the full width.
  - the **team-news row**: club crest 16, "Team news" (titleSmall), then a win-coloured check and "No absences", or the groups under the title in bodySmall; chevron; tap → Preview, team news.
  - Any other S1 line (a ban warning, the no-match eyebrow line) follows as a plain fact line.

**Live, half-time and full time** (`InMatchUi`). The ink strip and the two tall club panels become one compact scoreboard (about 140 dp instead of about 280):
- **Scoreboard** (32/32/8/8): the two clubs' colour halves (`ClubColors.panels`, no stripes, no stroke), each with the crest 24 on its plate, the short name in titleMedium (autosized; red-card marks beside it) and the scorers in labelSmall, home aligned left and away right; between them an 88 dp ink column with the score in scoreL (rolling) and the state chip (live minute with "+4", "HT", "FT", "Abandoned").
- **Bar** (ink, 8 dp corners), when there is something to say: while live the progress wave, then the bar line in bodySmall onInk: the Now line ("⚡ Haaland scores · 61'"), "Back about 21:02", "Win · HT 1–0", "Win · FT yesterday" (the result word SemiBold, volt for a win).
- **Facts** (card, 8/8/32/32, 10 dp padding, 6 dp gaps, well tiles with 16 dp corners and 12 × 14 padding):
  - live: **as it stands** as the feature tile ("As it stands" over "Man City go top" / "up to 3rd" / "down to 12th" / "Still 2nd", the position in scoreM with a win/loss arrow); late and close, two outcome chips under it ("City goal · 1st ▲1", "Brentford goal · 3rd ▼1"); then **momentum** as ten segments in the clubs' data colours with "Man City on top".
  - half-time: the **first-half stats** tile (xG, on target, possession: home value · label · away value over a split bar), then as it stands, then off injured as a plain row.
  - full time: the **highlights** as a compact row (84 × 48 thumbnail with a volt play button, "Highlights", the score), the **player tile** (top performer / top rated / top scorer: face with club crest, label over name, detail on the right), **table** and **xG** as a pair, bans and off injured as rows, then **Next: Sunderland (H)** with the date, tap → that match.
- No key-player cut-out on these cards: the scorers are on the halves and the player has his tile.

**Which match.** The main club's (Alerts, 3.10) live match. Otherwise its last match, if full time was under 18 h ago. Otherwise NEXT(main). Kickoff comes from SeasonIndex.
- If two or more followed clubs have matches in that window, the hero becomes a `HorizontalPager` with 6 dp page dots under it, main club first.

**Structure.** Three connected pieces:
- the strip;
- a 4 dp gap;
- two panels.

Corners:
- strip: 32 / 32 / 8 / 8;
- home panel: 8 / 8 / 8 / 32;
- away panel: 8 / 8 / 32 / 8.

**Strip** (ink; 72 dp, or 88 dp when live; horizontal padding 20)

| State | Leading numeral | Middle column (flex, 2 lines) | Trailing |
|---|---|---|---|
| Pre-match | kickoff "16:30", scoreXL volt | titleSmall white "Sun 6 Dec · in 3 days" ("Today · in 42 min" within 24 h); bodySmall onInkVariant ground up to its first comma (MATCHES.ground or NEXT.ground) | BellToggle 48 dp |
| Live | score "2–1", scoreXL white (digit roll) | LiveChip "67'" (MATCH.clock); bodySmall onInkVariant with the latest event: ball glyph + "Saka 71'" or card glyph + "Rice 58'" (EVENTS + resolution) | BellToggle |
| Half-time | score | StatusChip "Half-time" (inkRaised) + bodySmall onInkVariant latest event | BellToggle |
| Full time | score | StatusChip "Full time" + bodySmall "HT 1–0" (MATCHES.halfTimeScore) | none |
| Postponed | — | StatusChip "Postponed" + original date | none |

- **Live only:** a `LinearWavyProgressIndicator` runs along the strip's bottom inside the padding: 340 × 12 dp, volt, track inkRaised, progress = min(minute, 90) / 90, flat at HT. The strip height includes it.
- **BellToggle:** tap toggles alerts for this match. Long-press opens a menu: "Mute this match", "Alert settings" (→ Alerts).

**Panels** (two, each 188 dp wide, 4 dp seam)
- Fill: field with the clash rule and stripes.
- Padding 16. Home content is start-aligned and away content end-aligned. Both panels take the taller panel's height.

Top to bottom:
1. Crest plate 56 dp (crest 40) at the outer edge (BADGE).
2. 12 dp gap. Short name in titleLarge onField, autoSize 22 → 16, 1 line (TEAMS + curated table).
3. labelMedium onField 80%: "11th · 18 pts" (STANDINGS.overall.position, points).
   - At full time, once STANDINGS `played` has gone up, it reads "Up to 9th ▲2", "Down to 12th ▼1" or "Stay 1st" (derived from the kick-off snapshot). The arrow is in win or loss colour on a white 16% Pill.
4. 8 dp gap. FormPills: 5 × 16 dp, 3 dp gaps, oldest to newest, newest with a 1.5 dp white ring (TEAMFORM.form[], take 5).
5. 12 dp gap. **Key-player zone**, 124 dp tall, full panel width:
   - Arch halo (106 dp wide) and a cut-out L (88×112), bottom-flush and centred;
   - a LowerThirdPlate: Pill 34 dp, ink 88%, 3 dp `ring`-colour leading edge, 8 dp side insets, bottom 8. It overlaps the shoulders by 26 dp.

Key-player choice and plate text:

| State | Player | Plate |
|---|---|---|
| Pre-match | Club's top scorer: first row of PLAYER_LB(goals, 100) whose currentTeam = club, with goals > 0 | "Son" labelLarge white + "7" scoreS volt + ball glyph |
| Pre-match, no scorer | Captain from LINEUPS of the club's latest match (CLUB_FORM.form[0].matchId), `isCaptain` | "Romero" + Gem 16 |
| Line-ups out (LINEUPS has players) | The top scorer if in the XI, otherwise the captain | as above |
| Live or FT, side has scored | That side's most recent scorer (EVENTS.goals + resolution) | "Saka 63' 71'" (minutes in scoreXS volt) |
| Live or FT, side has not scored | Captain from this match's LINEUPS | "xG 0.42 · 5 shots" (MSTATS.expectedGoals, totalScoringAtt) |

If no player can be resolved, the zone collapses and the panel ends after the form pills. Height wraps; there is never an empty zone.

Total: 16 + 56 + 12 + 28 + 16 + 8 + 16 + 12 + 124 = 288 dp panels, plus 72 dp strip and 4 dp gap, about 364 dp.

**Other hero states**
- **No followed club:** the hero shows this matchweek's Big game (lowest sum of STANDINGS positions among unplayed matches). The strip eyebrow reads "Big game · 1st v 2nd" in labelMedium volt above the date. Below the hero: a FilledTonalButton "Choose your club" → Alerts.
- **Club idle** (no match within 14 days; international break): the hero shows its last result in the FT state. The strip middle line reads "Next · Sat 12 Dec v Chelsea" (NEXT).

**Data:** STANDINGS, TEAMFORM, NEXT, SeasonIndex, MATCH and EVENTS (live and FT), LINEUPS, MSTATS (live and FT), PLAYER_LB(goals, 100), IMG_CUTOUT, BADGE.

#### 2. Live now

Hidden when no other match is live.
- SectionHeader "Live now" with a LiveDot and a liveContainer count.
- `HorizontalUncontainedCarousel` (itemWidth 264, spacing 8) of **LiveCards** (ink, 264 × 140, radius 28, padding 16):
  - Row 1: LiveChip "67'" or StatusChip "HT".
  - Rows 2–3: crest plate 28 + titleSmall white short name (autoSize 15 → 13) + scoreM white, right-aligned.
  - Row 4: bodySmall onInkVariant with the latest event: glyph + "Saka 71'".
  - Bottom: a 232 × 10 dp wavy indicator in volt.
- Data: MATCHES (current matchweek) and EVENTS (per live match, 30 s while visible).

#### 3. Results

Hidden when nothing finished in the last 36 h.
- SectionHeader "Results", trailing caption "Wed 2 Dec".
- `HorizontalUncontainedCarousel` (itemWidth 280, spacing 8) of **ResultCards**, newest first. 280 × 204 dp, radius 28, padding 16:
  - Fill: the winner's field, or ink for a draw.
  - Row 1: "FT" labelMedium + "HT 1–0" labelMedium at 70%.
  - Rows 2–3 (40 dp each): crest plate 32 (crest 24), 10 dp, short name titleMedium onField (autoSize 18 → 14, 1 line), score scoreL right-aligned. The losing row is at 70% opacity.
  - Row 4: scorers in bodySmall, one line per side ("Saka 63' 71'", "(pen)", "(og)" from goalType), then "+n".
  - Footer well (onField 12% fill, radius 20, 44 dp): "xG 1.84 – 0.62" in scoreXS (MSTATS.expectedGoals) and a 120 × 24 dp momentum sparkline (MOMENTUM.predictions, home up / away down, onField at 100% / 55%).
  - The footer is hidden for matches without MSTATS or MOMENTUM; the card then wraps.
- Data: MATCHES, EVENTS + resolution, MSTATS, MOMENTUM (all cached forever after FT).

#### 4. Matchweek N

- SectionHeader "Matchweek 14", subtitle "4 played · 6 to come" (MATCHES.period counts), trailing "All" → Matches(14).

**BigGameCard** (volt, radius 28, padding 20, about 380 × 236)
- Shown when the unplayed match (excluding the hero's) with the lowest combined STANDINGS position has both clubs in the top 8.
- Burst decoration: voltDeep, 200 dp, anchored at the top-right corner and bleeding off it.
- Row 1: eyebrow labelMedium onVolt 70% "Saturday 5 Dec · Big game"; kickoff in scoreL onVolt, right-aligned.
- Row 2: columns 146 | 48 | 146.
  - Each side: crest plate 64 (crest 48), then the short name centred in titleMedium onVolt (autoSize 18 → 14, max 2 lines), then "6th" labelMedium onVolt 70%.
  - Centre: "v" in bodyMedium.
- Row 3: voltDeep well (radius 20, 56 dp, padding 12).
  - FormPills (14 dp) on each side (TEAMFORM).
  - Centre: a 72 × 6 dp three-segment H2H bar (onVolt 100% / 35% / 70% for home wins / draws / away wins) with counts in score2XS above each segment and "All-time" labelSmall below (H2H, home perspective).
- BellToggle 40 dp, top-right over the Burst (ink-filled when on).

**Fixture rows.** Then up to 5 ScoreLineRows for the remaining unplayed or live matches, grouped by day (day header in titleSmall: "Today", "Saturday 5 Dec").

**Data:** MATCHES, STANDINGS, TEAMFORM, H2H.

#### 5. Table snapshot

- SectionHeader "Title race" when the main club is in the top 5 or none is followed; otherwise "Around Spurs". Trailing "Table".
- **Leader row** (72 dp, radius 24):
  - fill primary in light, primaryContainer in dark;
  - Sunny 40 dp volt with "1" in scoreS onVolt;
  - crest plate 40;
  - short name titleMedium (onPrimary / onPrimaryContainer);
  - "13 played · GD +10" bodySmall at 80%;
  - points in scoreL, right-aligned.
- Then a grouped card of TableRow.Compact (52 dp): rows 2–4, or p−2 … p+2 for "Around".
  - Columns: position scoreXS, movement arrow, crest 24, name bodyLarge Medium, FormPills 14 dp, a gap chip "−4" (well Pill, scoreXS), points scoreM.
  - The followed club's row uses followTint + 3 dp edge bar.
- Data: STANDINGS, MW_STANDINGS(N−1), TEAMFORM.

#### 6. Golden Boot

- SectionHeader "Golden Boot", trailing "Stats".
- Podium (4.3) of PLAYER_LB(goals, 3). Unit label "goals".

#### 7. Player of the Month

Shown while today is no later than the last day of the month after the latest AWARDS `date`.
- **AwardCard** (club field, 380 × 156, radius 28, padding 20):
  - Clover4Leaf 40 dp volt badge with `emoji_events` onVolt;
  - labelMedium onField 80% "Player of the Month · November" (month from `date`);
  - full name titleLarge onField (autoSize 22 → 18, 2 lines);
  - crest plate 24 + short name labelLarge;
  - cut-out XL bottom-right on an Arch halo, bottom-flush.
- When `manager_awards` has the same `date`: a bottom strip (40 dp, field darkened 15%) reading "Manager · Fabian Hürzeler · Brighton" with crest 20. No photo.

#### 8. News

- SectionHeader "News", trailing "More" → News.
- One NewsHero, then two NewsRows.
- Source: CONTENT text `references=SDP_FOOTBALL_TEAM:{main}`, pageSize 3, topped up from `tagNames=News` when fewer than 3 come back.

**Footer.** labelSmall caption, centred: "Updated 19:42 · Data: Premier League".

**States**
- First load: the hero skeleton (ink strip plus two field-tinted panels with plate circles) and section skeletons.
- Refresh: `PullToRefreshBox`.
- Per-section ErrorCards.
- No cache and no network: a full EmptyState "Can't reach the Premier League" with Retry.

**Dark mode.** The strip uses ink #2B1868. Panels are unchanged; Spurs, Newcastle and Fulham panels carry the 14% stroke. Rows sit on #221F2A with plated crests. The volt card stays volt.

### 3.2 Matches

**One selector row.** There is no All / My clubs / Live row: "My clubs" is a star `IconButton` in the top bar (Material Symbols `star`, filled and primary when on; disabled with no followed club), and Live needs no filter. The selected matchweek token carries its dates under the number in 9 sp ("5–7 Dec"; "5 Dec" for one day; the first day when a matchweek spans two months), so the page has no subtitle. **Big games lead their day**: each day group opens with its big games as `BigGameCard`s (the BigGames rule, positions from the league table), then the rest as ScoreLineRows.

**Live markers.** One live signal per match on this page: the row's minute in volt in its ink column. No dot on the matchweek tokens, the "Live n" filter chip or the day header ("Today", not "Today · 1 live"); the floating nav's live dot shows only on a tab you are not on.

**Purpose.** Browse any matchweek fast.

**Top bar**
- Title "Matchweek 14".
- Subtitle "Fri 4 – Mon 7 Dec · 6 of 10 played", or "2 live now" while live: min and max MATCHES.kickoff, plus a count of `FullTime` periods.
- The default matchweek is CURRENT_MW.

**MatchweekScrubber** (sticky under the bar, 64 dp)
- A `LazyRow` of 38 tokens, 44 × 48 dp with 6 dp gaps, numbers in scoreS. The selection auto-centres.

| Token state | Look |
|---|---|
| Past | well fill, caption numeral |
| Current (CURRENT_MW) | volt fill, onVolt |
| Selected | ink fill, white numeral, widened to 56 dp |
| Future | 1 dp outlineVariant ring |
| Live | a 6 dp live dot above the numeral |

- The scrubber is synced with a `HorizontalPager` of 38 pages: swiping moves the selection and tapping a token scrolls the pager.

**Filter.** A connected ButtonGroup (40 dp): "All" | "My clubs" | "Live 3".
- "Live" exists only while matches are live.
- "My clubs" is disabled with a `PlainTooltip` "Follow a club in Alerts" when none is followed.

**Page content**
1. **Matchweek in numbers** (shown once at least one match is FT): a row of three equal tiles (about 121 × 84 dp, 8 dp gaps, card fill, radius 20).
   - "27" scoreL + "goals · 2.7 a game" labelSmall.
   - Biggest win: two crests 20 + "0–4" scoreL.
   - "3" scoreL + "red cards".
   - Derived from MATCHES.
   - Before kick-off of the first match, the strip is a single tile instead: "Starts Fri 4 Dec, 20:00".
2. **Day groups:** day header titleSmall ("Saturday 5 Dec") + bodySmall caption "6 matches", then a grouped card of **ScoreLineRows** (4.2).
3. **Past pages only:** a footer link "Table after matchweek 13" → `table?after=13`.

**States**
- Per-page skeleton (3 groups) and ErrorCard.
- "My clubs" empty: EmptyState "No Arsenal match in matchweek 14 · next: Sat 13 Dec" with a "Go to matchweek 15" tonal button.
- Polling: the current page refreshes every 30 s while matches are live.

**Dark mode.** Live rows use liveContainer at 50%; followTint is #2C2150.

### 3.3 Table

**Top bar.** Title "Table", no subtitle. Pinned under it, a full-width connected ButtonGroup **Standings | Players | Clubs** (Stats is part of this page; Players and Clubs are 3.4 without their own top bar). The time machine is the `history` action; open, an ink card above the rows reads "‹  After matchweek 9  ›  ×" (no second floating bar). There is no floating mini row for the main club.

**Controls.** None: there is no Overall · Home · Away · Before today chip strip; Standings is the overall table (as it stands inside a day window), straight under the column header.
- These switch between STANDINGS `overall`, `home` and `away`, each sorted by its own `position`.
- Rows reorder with `animateItem`.

**Header row** (32 dp, labelSmall caption, sticky): "#", "Club", "P", "GD", "Pts".

**TableRow** (60 dp), in three grouped cards with 8 dp gaps: rows 1–4, 5–17, 18–20.

| Part | Width (dp) | Content |
|---|---|---|
| Zone bar | 4 | Rounded bar: zoneUcl for 1–4, zoneRelegation for 18–20 |
| Gap | 8 | |
| Position | 24 | scoreXS centred. The leader's position sits in a Sunny 28 dp volt badge |
| Movement | 16 | ▲ / ▼ / • in win / loss / draw colour, from MW_STANDINGS(N−1) |
| Gap | 8 | |
| Crest | 24 | |
| Gap | 10 | |
| Name column | flex (≈178) | Short name bodyLarge Medium; under it FormPills 16 dp × 5 (TEAMFORM). In Home/Away mode the pills are replaced by the record "6-1-0" in labelMedium caption |
| P | 24 | scoreXS caption |
| GD | 36 | scoreXS onSurfaceVariant, signed |
| Pts | 36 | scoreM onSurface |
| End padding | 12 | |

- Followed clubs: followTint + 3 dp data-colour edge bar (in place of the zone bar's 8 dp gap).
- A club playing right now gets a live dot after its name and a liveContainer score chip "1–0" in place of its form pills (MATCHES).

**Tap to expand** (60 → 168 dp, `animateContentSize`, bottom corners morph):
- A row of three scoreM figures with labelSmall captions: "9-3-1" W-D-L, "28–12" GF–GA, and the gap to the leader.
- "Home 6-1-0 · 19 pts" and "Away 3-2-1 · 11 pts" in bodyMedium (STANDINGS splits).
- The next fixture as a mini ScoreLineRow with bell (TEAMFORM.next).
- A FilledTonalButton "Open Arsenal" → Club page.

**Time machine**
- A `HorizontalFloatingToolbar` (ink), bottom-centre, 16 dp above the nav bar:
  - "‹" IconButton | "After MW 13" labelLarge white | "›" IconButton;
  - the trailing `history` toggle shows or hides it.
- Stepping loads MW_STANDINGS(N), cached forever, and rows animate.
- If the payload lacks home and away splits, "Home" and "Away" disable with a PlainTooltip "Not available for past matchweeks".
- Deep entry: `table?after=N` from Matches.

**Legend** (below the last group): dot + "Champions League places", dot + "Relegation".

**Points race card** (below the legend; 380 dp wide, radius 28, padding 16)
- Title "Points race" titleMedium.
- Chart 348 × 220 dp: x = matchweek 1…N, y = cumulative points (MW_STANDINGS(1…N).overall.points; fetched lazily when the card first enters the viewport).
- All 20 clubs are drawn as 1 dp outlineVariant lines.
- Highlighted clubs are 2.5 dp lines in their data colour, each ending in a crest 18 dp:
  - by default the leader and the main club;
  - up to 3 highlights in total;
  - end crests are nudged to be at least 20 dp apart vertically, with a 1 dp leader line when moved.
- Below the chart: a scrollable FilterChip row of 20 crest chips toggles highlights.
- Axis: x ticks every 5 matchweeks; y labels at 0 and at the max, rounded to 10 (score2XS caption).

**States.** Skeleton of 20 rows; ErrorCard with cache. Before matchweek 1, rows appear in API order with zeros and the subtitle reads "Season starts Fri 14 Aug" (MATCHES(1) earliest kickoff).

**Dark mode.** Zone colours use the dark column; crests sit on plates.

### 3.4 Stats

**Where.** The Players and Clubs views of Table (3.3). Under the page's switch, a horizontally scrolling row of single-select FilterChips (32 dp). Players: the board (podium, rows), then Player of the Month.

#### Players

1. **Player of the Month** (hidden when AWARDS is empty)
   - `HorizontalUncontainedCarousel` (itemWidth 300, spacing 8) of compact AwardCards (300 × 156), newest month first, from `player_awards`.
   - A manager award of the same `date` appears as the card's bottom strip (name + crest 20, no photo).
2. **Chips:** Goals, Assists, Clean sheets, Yellow cards, Red cards. These map to PLAYER_LB `_sort` keys `goals`, `goal_assists`, `clean_sheets`, `yellow_cards`, `total_red_cards`, fetched with `_limit=25`.
3. **Podium** (4.3) for ranks 1–3. Unit labels: "goals", "assists", "clean sheets", "yellows", "reds". Ties share a rank ("=2").
   - Hidden when fewer than 3 players have a value above 0. The list then starts at 1.
4. **LeaderRows** for ranks 4–25 in one grouped card (64 dp each):
   - rank scoreXS caption ("=4" when tied);
   - PlayerAvatar 40;
   - name titleSmall (autoSize 15 → 13);
   - second line: crest 16 + short name bodySmall + flag 18×12 (playerMetadata.country.isoCode);
   - a 4 dp StatBar under the text, width ∝ value ÷ leader value, in the club's data colour;
   - value scoreM, right-aligned;
   - secondary labelSmall caption under the value:

     | Board | Secondary |
     |---|---|
     | Goals | "1 every 86'" (timePlayed ÷ goals) |
     | Every other board | "13 apps · 1,160'" (appearances, timePlayed) |

   - A final row "Show top 50" reloads with `_limit=50`.

#### Clubs

Data: CLUB_LB, one call, sorted on the client.

- **Chips:**

  | Chip | Key | Sort |
  |---|---|---|
  | Goals | `goals` | descending |
  | xG | `expectedGoals` | descending |
  | Shots | `totalShots` | descending |
  | Possession | `possessionPercentage` | descending |
  | Pass accuracy | `passingAccuracy` | descending |
  | Clean sheets | `cleanSheets` | descending |
  | Fewest conceded | `goalsConceded` | ascending |

- **Club podium:** the Podium (4.3) in club mode: three field panels (120 wide; heights 188 / 220 / 176) with a crest plate 64, the value in scoreXL (1st) or scoreL, and the short name in labelLarge onField.
- **ClubLeaderRows** (56 dp): rank, crest 28, name bodyLarge Medium, a 4 dp StatBar in the data colour, value scoreM. The footer caption reads "League average 1.4", computed over 20.
- **Finishing card** (Goals and xG chips only)
  - Title "Goals against xG".
  - 20 rows of 28 dp:
    - crest 16 + abbr (score2XS);
    - a diverging bar from a centre axis (goals − xG; right in win colour, left in loss colour, max half-width 120 dp);
    - value "+2.1" in scoreXS at the bar's end.

**States**
- Podium and row skeletons; ErrorCard.
- An empty board (for example red cards in August): EmptyState "No red cards yet this season".

**Dark mode.** Podium panels keep club colours; rows sit on #221F2A.

### 3.5 Search (`search`)

- Full-screen `SearchBar` (expanded), opened from Stats.
- Searches locally across the 20 clubs (TEAMS) and every squad player (SQUAD × 20, cached 1 d and fetched the first time Search opens). Matching is diacritics-insensitive on name, display and short name.
- Results:
  - clubs first: crest 32 + name;
  - then players (64 dp rows): avatar 48, full name titleSmall, crest 16 + short name + position in bodySmall.
- Recent searches appear as AssistChips (stored locally, last 8).
- Empty query shows the recent chips and the 20 crests in a 5-column grid.

### 3.6 Club page (`club/{teamId}`)

**Header** (immersive; status bar + 272 dp; field fill with stripes and the crest watermark; bottom corners 32)
- Top row: floating back button; on the right a **Follow** `ToggleButton` (40 dp).
  - Off: white 20% fill + `notifications` + "Follow".
  - On: volt + check + "Following", with Circle → Cookie4Sided icon-container morph and haptic.
  - Writes the followed-clubs preference.
- **Left column** (232 dp), at y = 72:
  - crest plate 88 (crest 68);
  - 12 dp gap;
  - full TEAMS `name` in headlineMedium onField (autoSize 28 → 22, max 2 lines);
  - ground in bodyMedium onField 80% (SeasonIndex home-match `ground`, up to the first comma);
  - 12 dp gap;
  - numbers row: position in scoreL + labelMedium suffix ("1st") | points in scoreL + "pts" | FormPills 18 dp (STANDINGS, TEAMFORM).
- **Right side:** the club's top scorer as a cut-out XL, bottom-flush on the header edge at 16 dp from the right, on an Arch halo (PLAYER_LB(goals, 100) filtered by currentTeam). A LowerThirdPlate overlaps its shoulders: "Top scorer · Son 7".
  - Hidden when no club player has a goal. The left column then widens to 348.
- The header renders instantly from cached TEAMS and the palette; it never shows a loading state. Numbers fill in when STANDINGS arrives.

**Sections** (HorizontalFloatingToolbar): Overview `dashboard`, Matches `sports_soccer`, Squad `groups`, News `newspaper`.

#### Overview, top to bottom

The first card in every state with a match (next, match day, line-ups out, live, result, postponed, abandoned) is the app's one match card (`ClubMatchCard`, the BigGameCard skeleton: "Matchweek 14" over the day or the state, the clubs' colour halves with "2nd · 26 pts", the time or the score in the ink column, the bell), with the highlights tile under it after full time; "Season over" keeps its card. After a result, "Next" heads the next match as the same card. The table block's header is "Table ›".

1. **Next match** card (NEXT; kickoff from SeasonIndex)
   - Eyebrow "Next match · Matchweek 15" labelMedium.
   - A ScoreLineRow-large: crest plates 48, names titleMedium, a centre bug with the time in scoreS.
   - "Sat 13 Dec · in 10 days" bodyMedium.
   - All-time H2H bar (H2H, 8 dp, three segments in the two data colours and draw, counts in scoreXS above) with the caption "All-time Premier League".
   - BellToggle 40 at the top-right.
2. **Form**: a FormStrip of 5 FormTiles (68 × 88 dp, 10 dp gaps; CLUB_FORM, newest on the right). Each tile:
   - a 4 dp W/D/L top bar;
   - opponent crest 28;
   - score scoreS;
   - "H"/"A" labelSmall.

   Tap a tile to open that match.
3. **Season numbers**: a 2 × 3 grid of StatTiles (186 × 104 dp, 8 dp gaps, card fill because they sit on the page, radius 20). Each shows a value in scoreL, a label in bodySmall, a rank chip ("3rd" scoreXS on chip; a volt Sunny 24 dp when 1st) computed from CLUB_LB, and an optional sub-value:

   | Tile | Value | Sub-value |
   |---|---|---|
   | Goals | goals | "xG 24.1" |
   | Conceded | goalsConceded | — |
   | Clean sheets | cleanSheets | — |
   | Possession | possessionPercentage, "%" | — |
   | Pass accuracy | passingAccuracy, "%" | — |
   | Shots | totalShots | "per game 14.2" (÷ STANDINGS played) |

   Data: CLUB_STATS.
4. **Season path** card: position by matchweek (MW_STANDINGS(1…N)). 348 × 160 dp:
   - y axis inverted (1 at the top, 20 at the bottom);
   - a 3 dp line in the data colour;
   - zone bands at 6% (zoneUcl for 1–4, zoneRelegation for 18–20);
   - the current position as a 10 dp dot + "1st" scoreXS label.
5. **Home and away**: two connected tiles (188 × 96, card fill, 4 dp seam): "Home" / "Away" labelMedium, "6-1-0" scoreL, "19 pts · 2nd" bodySmall (STANDINGS home/away, including their own `position`).
6. **Top performers**: `HorizontalUncontainedCarousel` (itemWidth 172, spacing 8) of PlayerCutoutPanels (172 × 216):
   - top scorer (PLAYER_LB goals), top assister (goal_assists), most clean sheets (clean_sheets), each filtered by currentTeam = club;
   - category label labelMedium, value scoreXL, surname plate;
   - categories with a value of 0, or no club player in the top 100, are skipped.
7. **News**: three NewsRows (CONTENT text `references=SDP_FOOTBALL_TEAM:{t}`, pageSize 3) and "More" → this club's News section.

#### Matches section

- ButtonGroup "Fixtures" | "Results" (Fixtures by default; Results by default after the season's last match).
- The season from SeasonIndex filtered to the club, grouped by month (titleSmall headers).
- ScoreLineRows; result rows get a 4 dp W/D/L leading bar; the next match row gets followTint.

#### Squad section (SQUAD)

- Groups: Goalkeepers, Defenders, Midfielders, Forwards. Each header shows its count ("Defenders · 9").
- Two-column grid of **SquadCards**, 186 × 148, radius 20, club field, padding 12:
  - shirt number scoreL onField at 60%, top-left;
  - bottom-left text column (104 dp): first name bodySmall onField 80%, surname titleSmall onField (autoSize 15 → 12, 2 lines), and a flag 18×12 + age bodySmall;
  - cut-out M (66 × 84), bottom-right and bottom-flush, on an Arch halo;
  - an "On loan" chip (white 16% Pill, labelSmall) at the top-right when `loan` is set.

  Tap a card to open the Player page.

#### News section

CONTENT text and video with `references=SDP_FOOTBALL_TEAM:{t}`, pageSize 20: NewsRows, with video rows marked by the play medallion.

**States.** Overview cards load independently, each with its own skeleton and ErrorCard. The Squad section shows a skeleton grid. An empty Fixtures list (season over) shows EmptyState "Season complete".

**Dark mode.** The header is unchanged (with the 14% stroke for Spurs, Newcastle and Fulham). Tiles on the page are #221F2A; tiles inside cards are #2C2934.

### 3.7 Player page (`player/{playerId}`)

**Header** (immersive; status bar + 280 dp; current-club field with stripes; bottom corners 32)
- **Right:**
  - the shirt-number watermark (168 sp, onField 12%), right-aligned, top at 56 dp;
  - an Arch halo 120 × 140;
  - a cut-out XL (96 × 122), bottom-flush at 16 dp from the right. The head may break 12 dp above the halo.
  - This is the shared element from the screen you came from.
- **Left column** (252 dp), at y = 72:
  - first name in titleMedium onField 80% (Regular);
  - surname in headlineLarge onField (autoSize 32 → 24, max 2 lines);
  - 8 dp gap;
  - chips (white 16% Pills, labelLarge): position (`extendedPosition.realPosition`, else `position`) and "#9" (shirtNum);
  - flag 24×16 + demonym bodyMedium;
  - crest plate 24 + club short name labelLarge (tap → Club).
- Data: PLAYER (first profile), SQUAD for `joinedClub` and `loan`.
- The header renders instantly from navigation arguments (name, shirt number, club id).

**Body** (single scroll, no sections)

1. **BioStrip:** four connected tiles (92 × 72, card fill, 4 dp gaps, outer radius 20, inner 6):

   | Tile | Value |
   |---|---|
   | Age | scoreM, from birth |
   | Height | "187" scoreM + "cm" labelSmall |
   | Foot | titleSmall "Left" (preferredFoot) |
   | Joined | year scoreM (SQUAD dates.joinedClub) |

   A tile without data is dropped and the rest stretch.
2. **Season card** (PSTATS). Title "This season" titleMedium.
   - **Outfield:** two hero tiles (170 × 120, well, 8 dp gap):
     - Goals scoreXL with "xG 6.42" bodySmall below and a delta chip "+1.6" (goals − expectedGoals; win colour when positive, loss when negative);
     - Assists scoreXL with "xA 3.10" and its delta chip.
   - **Goalkeeper:** Clean sheets and Saves (savesMade) as the hero tiles.
   - Then four small tiles (81 × 72, well, 8 dp gaps): Apps (appearances), Minutes ("1,034", timePlayed), "Min per goal" (outfield) or "Min per clean sheet" (keeper), "G + A".
   - **Rank chips** (AssistChips) under the tiles, only where he is in PLAYER_LB(k, 100): "2nd in the Golden Boot race", "5th for assists", "1st for clean sheets".
   - Missing PSTATS: EmptyState "No Premier League minutes this season" in place of the card.
3. **Recent matches** (PMATCHES, newest first, five rows, then "Show all"): 56 dp rows with date bodySmall, opponent crest 24 + short name, "H"/"A", score scoreS, W/D/L pill. Tap → Match.
4. **Career** (CAREER): a grouped list, newest first. Each row:
   - crest 24 (BADGE when the club id resolves to a PL badge; otherwise a Cookie9Sided well plate with 2-letter initials);
   - club titleSmall, competition bodySmall;
   - season span scoreXS;
   - appearances and goals ("98 · 41", scoreS) when the feed provides them.

**Dark mode.** Header unchanged. Page tiles #221F2A; tiles inside the Season card #2C2934.

### 3.8 Match centre (`match/{id}`)

**Theme.** Follows the system theme. The page surface is tinted 4% (light) or 7% (dark) toward the home field, using the `seededDarkScheme` approach extended to light.

#### Header (MatchHeader)

Immersive, full-bleed (412 dp). It wraps its height: about status bar + 300 dp pre-match and status bar + 330 dp with scorers.
- **Background:** left half home field, right half away field (clash rule), each with its own masked stripes. The vertical seam is hard, with no gap.
- **Top row** (56 dp):
  - floating back button;
  - centred on the seam, an ink Pill (28 dp, labelMedium onInk): "Matchweek 14 · Sun 6 Dec" (MATCH.matchWeek; date from SeasonIndex).
- **Main row:** three fixed columns, 128 | 124 | 128 dp, inside 16 dp margins. Because the columns are fixed, the score can never touch a name.
- **Side columns** (home and away, centred content):
  1. Crest plate 72 (crest 56).
  2. 8 dp gap. Short name in titleMedium onField (autoSize 18 → 14, max 2 lines, width 128).
  3. 4 dp gap. "3rd · 30 pts" labelMedium onField 80% (STANDINGS).
  4. 12 dp gap. **Event lines** (bodySmall Medium onField, centred, up to 4 lines then "+2 more", one per player):
     - goals: ball glyph 12 + "Saka 23', 67'" with "(pen)" / "(og)" from goalType; own goals are listed under the benefiting side;
     - red cards: red-card glyph + "Rice 58'".
     - Source: EVENTS + resolution.
- **ScoreBlock** (centre column; ink, radius 28, 124 dp wide, padding 12, wraps its height, top-aligned with the crest plates):

| State | Top | Main | Below |
|---|---|---|---|
| Pre-match | StatusChip "Sun 6 Dec" (inkRaised) | kickoff "16:30" scoreXL volt (autoSize 48 → 40) | "in 3 days" labelSmall onInkVariant |
| Live | LiveChip "67'" (MATCH.clock) | score scoreHero white (autoSize 64 → 48, digit roll) | "HT 1–0" labelSmall once past HT; then a `LinearWavyProgressIndicator` 100 × 10, volt on inkRaised, momentum-driven amplitude (1.7) |
| Half-time | StatusChip "Half-time" volt text | score | wave flat |
| Full time | StatusChip "Full time" volt text | score | "HT 1–0" |
| Postponed | StatusChip "Postponed" | original kickoff time, scoreL onInkVariant, struck through | — |

- **Info band:** an ink band (44 dp, full width, the header's bottom corners 32). Centred labelMedium onInkVariant with 16 dp icons:
  - `stadium` ground (to the first comma) · `groups` "60,187" · `sports` "Michael Oliver";
  - sources: MATCH.ground, MATCH.attendance (shown only when > 0), OFFICIALS referee;
  - absent parts are dropped with their separators.
- **Collapsed bar** (64 dp, ink): crest 24, abbr scoreXS, score scoreS, abbr, crest 24, LiveChip or StatusChip.
- **Goal celebration** (screen visible, score increases): ScoreBlock digit roll; the scoring side's crest plate SoftBoom morph; a 2 dp volt ring flashes around that half for 600 ms; `Confirm` haptic.

#### Sections (HorizontalFloatingToolbar)

| State (MATCH.period) | Sections | FAB slot |
|---|---|---|
| PreMatch | Preview `info` · Line-ups `groups` | BellToggle |
| FirstHalf, HalfTime, SecondHalf | Live `bolt` · Stats `bar_chart` · Line-ups · Commentary `chat` | BellToggle |
| FullTime | Summary `summarize` · Stats · Line-ups · Commentary | none |
| Postponed or abandoned | Preview only | none |

The `section` argument overrides the default (the first section).

#### Live and Summary

1. **MomentumChart card** (MOMENTUM). Hidden when `predictions` is empty.
   - Header row: "Momentum" titleMedium; legend of crest 16 + short name labelMedium for home, then away.
   - **Chart** (348 × 196):

     | Band | Height (dp) |
     |---|---|
     | Home marker band | 24 |
     | Home bars | 64 |
     | Away bars | 64 |
     | Away marker band | 24 |
     | Axis-label row | 20 |

   - **Bars:** one per prediction minute, value = Home − Away.
     - Bars go up in the home data colour or down in the away data colour.
     - Height ∝ |value| ÷ the match's max |value| × 64. Pill-ended, width = 0.7 × slot.
     - The two halves are separate blocks with a 6 dp gap; each block's length includes its stoppage time (`matchDetails.period[]`).
   - **Goal markers:**
     - SoftBurst 18 dp in the scoring side's data colour with a white ball glyph, centred on the goal minute in that side's band (own goals go on the benefiting side).
     - A marker whose centre is within 20 dp of the previous one in the same band moves to a second lane (the band grows to 44 dp only when needed). A third collision merges into a single SoftBurst carrying the count ("3").
     - Red cards: 8 × 11 dp redCard rects, placed the same way.
   - **Text:** none inside the plot. Axis labels "0'", "HT", "90'" only.
   - **Tooltip:** tapping a marker shows a `PlainTooltip` "Saka 63' · assist Ødegaard" (EVENTS + resolution).
   - **Live:** a 2 dp live-red "now" line with a 6 dp dot at the current minute; nothing is drawn after it.
2. **Key stats card:** four StatRows: xG, Possession, Shots (on target, as "13 (5)"), Corners (MSTATS). Trailing TextButton "All stats" → Stats.
3. **Key moments.** Data: EVENTS for content, TIMELINE for exact order (by seconds), MATCH for period changes.
   - **Layout:** a single column over a 2 dp outlineVariant spine at x = 26 dp. Each event starts with a minute bubble on the spine: well Pill 48 × 24, scoreXS "90+4'". The event body is 320 dp wide, starting at x = 60.
   - **GoalBanner** (320 × 96, radius 24, fill = benefiting side's field, clip):
     - cut-out M (66 × 84), bottom-flush in a 76 dp leading zone on an Arch halo;
     - text column: full name titleMedium onField (autoSize 18 → 15, 2 lines); "Assist Martin Ødegaard", "Penalty" or "Own goal" bodySmall onField 80%;
     - trailing: running-score chip, an ink Pill with scoreS white "2–1" (volt fill with onVolt text when the followed club scored).
   - **CardRow** (56 dp, card fill):
     - avatar 40 with a card-glyph badge at the bottom-right;
     - initialled name titleSmall;
     - "Yellow card" / "Second yellow" (a second yellow for the same player, derived) / "Red card" in bodySmall;
     - crest 20 trailing.
   - **SubRow** (56 dp):
     - incoming avatar 40 overlapping the outgoing avatar 32 at 60%;
     - "On Q. Timber" titleSmall with an up arrow (win);
     - "Off Y. Pino" bodySmall with a down arrow (loss);
     - crest 20.
   - Consecutive Card and Sub rows form a grouped card (outer 24 / inner 6, 2 dp gaps).
   - **Period chips,** centred across the full width, well Pill 32 dp labelMedium: "Kick-off", "Half-time · 1–0", "Full time · 2–1".
   - **Order:** newest first while live (new rows enter with `animateItem`); chronological at full time.
4. **Latest commentary** (live only): the 3 newest COMMENTARY entries (CommentaryRow) and a TextButton "All commentary" → Commentary.
5. **Highlights and report** (FT; hidden when empty)
   - `HorizontalMultiBrowseCarousel` (preferredItemWidth 280, height 158) of CONTENT video and text with `references=SDP_FOOTBALL_MATCH:{id}`.
   - Items are photos with the scrim and a title in titleSmall white.
   - Videos get a play medallion (ink Cookie9Sided 44 dp, volt `play_arrow`).
   - Tap → Story sheet.
6. **Head to head** (FT): the compact H2HBar (H2H) with "All-time Premier League · 85 meetings".
7. **Officials card** (OFFICIALS; hidden when empty): referee titleSmall with the `sports` icon; assistants bodyMedium.

#### Stats (MSTATS; 60 s while live; numbers count to new values)

1. **XgDuel card**
   - "Expected goals" labelMedium centred.
   - Home and away `expectedGoals` in scoreXL onSurface at the two ends. The lower value uses onSurfaceVariant. Club colour is never used for text.
   - An 8 dp split bar, 348 wide, proportional, in the two data colours with a 2 dp gap.
   - "2 goals" / "1 goal" bodySmall caption under each end.
2. **PossessionBar card:** a 348 × 44 Pill split by `possessionPercentage` in the data colours.
   - "58%" scoreS inside each segment, in white or #13111A, whichever contrasts more with that segment.
   - Minimum segment 64 dp.
3. **StatRows** in grouped cards, with a titleSmall header inside each card:

   | Group | Rows |
   |---|---|
   | Attack | Shots (`totalScoringAtt`), On target (`ontargetScoringAtt`), Corners (`wonCorners`), Offsides (`totalOffside`) |
   | Passing | Passes (`totalPass`), Pass accuracy (accuratePass ÷ totalPass, %) |
   | Defence and discipline | Saves (`saves`), Fouls (`fkFoulLost`), Yellow cards and Red cards (counted from EVENTS.cards) |

   **StatRow** (52 dp):
   - values scoreS at both ends (leader onSurface, trailer onSurfaceVariant);
   - label bodyMedium onSurfaceVariant centred;
   - under it, twin 6 dp bars growing outward from the centre (max 166 dp each, 16 dp centre gap): the leader at full data colour, the trailer at 40%.

#### Line-ups

Data: LINEUPS, plus MOMENTUM `lineUp[]` for formation places.
- ButtonGroup "Pitch" | "List".
- **Pitch card** (380 × 760, radius 28, pitch gradient and markings)
  - Home in the bottom half attacking up; away in the top half attacking down.
  - Formation tag at each half's outer corner: crest plate 24 + "4-3-3" scoreS white (LINEUPS formation, else formationUsed).
  - Placement: a static Opta grid maps (formationUsed, formationPlace) → (line, slot). Fallback: LINEUPS `position` groups in listed order.
  - Up to 5 lines per half, 72 dp apart; tokens evenly spaced across 380.
- **PlayerToken** (slot 76 × 72):
  - PlayerAvatar 40 with a 2 dp `ring` stroke (white when ring = field);
  - shirt badge 18 dp ink Circle, score2XS white, bottom-left;
  - captain Gem 16 top-left (`isCaptain`);
  - top-right stacked badges: SoftBurst 14 (with "×2" when needed), card glyph, sub-off arrow;
  - surname in pitchName white, centred, max 2 lines, autoSize 11 → 10. Never ellipsized.
  - Tap → Player.
- **Bench:** two columns of 186 dp under the pitch.
  - Header: crest 20 + "Substitutes" labelMedium.
  - Rows (52 dp): avatar 32, shirt number scoreXS caption, initialled name bodyMedium, "↑ 62'" in win colour when used (EVENTS.subs).
- **List mode:** per team, grouped by position, then the substitutes. Rows match the bench rows.
- **Before line-ups exist:**
  - EmptyState "Line-ups arrive about an hour before kick-off";
  - a Switch "Notify me", bound to the Line-ups alert preference;
  - re-polls every 5 min from 90 min before kickoff.

#### Commentary (COMMENTARY)

- Rows in one card, 12 dp apart, no dividers:
  - **time column** (52 dp, scoreXS caption): the match minute, derived from the entry timestamp and the period starts ("67'", "45+2'"); before kick-off or after full time it shows the local clock time "18:55";
  - **text** in bodyMedium onSurface.
- Paging: infinite scroll using `_next`.
- Live:
  - newest first, polled every 30 s;
  - new entries slide in at the top;
  - when the list is scrolled away from the top, a level-3 Pill "3 new" (ink, labelLarge white) appears at the top centre and scrolls up on tap.

#### Preview (pre-match)

Order and blocks follow content.md §4.3 (team news, key players, form, table and stakes, head to head with the meetings as ScoreLineRows, season, officials, news). Header: the alert control is an icon bell (content.md §4.1). Line-ups changes are In / Out player chips (§4.4); Commentary opens on Key (§4.8); Match info only in the Info tab (§4.10).

1. **H2HBar card** (H2H, 380 × 112, three connected segments):
   - home wins scoreXL on the home field;
   - draws on chip;
   - away wins on the away field;
   - each segment carries a labelSmall caption ("Arsenal wins", "Draws", "Spurs wins"), and its width is proportional to its count (min 88 dp).
   - Below: "All-time Premier League · 85 meetings" labelMedium, and "Goals 120–98 · Clean sheets 21–19 · Home wins 30–24" bodySmall caption.
2. **Previous meetings:** PREVIEW.previousMeetings with **this matchId excluded**, max 5. Each is a ScoreLineRow with an eyebrow line "Apr 2026 · Emirates Stadium" (labelSmall caption). Tap → that match.
3. **Season so far** (PREVIEW.seasonPerformance): mirrored StatRows for Position (inverted: lower is better), Points, xG, xG per game (derived), Clean sheets.
4. **Form:** two rows (crest 24 + short name), each with 5 FormPills (20 dp) and the opponent crest 14 under each pill (TEAMFORM.form[]).
5. **Key men:** PlayerFaceOff, two connected PlayerCutoutPanels (188 × 216, 4 dp seam, clash rule).
   - Each club's top scorer: PLAYER_LB(goals, 100) filtered by currentTeam, with "xG 6.4" from that player's PSTATS.
   - Value scoreXL + "goals", surname plate.
   - A side without a scorer shows its captain from the latest LINEUPS (CLUB_FORM → matchId) with "Captain".
6. **Officials** (OFFICIALS, when present).
7. **Preview stories:** NewsRows from CONTENT text with `references=SDP_FOOTBALL_MATCH:{id}`; hidden when none.

#### Match states

- The header renders immediately from the SeasonIndex row and cache; sections load lazily.
- Every section has its own skeleton and ErrorCard.
- MOMENTUM, COMMENTARY or MSTATS missing (often on older matches): the card or section hides. An empty chart is never shown.

**Dark mode.** Header and pitch are unchanged (the pitch uses its dark gradient); ScoreBlock ink #2B1868; cards #221F2A.

### 3.9 News

**Top bar.** Title "News", no subtitle.

**Filters:** FilterChips "All" | one chip per followed club (crest 20 + short name; `references=SDP_FOOTBALL_TEAM:{t}`) | "Videos" (type `video`).

**Your clubs first.** Under "All", one connected block per followed club, main club first, three clubs at most: the club's colour band (56 dp, crest on its plate, short name in titleMedium, "All ›" → that club's chip), its lead story (the newest with a photo: 16:9 photo, title in titleLarge, "4h ago"), then two NewsRows. Then SectionHeader "Premier League" and the league feed below, without the stories already shown.

**List** (CONTENT, pageSize 30; "Load more" at the end raises pageSize by 20 and refetches; footer caption "Showing the latest {pageSize}")

1. **NewsHero:** the first item with `leadMedia`. 380 × 238 (16:10), radius 28:
   - the photo with the scrim;
   - title headlineSmall white (3 lines max), placed 20 dp from the bottom;
   - date "3h ago" labelMedium onInkVariant;
   - up to 2 referenced-club crests (20 dp on white Cookie9Sided plates).
2. Then repeat **NewsRow, NewsRow, NewsCard**.
   - **NewsRow** (108 dp, grouped):
     - text column (224 dp): title titleSmall (3 lines), meta labelSmall caption ("Yesterday" + crest 16 of the first team reference);
     - thumbnail 112 × 84, radius 16, on the right.
     - Items without `leadMedia` are text-only rows.
   - **NewsCard** (380 wide):
     - photo 16:9 on top, with corners 28 / 28 / 0 / 0;
     - padding 16: title titleMedium (3 lines), summary bodyMedium onSurfaceVariant (2 lines), meta row.
3. "Latest" only: after the third item, a **Video strip**, a `HorizontalMultiBrowseCarousel` (preferredItemWidth 280, height 158) of CONTENT video with the play medallion.
4. A match-referenced item shows a ScoreBug.Mini chip in its meta row.

**Story sheet** (tap any item)
- `ModalBottomSheet`; the photo is a shared element from the list.
- Content:
  - 16:9 photo (`?width=1280`), corners 28 at the top;
  - title headlineSmall;
  - date labelMedium caption;
  - summary (or description) bodyLarge.
- **"In this story"** chips from `references`:
  - clubs: crest 20 + short name AssistChip → Club;
  - matches: ScoreBug.Mini chip → Match.
- Actions:
  - "Open on premierleague.com" (volt Button, `open_in_new`) opens `hotlinkUrl` in a Partial Custom Tab (90% height, ink toolbar, share on). Shown **only when `hotlinkUrl` is non-blank**.
  - Share (OutlinedIconButton): shares the title and, when present, the link.
- Video items open the same sheet, with the play medallion over the photo when `hotlinkUrl` is present.

**States.** Skeleton (hero + 5 rows); ErrorCard. Club filter empty: "No recent stories about Brighton". "Video" empty: "No new videos".

**Dark mode.** Scrim unchanged; rows and cards #221F2A.

### 3.10 Alerts and settings (`alerts`)

**Top bar.** `MediumFlexibleTopAppBar`: title "Alerts", subtitle "Matches you follow buzz your phone", back button.

1. **Permission card** (only when notifications are off): ink, radius 28, padding 20.
   - "Notifications are off" titleLarge white.
   - "Turn them on to get goals, red cards and results for your clubs." bodyMedium onInkVariant.
   - Volt Button "Turn on notifications".
2. **Live Updates card** (notifications on, but `NotificationManager.canPostPromotedNotifications()` false): a tonal card "Allow Live Updates" with a TextButton that opens `Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS`.
3. **Your clubs:** a 4-column grid of **ClubTiles** (89 × 100 dp, 8 dp gaps, radius 20; TEAMS).
   - Each tile: crest 40, then the short name in labelMedium with 4 dp side padding (81 dp of text width), autoSize 13 → 11, 2 lines, never ellipsized.
   - Selected: field fill, the crest on a white Cookie9Sided plate (scale-in), onField text, a volt Cookie4Sided 20 dp check badge at the top-right (fastSpatial), corners 20 → 28, `ToggleOn` haptic.
   - The first selected club is the **Main** club (a "Main" labelSmall Pill under the name). Main drives the Today hero, the Today crest action and the Live Update preview.
   - Long-press menu: "Make main club", "Open club page".
4. **What to send:** a grouped list of SwitchRows (72 dp). Each has a leading 40 dp Circle on well with an icon, titleSmall, bodySmall caption and a trailing `Switch` (with thumb icon).

   | Row | Caption |
   |---|---|
   | Goals | Scorer, assist and the new score |
   | Red cards | Sendings-off only |
   | Kick-off | When the match starts |
   | Half-time and full-time | Score at the break, and the result with scorers |
   | Line-ups | About an hour before kick-off |
   | Reminder | Trailing connected ButtonGroup "15 / 30 / 60" min instead of a switch caption; a separate switch enables it |

5. **Live score:**
   - Switch "Live Update": "Pin the score to your status bar and lock screen while your match is on".
   - **NotificationPreview** below it: a Compose-drawn replica of the Live Update (status chip "16:30", title, crest start and end icons, a two-segment bar) using the main club's next real fixture (NEXT). No invented score.
6. **Belled matches:** compact ScoreLineRows for individually belled matches, with a trailing `notifications_off` IconButton to remove each. Hidden when empty.
7. **Appearance:** connected ButtonGroup "System" | "Light" | "Dark".
8. **Test:** an OutlinedButton "Send a test goal", enabled only when notifications are on. It replays the main club's most recent real goal (CLUB_FORM → EVENTS) as a goal notification with subText "Test".
9. **Footer** (bodySmall caption): "Data: Premier League. Live scores can lag the broadcast by up to a minute. Updated 14:02."

**Dark mode.** Unselected tiles #221F2A with crests on plates; selected tiles use club colours.

---

## 4. Component inventory

Sizes are dp. "Data colour" and "clash rule" are defined in 1.2.

### 4.1 Identity and imagery

| Component | Spec |
|---|---|
| ClubCrest(teamId, size, plate = Auto) | BADGE SVG at 16–72. Auto plate: on colour or ink, white Cookie9Sided (×1.3); on dark neutral, #F3EEF7 Circle (×1.25); otherwise bare. Field-circle abbr placeholder. Tappable → Club unless disabled |
| ClubPanel(palette, height) | Field fill, onField content (via `LocalContentColor`), masked stripes when striped and ≥ 160 tall, optional crest watermark, dark 14% stroke rule |
| PlayerCutout(id, size S/M/L/XL, shirtNum) | IMG_CUTOUT, bottom-anchored, fixed slot, shirt-number placeholder, IMG_40 fallback. Never larger than XL (96 × 122) |
| PlayerAvatar(id, D, palette, shirtNum) | Circle head crop (width 1.7 D, top-aligned) on field; D ∈ {24, 28, 32, 40, 48}; shirt-number fallback |
| PlayerCutoutPanel | ClubPanel + Arch halo + PlayerCutout + optional top-left label, top-right value (scoreXL or scoreL + unit labelSmall) + LowerThirdPlate |
| LowerThirdPlate | Pill 32–36, ink 88%, 3 dp `ring` leading edge, labelLarge white (autoSize 15 → 11) + optional scoreS volt value + glyph; overlaps the shoulders by 24–28 |
| Flag(iso, w × h) | FLAG SVG, 3:2, 2 dp corners, 0.5 dp outline at 12%, `globe.svg` fallback |
| AwardCard(full 380 × 156 / compact 300 × 156) | Field panel, Clover4Leaf volt badge, month eyebrow, name, crest, XL cut-out, optional manager strip |
| SquadCard | 186 × 148 field card: number, name, flag + age, M cut-out, loan chip |
| ClubTile | 89 × 100 grid tile: crest 40, two-line autosized name; selected = field fill, plate, volt Cookie4Sided check, corner morph, "Main" Pill |

### 4.2 Match state

| Component | Spec |
|---|---|
| ScoreBug.Row | 72 × 36 Pill. Upcoming: chip fill, time scoreS. Live: live fill, score scoreS onLive, with "67'" scoreXS live below. HT: ink, score, "HT" below. FT: ink, score white. Postponed: chip "P–P" |
| ScoreBug.Mini | Inline 28 dp chip: crest 16, abbr scoreXS, score scoreXS, abbr, crest 16, on ink |
| ScoreBlock | The match header's ink centre block (3.8): 124 wide, status chip, scoreHero, sub-line, optional wavy |
| LiveChip / LiveDot / StatusChip | Live-fill Pill (pulsing 8 dp dot + minute in scoreXS onLive); a lone 6–8 dp dot; neutral status Pill (FT, HT, Postponed) on chip or inkRaised |
| BellToggle | 40 or 48 `FilledIconToggleButton`. Off: chip fill + `notifications`. On: volt + `notifications_active` + Circle → Cookie4Sided container morph + haptic. Long-press menu |
| YourClubHero | Strip + 4 dp gap + two connected panels with key-player zones; states in 3.1 |
| LiveCard | Ink 264 × 140: LiveChip, two crest-plate + name + scoreM rows, latest event, volt wavy |
| ResultCard | 280 × 204 on the winner's field (ink for a draw): FT/HT row, two score rows (loser at 70%), scorers, xG + sparkline footer |
| BigGameCard | Volt card: Burst, three-column face-off with names under crests, form + H2H well, bell |
| BigGameCard | Must watch, on Today and Matches. **Rule** (`BigGames`): both clubs among Arsenal, Chelsea, Liverpool, Man City, Man Utd, Spurs; or a derby (North London, Merseyside, Manchester, Tyne–Wear, M23); or both in the top four. **One compact size in every state:** 132 dp tall, 300 dp wide side by side (a `LazyRow`, 8 dp apart), full width when alone. A 44 dp ink strip: the label in labelLarge volt — why it is a must-watch, never the section's own name: the derby ("North London derby · 8th v 1st"), "Top-four clash · 2nd v 3rd", or "Big six clash · 9th v 3rd"; "Matchweek 14" on the club page and the 40 dp bell before full time; 3 dp under it the two colour halves around a 76 dp ink column. Each half stacks the crest 24 on its plate over the name (titleSmall Bold, autosized) and "8th · 19 pts", on its outer side. The column holds the kick-off time (scoreS) over the day ("Today", "Tomorrow", "Sun 7 Dec"), or the score (scoreM) over the minute in volt, "HT", "FT", "Abandoned"; "P–P" over "Postponed". 24 dp outer corners, 6 dp inner. No emoji anywhere: Material Symbols only. |
| ScoreLineRow | The one match row: the games-row card stretched to 64 dp, used by Matches, club fixtures, meetings, alerts and a player's games. Each club on its own colour half (`ClubColors.panels`, away side takes its clash colour, 2 dp apart), crest 22 on its white plate at the inner edge beside the short name (titleSmall SemiBold, autosized; home right-aligned, away left-aligned); an 80 dp ink column between them with the time (scoreXS) or the score (scoreS) over one labelSmall label: the live minute in volt with a live dot, "HT", "FT" (a volt play glyph when highlights exist), "Abandoned", a tag ("MW 29", "XI") or a short sub-line ("in 2 h", "Delayed"). After FT the loser's name drops to Normal at 70 %. Postponed: "P–P", row at 60 %. A 1 dp outlineVariant edge when a half is close to the page. No TV line, no trailing bell (the long-press menu keeps "Alert me for this match"). |
| MatchweekScrubber | Sticky `LazyRow` of 38 tokens (44 × 48) with past / current / selected / future / live states, synced to a pager |
| FormPills | 5 rounded-square pills (14 / 16 / 18 / 20) in win / draw / loss, letter in score2XS on-colour, oldest → newest left to right, newest with a 1.5 dp ring |
| FormTile / FormStrip | 68 × 88 tile: 4 dp W/D/L top bar, opponent crest 28, score scoreS, H/A; the strip holds 5 tiles with 10 dp gaps |
| MinuteBubble / GoalBanner / CardRow / SubRow / PeriodChip | Key-moments parts (3.8): well Pill 48 × 24 on a 2 dp spine; 320 × 96 field banner with cut-out; 56 dp rows; centred period Pill |
| CommentaryRow / NewEntriesPill | 52 dp time column + bodyMedium text; ink level-3 "N new" Pill |
| PitchView / PlayerToken / BenchList | 380 × 760 ink pitch with formation grid; 76 × 72 token (avatar 40, ring, shirt badge, Gem, event badges, 2-line name); two 186 columns |

### 4.3 Tables, stats and charts

| Component | Spec |
|---|---|
| TableRow (Full / Compact / Expanded) | 60 / 52 / 168 dp rows per 3.3 and 3.1; zone bar, Sunny leader, movement, form or record, live chip |
| LeaderFeatureRow | 72 dp primary panel with Sunny, crest plate, name, "13 played · GD +10", points scoreL |
| Podium(players / clubs) | Three 120-wide panels, 10 dp gaps, bottom-aligned, heights 188 (2nd) / 220 (1st) / 176 (3rd), radius 24.<br>Rank badge at (8, 8): 1st Sunny 32 volt; 2nd and 3rd white Circle 28.<br>Value at the top-right: scoreXL for 1st, scoreL otherwise, plus unit.<br>Cut-out XL for 1st, L otherwise (players) or crest plate 64 (clubs), bottom-flush.<br>Surname LowerThirdPlate.<br>Rises 2-1-3 |
| LeaderRow / ClubLeaderRow | 64 / 56 dp: rank, avatar 40 or crest 28, name + club line, 4 dp StatBar in the data colour, value scoreM + secondary caption |
| StatBar | 4 dp single bar ∝ value ÷ leader value |
| StatRow | 52 dp mirrored row: values at both ends, centred label, twin 6 dp bars from the centre, leader emphasised |
| PossessionBar | 348 × 44 split Pill in data colours, percentage inside each segment |
| XgDuel | Two scoreXL values with an 8 dp proportional split bar |
| H2HBar (compact / card) | 8 dp three-segment bar with counts above; or 380 × 112 three connected panels (home field / chip / away field) |
| StatTile / BioStrip | Tile with scoreL or scoreM value, bodySmall label, optional rank chip (volt Sunny when 1st) and sub-value; a BioStrip connects 4 tiles |
| MomentumChart (full / sparkline) | 348 × 196 diverging per-minute bars with half blocks, marker bands and lanes, axis-only text, tooltips, live "now" line; the 120 × 24 sparkline has no markers or axes |
| LineChart (PointsRace / SeasonPath) | Thin neutral lines plus up to 3 highlighted 2.5–3 dp data-colour lines with end crests nudged ≥ 20 dp apart; ≤ 3 labels per axis |
| FinishingChart | 20 rows × 28 dp diverging goals − xG bars with crest + abbr |

### 4.4 Content and chrome

| Component | Spec |
|---|---|
| NewsHero / NewsRow / NewsCard / VideoTile | 380 × 238 scrimmed 16:10 hero; 108 dp row with a 112 × 84 thumbnail; 16:9 card; 280 × 158 carousel tile with a play medallion |
| StorySheet | `ModalBottomSheet`: photo, title, date, summary, "In this story" chips, link button only when `hotlinkUrl` is set, share |
| SectionHeader | 40 dp: titleLarge, title only; when it leads somewhere, a chevron follows the title and the whole header is the link |
| SectionToolbar | `HorizontalFloatingToolbar` (ink, vibrant) with connected ToggleButtons and an optional FAB slot |
| ImmersiveHeader / FloatingBackButton / CompactBar | Edge-to-edge header with a 40 dp status scrim; 40 dp back circle; 64 dp pinned bar after 70% scroll |
| Skeleton / ErrorCard / EmptyState / StaleBanner | Final-size well blocks with an alpha pulse; 56 dp inline error with Retry; Cookie12Sided 96 + icon + one sentence + action; "Offline · showing 14:02" Pill under the top bar |
| SwitchRow / NotificationPreview | 72 dp row with an icon circle, title, caption and Switch; a Compose replica of the Live Update built from the next real fixture |

---

## 5. Notifications and Live Update

**Icons, defaults, the live bar.**
- Small icons say what happened (no cog-like ball at 18 dp): the goal frame with a ball in the net for a goal or one ruled out, a red card, the whistle at kick-off, a timer at half-time, the chequered flag at full time, the line-up, play for highlights, a crossed calendar when called off, a calendar for a moved fixture, news, a trophy; the Live Update and the app's own notifications use the scoreboard and the "90′" mark (`ic_notification`, drawn from the launcher icon).
- **The Live Update's status chip** is one icon and about seven characters, and phones draw it differently:
  - HyperOS (Xiaomi, Redmi, POCO) draws the chip's icon in colour and as wide as it is: once there is a score, both crests side by side, home first, then "3–1" ("MUN 3–1 COV" while a crest isn't loaded). HyperOS also paints that icon white in the notification row's circle, where the crests read as two small shapes.
  - A stock chip paints its one 16 dp icon in a single colour and shows the words only if all of them fit in 74 dp, so it keeps the scoreboard and one club: "MUN 3–1".
- On by default: line-ups, kick-off, goals (and ruled out), red cards, half-time and full time, fixture changes. Off by default: penalties, team news, highlights, awards.
- The Live Update's bar tells the match (Android draws it from a description: coloured stretches and square markers only, so no balls or circles): a neutral grey line that is no club's colour; every goal a small block cut out by a break on each side, in the scoring club's colour (the crests at the ends say whose is whose); red cards red square markers, and the side that is down a man carries a small red card on its crest at the end of the bar (two for two), since a red marker can't carry a team (team colours include red); no tracker icon, the filled part is the time played. Red cards in the text name the club: "Liverpool's Barcola sent off 60'". The text line names every event: "90' · Barcola sent off 60' · Emegha 82' · Estêvão 87'" (the latest three).
- Sound: ninety's own alert (`res/raw/ninety_alert.wav`), one soft low tap (E5, a mallet pluck with a 6 ms attack and a 70 ms decay; 0.3 s; −14 dBFS), quiet enough for twenty alerts a match, on the Goals, Match status and Line-ups channels (ids `goals_v2`, `events_v2`, `prematch_v2`: Android fixes a channel's sound at creation, so the old ids are deleted at start-up). Live score and News stay silent.
- Goal alerts carry the ball as their small icon, on a circle in the scoring club's colour.
- Full time: the collapsed line is the summary (your club's result and table move, or a belled match's scorers); the expanded text never repeats it for a belled match — one scorers line per club, then "Red card: Barcola (Liverpool) 60'".

**One notification per match.** Every in-match fact — line-ups, kick-off, goals, red cards, half-time, full time, highlights, called off — posts to the match's one notification (tag `match:<id>`): the newest fact replaces the last and alerts again; a silent update of an older fact (a scorer named later) never overwrites a newer one. No group summaries, and no buttons on these alerts (a tap opens the right section); Mute and Unpin stay on the pinned Live Update. During a match the shade holds the Live Update and that one notification.

`MatchNotifier`, `LiveMatchService`, `ScheduleWorker` and `AlarmReceiver` post these notifications; this section defines their content. Channel ids stay stable; a channel is added only where one is missing.

### 5.1 Common rules

- **Small icon:** the monochrome ball.
- **`setColor`:** the relevant club's data colour (light-theme rule) for club events, otherwise #5A2BD6. Never volt.
- **Large icon:** a 256 px bitmap drawn offscreen: the scorer's (or carded player's) head crop on a field-colour circle with a 6 px `ring` edge (IMG_CUTOUT). Fallback: BADGE_PNG.
- **Grouping:** one group per match (`match:{id}`), with an InboxStyle summary once it holds two or more notifications.
- **Tap:** `plbox://match/{id}?section=…`, with the synthetic back stack [Today, Match].
- **Scores:** always home–away. Copy follows 1.9.

### 5.2 Event notifications

| Event | Title | Text and extras |
|---|---|---|
| Goal | "Arsenal 2–1 Spurs" | "Goal · Saka 71' · assist Ødegaard" ("(pen)" or "(og)" from goalType). subText "Matchweek 14". Large icon: the scorer. Actions: "Open match", "Mute match" |
| Red card | "Arsenal 2–1 Spurs" | "Red card · Rice 58'". Large icon: the player |
| Kick-off | "Kick-off · Spurs v Arsenal" | "Tottenham Hotspur Stadium · Ref Michael Oliver" (ground, OFFICIALS when present). Large icon: the followed club's crest |
| Half-time | "Half-time · Spurs 0–1 Arsenal" | "Saka 23' · xG 0.41–1.12 · Possession 41–59%" (EVENTS, MSTATS) |
| Full time | "Full time · Spurs 1–2 Arsenal" | BigText, one line per side: "Spurs · Son 41'" / "Arsenal · Saka 23', 58'". Once STANDINGS `played` has gone up, the notification is updated silently (`setOnlyAlertOnce`) with "Arsenal stay 1st · 33 pts". Large icon: the winner's crest (the followed club's on a draw) |
| Line-ups | "Arsenal line-up · 4-3-3" | BigText: the XI grouped by LINEUPS `position` in listed order: "Raya; White, Saliba, Gabriel, Calafiori; Rice, Ødegaard (c), Merino; Saka, Havertz, Martinelli". Action "See line-ups" → `section=lineups` |
| Reminder | "Spurs v Arsenal in 15 min" | Ground. The lead time follows the Alerts setting (15 / 30 / 60) |

### 5.3 Live Update

A promoted ongoing notification: `setRequestPromotedOngoing(true)`, ongoing, content title set, not colorized, no custom views, `NotificationCompat.ProgressStyle`, silent Live channel.

- **When:**
  - Only when the Live Update switch is on.
  - For followed or belled matches, from 30 min before kickoff.
  - At most two at a time, earliest kickoff first.
- **Pre-match:**
  - Title "Spurs v Arsenal".
  - Text "Kick-off 16:30 · Tottenham Hotspur Stadium".
  - `setShortCriticalText("16:30")`.
  - Countdown chronometer to kickoff (`setUsesChronometer`, `setChronometerCountDown`).
- **Live:**
  - Title "Spurs 1–2 Arsenal".
  - Text: the minute plus the latest event: "67' · Goal Saka 58'" or "67' · Red card Rice".
  - subText: other followed live scores as abbr codes ("CHE 1–0 LIV"), else "Matchweek 14".
- **Short critical text** (status-bar chip, ≤ 7 characters):

  | Moment | Text |
  |---|---|
  | Live, minute ≤ 99 with no stoppage | "1–2 67'" |
  | Stoppage time | "1–2" |
  | Half-time | "HT 1–2" |
  | Full time | "FT 1–2" |

- **ProgressStyle:**
  - Two `Segment`s:
    - first half: length 45 + first-half injury time, colour #5A2BD6;
    - second half: length 45 + second-half injury time, colour #7B56E8.
    - Injury time comes from MOMENTUM `matchDetails.period[]` once announced, else 0.
  - Progress = elapsed minutes on that axis (45+3' maps to 48). It freezes at half-time.
  - `Point`s mark goals at their axis position, in the scoring side's data colour (light). At most 4, newest kept.
  - `setProgressStartIcon` = home BADGE_PNG; `setProgressEndIcon` = away BADGE_PNG; `setProgressTrackerIcon` = the ball glyph on a #5A2BD6 circle.
  - `setStyledByProgress(true)`.
- **Actions:** "Mute until full time", "Open match". Tap → `plbox://match/{id}?section=live`.
- **Full time:** "FT 1–2" for 10 min with `setOngoing(false)`; then it is cancelled. The full-time alert is posted separately.

---

## 6. Quality bar (checklist for screenshots, light and dark)

1. No club name is truncated or ellipsized at 412 dp and font scale 1.0, in either theme. Test Bournemouth, Aston Villa, Sunderland and Newcastle in the hero, Big game, ResultCard, ScoreLineRow, TableRow, ClubTile, match header and podium.
2. No player name is ellipsized. Pitch names may wrap to 2 lines or shrink to 10 sp; plates may shrink to 11 sp.
3. No card or panel has more than 24 dp of contiguous unused space inside its padding, in any state (pre-match, live, HT, FT, empty).
4. No score container overlaps any name, crest or glyph. Test with "10–2", "90+12'", five scorers per side and two goals in the same minute.
5. The words "Goal", "Player", "Unknown", "null" or "Round" never appear as a name or header.
6. Every player mention outside prose shows a face, a cut-out or a shirt number.
7. Every club mention of 13 sp or larger outside prose has its crest (16 dp or larger) within 12 dp.
8. Crests on colour or ink sit on a white Cookie9Sided plate. On dark neutral surfaces they sit on the light Circle plate. No crest is pixelated.
9. Every number uses the condensed tabular face, and number columns right-align. No name or sentence is set in the condensed face.
10. Text contrast is at least 4.5:1 (3:1 for 18 sp and larger and for chart marks) on its real background, every club panel included, in both themes. Nothing is smaller than 12 sp except pitch names (10 sp or larger).
11. Volt never appears as text or an icon on a light surface. Volt fills carry onVolt content only. At most one volt-filled card per screen.
12. Live red and wavy indicators appear only on live content. Form "L" uses loss (#A8123A / #FF8A9E), never live red.
13. Two clubs in one composition never have panels or data colours closer than ΔE76 25.
14. Club colour is never used as text on a neutral surface.
15. Cut-outs appear only on club-colour or ink panels, bottom-flush, no larger than 96 × 122 dp. The head breaks the panel top only in the Player header.
16. Each MaterialShape appears only with its meaning from 1.4.
17. Radii come only from {2, 5, 6, 12, 16, 20, 24, 28, 32, full} and are concentric within ±2 dp.
18. No card uses more than three text sizes or two weights, digits excluded.
19. Screen margins are 16 dp, and sections have 20 dp above a 40 dp header and 8 dp below, cards 8 dp apart, all ±2 dp. Every SectionHeader looks identical.
20. Touch targets are at least 48 dp and interactive list rows at least 52 dp. Every crest, face and name navigates to its page.
21. Every match token shows exactly one state: time, live minute, HT, FT or P–P. Matchweek labels equal the API `matchWeek`.
22. A followed club is identifiable in any list within a second: followTint plus edge bar, field row, or volt marker.
23. No match appears twice on the same screen.
24. Loading uses final-size skeletons with no layout shift over 8 dp when data lands. There is never a bare `CircularProgressIndicator` and never a blank screen.
25. Every section has a designed error state (cached data plus Retry) and empty state (one sentence naming what comes next, with a date where one exists).
26. The momentum chart has no text inside the plot, markers at least 20 dp apart, and three axis labels at most.
27. Status-bar icons are legible over every header, Man City, Coventry and Hull halves included. The last list item clears the nav bar plus 16 dp.
28. Dark theme: no pure-black surface; ink is at least 6 L* above the surface; panels below 1.5:1 against the surface carry the 14% stroke. Every light screenshot has a passing dark twin.
29. Every displayed value traces to an alias in 0.1 or a derivation in 0.3. Nothing is hard-coded, and nothing outside docs/api.md is read.
30. Nothing animates longer than 600 ms except loops. With the animator duration scale at 0, everything is static.

---

## Appendix A. Payload facts outside docs/api.md

Facts marked "checked" were seen in live payloads (sample files); facts marked "reported" come from API research and have not been checked. Only the first three are used, because they constrain rendering rather than add data. The rest are **not used** until `docs/api.md` documents them.

| Fact | Status |
|---|---|
| IMG_CUTOUT is 220 × 280 px; IMG_40 is 80 × 80 px (both checked) | Used for sizing (1.6) |
| PLAYER_LB `stats.expectedGoals` and `expectedAssists` are null (checked) | Used defensively: never read |
| PREVIEW.previousMeetings includes the match itself (checked) | Used: excluded |
| CONTENT items carry `body`, `canonicalUrl`, `subtitle`, `author`, `duration`, `related`; article `hotlinkUrl` is empty (checked) | Not used. Documenting `body` + `canonicalUrl` would turn the Story sheet into a native reader (paragraphs bodyLarge 17/27, h2 titleLarge, full-width images radius 20, embeds as link cards, "Open on premierleague.com") and add video duration pills |
| COMMENTARY entries carry `type` (checked) | Not used. Would add glyphs and key-entry emphasis |
| MOMENTUM carries manager names, `varReviewed`, card and sub reasons, all six officials (reported) | Not used. Would add the manager to Club and Match headers, VAR tags and card reasons |
| MSTATS carries goal-mouth zone counts, big chances, xGOT (reported) | Not used. Would add a shot map and big-chance rows |
| PLAYER_LB pages with `_next` (100 per page) and sorts by `saves_made`, `total_shots`, `time_played` (reported) | Not used. Would add more boards, per-90 ranks and percentiles |
| PSTATS carries foot, head and penalty breakdowns (reported) | Not used. Would add a Finishing card on the Player page |
