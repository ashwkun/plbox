# plbox content spec: what to show, where, and in what order

This is source of truth #1 (see `conventions.md`). It decides **what** each surface shows, **in which order**, and **what is hidden**, for every match state. Where `design.md` disagrees on content or order, this file wins. Visual treatment (colour, type, shape, motion, component sizes) stays with `design.md`. Appendix C lists every place `design.md` and `api.md` must change.

It merges three content proposals (fan, editor, data). Where they disagreed, the choice and a one-line reason are in Appendix B; the main text states only the decision.

**Running example.** The main followed club is **Spurs** (PL id 6). The recorded match is **Spurs v Fulham**, matchId 2645324, Thu 3 Dec 2026, 20:00, matchweek 13, Tottenham Hotspur Stadium, referee Paul Tierney. It is the last match of matchweek 13. Before kick-off Spurs were 11th on 18 points, Fulham 17th on 11. Line-ups appeared at 18:55. Spurs' next match is Arsenal (H), Sun 6 Dec, 16:30. Scorers, minutes and final scores in the examples are illustrative.

Aliases (STANDINGS, MATCH, EVENTS, LINEUPS, …) are those of `design.md` §0.1. This spec adds FPL aliases, CONTENT classes and derived values in Appendix A.

---

## 1. Principles

These decide every ordering question this file doesn't answer explicitly.

1. **Answer the question of the moment first.** Each state has one question (§2.1). On Today the first card answers it; in the Match centre the default tab answers it; in a notification the title and first line answer it.
2. **Your club first, never behind a swipe.** Lists that mix matches are ordered: followed clubs, then belled matches, then matches that affect you (Appendix A.4), then the rest. Followed clubs' cards are stacked, never in a pager or carousel.
3. **Perishable before durable.** Live, then just happened, then about to happen, then standings, then stories, then season stats. League-wide content (Golden Boot, Player of the Month, Big game, general news) appears on Today only in S0, S1 and S8. From S3 to S6 Today has no reading material at all.
4. **States come from data, not the clock.** S3 means LINEUPS has players; S4–S7 come from `MATCH.period`; highlights appear when a highlights item exists. The clock only drives polling and relative copy ("in 3 h").
5. **Nothing empty, nothing stale.** No "0–0" before kick-off, no zero stats, no empty momentum chart, no placeholder cards. A block whose moment has passed is removed, not greyed out. An absence is shown only when the absence is the news ("Unchanged XI", "Full squad available", "No reported absences").
6. **Meaning before data.** "Up to 7th ▲4", "2 changes", "Fulham equalise" come before tables and lists. Every derived value states its assumption ("as it stands", "if other results stand").
7. **Newest first while live; story order (oldest first) after full time.**
8. **Never yank the user.** Block order is fixed within a phase. Sections change only at four moments: line-ups out, kick-off, half-time (one card inserted, one removed), full time. A tab the user has selected stays selected; new blocks above the fold animate in only when the list is scrolled to the top, otherwise they are inserted silently.
9. **The header is the truth.** `MATCH` score, period and clock beat EVENTS, which can lag. If the score changed and EVENTS has no scorer yet, show "scorer to follow" and fill the name in place. "Unknown", "Player", "null" are never rendered.
10. **Never fabricate.** No odds, polls, ratings, predicted XIs, win probability or TV channels. MOMENTUM is labelled "Momentum" (scoring threat), never "win probability". FPL bonus is labelled "FPL bonus", never "player of the match". The last XI is labelled "Last starting XI", never "predicted". Optional sources (FPL, highlights) only add blocks; when they fail, their block is absent and nothing else moves.
11. **Score lines are always home–away** ("Spurs 2–1 Fulham", "TOT 2–1 FUL"). Perspective words ("Win", "Up to 7th") are used only for followed clubs.
12. **One alert per real event.** Corrections edit the original notification. After full time each match leaves exactly one notification in the shade. The pinned live notification ends the moment full time is confirmed.

---

## 2. Match states

### 2.1 States, triggers and the question each answers

States are computed **per match**, from SeasonIndex (kick-off), MATCH (period, clock, score) and LINEUPS. The first row whose trigger holds, in the order S9, S4–S6, S3, S7, S8, S2, S1, S0, wins.

| State | Enters when (data) | Leaves when | The fan's question |
|---|---|---|---|
| **S0 Quiet** | The club's next PL kick-off is more than 7 days away, or there is none, and no result is in focus (§2.4) | Next kick-off comes within 7 days | When do we play next? Who's coming back? |
| **S1 Next** | 0 < kick-off − now ≤ 7 days, and not S2 | S2 starts | Who, when, and who's fit? |
| **S2 Match day** | `period = PreMatch`, LINEUPS has fewer than 11 players for both sides, and kick-off is on today's local date **or** less than 12 h away | Line-ups appear | What time, who's fit, what's at stake? |
| **S3 Line-ups out** | `period = PreMatch` and LINEUPS has ≥ 11 players for either side | `period` becomes `FirstHalf` | Who's playing, and what changed? |
| **S4 First half** | `period = FirstHalf` | `HalfTime` | Score, minute, what just happened, who's on top? |
| **S5 Half-time** | `period = HalfTime` | `SecondHalf` | How did the half go? When does it restart? |
| **S6 Second half** | `period = SecondHalf` (including stoppage time) | `FullTime` | Score, time left, are we pushing or holding on? |
| **S7 Just finished** | `period = FullTime` and now − FT < 3 h | FT + 3 h | What happened, and what does it mean? |
| **S8 After** | `period = FullTime`, now − FT ≥ 3 h, while this result is still the club's focus (§2.4). For a match no followed club plays, simply FT ≥ 3 h | Focus moves to the next match | Let me watch it. Where are we? What's next? |
| **S9 Off** | MATCH `period` or `resultType` contains, case-insensitively, "postpon", "abandon", "cancel" or "suspend" (exact strings unverified) | Focus rules (§2.4) | Is it off? Why? When is it now? |

Notes:
- **Kick-off** comes only from SeasonIndex (London local time, converted to the device zone). Never from NEXT or `TEAMFORM.next`: both skip the match being played (verified 3 Dec, 20:11).
- **Line-ups land about 65 minutes before kick-off** (18:54–18:55 for 20:00 on 1 and 3 Dec; TIMELINE `LINEUP_CONFIRMED`, the COMMENTARY `lineup` entry and LINEUPS all appear together). Before that LINEUPS returns empty arrays, not 404. "Line-ups due about HH:MM" always shows kick-off − 65 min.
- The S2 "less than 12 h away" clause covers devices far from London, where a 20:00 London kick-off is after local midnight.

### 2.2 Sub-states

| Sub-state | Condition | What it changes |
|---|---|---|
| **S1 Time TBC** | The match's matchweek has every kick-off at one identical instant and is not matchweek 38 (verified: matchweeks 24–37 are one placeholder instant each; `tbc` is absent from MATCHES), or MATCH `tbc` = 1 | Date shows as "Provisionally Sat 20 Mar · time TBC" (rows: "TBC"). No countdown. The first real time is a "Time confirmed" event, not "Kick-off moved" |
| **S3 Partial** | Only one side's LINEUPS is filled (TIMELINE `LINEUP_CONFIRMED` carries a teamId) | The missing side reads "Fulham XI not out yet"; never an empty pitch half |
| **S3 Delayed** | now ≥ kick-off + 5 min and still `PreMatch` | Countdown is replaced by "Kick-off delayed". At kick-off + 45 min: "Delayed · awaiting update". Never claim a postponement the API hasn't stated |
| **S4 Early** | `FirstHalf`, clock < 10 and no goal or red card yet | Live tab shows the compact XIs; no momentum or stats (§4.5) |
| **Stoppage** | `FirstHalf` and clock > 45, or `SecondHalf` and clock > 90 | Clock reads "45+2'" / "90+3'"; the "+N" board shows once announced |
| **S6 Late** | `SecondHalf`, clock ≥ 80 | Nothing on its own |
| **S6 Late and close** | S6 Late and \|goal difference\| ≤ 1 | Swing lines, Pressure line, Now block grows to 5 lines (§4.5). Order never changes |
| **S7 As it stands** | FT, and another PL match today is live or still to play | Table impact carries "as it stands" |
| **S8 + H** | A highlights item for the match exists (Appendix A.3) | Highlights become the first block of the result card and of Summary |
| **S9 Postponed / Abandoned / Rearranged** | as named; Rearranged = SeasonIndex kick-off of a postponed match has changed | Copy per §3.4, §4.10 |
| **Stale** | The last good MATCH poll is more than 90 s old | Every live surface adds "Updated 2 min ago". The clock never extrapolates more than 2 min past the last poll |

### 2.3 Clock, added time, half-time and full-time moments

- **Clock.** `MATCH.clock` is minutes elapsed (the second half starts at 45; it read 97 at FT of a 98-minute match). Display: `FirstHalf` c ≤ 45 → "c'", c > 45 → "45+(c−45)'"; `SecondHalf` c ≤ 90 → "c'", c > 90 → "90+(c−90)'". Between polls add whole minutes elapsed since the poll, at most +2.
- **Added time "+N".** From the COMMENTARY entry of type `added time` ("Fourth official has announced 6 minutes of added time.", verified live), else MOMENTUM `matchDetails.period[i].announcedInjuryTime` ÷ 60 (seconds; verified after FT). Shown from the announcement until the period ends.
- **Half-time restart.** "Back about HH:MM" = end of the first half + 15 min. End of the first half = TIMELINE `FIRST_HALF_END`, else MOMENTUM `period[0].end`, else the first poll that saw `HalfTime`.
- **FT moment.** TIMELINE `SECOND_HALF_END`, else MOMENTUM `period[last].end`, else the first poll that saw `FullTime`. Persist it; S7/S8 and every "hold" rule count from it.
- **Attendance** exists only from FT (verified). Never show an attendance slot while live.

### 2.4 Focus match and club state

A club's **focus match** drives its Today card, its Club page and its Live Update. Candidates are the club's matches in SeasonIndex. Pick the first that applies:

1. a match in S3–S7;
2. a match in S2;
3. a match in S9 whose original kick-off is between now − 24 h and now + 7 days;
4. its last result (S8) while now is before the **hold end** = later of (08:00 local the morning after FT) and (earlier of FT + 24 h and next kick-off − 24 h);
5. otherwise its next unplayed match (S1 or S0).

The **club's state** is its focus match's state.

**Bridging lines.**
- While a result is the focus (S7, S8): a "Next · Sun 6 Dec · 16:30 · Arsenal (H)" line.
- While the next match is the focus (S0, S1): a "Last · W 2–1 v Fulham" line when that result is under 72 h old (always in S0).

**Several followed clubs.** Rank them by state tier, then main club first (the first club in Alerts), then earlier kick-off:

| Tier | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|---|---|---|---|---|---|---|---|
| State | S4, S5, S6 | S3 | S2 | S7 | S9 | S8 | S1 | S0 |

- The main club always gets a full card. Another followed club gets a full card when it is in S2–S7 or S9, otherwise a one-line row ("Coventry · Sat 12:30 · Derby (A)").
- Two followed clubs playing each other are one card, seen from the main club's side (if neither is main, the home side's).
- **Belled matches never get a focus card.** They lead Live now with a bell glyph and get notifications.

---

## 3. Today

### 3.1 Top bar subtitle

| Situation | Subtitle |
|---|---|
| Default | "Thursday 3 December · Matchweek 13" |
| Any PL match live | "Thursday 3 December · 3 live" (tap → Matches, scrolled to the first live match) |
| International break (no PL match league-wide for ≥ 10 days around today) | "No Premier League until Sat 21 Mar" |
| Main club in S9 | "Spurs v Fulham postponed" |

### 3.2 Section catalogue

| Code | Section | Contents | Data | Exists when |
|---|---|---|---|---|
| **F** | Focus cards | One full card per qualifying followed club (§2.4), stacked, ranked by tier. Content per state in §3.4 | see §3.4 | Always (no followed club: the Big-game hero of `design.md` with the same state logic, plus "Choose your club") |
| **O** | Other followed clubs | One-line rows: "Coventry · Sat 12:30 · Derby (A)" or "Coventry · W 2–0 v Derby" | SeasonIndex | A followed club has no full card |
| **L** | Live now | Vertical list of compact rows (§3.5), never a carousel | MATCHES (current), EVENTS | Any live match not shown in F |
| **A** | As it stands | 5 rows: main club ±2 (rows 1–5 if it is in the top 3). Each row: position, arrow vs Baseline, club, P, GD, Pts; a club playing now shows a live chip "1–0 67'" in place of form. Header "As it stands · live" | AsItStands | At least one live match **other than the focus match** involves a club within ±3 places of the main club. When only the focus match is relevant, the card's "As it stands" line is enough |
| **D** | Results | Matches that finished in the last 36 h, excluding F's matches. Today's first; within a day AffectsYou first, then kick-off. Each row: score and one scorer line per side. A play glyph when highlights exist. In S8 the header carries matchweek totals: "Matchweek 13 · 27 goals" | MATCHES, EVENTS, CONTENT highlights | Anything finished in 36 h |
| **C** | Coming up | S0: the next round, only when it starts within 4 days. S1: "This matchweek": the Big game card (both clubs in the top 8) then rows. S2/S3: "Later today", then "6 more this matchweek" collapsed. S4–S7: "Later today" only. S8: the rest of the matchweek, Big game first | MATCHES, STANDINGS, H2H | Anything left to show |
| **T** | Table snapshot | `design.md` "Around Spurs" / "Title race". In S7 while others still play, it shows the computed table tagged "as it stands" | STANDINGS, AsItStands | Hidden whenever A is shown |
| **N** | Club news | S0: 5 items. S1: 3, team-news items first. S8: 3, this match's report and reaction first. S9: 3, the postponement story first. Classified per Appendix A.3 (roundups, games, giveaways and votes dropped) | CONTENT `references=SDP_FOOTBALL_TEAM:{main}` | Items exist |
| **M** | Match reading | Match-specific items only, at most 2. S2: team-news and preview items. S7: reaction items. Never roundups | CONTENT `references=SDP_FOOTBALL_MATCH:{id}`, classified | Items exist |
| **W** | Squad watch | Main club only. Order: Suspended (until date) → Out (with return date, most-used players first by FPL `minutes`) → Doubtful (75 / 50 / 25 %) → One booking from a ban → Back in contention (status became `a` in the last 7 days). Each row shows "updated 2 d ago" (`news_added`). Empty: "Full squad available" | FPL_BOOT, SQUAD, BanWatch, a locally kept status history | S0 only; FPL reachable |
| **P** | Player and Manager of the Month | `design.md` card | AWARDS | For 10 days after a new award is first seen. If the winner plays for or manages a followed club, it sits directly under F for its first 3 days |
| **G** | Golden Boot | Top 3, plus the main club's best scorer with his rank when outside the top 3 ("Marmoush · 9 · 6th") | PLAYER_LB(goals) | — |

### 3.3 Section order per state

State = the state of the **first** focus card. `*` = only when its "exists when" holds. F is always first; O, when present, always comes directly after F. When L and A both show, A comes directly after L.

| State | Order, top first | Hidden in this state | Why |
|---|---|---|---|
| **S0** | F → O → L\* → A\* → N → W → T → D\* → P\* → G → C\* | Countdowns, M | No football for us: news and fitness are the content |
| **S1** | F → O → L\* → A\* → D\* → T → C → N → G → P\* | W (it is a line in F), M | Results and the table frame the coming match; reading is low priority |
| **S2** | F → O → L\* → A\* → C → D\* → T → M\* | N, W, P, G, Big game card | Match day is time-poor: only today's football and match-specific reading |
| **S3** | F → O → L\* → A\* → C\* → D\* → T | N, M, W, P, G | The XI is the news; nothing to read |
| **S4, S5, S6** | F → O → L\* → A\* → D\* → C\* | T (A or the card line replaces it), N, M, W, P, G | Every score that matters within 3 seconds, no swiping |
| **S7** | F → O → L\* → A\* (else T) → D → C\* → M\* | N, W, P, G | The result, what it means, then the rest of the day |
| **S8** | F → O → L\* → A\* → N → T → D → C\* → P\* → G | M, W | The morning-after read and watch |
| **S9** | F (postponed card, then the next match card) → O → L\* → A\* → N → T → D\* → C\* | M, W, P, G | Why it's off and when we play next |

### 3.4 Focus card content per state

Lines are in priority order. When space is short, the lowest lines go first. "Hide" lists what must not appear.

| State | Ordered content (data) | Hide |
|---|---|---|
| **S0** | 1. Eyebrow "International break" or "No match this weekend", only when true. 2. "Next · Sat 22 Nov · 15:00 · Chelsea (H)" + "in 19 days" (SeasonIndex; Time TBC form when it applies). 3. "11th · 18 pts · 12 behind 1st" + form 5 (STANDINGS, TEAMFORM). 4. "Last · W 2–1 v Fulham · Marmoush 2" (CLUB_FORM, EVENTS). 5. Key-player zone: club top scorer (PLAYER_LB) | Countdown in hours, bell, ground, H2H, team news (W has it) |
| **S1** | 1. Opponent crest and name, (H)/(A). 2. "Sun 6 Dec · 16:30 · in 3 days"; "Moved from Sat 15:00" for 72 h after a change. 3. Both clubs' position, points, form 5. 4. **Team-news line** (ours): "Out: Sávio, Xavi, Odobert +1 · Doubtful: Tel 75%" (at most 3 names, then "+n"); "No reported absences" when empty; tap → Preview, team news. Hidden when FPL is unreachable. 5. **Ban line**, only when true: "van de Ven is one booking from a ban". 6. "Last met: Spurs 3–1 Fulham · Apr", or "Reverse fixture: Fulham 1–0 Spurs · Sep" for this season (PREVIEW, this match excluded). 7. Bell. 8. "Last · W 2–1 v Fulham" when under 72 h old. Key-player zone: top scorer, with an availability mark if FPL flags him | Ground, referee, all-time H2H, stats, news, a big kick-off numeral (date reads better beyond 48 h) |
| **S2** | 1. Kick-off "20:00" large + "in 3 h 12 min" ("in 42 min" under 1 h). 2. Opponent, (H)/(A), ground; "Ref Paul Tierney" once appointed. 3. "Line-ups due about 18:55". 4. **Team news, both sides**: ours (Out / Doubtful % / Suspended / One booking from a ban), then theirs (Out and Suspended only), at most 3 names per side. 5. **Stakes**: "Win → 7th · Draw → 9th · Defeat → 12th" with "if other results stand", dropped when this is the round's last match (as here). Hidden when all three give the same position. 6. Both forms. 7. Bell. Key-player zone: top scorer, marked if doubtful | Previous meetings, H2H, season stats, news |
| **S3** | 1. "Kick-off 20:00 · in 42 min" + "4-3-1-2 v 4-2-3-1". 2. **"Spurs XI · 2 changes"**, then the XI by lines, GK first, from `formation.lineup`: "Kinsky; Porro, van Hecke, van de Ven (c), Udogie; Gray, Tonali, Espanha Fernandes; Gallagher; Marmoush, Williams-Barnett". Changed starters marked. 3. **Not starting**: "Kudus (bench), Odobert (injured)", plus the club's top scorer or usual captain if he is not in the XI ("Solanke on the bench"). 4. Opponent line: "Fulham 4-2-3-1 · 1 change: Iwobi in" (Partial: "Fulham XI not out yet"). 5. Stakes, one line. 6. Bell | Team-news list (the real XI supersedes it), form, line-ups ETA, key-player zone (the XI block replaces it) |
| **S4 Early** | 1. Score "0–0" + clock. 2. "Kicked off 20:01 · 4-3-1-2 v 4-2-3-1". 3. Now line (§4.5), once there is one | Momentum, xG, positions, countdown |
| **S4, S6** | 1. Score, clock, "+4" once announced, red-card marks. 2. Scorers per side with minutes, "(pen)", "(og)"; red cards with minute. 3. **Now line**: the latest goal or red card if under 5 min old, otherwise the latest meaningful commentary line ("41' · Marmoush shot saved"; Appendix A.5). 4. "As it stands: 12th ▼1", only when it differs from Baseline. 5. Momentum caption "Fulham on top · last 10 min", only when the Momentum rule holds (Appendix A.4). Key-player zone: that side's latest scorer, else captain with "xG 0.42 · 5 shots" | Countdown, ground, form, team news, last meeting |
| **S6 Late and close** | As S4/S6, with: line 3 always the latest meaningful commentary line, even a corner; line 4 becomes **Swing**: chasing "As it stands: 12th · a Spurs goal → 9th"; holding "As it stands: 7th · if Fulham score → 9th". The key-player zone collapses so line 3 stays visible | as above |
| **S5** | 1. Score + "Half-time · back about 21:02". 2. First-half scorers and red cards. 3. "xG 1.24–0.31 · on target 4–1 · possession 58%" (MSTATS, null = 0). 4. "As it stands: 9th ▲2" | Now line, momentum caption |
| **S7** | 1. "Full time" + score + result word for the followed club ("Win", "Draw", "Defeat"). 2. Scorers and red cards. 3. **Table impact**: "Up to 7th ▲4 · 21 pts" / "Down to 12th ▼1" / "Stay 11th", plus "as it stands" per §2.2. 4. **Highlights tile** the moment one exists. 5. "Top performer: Marmoush · 2 goals · FPL bonus 3 (provisional)" (followed side's highest BPS; hidden without FPL). 6. "xG 1.84–0.62". 7. "Next · Sun 6 Dec · 16:30 · Arsenal (H)" | Clock, bell, countdown, form, team news, any "highlights coming" placeholder |
| **S8** | 1. **Highlights tile** (S8 + H). 2. Score and scorers, one line. 3. "7th · 21 pts" with the arrow vs before this match. 4. Top performer line (final once `bonus_added`). 5. Next line with relative date | Live strip, stats |
| **S9 Postponed** | 1. "Postponed · Spurs v Fulham". 2. "Was Thu 3 Dec · 20:00 · New date to be confirmed", or "Rearranged: Wed 14 Jan · 19:30". 3. "Why" link when a CONTENT item references the match. Then the next real match as a second card in S1 form | Score, countdown, bell, team news for the dead date |
| **S9 Abandoned** | 1. "Abandoned after 67' · Spurs 1–0 Fulham". 2. Scorers so far. 3. "Awaiting a decision" | Table impact |

### 3.5 Live now rows

- **Row:** clock "67'" or "HT"; crests; short names; score; red-card glyph with count per side. For 3 minutes after a goal or red card, a sub-line "Goal · Saka 71'" / "Red card · Rice 58'".
- **Order**, computed when the round's first match kicks off and **never re-sorted on goals**:
  1. belled matches (bell glyph);
  2. AffectsYou: involves a club within ±3 places of the main club at Baseline, or the main club's next opponent (tag "Affects you");
  3. involves a club in positions 3–6 or 16–19 (the race lines);
  4. kick-off, then home name.
- At most 6 rows, then "All live (8)" → Matches.
- A goal rolls the score digit in place; the row does not move.

### 3.6 Concurrency

| Case | Today | Notifications |
|---|---|---|
| **Sat 15:00: Spurs live, 5 others live, the 12:30 finished, a 17:30 to come** | F (Spurs, live) → L (5 rows, Affects you first) → A (if a neighbour is playing) → D (the 12:30) → C ("Later today": 17:30). No news, no stats | Spurs only. One Live Update |
| **Spurs play Sun 16:30; Sat 15:00 matches live** | F (S1) → L (6 rows) → A ("As it stands" shows rivals moving before we play) → D → T hidden → C → N … | None, unless a match is belled |
| **Spurs kick off 17:30; the 15:00 matches are live** | F (S2/S3) stays first: it's our day. L directly under it. C drops the live matches (a match appears once per screen) | Spurs line-ups alert as usual |
| **Two followed clubs live at once** (Spurs main, Coventry) | Two full live cards stacked, Spurs first; each has its own "As it stands" line. L shows the others | Two match groups; two Live Updates (§6.4); each ends on its own whistle |
| **Followed clubs play each other** | One card from the main club's side | One set of alerts |
| **Belled match live, no followed match live** | Belled match leads L with a bell glyph; it never becomes a focus card | Its alerts per §6.1; it may hold the Live Update |
| **Spurs finished at 14:25 (12:30 KO), 15:00 games live** | F (S7, "as it stands") → L → A | FT alert says "as it stands"; silently updated when the day's last match ends |
| **Midweek round** (Spurs Wed 19:30; weekend result Sun 18:20) | Mon: S8 (Sunday's result, highlights first). Tue from the hold end: S1 for Wednesday; Tuesday's 19:30 games put L under F. Wed: S2, D shows "Last night". Stakes include Tuesday's results | Matches tab opens on the midweek round (§5.1) |
| **International break** | F ("International break · Next · Sat 22 Nov") → N (5) → W (who's due back before the 22nd) → T → P (often awarded in breaks) → G | Team-news digest only |
| **No followed club** | Big-game hero with state logic, "Choose your club", then the S1 order | Belled matches only |

---

## 4. Match centre

The same screen for any match. "Followed" marks extras shown only when a followed club plays.

### 4.1 Header per state

| State | Content, most important first | Hide |
|---|---|---|
| **S0–S2** | Crests and names; "11th · 18 pts" per side; kick-off time large; date; "in 3 days" / "in 3 h 12 min"; info line: ground · referee (once appointed) · matchweek; bell | Score, clock, scorer lines, attendance |
| **S1 Time TBC** | As above, date "Provisionally Sat 20 Mar", time "TBC" | Countdown |
| **S3** | As S2 plus a "Line-ups out" chip and formations under the crests ("4-3-1-2"); countdown in minutes | Line-ups ETA |
| **S4, S6** | Score; clock with "+4" board once announced; scorers per side (surname, minutes, "(pen)", "(og)" from `goalType`); red cards. In S6 a small "HT 1–0" | Kick-off time, countdown, positions (they live in As it stands), form |
| **S5** | Score; "Half-time"; "Back about 21:02"; scorers; red cards | Clock |
| **S7, S8** | Score; "Full time"; "HT 1–0"; scorers; red cards; info line: ground · attendance · referee | Clock, live chip, countdown |
| **S9** | "Postponed" with the original date struck through, plus "Rearranged: Wed 14 Jan · 19:30" when known; or "Abandoned after 67'" with the score | Score (postponed), countdown |

### 4.2 Tabs, order and default per state

| State | Tabs in order | Opens on | Why |
|---|---|---|---|
| S0, S1, S2 | **Preview** · Line-ups · Table | Preview | Team news and stakes are the question |
| S3 | **Line-ups** · Preview · Table | Line-ups | The XI is the news |
| S4 (incl. Early), S5, S6 | **Live** · Stats · Line-ups · Commentary · Table | Live | Stats is inserted 2nd once MSTATS has any non-null value besides possession (usually by 2') |
| S7, S8 | **Summary** · Stats · Line-ups · Commentary · Table | Summary | Live is renamed Summary in the same slot |
| S9 Postponed | **Info** · Table | Info | — |
| S9 Abandoned | **Summary** · Stats · Line-ups · Commentary | Summary | As at abandonment |

- **Never yank.** When the state changes while the screen is open, the selected tab stays selected even if it no longer belongs to the new set (Preview after kick-off); it disappears when the user leaves the screen or picks another tab. A newly default tab gets a "new" dot. Defaults apply to new opens.
- **Deep links** (`plbox://match/{id}?section=`): goal, red card, penalty → `live` (or `summary` after FT) scrolled to the event; line-ups → `lineups`; half-time → `live`; full time and highlights → `summary`; postponed → `info`; kick-off moved → `preview`. Add `table` and `info` to the section names.

### 4.3 Preview (S0–S2; second tab in S3)

| # | Block | Data | Rule |
|---|---|---|---|
| 0 | "Line-ups due about 18:55 · Notify me" (switch bound to this match's line-ups alert) | — | S2 only; hidden when that alert is already on |
| 1 | **Team news**, both sides (followed club first, else home first). Rows: player, status (Out / Doubtful 75% / Suspended until 13 Dec / One booking from a ban), detail ("Knee · back 6 Dec"), "updated 2 d ago". Max 6 per side, then "+n". Link to the club's team-news article when one exists. "No reported absences" for a side with none | FPL_BOOT ⋈ SQUAD; BanWatch; CONTENT team-news class | Hidden in S3 (Line-ups has "Not in squad"). Whole block hidden when FPL is unreachable |
| 2 | **Table and stakes**: both positions, points, the gap. S2–S3, followed: the stakes line | STANDINGS; Stakes | — |
| 3 | **Form**: last 5 per side, each with opponent crest, score, H/A | TEAMFORM | — |
| 4 | **Previous meetings**: up to 5, newest first, this match excluded; a meeting this season is labelled "Reverse fixture" | PREVIEW.previousMeetings | — |
| 5 | **Venue form and season**: the home side's home record vs the away side's away record (W-D-L, GF–GA, pts); then xG, goals for, goals against, clean sheets with league rank | STANDINGS home/away; PREVIEW.seasonPerformance; CLUB_LB | Season numbers hidden until both clubs have played 3 |
| 6 | **Key players**: each side's top scorer (goals, xG) and top assister; penalty taker (FPL `penalties_order` = 1); marked when FPL flags them | PLAYER_LB, PSTATS, FPL_BOOT | — |
| 7 | **Head to head**, all-time PL | H2H | — |
| 8 | **Officials and managers**: referee, assistants, fourth official, VAR (appointed about 5 days out); managers from each club's last LINEUPS until this match's arrive | OFFICIALS, LINEUPS.managers | Hidden when empty |
| 9 | **Reading**: up to 3 match-specific items | CONTENT, classified | — |

### 4.4 Line-ups

| State | Blocks in order |
|---|---|
| **S0–S2** | 1. Banner: "Official line-ups about an hour before kick-off" (S2: "due about 18:55"). 2. **Last starting XI** per side, labelled "Last PL starting XI · v Brentford (D 1–1) · 29 Nov · 4-3-3", drawn from that match's LINEUPS `formation.lineup`, with FPL overlays on each player (injured, doubtful %, suspended). Followed side expanded, the other collapsed (neutral match: both expanded). No bench. 3. "Also unavailable": FPL-flagged squad players not in that XI |
| **S3** | 1. **Changes** per side: "2 changes · In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)", or "Unchanged". 2. Pitch with both XIs, formations, captains, a "new" mark on changed starters. 3. Benches. 4. **Not in squad**: players who started the previous PL match or started ≥ 50% of the club's PL matches (FPL `starts` ÷ STANDINGS played), in neither XI nor bench, with the FPL reason or "no reason given". 5. Managers |
| **S4–S6** | 1. Pitch with live marks: goals, assists, yellow, red, the minute subbed off. 2. Benches, used subs first with "on 62'". 3. Not in squad, collapsed. The Changes block is gone |
| **S7, S8** | As live, final, plus FPL bonus marks 3/2/1 with a legend "FPL bonus" ("provisional" until `bonus_added`) |

### 4.5 Live

Blocks have one fixed order for S4 and S6, including late drama. Blocks appear or leave by their own rule; nothing ever moves.

| # | Block | Data | Rule |
|---|---|---|---|
| 1 | **Now**: the 3 newest meaningful commentary lines (Appendix A.5), rendered short, with minute | COMMENTARY `_sort=timestamp:desc` | 5 lines in Late and close |
| 2 | **Starting XIs** as text, one line per side: formation and surnames by line, changes marked → Line-ups | LINEUPS | Only in S4 Early |
| 3 | **Momentum**: the match so far, goal and red markers, a now-line. Caption only when the Momentum rule holds: "Fulham on top · last 10 min". Late and close: the last 20 minutes are emphasised and a **Pressure** line is added: "Last 10 min: Spurs 4 attempts, 3 corners · Fulham 1 attempt, 0 corners", plus the "+5" board once announced | MOMENTUM (60 s); COMMENTARY for Pressure | From ≥ 5 per-minute entries (about 6'). Never labelled win probability |
| 4 | **As it stands**: 5 rows around the main club with live chips, plus "If it ends like this: 9th ▲2". Late and close adds **Swing**: "A Spurs goal: 7th ▲4 · A Fulham goal: 13th ▼2" | AsItStands, Swing | Followed club playing, or either club is AffectsYou. A short block, so it sits above the long list |
| 5 | **Key events, newest first**: goals (scorer, assist, running score), red cards with reason (MOMENTUM `cardReason`), penalties, VAR decisions, woodwork, yellows, subs (with "injury" from commentary), "+N added", period chips | EVENTS, TIMELINE, MOMENTUM, COMMENTARY | From the first event after kick-off; the latest 12, then "All" |
| 6 | **Key stats**: xG, shots (on target), big chances, possession, corners → Stats | MSTATS (null = 0) | Once Stats exists |
| 7 | **Elsewhere**: other live matches as Live now rows, ranked per §3.5, at most 5 | MATCHES | Other matches live |

**Half-time (S5).** Block 1 is removed and the **HT card** is inserted at the top; the rest keep their order:
1. HT card: score, first-half scorers and cards, "Second half about 21:02"; xG, shots (on target), possession, corners; threat share "Spurs 62% of the threat" (Appendix A.4).
2. Momentum, first half, complete.
3. As it stands.
4. Key events, newest first.
5. Elsewhere (most at HT too).

Key stats are hidden at HT: the HT card carries them.

At the second-half kick-off the HT card leaves and Now returns at the top.

**Hidden in every live layout:** Preview content, team news, form, H2H, countdown, line-ups ETA, season stats, news, attendance.

### 4.6 Summary

**S7 (0–3 h after FT)**

| # | Block | Data |
|---|---|---|
| 1 | **Highlights** tile, only once published (thumbnail from `leadMedia`, our own title "Highlights · Spurs 2–1 Fulham"; tap opens `hotlinkUrl`) | CONTENT highlights class |
| 2 | **What it means**. Followed: "Spurs beat Fulham 2–1 · up to 7th ▲4 · 21 pts" (+ "as it stands"), mini table ±2, "Next · Sun 6 Dec · 16:30 · Arsenal (H)". Neutral: both clubs' new positions | AsItStands, Baseline, SeasonIndex |
| 3 | **Key events, chronological**: goals with assist, pen, og, reds, VAR, missed penalties, period chips with the HT score. Subs and yellows folded under "Show all" | EVENTS, TIMELINE, COMMENTARY |
| 4 | **Top performers**: BPS top 3 across both teams, each with a reason ("2 goals", "6 saves, clean sheet"), labelled "FPL bonus · provisional" until `bonus_added` | TopPerformers |
| 5 | **Momentum**, full match, with goal and red markers | MOMENTUM |
| 6 | **Key stats** + "All stats" | MSTATS (refetched at FT + 15 min, then cached forever) |
| 7 | **Report and reaction**: match-specific items, no roundups | CONTENT |
| 8 | **Elsewhere**, compact | Only while other matches are live |
| 9 | **Match info**: ground, attendance, referee and VAR, managers | MATCH, OFFICIALS, LINEUPS |

**S8:** the same order. Block 2 loses "as it stands" once every match of that day has finished. Block 4 drops "provisional" once `bonus_added`. Block 8 is gone.

**Hidden after FT on every match surface:** Preview, team news, form, H2H, countdown, Now, the now-line, live chips, line-ups ETA, stakes, bell.

### 4.7 Stats (from the first non-null stat)

Order: xG (and xG on target); possession; shots, on target, big chances created, big chances missed; corners, touches in the opposition box, offsides; passes and accuracy; tackles won, interceptions, clearances, saves; fouls, yellows, reds.
- MSTATS returns null for zero while live: render null as 0.
- Possession and shots always show; xG shows once either side has a shot; every other row shows once either side is above 0.
- Rare rows (woodwork, errors leading to a goal, penalties won) only when non-zero.
- At HT the caption reads "First half". There are no per-half splits, so there is no toggle.

### 4.8 Commentary (S4 onwards)

- Live: newest first, chips "Key | All". Key types: goal, own goal, penalty\*, red card, second yellow, yellow card, substitution, post, attempt saved, added time, start, end 1, end 2, end 14, any entry whose text contains "VAR".
- After FT: oldest first, with a "Latest first" toggle.
- Never shown before kick-off (it holds only "Lineups are announced…").

### 4.9 Table tab

| State | Content |
|---|---|
| S0–S3 | The current table, both clubs highlighted; S2–S3 followed: the stakes line on top |
| S4–S7 | "As it stands": live chips, arrows vs Baseline. "Final for today" once the day's last match ends |
| S8 | The official table, arrows vs the previous matchweek |

### 4.10 Info (S9 postponed)

1. Status and original date and time.
2. Reason: a link to a CONTENT item referencing the match, when one exists.
3. "Rearranged: Wed 14 Jan · 19:30" once SeasonIndex has it, else "New date to be confirmed".
4. The club's next match card.

Preview returns when the rearranged match enters S1. **Abandoned**: Summary as it stood, under the banner "Abandoned after 67' · awaiting a decision"; no table impact.

### 4.11 Hide matrix (● shown · – hidden · ◐ conditional)

| Block | S1 | S2 | S3 | S4 Early | S4/S6 | S5 | S7 | S8 | S9 |
|---|---|---|---|---|---|---|---|---|---|
| Countdown | ● | ● | ● | – | – | – | – | – | – |
| Team news (FPL) | ◐ | ◐ | – | – | – | – | – | – | – |
| Stakes | – | ● followed | ● followed | – | – | – | – | – | – |
| Last starting XI | ● | ● | – | – | – | – | – | – | – |
| Official XI, changes | – | – | ● | XIs as text | XI + marks | XI + marks | final | final | – |
| Previous meetings, venue form, key players, H2H | ● | ● | ● (2nd tab) | – | – | – | – | – | – |
| Momentum | – | – | – | – | ● (≥ 5 entries) | 1st half | ● | ● | – |
| Key events | – | – | – | ◐ | newest first | newest first | oldest first | oldest first | abandoned only |
| Stats tab | – | – | – | ◐ | ● | ● | ● | ● | abandoned only |
| Commentary tab | – | – | – | ● | ● | ● | ● | ● | abandoned only |
| As it stands | – | – | – | – | ◐ | ◐ | → What it means | final | – |
| HT card | – | – | – | – | – | ● | – | – | – |
| Elsewhere | – | – | – | ◐ | ◐ | ◐ | ◐ | – | – |
| Highlights | – | – | – | – | – | – | ◐ | ◐ | – |
| Top performers | – | – | – | – | – | – | ◐ | ◐ | – |
| Attendance | – | – | – | – | – | – | ● | ● | – |

---

## 5. Other surfaces

### 5.1 Matches list

**Row per state** (row layout per `design.md` D13)

| State | Centre | Under the centre / sub-line | Trailing | Never shown |
|---|---|---|---|---|
| S0–S2 | "15:00" (device time), "TBC" when Time TBC | Followed or belled rows under 6 h away: "in 2 h" | Bell (filled when belled); followed rows tinted | Score, ground, positions |
| S3 | "20:00" + an "XI" tag; tapping the row opens Line-ups | — | Bell | Score |
| S4, S6 | Score in live style + "67'" / "45+2'" | "Goal · Saka 71'" or "Red card · Rice 58'" for 3 min, then removed | Red-card glyph per side; bell | Kick-off time |
| S5 | Score + "HT" | — | Red cards | — |
| S7, S8 | Score + "FT"; winner Medium weight, loser Regular | — | Play glyph once highlights exist; red cards | HT score, clock, scorers |
| S9 | "P–P" with "New date TBC" or "Rearranged · Wed 14 Jan"; abandoned: the score with "Abandoned 67'". Row at 60% opacity | — | — | Kick-off time |

- **Order within a day:** kick-off, then followed club first within a slot, then home name. Live rows never re-sort.
- **Day headers:** "Today · 2 live", "Tomorrow", "Saturday 6 December".
- **Page subtitle:** before: "Starts Fri 5 Dec, 12:30"; during: "4 played · 2 live · 4 to come"; after: "Complete · 27 goals · 3 red cards".
- **Default matchweek:** a matchweek with a live match; else the matchweek of the next unplayed match, **unless** the last completed matchweek finished under 24 h ago and that next match is more than 24 h away, in which case the completed one. A postponed match stays in its original matchweek as "P–P"; it never counts as "unplayed" for this rule.
- **Opening position:** the first live match, else today's group, else the first unplayed day.

### 5.2 Table screen

- **While any PL match is live:** "As it stands" is the default, with a toggle "Live | Before today". Subtitle "As it stands · 3 live". Playing clubs show "1–0 67'" in place of form. Arrows compare with Baseline. Ties share "=" only when points, GD and goals for are all equal.
- **After the day's last FT:** "Final for today" until STANDINGS `played` catches up, then the official table silently.
- **Nothing live:** the official STANDINGS; the Live toggle is hidden; arrows vs MW_STANDINGS(N−1).
- **Columns:** Pos, arrow, club, P, GD, Pts, form 5. Tap a row: W, D, L, GF, GA and "Next · Arsenal (H) · Sun" (from SeasonIndex). Toggle Overall | Home | Away.
- **Followed rows** are tinted. The screen opens with the main club in view; when it scrolls off, a sticky mini row of it sits at the bottom.
- **Zones:** 1–4 and 18–20 only.

### 5.3 Club page: Overview order per state of the club's focus match

**Header in every state:** crest, full name, "11th · 18 pts · GD −1", form 5, manager (from the last LINEUPS `managers`), Follow toggle, plus a status chip that opens the match: "Live 1–0 67'", "HT 1–0", "FT 2–1 · W", "Next · Sun 16:30" or "Postponed".

| # | S0, S1 | S2, S3 | S4–S6 | S7, S8 | S9 |
|---|---|---|---|---|---|
| 1 | **Next match** card (S1 adds the team-news line and ban line) | **Match-day card**: S2 countdown, team news both sides, stakes, line-ups ETA; S3 the XI and changes | **Live card**: score, clock, scorers, Now line → Live | **Result card**: score, scorers, table impact, top performer; highlights first when published | **Postponed** card |
| 2 | Last result (S0 always; S1 if under 72 h) | Squad watch (S2); Not in squad (S3) | As it stands ±2 | Next match card | Next match card |
| 3 | Squad watch ("Full squad available" when empty) | Form | Form | Table ±2 (as it stands → final) | Squad watch |
| 4 | Form | Table ±2 | Season numbers | News (report and reaction first) | Form |
| 5 | Table ±2 | News (team-news and line-up articles first) | — | Form (with this result) | Table ±2 |
| 6 | News | Season numbers | — | Season numbers | News |
| 7 | Season numbers | Top performers | — | Top performers | Season numbers |
| 8 | Top performers | Home and away, Season path | — | Home and away, Season path | Top performers, Home and away, Season path |
| 9 | Home and away, Season path | — | — | Squad watch | — |

- Live hides news, top performers, season path and home and away: the page is a launch pad to the match.
- **Squad section:** each card gains an availability badge: injured with return date, doubtful %, suspended, "4 yellows".
- **Matches section:** while live, the live row sits at the top of Fixtures.

### 5.4 Player page order

1. **Header** (name, number, position, club, flag, age).
2. **Availability banner**, only when not fully available: "Thigh injury · expected back 20 Dec", "75% chance of playing", "Suspended until 13 Dec", "Unavailable · not included in squad". Plus "One booking from a ban" when BanWatch says so. (FPL_BOOT)
3. **This match**, only while his club is in S3–S8: S3 "Starting v Fulham" / "On the bench" / "Not in squad (knee)"; live "On since 62' · goal 71' · yellow 80'"; FT "90 min · 2 goals · FPL bonus 3 (provisional)". (LINEUPS, EVENTS, FPL_FIX)
4. **Season card** with rank chips ("6th in the Golden Boot race"). (PSTATS, PLAYER_LB)
5. **Recent matches**, last 5. (PMATCHES)
6. **Discipline and set pieces**: "4 yellows · one more before Spurs' 19th match = 1-match ban"; reds; "Penalties: 1st choice · Corners: 2nd". Each line hidden when zero or null. (FPL_BOOT, `LeagueRules`)
7. **BioStrip** (height, foot, joined).
8. **Career**.
9. **News mentioning him**: CONTENT items with an `SDP_FOOTBALL_PLAYER:{id}` reference; hidden when none.

Hidden: the season card with no minutes ("No Premier League minutes this season" replaces it); keeper tiles for outfielders and attacking tiles for keepers; any per-90 figure under 270 minutes.

### 5.5 News and Stats tabs

- **News tab:** "Your clubs" first in every state; content classified per Appendix A.3.
- **Stats tab:** unchanged; no "live" claims (PLAYER_LB doesn't update during matches).
- **On Today:** per §3.3. Summary:

| Item | S0 | S1 | S2 | S3–S6 | S7 | S8 | S9 |
|---|---|---|---|---|---|---|---|
| Club news | 2nd after live (5 items) | low (3) | — | — | — | after live (3, report first) | after live (why first) |
| Match reading | — | — | last (≤ 2) | — | last (≤ 2) | — | — |
| Highlights (own match) | — | — | — | — | in F | first in F | — |
| Golden Boot, Player of the Month | yes | yes | — | — | — | yes | — |

---

## 6. Notifications

### 6.1 Channels and defaults

Keep the existing channel ids; rename display names; add `news`.

| Channel id (display name) | Importance | Carries |
|---|---|---|
| `goals` ("Goals and red cards") | High | Goal, goal ruled out, penalty, red card |
| `events` ("Match status") | Default | Half-time, full time, kick-off, postponed, abandoned |
| `prematch` ("Line-ups and fixtures") | Default | Line-ups, kick-off moved, time confirmed, rearranged |
| `news` ("Team news and highlights") | Low (silent) | Team-news digest, ban triggered, highlights, Player/Manager of the Month |
| `live` ("Live score") | Low, ongoing | The Live Update |

| Event | Main club | Other followed club | Belled match |
|---|---|---|---|
| Line-ups | On | On | Off |
| Live Update | On | On | On |
| Kick-off | Only when Live Update is off or not permitted | same | same |
| Goal, goal ruled out | On | On | On |
| Penalty awarded / saved / missed | On | On | Off |
| Red card | On | On | On |
| Half-time | On | On | Off |
| Full time | On | On | On |
| Ban triggered | On | On | — |
| Highlights | On | On | Off |
| Kick-off moved, time confirmed, postponed, abandoned, rearranged | On | On | On |
| Team-news digest | On | Off | — |
| Player/Manager of the Month | On | On | — |

No league-wide alerts. The pre-match reminder is removed: the line-ups alert and the Live Update replace it.

### 6.2 Copy rules

- **In-match events** (goal, ruled out, penalty, red card): **title = the score line** with short names, home–away: "Spurs 1–1 Fulham". **Text starts with what it means**, then who and when: "Fulham equalise · Iwobi 61' · assist King". The title is never truncated (short names ≤ 11 characters) and the meaning is on the lock screen's one text line.
- Minutes "67'", "90+4'". Scores with an en dash. No exclamation marks, no emoji.
- Large icon: the scorer's or carded player's cut-out, else the acting club's crest (`design.md` §5.1).
- `setOnlyAlertOnce` for every silent correction.

### 6.3 Catalogue

| Event | Fires when | Title | Text (collapsed) | Expanded / extras | Tag, tap |
|---|---|---|---|---|---|
| **Line-ups** | The followed club's LINEUPS first has ≥ 11 players | "Spurs XI · 2 changes" / "Spurs XI · unchanged" | "In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)" | BigText: "4-3-1-2: Kinsky; Porro, van Hecke, van de Ven (c), Udogie; Gray, Tonali, Espanha Fernandes; Gallagher; Marmoush, Williams-Barnett" / "Not in squad: Richarlison" / "Fulham 4-2-3-1 · 1 change: Iwobi in" (appended silently when their XI lands). Action "See line-ups" | `lineups:{match}` → Line-ups |
| **Kick-off** (only when no Live Update) | `period` → `FirstHalf` | "Kick-off · Spurs v Fulham" | "Tottenham Hotspur Stadium · Ref Paul Tierney" | — | `ko:{match}` → Live |
| **Goal** | MATCH score rises (fast path), enriched from EVENTS | "Spurs 1–0 Fulham" | Phrase (table below) + "· Marmoush 23' · assist Gallagher". Variants: "· Marmoush 23' (pen)"; "· own goal, Bassey 34'"; scorer unknown after the poll: "· 23' · scorer to follow", filled in silently later | Line 2, followed, when the live position changes: "As it stands: Spurs up to 9th ▲2". Action "Mute match" | `goal:{match}:{n}` (n = goal number by score sum) → Live at the event |
| **Several goals in one poll** | ≥ 2 new goals in one poll | "Spurs 2–1 Fulham" | "2 goals · Marmoush 67' · Iwobi 70' (pen)" | — | one tag per goal, posted as one alert |
| **Goal ruled out** | MATCH score drops, or an alerted goal is missing from EVENTS for 2 polls | New score: "Spurs 0–0 Fulham" | "Goal ruled out · Marmoush 23'" + " · VAR" when commentary mentions VAR | **Replaces** the goal notification (same tag) and alerts | same tag → Live |
| **Penalty** | COMMENTARY entry of type `penalty won`/`penalty conceded`, or text starting "Penalty {club}." (types unverified; no alert if neither matches) | Score line | "Penalty to Spurs · won by Gallagher · 67'" | Scored → this notification is cancelled and the goal alert posts. Saved/missed → same tag, alerts: "Penalty saved · Kinsky denies Iwobi · 68'" / "Penalty missed · Marmoush · 68'" | `pen:{match}:{n}` → Live |
| **Red card** | EVENTS card `StraightRed` or second yellow | Score line | "Red card · Fulham down to 10 · Bassey 58' (second yellow)"; "down to 9" for a second red on one side | Large icon: the player | `red:{match}:{event}` → Live |
| **Ban triggered** (followed club's player) | A booking takes his PL yellows to a threshold (BanWatch) | "van de Ven will miss Arsenal" (the club's next PL match; "the next two PL matches" at 10) | "5th Premier League booking · one-match ban · 71'" | — | `ban:{player}` → Player |
| **Half-time** | `period` → `HalfTime` | "Half-time · Spurs 1–0 Fulham" | "Marmoush 23' · xG 1.24–0.31 · on target 4–1" (+ " · Fulham down to 10") | Line 2, followed: "As it stands: Spurs 9th ▲2" | `ht:{match}` → Live (HT layout) |
| **Full time** | `period` → `FullTime` | "Full time · Spurs 2–1 Fulham" | Followed: "Win · up to 7th ▲4" (+ " · as it stands"), "Draw · stay 11th", "Defeat · down to 12th ▼1". Belled: scorers "Saka 23', Havertz 70' · Palmer 51' (pen)" | BigText: result line + "· 21 pts" / "Spurs: Marmoush 23', 67'" / "Fulham: Iwobi 61'" / "Red: Bassey 58'" / "Next: Arsenal (H) · Sun 6 Dec 16:30". Silent updates: "as it stands" dropped when the day's last match ends; scorer fixes at FT + 15 min. Large icon: winner's crest (followed club's on a draw) | `ft:{match}` → Summary |
| **Highlights** | A highlights item references a followed club's match | If the FT notification is still showing: it gains the action "Watch highlights" and the text suffix " · Highlights ready", silently. Otherwise post: "Highlights · Spurs 2–1 Fulham" | "Tap to watch" | Tap opens `hotlinkUrl` | `ft:{match}` or `hl:{match}` |
| **Kick-off moved** | Daily SeasonIndex diff, followed or belled match, not a placeholder | "Kick-off moved · Spurs v Arsenal" | "Now Sun 14 Dec 16:30 (was Sat 13 Dec 15:00)" | — | `fx:{match}` → Preview |
| **Time confirmed** | A placeholder kick-off becomes real. Several in one diff → one notification | "Time confirmed · Spurs v Arsenal" / "3 Spurs fixtures confirmed" | "Sun 14 Mar 16:30" / one line per match in BigText | — | `fx:{match}` / `fx:batch` → Club, Matches section |
| **Postponed** | State → S9 postponed | "Postponed · Spurs v Fulham" | "Was Thu 3 Dec 20:00 · new date to be confirmed" | Later, same tag: "Rearranged · Spurs v Fulham" / "Wed 14 Jan 19:30" | `off:{match}` → Info |
| **Abandoned** | State → S9 abandoned | "Abandoned · Spurs 1–0 Fulham" | "Stopped after 67'" | — | `off:{match}` → Summary |
| **Team-news digest** | The main club's FPL statuses or news changed since the last digest. Sent at 18:00 local the day before a match and at kick-off − 3 h; outside match weeks at most once a day at 18:00. Suppressed from kick-off − 75 min until FT | "Spurs team news" | "Tel back in contention · Mudryk out (ankle, return unknown)" | — | `tn:{club}` → Preview team news if the next match is within 7 days, else Club |
| **Player/Manager of the Month** | A new AWARDS entry for a followed club's player or manager | "Player of the Month · Marmoush" | "Spurs · November" | — | `award:{date}` → Player |

**Goal phrase** (S = scoring club; own goals count for the benefiting club; "late" = minute ≥ 85):

| Before → after, from S's side | Phrase | Late |
|---|---|---|
| Level → ahead | "Spurs lead" | "Spurs go ahead late" |
| Behind by 1 → level | "Fulham equalise" | "Fulham equalise late" |
| Ahead → further ahead | "Spurs extend the lead" | same |
| Behind by 2+ → still behind | "Fulham pull one back" | same |

### 6.4 The Live Update (pinned live notification)

Rules: promoted ongoing, ProgressStyle (MetricStyle can't place goals), not colorized, no custom views, never part of a group. **At most 2 at once**: main club's match first, then another followed club's, then belled (earliest kick-off). Any further watched live match goes into a subText. If the user dismisses one, it is not reposted for that match (`setDeleteIntent`). **Actions:** "Mute until full time" (alerts muted; the pin stays), "Unpin" (required by Android for sports). Tap → Live.

| Phase | Title | Text | Status chip (≤ 6 characters: Android shows the whole text only under 7) | Progress | subText |
|---|---|---|---|---|---|
| **Pre** (kick-off − 15 min → kick-off) | "Spurs v Fulham" | S3: "Kick-off 20:00 · 4-3-1-2, 2 changes"; S2: "Kick-off 20:00 · Tottenham Hotspur Stadium" | `setWhen(kick-off)` countdown ("12min"); no short text | Empty, two 45-minute segments; start/end icons = home/away crests | "Matchweek 13" |
| **S4 Early** | "Spurs 0–0 Fulham" | "4' · kicked off 20:01" | "0–0" | Minute; tracker = ball | as below |
| **S4, S6** | "Spurs 1–0 Fulham" | "67' · Marmoush 23'" (the latest goal or red: "67' · Bassey sent off 58'"); "· Fulham 10 men" appended when a red isn't the latest | "1–0" | Minute (45+3' maps to 48); points at goals in the scorer's colour and at reds, newest 4 kept | Other watched live matches, max 2: "ARS 1–0 CHE 64' · LIV 0–0 MCI HT"; if none, followed: "As it stands: 9th ▲2" when changed; else "Matchweek 13" |
| **Stoppage** | same | "90+3' (+5) · Marmoush 23'" | "1–0" | Held at the period's end until the segment grows by the announced time | same |
| **S6 Late and close** | same | as S6 | "1–0" | as S6 | If no other watched match is live: "If it ends now: 7th ▲4" |
| **S5** | "Spurs 1–0 Fulham" | "Half-time · back about 21:02" | "HT 1–0" | Frozen at 45 | same |
| **S7** | — | Cancelled the moment `FullTime` is seen; the FT alert posts at once. If another watched match is live, its Live Update carries on | — | — | — |
| **S9** | — | Cancelled; the status alert posts | — | — | — |

### 6.5 Grouping, lifecycle and corrections

- **Group** per match `match:{id}`; summary "Spurs 2–1 Fulham · 78'". Newest first.
- **At FT:** cancel the match's line-ups, kick-off, goal, penalty, red and HT notifications. The FT notification is the only one left and its BigText holds every goal and red card. Two followed matches → two groups, one FT card each.
- **Corrections** reuse the tag: a corrected scorer, assist or minute updates silently; a ruled-out goal alerts.
- **Merge:** events seen in the same poll become one alert. Separate polls alert separately.
- **Catch-up** after Doze or offline: events more than 10 min old are not alerted one by one; they are folded silently into the group and the Live Update. If the match finished while offline, only the FT notification posts.
- **Keys** are stored so a restart never re-alerts.

---

## 7. Transitions and freshness

### 7.1 What changes at each transition (the recorded match)

| Time (Thu 3 Dec) | Transition | Today | Match centre | Notifications |
|---|---|---|---|---|
| 00:00 | S1 → S2 | Card becomes the match-day card: countdown, team news both sides, stakes, line-ups ETA. N, P, G leave; M may appear | Preview gains the "Line-ups due" row and stakes | Team-news digest was due 18:00 the day before |
| 17:00 | — | — | — | Team-news digest if anything changed since |
| 18:55 | S2 → S3 | Card shows "Spurs XI · 2 changes" and the XI. Team-news lines and the line-ups ETA leave; M leaves | Default becomes **Line-ups** (selected tab kept, "new" dot). Preview drops team news | Line-ups alert; the team-news digest is suppressed from 18:45 |
| 19:45 | — | — | — | Live Update appears (pre) |
| 20:01 | S3 → S4 Early | Card shows "0–0 · 1'". Countdown, stakes, XI leave | Preview removed (sticky if selected). Live inserted first, then Line-ups, Commentary, Table; Stats once the first stat lands | Live Update "0–0" |
| ~20:07 | Momentum ≥ 5 entries | — | Momentum appears | — |
| 20:10 | S4 Early → S4 | Momentum caption possible | XI text block leaves | — |
| ~20:48 | S4 → S5 | HT digest and "back about 21:02" | HT card inserted at the top of Live; Now removed | HT alert; Live Update "HT 1–0", frozen |
| ~21:03 | S5 → S6 | Now line returns | HT card leaves; Now returns | Live Update resumes; no alert |
| 21:40 (85') | S6 → Late and close | Swing line | Now 5 lines, Pressure line, Swing | Live Update subText "If it ends now" |
| ~21:52 | S6 → S7 | Result card; L/A/D around it | Live renamed **Summary**, re-sorted oldest first (the only reorder). As it stands → What it means. Live chips go | Live Update cancelled; FT alert; earlier alerts cancelled |
| 21:52 + n | S7 + H | Highlights tile inserted in the card | Highlights inserted as Summary block 1 | FT alert gains "Watch highlights" |
| ~00:52 | S7 → S8 | N returns (report first); P, G return | No change | — |
| Fri ~21:52 | S8 → S1 (hold end: FT + 24 h, earlier than Arsenal KO − 24 h) | The Arsenal match leads, with "Last · W 2–1 v Fulham" | — | — |

### 7.2 Polling per state

Background polling only for watched matches (followed clubs and belled). Foreground follows what is on screen. FPL and CONTENT failures never block anything.

| State | Foreground | Background |
|---|---|---|
| **S0** | Current matchweek 10 min; CONTENT on open (10 min TTL); FPL_BOOT 6 h | SeasonIndex future matchweeks daily (for Kick-off moved / Time confirmed); FPL_BOOT 6 h (digest) |
| **S1** | As S0; OFFICIALS 6 h until filled; PREVIEW 24 h; FPL_BOOT 3 h | As S0; FPL_BOOT 3 h from kick-off − 2 days |
| **S2** | FPL_BOOT 1 h; CONTENT (match) 30 min | Alarm at kick-off − 80 min starts the service: LINEUPS every 2 min until both sides are found |
| **S3** | LINEUPS 2 min until both sides (Partial); MATCH 60 s from kick-off − 5 min | Same |
| **S4, S6** | MATCH and EVENTS 20 s; COMMENTARY 30 s; MSTATS and MOMENTUM 60 s; current matchweek 30 s (other live scores, As it stands) | MATCH and EVENTS 30 s; COMMENTARY 30 s (penalties, VAR, added time); current matchweek 60 s (subText, As it stands) |
| **S5** | MATCH 30 s; MSTATS once at HT | MATCH 60 s |
| **S7** | At FT: final EVENTS, MSTATS, MOMENTUM, TIMELINE; again at FT + 15 min, then cached forever. STANDINGS every 2 min until `played` rises (cap 60 min). FPL_FIX and FPL_STATUS every 15 min until `bonus_added` (cap 3 h). CONTENT highlights every 10 min | CONTENT highlights every 30 min until found or FT + 14 h (highlights land 2–7 h after FT, sometimes the next morning) |
| **S8** | CONTENT on resume | Highlights poll continues as above |
| **S9** | SeasonIndex for that matchweek on open | Daily, until a new date appears |

### 7.3 Staleness and failure

- Live surfaces show "Updated 2 min ago" when the last good MATCH poll is over 90 s old; offline shows the `design.md` StaleBanner.
- The clock extrapolates at most 2 min past the last poll, then holds.
- FPL down: team news, ban lines, top performers and availability banners are absent; nothing else moves.
- Highlights never get a "coming soon" placeholder.

---

## Appendix A. Data this spec adds

### A.1 FPL aliases (optional source; add to `docs/sources.md`)

Base `https://fantasy.premierleague.com/api/`. Verified on 3 Dec 2026.

| Alias | Path | Fields used | Cache |
|---|---|---|---|
| FPL_BOOT | `bootstrap-static/` | `teams[].code` (= PL team id); `elements[]`: `code` (= PL player id; also `opta_code` "p223340"), `team_code`, `status` (a, d, i, s, u, n), `chance_of_playing_next_round`, `news`, `news_added`, `yellow_cards`, `red_cards`, `starts`, `minutes`, `penalties_order`, `corners_and_indirect_freekicks_order`, `direct_freekicks_order`; `events[]` (`id`, `is_current`) | 1–6 h by state |
| FPL_FIX | `fixtures/?event={gw}` | `code` (= PL matchId), `stats[]` `bps` and `bonus` | 15 min after FT until bonus added |
| FPL_STATUS | `event-status/` | `status[].bonus_added` per date | 15 min after FT |

**Status filter.** Show `i`, `d`, `s`, `n`. Show `u` only when `news` is not a transfer or loan (drop news matching "has joined", "loan", "permanently", "left the club"). Verified: Vicario, Romero, Sarr are `u` because they left; Richarlison is `u` with "not included in squad." and **must** show.

### A.2 Derived values

| Value | Computation |
|---|---|
| **Baseline** | STANDINGS with every match that kicked off today removed (subtract its result where `played` already counts it), re-ranked. Arrows on live and same-day tables compare with it |
| **AsItStands** | STANDINGS; for each match live or finished today whose result `played` doesn't yet count (compare `played` with the club's FullTime count in SeasonIndex), add the current score (3/1/0 points, GD, GF). Rank by points, GD, goals for (STANDINGS is `live:false` and doesn't move during play, verified) |
| **Stakes** | AsItStands with the focus match set to 1–0, 0–0, 0–1 from the club's side → three positions. Label "if other results stand" unless no other match of the matchweek remains. Hidden when all three are equal |
| **Swing** | AsItStands with one more goal for each side |
| **TableImpact** | Position under AsItStands at FT vs Baseline: "Up to 7th ▲4", "Down to 12th ▼1", "Stay 11th". "as it stands" while any other match today is live or still to play |
| **ResultWord / headline** | "Win" / "Draw" / "Defeat"; "Spurs beat Fulham 2–1" / "Spurs draw 1–1 with Fulham" / "Spurs lose 2–1 to Fulham" (winner's score first, prose only) |
| **LastXI** | LINEUPS of CLUB_FORM `form[0].matchId`: starting XI, `formation.lineup`, date, result |
| **XIChanges** | In = this XI − LastXI; Out = LastXI − this XI, each with a reason: on the bench (in `subs`), injured / suspended / doubtful (FPL), else "not in squad" |
| **BanWatch** | FPL `yellow_cards` (PL only; cup cautions are separate competitions) against `LeagueRules`: 5 by the club's 19th PL match → 1 match; 10 by the 32nd → 2; 15 → 3. "One booking from a ban" = 4 with the next match ≤ 19th, 9 with the next ≤ 32nd, or 14. Live: add this match's yellows from EVENTS |
| **AffectsYou** | A match involving a club within ±3 places of the main club at Baseline, or the main club's next opponent |
| **Momentum rule** | Caption "{Club} on top · last 10 min" when the sign of MOMENTUM `Combined` favoured that club in at least 7 of the last 10 entries |
| **Threat share** | Σ Home ÷ Σ (Home + Away) over the half's MOMENTUM entries: "Spurs 62% of the threat" |
| **Pressure** | Per team (`team1`), COMMENTARY entries of type attempt saved, miss, attempt blocked, post, goal, and of type corner, over the last 10 match minutes |
| **TopPerformers** | FPL_FIX `bps` for the fixture, top 3 across both teams, mapped to PL ids by `code`; reason from his events and stats. "provisional" until `bonus_added`. Shown only after FT |
| **KickoffMoved / TimeConfirmed** | Daily diff of SeasonIndex kick-offs for watched matches against stored values; a change away from a placeholder is TimeConfirmed |
| **LineupsEta** | Kick-off − 65 min |
| **RestartTime** | §2.3 |

### A.3 CONTENT classes

`references=SDP_FOOTBALL_MATCH:{id}` also returns roundups, votes and the league injury roundup (verified). Classify every item:

| Class | Rule |
|---|---|
| Match-specific | References this match and has at most 2 `SDP_FOOTBALL_MATCH` references |
| **Highlights** | Type `text`, tag `Highlights` or `label:Match highlights`, references the match; `hotlinkUrl` is a YouTube or club URL (verified: the `video` feed doesn't carry them). Display our own title "Highlights · Spurs 2–1 Fulham", never the item title (verified: emoji and all-caps clickbait) |
| Team news | Tag `ClubTeamNews` or `franchise:injury-news`, or a title containing "team news" |
| Line-up article | Match-specific, published within 10 min of `LINEUP_CONFIRMED` |
| Always drop | `content-type:game`, `label:Gaming`, `series:gaming`, `label:Giveaways`, award votes (an `*-award` tag and a title starting "Vote", "Pick", "Choose" or "Select"), blank titles |

### A.4 COMMENTARY

Entries carry `type`, `time` ("90'+7'"), `team1`, `player1`, `player2`, `comment` (verified). `_sort=timestamp:desc` returns newest first, at most 100 per page. Types seen: lineup, start, end 1, end 2, end 14, goal, miss, attempt saved, attempt blocked, post, corner, offside, free kick won, free kick lost, yellow card, substitution (text adds "because of an injury"), added time, start delay, end delay. **Not yet seen:** penalty, red card, second yellow, own goal, VAR types: match on text ("Penalty", "VAR", "red card") until a replay shows them.

### A.5 The Now line and Now block

Meaningful types and their short form (names resolved from `player1`/`player2`, else taken from the text):

| Type | Short form |
|---|---|
| goal / own goal | "Goal · Marmoush (Spurs)" |
| penalty\* | "Penalty to Spurs" / "Penalty saved" / "Penalty missed" |
| red card, second yellow | "Bassey sent off" |
| yellow card | "Gallagher booked" |
| substitution | "Spurs: Kudus on, Gray off" (+ " (injury)") |
| post | "Marmoush hits the woodwork" |
| attempt saved / miss / attempt blocked | "Marmoush shot saved" / "Marmoush off target" / "Marmoush shot blocked" ("header" when the text says so) |
| corner | "Corner, Fulham" |
| added time | "+5 added" |
| text contains "VAR" | first sentence of the text, verbatim |

Excluded: free kick won/lost, offside, lineup, start/end delay. Fallback: the first sentence of `comment`, cut at 60 characters.

---

## Appendix B. Decisions where the proposals disagreed

| # | Topic | Decision | Why |
|---|---|---|---|
| B1 | S3 trigger | LINEUPS ≥ 11 players (data), no clock window | Line-ups land at about KO − 65 (verified); a clock trigger shows an empty state |
| B2 | S2 start | Local match day **or** < 12 h | Covers devices outside the UK |
| B3 | Late threshold | 80' with \|diff\| ≤ 1 | Two of three proposals; 75' fires too often |
| B4 | Kick-off delayed | At KO + 5 min | MATCH is polled every 60 s pre-match and the period lags |
| B5 | Result hold | FT + 24 h or next KO − 24 h, floor 08:00 next morning | 18 h dropped Sunday-night results before breakfast; 36 h overlapped midweek rounds |
| B6 | Card ranking | State tier, then main club | A live second club matters more than the main club playing tomorrow |
| B7 | Belled matches | Never a focus card | Bells are per match, not identity; Live now and alerts cover them |
| B8 | Live now | Always vertical rows | 6–7 matches at 15:00 must be readable without swiping |
| B9 | As it stands snippet | Only when another live match involves a neighbour | Otherwise the card's line says it; avoids a duplicate block |
| B10 | Team news on Today | A line in the card in S1–S2, a section only in S0 | One place per state; the full list is one tap away in Preview |
| B11 | Live tab order | Now → Momentum → As it stands → Key events → Key stats → Elsewhere, fixed through late drama | The header already shows score, scorers and reds; Now and Momentum answer "what's happening, who's on top"; short blocks above the long list; late drama changes content, never order (no yank) |
| B12 | Stats tab | Appears with the first non-null stat | No empty stats tab |
| B13 | Summary | Highlights first once published | It is why people come back; the FT alert already gave the table impact |
| B14 | H2H after FT | Dropped | Past its moment |
| B15 | Commentary after FT | Oldest first with a toggle | Story order after FT |
| B16 | Highlights source | CONTENT `text` tagged Highlights, our own title | Verified; the `video` feed lacks them and titles carry emoji |
| B17 | Bonus | After FT only, labelled "FPL bonus", "Top performer" (not "Star man") | FPL lags live; "star man" implies a judgement the data doesn't make |
| B18 | Stakes | S2–S3 only; hidden when all equal | Too much can change before match day; "whatever happens" is low value |
| B19 | Arrows | vs Baseline (before today's first KO), computed | Tells the day's story and needs no snapshot |
| B20 | Notification titles | Score line home–away; meaning first in the text | Keeps the home–away rule and an untruncated score; the meaning still reaches the lock screen |
| B21 | Live Update start | KO − 15 min | Android: Live Updates only when the event is imminent; the line-ups alert covers earlier |
| B22 | Live Update end | Cancelled at FT | Android: past events must not be Live Updates; the FT alert carries the result |
| B23 | Status chip | "1–0" / "HT 1–0" (≤ 6 characters) | Android shows the whole chip text only under 7 characters; "1–0 34'" is 7 |
| B24 | Concurrent pins | Up to 2 Live Updates | Each match keeps its own goal dots; simpler than a Switch action |
| B25 | Kick-off alert | Only without a Live Update | The pin appearing is the signal |
| B26 | HT alert | Sounds (default channel) | Unanimous on content; two of three wanted it audible |
| B27 | Penalty alert | On for followed, only from a recognised commentary entry | Types unseen so far; no false alerts, goals still covered |
| B28 | Ban alert | "will miss {next PL opponent}" | Since 2024/25 PL cautions count, and are served, in the PL only |
| B29 | Team-news digest | On, silent, main club, fixed times | Predictable; 6-hourly batches were noisy; opt-in hid a strength |
| B30 | FPL `u` | Filter by news text | "not included in squad" is real news (verified) |
| B31 | Placeholder kick-offs | "Provisionally … · time TBC"; "Time confirmed" alert | Matchweeks 24–37 share one instant (verified) |
| B32 | Default matchweek | Completed round held 24 h when the next is > 24 h away | Sunday-night results stay the default on Monday |
| B33 | Row sub-line | "Goal · Saka 71'" for 3 min | Text beats a glyph |
| B34 | Positions in rows | Not shown | Noise; the Big game tag covers it |
| B35 | Player of the Month | 10 days (3 under the card if ours) | Middle of 7/10/14 |
| B36 | Table section in Match centre | Added | As it stands lives there during play |
| B37 | Postponed | Info tab | Preview content is for a date that no longer exists |
| B38 | Line-ups alert lifetime | Cancelled at FT with the rest | One card per match after FT |

---

## Appendix C. Changes to `design.md` and `api.md`

1. **design.md §0.4 "Deliberately absent"** is out of date. Available: injuries, suspensions and set-piece takers (FPL), FPL bonus (labelled, not "player of the match"), manager names (LINEUPS `managers`), six officials incl. fourth and VAR (OFFICIALS), commentary types (COMMENTARY `type`), added time (COMMENTARY, MOMENTUM `announcedInjuryTime`), card and sub reasons (MOMENTUM), big chances and woodwork (MSTATS). Still absent: TV, odds, ratings, predicted XIs, win probability.
2. **§0.1 aliases:** add FPL_BOOT, FPL_FIX, FPL_STATUS. COMMENTARY reads `type`, `time`, `team1`, `player1`, `player2`. LINEUPS reads `formation.lineup` and `managers`. MATCHES Time TBC rule. `v2/matches/{id}` does carry `kickoff` and `tbc` (correct §0.2's "MATCH does not carry kickoff"; SeasonIndex stays the kick-off source).
3. **§0.3:** the commentary minute comes from `time`, not from timestamps. Add the Appendix A.2 values.
4. **§3.1 Today:** per-state section order (§3.3) replaces the fixed order; focus cards are stacked, never a `HorizontalPager`; Live now is a vertical list, not a carousel; add As it stands, Squad watch, Match reading; Golden Boot and Player of the Month only in S0, S1, S8; the hero's "Which match" uses §2.4 (never NEXT); the key-player zone gives way to the XI block in S3.
5. **§3.2 Matches:** row content per §5.1; default matchweek rule; drop the HT score from FT rows.
6. **§3.3 Table:** As it stands default while live; arrows vs Baseline; sticky own row.
7. **§3.6 / §3.7:** Club overview per §5.3; Table ±2 and Squad watch blocks; availability badges; Player page order per §5.4 (BioStrip moves below the season card).
8. **§3.8 Match centre:** state-dependent tabs (§4.2) with Line-ups default in S3; add Table and Info sections; Preview order per §4.3 (team news first, not H2H); pre-match Line-ups shows the last starting XI, not an EmptyState; Live order per §4.5; Summary per §4.6; Commentary hidden before kick-off.
9. **§3.10 Alerts:** rows become Goals, Red cards, Penalties, Line-ups, Half-time and full-time, Kick-off (only when Live Update is off), Fixture changes, Team news, Highlights, Awards. Remove Reminder.
10. **§5 Notifications:** copy per §6.2–6.3; chip text per B23; Live Update from KO − 15, cancelled at FT, actions "Mute until full time" and "Unpin", subText per §6.4; FT collapses the group.
11. **conventions.md deep links:** add `section=table` and `section=info`.
12. **api.md:** EVENTS assist field is `assistPlayerId` (not `assistId`); `goalType` ∈ Goal, Penalty, Own; card `type` includes Yellow, StraightRed. STANDINGS is `live:false` during play. MSTATS returns null for zeros while live. Attendance only from FT. MOMENTUM is momentum, not win probability, and is `{}` before kick-off. Add the highlights rule (A.3).

---

## Appendix D. Acceptance checks (replay scenes)

| Scene | Must appear | Must not appear |
|---|---|---|
| `pre-early` (S2) | Today card: "in … h … min", "Line-ups due about 18:55", team news for both sides, stakes without "if other results stand" (last match of the round); Match centre opens on Preview | "0–0", Golden Boot, Player of the Month, club news, "predicted", Vicario or Romero in team news |
| `pre` (S3) | "Spurs XI · n changes" on Today and in the line-ups notification; Match centre opens on Line-ups; Live Update pre-phase | "Line-ups due", the team-news list on Today, Stats and Commentary tabs |
| `live1` (S4) | Card score + clock + Now line; Live tab Now first; Live Update chip shows the score only (e.g. "0–1") | Countdown, Preview tab on a new open, news on Today, momentum before 5 entries, attendance |
| `ht` (S5) | "Back about HH:MM"; HT card first in Live; chip "HT 0–1"; HT alert with xG and on target | Now block |
| `live2` (S6) | "+N" once announced; at 80'+ with a one-goal margin: Pressure line and Swing | Any block reordering compared with `live1` |
| `ft` (S7) | Summary default; "What it means" with "Up to / Down to / Stay"; one FT notification in the shade; no Live Update | Preview, countdown, Now, team news, H2H, a highlights placeholder |
| Saturday 15:00 (synthetic) | Every live match visible as a row within one scroll, Affects you first | A carousel |
| Postponed (synthetic) | "Postponed", original date, the next match card under it; Info tab | Any score for the match |

---

Sources consulted beyond the repo: Android Developers, [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) (promotion rules, chip text under 7 characters, Unpin action for sports, no repost after dismissal, no Live Update for past events); [Premier League: players close to a ban](https://www.premierleague.com/en/news/4425344) and [VAVEL: yellow-card rules and cut-offs (Nov 2026)](https://www.vavel.com/en/football/2026/11/19/premier-league/1279795-premier-league-yellow-card-suspension-rules-bookings-cut-off-dates.html) (5 by match 19, 10 by match 32, PL cautions served in the PL). Payloads checked locally: FPL `bootstrap-static` (3 Dec), matchweeks 14/20/24/30/38 (placeholder kick-offs), CONTENT highlights sample, COMMENTARY for 2645198, 2645317, 2645319 and the live 2645324.
