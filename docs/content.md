# plbox content spec: what to show, where, and in what order

This is source of truth #1 (see `conventions.md`). It decides **what** each surface shows, **in which order**, and **what is hidden**, for every match state. Where `design.md` disagrees on content or order, this file wins. Visual treatment (colour, type, shape, motion, component sizes) stays with `design.md`. Appendix C lists every place `design.md` and `api.md` must change.

It merges three content proposals (fan, editor, data). Where they disagreed, the choice and a one-line reason are in Appendix B; the main text states only the decision. The final section, **Decisions**, records the review findings that were rejected or applied differently from how they were proposed.

**Running example.** The main followed club is **Spurs** (PL id 6). The recorded match is **Spurs v Fulham**, matchId 2645324, Thu 3 Dec 2026, 20:00, matchweek 13, Tottenham Hotspur Stadium, referee Paul Tierney. Matchweek 13 is a midweek round (Tue 1 – Thu 3 Dec) and this is its last match. After matchweek 12 Spurs were 8th; before kick-off they were 11th on 18 points, Fulham 17th on 11. Line-ups appeared at 18:55. Spurs' next match is Arsenal (H), Sun 6 Dec, 16:30. Scorers, minutes and final scores in the examples are illustrative.

Aliases (STANDINGS, MATCH, EVENTS, LINEUPS, …) are those of `design.md` §0.1. This spec adds FPL aliases, CONTENT classes and derived values in Appendix A.

---

## 1. Principles

These decide every ordering question this file doesn't answer explicitly.

1. **Answer the question of the moment first.** Each state has one question (§2.1). On Today the first card answers it; in the Match centre the default tab answers it; in a notification the title and first line answer it.
2. **Your club first, never behind a swipe.** Lists that mix matches are ordered: followed clubs, then belled matches, then matches that affect you (Appendix A.2 AffectsYou), then the rest. Followed clubs' cards are stacked, never in a pager or carousel. One exception: the Matches list is chronological by design (§5.1); followed rows are tinted there instead of moved.
3. **Perishable before durable.** Live, then just happened, then about to happen, then standings, then stories, then season stats. League-wide content (Golden Boot, Player of the Month, Big game, general news) appears on Today only in S0, S1, S8 and S9 (S9 behaves like S1 for league-wide content). From S3 to S6 Today has no reading material at all.
4. **States come from the match's own data, not the clock, not news and not other matches.** S3 means LINEUPS has players; S4–S7 come from `MATCH.period`; S9 comes from MATCH or SeasonIndex, never from a news item; S8 is simply "full time at least 3 h ago"; highlights appear when a highlights item exists. Which match a club-level surface shows (its focus, §2.4) is a separate choice and never changes a match's state. The clock only drives polling, relative copy ("in 3 h") and the timeouts of a match that never starts (§2.2 Delayed).
5. **Nothing empty, nothing stale.** No "0–0" before kick-off, no zero stats, no empty momentum chart, no placeholder cards. A block whose moment has passed is removed, not greyed out. An absence is shown only when the absence is the news ("Unchanged XI", "Full squad available", "No reported absences").
6. **Meaning before data.** "Up to 7th ▲4", "2 changes", "Fulham equalise" come before tables and lists. Every derived value states its assumption ("as it stands", "if other results stand", "After Thu 3 Dec").
7. **Newest first while live; story order (oldest first) after full time**, from the next open (Principle 8).
8. **Never yank the user.** The order of tabs and of Today's sections may change at any state change, but never under the user's eyes. On a screen that is open: a tab that appears is appended at the end of the tab row (with a "new" dot), except Live at kick-off, which is inserted first (§4.2); a tab that no longer belongs stays, selected or not, until the screen is left; a section or block that appears is inserted in its own slot, animated only when the list is scrolled to the top, otherwise silently; a block whose moment has passed leaves its slot; nothing already shown changes place relative to the rest. The full order of the new state applies on the next open or a pull-to-refresh. A tab the user has selected stays selected. Changes driven by the clock alone (S1 → S2 at midnight, S7 → S8 at FT + 3 h, the hold end and every other focus change of §2.4, the timeouts of §2.2 Delayed) are applied only while the screen is not showing, or on pull-to-refresh.
9. **The header is the truth.** `MATCH` score, period and clock beat EVENTS and COMMENTARY, which lag. If the score changed and neither has the goal yet, show "Goal · Fulham · scorer to follow" and fill the name in place. "Unknown", "Player", "null" are never rendered.
10. **Never fabricate.** No odds, polls, predicted XIs or win probability. Player ratings and the UK TV channel are allowed only from a verified source in `docs/sources.md` (365Scores), labelled with the source ("Rating · 365Scores", "On Sky Sports Main Event"), and are optional enrichments like FPL. MOMENTUM is labelled "Momentum" (scoring threat), never "win probability". FPL bonus is labelled "FPL bonus", never "player of the match". The last XI is labelled "Last starting XI", never "predicted". Optional sources (FPL, highlights) only add blocks; when they fail, their block is absent and nothing else moves.
11. **Score lines are always home–away** ("Spurs 2–1 Fulham", "TOT 2–1 FUL"). Perspective words ("Win", "Up to 7th") are used only for followed clubs.
12. **One alert per real event.** Corrections edit the original notification. After full time each match leaves exactly one notification in the shade; goals, red cards and a triggered ban fold into it. A postponement leaves only the Postponed notification. The pinned live notification ends the moment full time is confirmed.

---

## 2. Match states

### 2.1 States, triggers and the question each answers

States are computed **per match**, from that match's SeasonIndex row (kick-off, matchweek), MATCH (period, clock, score, resultType) and LINEUPS, and nothing else: a news item never changes a state. The first row whose trigger holds wins, in this order: S9 Abandoned, S4–S6, S9 Postponed, S9 Not played, S3, S7, S8, S2, S1, S0.

| State | Enters when (data) | Leaves when | The fan's question |
|---|---|---|---|
| **S0 Quiet** | `PreMatch`, kick-off more than 7 days away. A club with no next match at all is in Close season (§2.2) | Kick-off comes within 7 days | When do we play next? Who's coming back? |
| **S1 Next** | `PreMatch`, 0 < kick-off − now ≤ 7 days, and not S2 | S2 starts | Who, when, and who's fit? |
| **S2 Match day** | `PreMatch`, neither side's LINEUPS has 11 players, and kick-off is on today's local date **or** less than 12 h away. Includes the time after kick-off while still `PreMatch`, up to kick-off + 3 h (Kick-off due, Delayed, §2.2) | Line-ups appear; still `PreMatch` at kick-off + 3 h → S9 Not played | What time, who's fit, what's at stake? |
| **S3 Line-ups out** | `PreMatch` and LINEUPS has ≥ 11 players for either side. The Today card and the Match centre switch to the XI only once the followed side's XI is out (S3 Partial, §2.2) | `period` becomes `FirstHalf`; still `PreMatch` at kick-off + 3 h → S9 Not played | Who's playing, and what changed? |
| **S4 First half** | `period = FirstHalf` | `HalfTime` | Score, minute, what just happened, who's on top? |
| **S5 Half-time** | `period = HalfTime` | `SecondHalf` | How did the half go? When does it restart? |
| **S6 Second half** | `period = SecondHalf` (including stoppage time) | `FullTime` | Score, time left, are we pushing or holding on? |
| **S7 Just finished** | `period = FullTime` and now − FT < 3 h | FT + 3 h | What happened, and what does it mean? |
| **S8 After** | `period = FullTime` and now − FT ≥ 3 h. The same rule for every match, followed or not | Never (final state) | Let me watch it. Where did it leave us? |
| **S9 Postponed** | Called off before kick-off, as stated by MATCH or SeasonIndex. Either: (a) MATCH `period` or `resultType` contains, case-insensitively, "postpon" or "cancel" (exact strings unverified), while the SeasonIndex kick-off is the one stored when the flag was first seen; or (b) within 7 days before the stored kick-off, the match leaves SeasonIndex or its kick-off moves onto a placeholder instant (§2.2 Time TBC; any matchweek's). A CONTENT item never enters S9: it only adds the "Reports say postponed" line (§2.2). On a fresh install (nothing stored), a flagged match whose SeasonIndex kick-off is more than 7 days ahead is treated as already rearranged | A new real kick-off appears: the match returns to S0–S2 with the Rearranged label (§2.2) | Is it off? Why? When is it now? |
| **S9 Not played** | Still `PreMatch` at kick-off + 3 h, with no postponement stated (the API left it, or it was called off on the day and the strings are unknown) | `period` moves on; MATCH or SeasonIndex states a postponement (→ S9 Postponed, with its alert) or a new kick-off appears | Did it happen? |
| **S9 Abandoned** | MATCH `period` or `resultType` contains "abandon", while the SeasonIndex kick-off is still the one stored when that was first seen | A new kick-off (a replay) appears; or `FullTime` first seen more than 24 h after the abandonment: the result stands (§4.10), straight to S8 | Is it off? What happens now? |

Notes:
- **Kick-off** comes only from SeasonIndex (London local time, converted to the device zone). Never from NEXT or `TEAMFORM.next`: both skip the match being played (verified 3 Dec, 20:11).
- **Line-ups land about 65 minutes before kick-off** (18:54–18:55 for 20:00 on 1 and 3 Dec). Before that LINEUPS returns empty arrays, not 404. "Line-ups due about HH:MM" always shows kick-off − 65 min. Partial and complete line-ups are read only from LINEUPS player counts per side. TIMELINE has exactly one `LINEUP_CONFIRMED` per match, for an arbitrary side (2645324: one event, teamId 54, while both XIs were out); it can be late (2645320: 4.7 min before kick-off) or missing (2645201). Use it only as a timestamp.
- The S2 "less than 12 h away" clause covers devices far from London, where a 20:00 London kick-off is after local midnight.
- **Postponements** are usually announced a day or more ahead. From the day before a followed or belled match, its MATCH (period, resultType and `kickoff`; a changed `kickoff` refetches its matchweek in SeasonIndex) and its CONTENT are polled hourly in the background (§7.2) so the S9 triggers are seen in time. Once a Postponement item (Appendix A.3) is seen, MATCH is polled every 5 min until MATCH or SeasonIndex confirms or the match kicks off. The first real postponed payload is recorded and the exact strings pinned (Appendix C).
- **Postponed with a new date at once.** Within 7 days before the stored kick-off, a move of the kick-off more than 7 days later onto a real instant is a postponement that already has a date: the alert is Postponed, worded "now listed for …" (§6.3), not Kick-off moved; the match takes the state of its new date with the Rearranged label. It is not S9: SeasonIndex can't tell a parked date from a real midweek rearrangement, and S9 leaves on exactly such a date.
- No state uses "suspend": a stoppage is the Suspended sub-state of S4/S6 (§2.2).

### 2.2 Sub-states

| Sub-state | Condition | What it changes |
|---|---|---|
| **S0 Close season** | The club has no next PL match: from its last match of the season until season+1's first match is in SeasonIndex | Card, subtitle and Today order per §3.1, §3.3, §3.4. Season+1 is detected from TEAMS or MATCHES(1) for season+1 (daily check from 1 June); the season id then rolls over (`LeagueRules.season`, never hard-coded) |
| **International break** (S0) | Today lies between two consecutive PL match dates (league-wide, London) that are at least 12 days apart. 2026/27: the three international breaks leave gaps of 13 (8 → 21 Nov), 20 and 21 days; every other gap is 10 days or less | Eyebrow "International break" on the card; subtitle "No Premier League until Sat 21 Nov" (§3.1) |
| **Season start** | A club has not yet played this season | Its position, form and stakes are hidden. Until the season's first match ends, every table reads "Before the season": clubs alphabetical, no positions, arrows or form. The club's first match has no LastXI (A.2): no pre-match Line-ups tab and no change count |
| **Time TBC** (S0; S1 only if still unconfirmed in the last week) | The kick-off is its matchweek's **placeholder instant**: the matchweek's most common kick-off instant while ≥ 6 of its matches share it, whatever the distance, in any matchweek but 38. Only matches on that instant are TBC. Verified on all 38 matchweeks of 2026/27: confirmed matchweeks 1–23 have at most 5 matches on one instant; placeholder matchweeks 24–38 have all 10 on one; MATCH `tbc` is 0 on them (e.g. 2645425), so `tbc` is not used | Date shows as "Provisionally Sat 20 Mar · time TBC" (rows: "TBC"). No countdown. A match leaving the instant is a "Time confirmed" event, not "Kick-off moved"; when the instant drops below 6 matches (the TV picks are out), the matches still on it are confirmed at that time too (Time confirmed, "Sat 20 Mar · 15:00") |
| **S3 Partial** | Only one side's LINEUPS has ≥ 11 players | Per side. A side whose XI is out shows it; a side whose XI is not out keeps its S2 blocks (its team news; "Line-ups due about 18:55" until that time, then "Spurs XI not out yet"). The Today card and the Match centre default switch to the XI only once the **followed** side's XI is out (either side's for a neutral match): until then the card keeps its S2 layout plus a line "Fulham XI out · 1 change: Iwobi in", and Preview stays the default. Never an empty pitch half |
| **Reported postponed** (S1–S3) | A CONTENT item of class Postponement (A.3) references the match, and MATCH and SeasonIndex don't (yet) say so | A soft line "Reports say postponed · awaiting confirmation" on the card, at the top of Preview and in the Match centre info line; the item's title is its "Why" link. Nothing else changes: the line-ups alert, the Live Update and the digest stay scheduled. MATCH is polled every 5 min until it or SeasonIndex confirms (→ S9 Postponed) or the match kicks off (the line goes) |
| **Kick-off due** (S2, S3) | now is between kick-off and kick-off + 5 min, still `PreMatch` | "Kick-off due" replaces the countdown on the card, the header, followed or belled rows and the Live Update (no chronometer, no chip) |
| **Delayed** (S2, S3) | now ≥ kick-off + 5 min, still `PreMatch`, until kick-off + 3 h | "Kick-off delayed" (rows: "Delayed" in place of the time, every row); at kick-off + 45 min "Delayed · awaiting update". Live Update text "Kick-off delayed", no chronometer, chip "Delay"; it is cancelled at kick-off + 2 h (Android: no Live Update for a past event). At kick-off + 3 h the match becomes S9 Not played: no alert, and the club's focus moves on (§2.4). Never claim a postponement the API hasn't stated |
| **S4 Early** | `FirstHalf`, clock < 10 and no goal or red card yet | The Momentum and Key stats blocks wait until Early ends; the Stats tab follows its own trigger (§4.2). The XIs-as-text block has its own rule: until 15', whatever happens (§4.5) |
| **Stoppage** | `FirstHalf` and clock > 45, or `SecondHalf` and clock > 90 | Clock reads "45+2'" / "90+3'"; the "+N" board shows once announced |
| **Suspended** (S4, S6) | MATCH `period` or `resultType` contains "suspend"; or a COMMENTARY `start delay` entry has had no `end delay` after it for at least 5 min **and** `MATCH.clock` has not advanced for at least 2 consecutive polls (at least 2 min). Treatment stoppages log the same pair while the clock keeps running (2645324, 6': "Delay in match (Tottenham Hotspur)", then "Delay over"; `MATCH.clock` counts from the period start and doesn't stop), so an open delay with a running clock changes nothing on screen | The live layout stays. A "Play stopped" chip replaces the clock on the header, the card and rows; Live Update text "Play stopped 67'". No alert. The match keeps its score in AsItStands. Leaves on `end delay`, or when the frozen clock advances; becomes S9 Abandoned only when the API says "abandon" |
| **S6 Late** | `SecondHalf`, clock ≥ 80 | Nothing on its own |
| **S6 Late and close** | S6 Late and \|goal difference\| ≤ 1 | The As it stands line becomes the Swing string (A.2), the same on the card and in the Live tab; Pressure line; Now block grows to 5 lines (§4.5). Order never changes |
| **S7 As it stands** | FT, and another PL match on the same London date is live or still to play | TableImpact carries "as it stands" and is recomputed on every current-round poll, so it always matches A and the Table (A.2) |
| **+H** (S7, S8) | A highlights item for the match exists (Appendix A.3) | The Highlights tile becomes line 1 of the result card and block 1 of Summary at once, whichever of S7 or S8 it lands in |
| **S8 Archived** | S8, and either club has kicked off a later PL match, or FT was 7 days ago or more | The header status reads "FT · Thu 3 Dec"; Summary takes the archived order with "After Thu 3 Dec" (§4.6); the Table tab shows that match day's final table (§4.9). No Next line |
| **Other season** | A match not in the current SeasonIndex (opened from Previous meetings, §4.3) | Built from MATCH (it carries kick-off and period; verified: 2562169, Fulham v Spurs, 1 Mar 2026, serves MATCH, EVENTS and MOMENTUM) plus the match's CONTENT for highlights. The one list: tabs Summary · Stats · Line-ups · Commentary; Summary = Highlights (when CONTENT has them), key events, momentum, key stats, match info. No What it means, no Next line, no Table tab, no top performers, no report |
| **Rearranged** (label) | A match that was S9 Postponed now has a new real kick-off, or was postponed with a new date at once (§2.1 notes). It is in its normal state (S0, S1, S2, …) | "Rearranged · was Thu 3 Dec" on the card's date line, the Match centre info line and the Matches row, until FT |
| **Replay** (label) | A match that was S9 Abandoned has a new kick-off. It is in its normal state (S0, S1, S2, …) | "Replay · abandoned Thu 3 Dec" on the card's date line, the Match centre info line and the Matches row, until FT. The void match's score, events, momentum and stats are dropped from every surface the moment the new kick-off appears; the goal-alert counter keeps counting (§6.3) |
| **Stale** | The last good MATCH poll is more than 90 s old | Every live surface adds "Updated 2 min ago". The clock never extrapolates more than 2 min past the last poll |

### 2.3 Clock, minutes, added time, half-time and full-time moments

- **Clock.** `MATCH.clock` is minutes elapsed (the second half starts at 45; it read 97 at FT of a 98-minute match). Display: `FirstHalf` c ≤ 45 → "c'", c > 45 → "45+(c−45)'"; `SecondHalf` c ≤ 90 → "c'", c > 90 → "90+(c−90)'". Between polls add whole minutes elapsed since the poll, at most +2.
- **Event minutes.** EVENTS `time` also counts minutes elapsed, so first-half stoppage runs past 45 (2645256: a first-half red at 45+8' has `time` "53", period `FirstHalf`; a second-half yellow in the same match is also "53"). Display: `FirstHalf` and t > 45 → "45+(t−45)'"; `SecondHalf` and t > 90 → "90+(t−90)'"; a `SecondHalf` substitution at t = 45 (a half-time change) → "46'". Sort by (period, time, timestamp), never by `time` alone. The rule applies to key events, header scorers, row sub-lines, notification text and the "late" goal threshold (`SecondHalf`, minute ≥ 85). COMMENTARY `time` comes already formatted ("90'+7'").
- **Added time "+N".** From the COMMENTARY entry of type `added time` ("Fourth official has announced 6 minutes of added time.", verified live), else MOMENTUM `matchDetails.period[i].announcedInjuryTime` ÷ 60 (seconds; verified after FT). Shown from the announcement until the period ends.
- **Half-time restart.** "Back about HH:MM" = end of the first half + 15 min. End of the first half = TIMELINE `FIRST_HALF_END`, else MOMENTUM `period[0].end`, else the first poll that saw `HalfTime`.
- **FT moment.** TIMELINE `SECOND_HALF_END`, else MOMENTUM `period[last].end`, else the first poll that saw `FullTime`. Persist it; S7/S8 and every "hold" rule count from it.
- **Attendance** exists only from FT (verified). Never show an attendance slot while live.
- **London date.** "Today" in league-day values (Baseline, the day window, "Final for today", Results, S7 As it stands, kick-off slots) is the Europe/London date. Inside a day window (§5.2), which runs to 06:00 the next morning, "today" stays the **window's date**: the London date of the window's first kick-off. Baseline, AsItStands and the table headers keep using it until 06:00; after midnight the header reads "Final for Thu 3 Dec" instead of "Final for today". The device date is used only for display and for S2's "today's local date".
- **Goal ruled out** (in the app, not only in notifications). Detected as in §6.3: the MATCH score drops (the cancelled goal is that side's latest goal), or a goal already shown is missing from EVENTS for 2 polls. On it, everywhere at once: the header and card scorer lines drop the goal; the card's Now line and the Live tab's pinned Now entry read "Goal ruled out · Marmoush 23'" (+ " · VAR" when commentary mentions VAR) for 2 min, replacing the goal's meaning; L, Matches and Elsewhere row sub-lines read "Goal ruled out" for the rest of their 3 min (3 min if the goal's sub-line had already gone); key events keep the entry struck through, labelled "Ruled out (VAR)" or "Ruled out"; the Live Update's text and goal point go (§6.4); the momentum goal marker goes; As it stands, Swing and TableImpact are recomputed; the next goal's phrase (§6.3) uses the corrected score. A goal that never reached the MATCH score changes nothing.

### 2.4 Focus match and club state

A club's **focus match** drives its Today card, its Club page and its Live Update. Focus only chooses which match a club-level surface shows; it never changes a match's state. Candidates are the club's matches in SeasonIndex (keyed by matchId). Pick the first that applies:

1. a match in S3–S7;
2. a match in S2;
3. its last result (S8) while now is before the **hold end** = later of (08:00 local the morning after FT) and (earlier of FT + 24 h and next kick-off − 24 h);
4. a match in S9 Postponed or S9 Abandoned whose stored kick-off is between now − 24 h and now + 7 days, that was first seen in S9 less than 24 h ago (the Postponed or Abandoned alert answered "is it off?"; after that it is demoted to the one-line row), **and** whose kick-off is earlier than the club's next real match (a postponed Saturday match never leads while the club plays on Wednesday first);
5. otherwise its next match not in S9 (a rearranged match counts with its new date): S1 or S0; Close season when there is none.

An S9 Not played match is never the focus.

The **club's state** is its focus match's state. Focus changes that come from the clock (the hold end, an S9 card's demotion 24 h after it was first seen, a postponement window closing, the S9 Not played timeout) are applied only when Today is not on screen, or on a pull-to-refresh (Principle 8).

An S9 match inside its window (stored kick-off between now − 24 h and now + 7 days) that isn't the focus shows as a one-line row under the card, on Today and on the Club page: "Thu v Fulham postponed · new date TBC", "Thu v Fulham abandoned · awaiting a decision", "Thu v Fulham · not played · awaiting update".

**Bridging lines.**
- While a result is the focus (S7, S8): a "Next · Sun 6 Dec · 16:30 · Arsenal (H)" line.
- While the next match is the focus (S0, S1): a "Last · W 2–1 v Fulham" line when that result is under 72 h old (always in S0).

**Several followed clubs.**
- The **main club's** card (the first club in Alerts) is first whenever its state is S2–S7 or S9. The other followed clubs are ordered by state tier, then earlier kick-off. One of them goes above the main club only when the main club is in S0, S1 or S8 and that club's tier ranks higher. A lower tier number ranks higher (tier 1 first).

| Tier | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|---|---|---|---|---|---|---|---|
| State | S4, S5, S6 | S3 | S2 | S7 | S9 | S8 | S1 | S0 |

- The main club always gets a full card. Another followed club gets a full card when it is in S2–S7 or S9, otherwise a one-line row ("Coventry · Sat 12:30 · Hull City (A)").
- **Live compact card** (the one definition): crests, score, clock, red-card marks; one scorers line per side (§2.3 minutes); "As it stands: Coventry 17th ▼1" only when it differs from Baseline; no key-player zone; about 140 dp; tap → its Match centre. A followed club's live card takes this form whenever the card above it is live (two live cards) or is the main club's S2/S3 card (our match day keeps its full card, the other live score stays on the first screen). The non-live compact form is the strip of §3.2 F.
- Two followed clubs playing each other are one card, seen from the main club's side (if neither is main, the home side's).
- **Belled matches never get a focus card.** They lead Live now with a bell glyph and get notifications.

**No followed club.** The **hero** card (`design.md`'s Big-game hero, with the state logic of §3.4) shows, first that applies: the live match with the lowest combined position of its two clubs; a match that finished under 3 h ago, same ranking; the next round's (A.2) unplayed match with the lowest combined position (at Season start, the earliest kick-off, then home club name). It never changes while it is live or in S7. With no followed club there is no main club, so: Today's section order follows the hero's state per §3.3; A, W and N never show; AffectsYou is empty; L ranks belled, then the race lines (3–6, 16–19), then kick-off; T is `design.md`'s "Title race"; the hero card has no As it stands, Stakes, Swing, TableImpact, team-news or ban lines and no perspective words (Principle 11).

---

## 3. Today

### 3.1 Top bar subtitle

The first row that applies wins.

| Situation | Subtitle |
|---|---|
| Main club's focus in S9 and PL matches live | "Spurs v Fulham off · 6 live" / "Spurs v Fulham abandoned · 6 live" (tap → Matches, scrolled to the first live match): the card already says it's off; the live count is what the fan wants next |
| Main club's focus in S9 | "Spurs v Fulham postponed" / "Spurs v Fulham abandoned" |
| Any PL match live | "Thursday 3 December · 3 live" (tap → Matches, scrolled to the first live match) |
| International break (§2.2) | "No Premier League until Sat 21 Nov" |
| Close season | "Premier League returns Sat 21 Aug" once season+1's first match is known, else "Season over" |
| Default | "Thursday 3 December · Matchweek 13": the matchweek of the round (A.2) containing today, else of the next round |

### 3.2 Section catalogue

| Code | Section | Contents | Data | Exists when |
|---|---|---|---|---|
| **F** | Focus cards | One full card per qualifying followed club (§2.4), stacked and ranked per §2.4. Content per state in §3.4. **Compact form** of a non-live card: one strip (opponent or result, date, position; tap to expand), used per §3.3. The strip's position follows the table mode of §5.2: inside a day window it reads "As it stands: 9th ▲2" when that differs from Baseline, else the plain position ("11th", no arrow). A live card drawn compact is the live compact card of §2.4. An S9 match in its window that isn't the focus adds its one-line row under the card | see §3.4 | Always (no followed club: the hero of §2.4, plus "Choose your club") |
| **O** | Other followed clubs | One-line rows: "Coventry · Sat 12:30 · Hull City (A)" or "Coventry · W 2–0 v Hull City" | SeasonIndex | A followed club has no full card |
| **L** | Live now | Vertical list of compact rows (§3.5), never a carousel. A match that ends keeps its slot as an FT row until its kick-off slot has finished (§3.5) | Current-round MATCHES every 30 s and EVENTS on each score or red-card change (§7.2, whatever the followed club's state) | Any live match not shown in F, or FT rows still held |
| **A** | As it stands | 5 rows: main club ±2 (rows 1–5 if it is in the top 3). Each row: position, arrow (Appendix A.2 Arrows), club, P, GD, Pts; a club playing now shows a live chip "1–0 67'" in place of form. Header "As it stands · 1 live" | AsItStands | Both: (1) at least one live match that is **not a followed club's match** (every followed club's match counts as a focus match here) involves a club within ±3 places of the main club; (2) at least one of its 5 rows has a position that differs from Baseline (Principle 5: six 0–0s don't make a table worth showing). When only a focus match is relevant, each card's "As it stands" line is enough |
| **D** | Results | Matches that finished in the last 36 h, excluding F's matches and rows still held in L. Today's (London date) first; within a day belled first (bell glyph), then AffectsYou, then kick-off, then home name. Rows (not cards), each: score and one scorer line per side; no HT score. A play glyph when highlights exist (the league-wide highlights query, §7.2). In S8 the header carries the round's totals: "Matchweek 13 · 27 goals" | MATCHES, EVENTS, CONTENT highlights | Anything finished in 36 h |
| **C** | Coming up | Rows are ordered belled first (bell glyph), then AffectsYou, then kick-off, then home name, within each group below. S0: the **next round** (the earliest round, Appendix A.2, with unplayed matches); inside the league-day window (§3.3) it reads "Today", then the rest of the round. S1 and S9 outside the league-day window: the Big game card, then the round's other rows collapsed under "This matchweek · 9 matches" (the focus match's round; the count leaves out F's matches). S1 and S9 inside the window: today's rows first, then the rest of the round collapsed. S2/S3: "Later today", then "6 more this matchweek" collapsed. S4–S7: "Later today" only. S8 inside the window: today's remaining matches, then the rest of the round collapsed; outside it: the rest of the round, Big game first. **Big game**: a match of the round whose clubs are both in the top 8; when several qualify, the lowest combined position; none at Season start. A match shown in L or F is never repeated here | MATCHES, STANDINGS, H2H | Anything left to show. In S0, only when the next round starts within 4 days |
| **T** | Table snapshot | `design.md` "Around Spurs" / "Title race", in the mode of the Table screen at that moment (§5.2), with one exception: outside a day window while the main club's focus is a result (S8 until the hold end), it is the current table with arrows vs that match day's Baseline, headed "Since Thu 3 Dec", so Spurs' arrow equals the card's TableImpact (A.2 Arrows) | STANDINGS, AsItStands, TableAt | Hidden whenever A is shown |
| **N** | Club news | S0: 5 items. S1: 3, team-news items first. S8: 3, this match's report and reaction first. S9: 3, the postponement story first. Classified and ranked per Appendix A.3 | CONTENT `references=SDP_FOOTBALL_TEAM:{main}` | Items exist |
| **M** | Match reading | Match-specific items only (A.3), at most 2. S2: Team news, then Preview items. S7: the Report, then Reaction items. Never roundups, the live blog or the "Report" shell | CONTENT `references=SDP_FOOTBALL_MATCH:{id}`, classified | Items exist |
| **W** | Squad watch | Main club only. Order: Suspended (until date) → Out (with return date, most-used players first by FPL `minutes`) → Doubtful (75 / 50 / 25 %) → One booking from a ban → Back in contention (status became `a` in the last 7 days). Each row shows "updated 2 d ago" (`news_added`). Empty: "Full squad available" | FPL_BOOT, SQUAD, BanWatch, a locally kept status history | S0 only (not in Close season); FPL reachable |
| **P** | Player and Manager of the Month | `design.md` card | AWARDS | For 10 days after a new award is first seen. When the winner plays for or manages a followed club, it sits directly after O for its first 3 days, in S0, S1, S8 and S9 only; the 3-day clock pauses while P is hidden |
| **G** | Golden Boot | Top 3, plus the main club's best scorer with his rank when outside the top 3 ("Marmoush · 9 · 6th"). One source per render: the top 3, his count and his rank all come from PLAYER_LB(goals), paged until the club has a row; only when PLAYER_LB is unreachable, every row comes from FPL_BOOT `goals_scored`, rank computed from FPL | PLAYER_LB(goals), else FPL_BOOT | Hidden while the leader has 0 goals (Season start) |

### 3.3 Section order per state

State = the state of the **first** focus card. `*` = only when its "exists when" holds. F is always first and O comes directly after F; a promoted P (ours, first 3 days) comes directly after O in S0, S1, S8 and S9. When L and A both show, A comes directly after L.

**Compact F.** While L has rows and F's state is S0, S1 or S8, F is drawn compact so that L starts on the first screen. In S9, the next-match card under the postponed or abandoned card is drawn compact while L has rows. It expands on tap, and returns to full when L empties (applied per Principle 8). A followed club's live card under another live card or under the main club's S2/S3 card is the live compact card (§2.4).

**League-day window** = from 2 h before the first kick-off of today's London date until that date's last match has finished, and for as long as L still has rows. S0, S1 and S8 have two orders: the league-day order inside this window, the default order outside it. Before the window opens nothing in C is perishable yet (a 14:00 kick-off at 10:00), and after the day's last FT C holds only later days; in both cases yesterday's results and the club's own news come first.

| State | Order, top first | Hidden in this state | Why |
|---|---|---|---|
| **S0** | Default: F → O → D\* → N → W → T → P\* → G → C\*. **League-day window:** F → O → L\* → A\* → C → D\* → N → W → T → P\* → G | Countdowns in hours (the card's days-only "in 12 days" stays), M | No football for us: fresh results, news and fitness are the content, except while today's matches are about to start or live, which decide where we'll stand |
| **S0 Close season** | F → O → N → T (final table) → G (final Golden Boot) → P\* | L, A, C, D, W, M | Nothing to play; the season's ending and the news are the content |
| **S1** | Default: F → O → D\* → N → T → C (Big game card, then "This matchweek · 9 matches" collapsed) → G → P\*. **League-day window:** F → O → L\* → A\* → C (today first) → D\* → T → N → G → P\* | W (it is a line in F), M | On a Tuesday four days out, the only fresh content is the last results and the club's news (press conference, injuries); the table and a fixture list four days ahead are durable. While today's other matches are about to start or live, they move us more than stories (Principle 3) |
| **S2** | F → O → L\* → A\* → C → D\* → T → M\* | N, W, P, G, Big game card | Match day is time-poor: only today's football and match-specific reading |
| **S3** | F → O → L\* → A\* → C\* → D\* → T | N, M, W, P, G | The XI is the news; nothing to read |
| **S4, S5, S6** | F → O → L\* → A\* → D\* → C\* | T (A or the card line replaces it), N, M, W, P, G | Every score that matters within 3 seconds, no swiping |
| **S7** | F → O → L\* → A\* (else T) → D → C\* → M\* | N, W, P, G | The result, what it means, then the rest of the day |
| **S8** | Default: F → O → D\* → N → T → C\* → P\* → G. **League-day window:** F → O → L\* → A\* → C\* (today's remaining matches first) → D\* → N → T → P\* → G | M, W | The morning after: watch (the highlights tile in F), then the other results we haven't seen, then the reaction to our match; T comes after them because the card already carries our table impact. While today's matches are about to start or live, they move us more than stories (Principle 3) |
| **S9** | F (postponed or abandoned card, then the next match card) → O → L\* → A\* → N → T → D\* → C\* → G → P\* | M, W | Why it's off and when we play next; the round goes on without us, so league-wide content returns as in S1 |

### 3.4 Focus card content per state

Lines are in priority order. When space is short, the lowest lines go first. "Hide" lists what must not appear. Focus cards show followed clubs' matches, so they carry no bell; the no-club hero (§2.4) is an unfollowed match and keeps its bell from S0 to S6. Every fact uses the one template of Appendix A.6, the same in notifications.

| State | Ordered content (data) | Hide |
|---|---|---|
| **S0** | 1. Eyebrow, only when true: "International break" (§2.2), else "No Premier League match this round" (the club has no PL match in the round containing today, else in the next round). 1a. With that eyebrow, when ESPN lists a club fixture in another competition before the next PL match: "League Cup · Wed 19:45 v Liverpool" (plain line, no live coverage, no tap; ESPN team schedule, Appendix C #13; absent when ESPN fails). 2. "Next · Sat 21 Nov · 15:00 · Ipswich (H)" + "in 12 days" (days only; SeasonIndex; Time TBC form when it applies). 3. "11th · 18 pts · 12 behind 1st" + form 5 (STANDINGS, TEAMFORM). 4. "Last · W · Leeds 1–2 Spurs · Marmoush 2" (CLUB_FORM, EVENTS). 5. Key-player zone: club top scorer (ClubLeaders), hidden while his total is 0 | Countdown in hours, bell, ground, H2H, team news (W has it), a "top scorer" on 0 goals |
| **S0 Close season** | 1. "Season over · finished 11th · 52 pts" (STANDINGS). 2. Final form strip (TEAMFORM). 3. "Top scorer: Marmoush · 14" (ClubLeaders). 4. "New season fixtures to come", until season+1's SeasonIndex has the club's first match; then the normal S0 card with "Season starts Sat 21 Aug" | Countdown, bell, team news, stakes |
| **S1** | 0. Eyebrow "No Premier League match this round", only when true (a weekend match moved into the following midweek leaves the round containing today without us), with S0's line 1a when ESPN has one. 1. Opponent crest and name, (H)/(A). 2. "Sun 6 Dec · 16:30 · in 3 days": "Tomorrow · 15:00" when kick-off is on the next local date, else "in n days" (n = 2 to 7, local calendar days), never hours and never "in 0 days"; "Moved from Sat 15:00" for 72 h after a change; "Rearranged · was Thu 3 Dec" or "Replay · abandoned Thu 3 Dec" when it applies. 3. Both clubs' position, points, form 5 (hidden per Season start). 4. **Team-news line** (ours): "Out: Sávio, Xavi, Odobert +1 · Suspended: van de Ven · Doubtful: Tel 75%" (groups in that order, each only when non-empty, at most 3 names per group, then "+n"). Suspended merges FPL status `s` with our own derivation (A.2 BanWatch: a yellow-card threshold reached, or a red card), so a ban shows before FPL updates; one entry per player. "No reported absences" when all are empty; tap → Preview, team news. Out and Doubtful are hidden when FPL is unreachable; Suspended still shows what BanWatch has already derived. 5. **Ban line**, only when true: "van de Ven is one booking from a ban". 6. "Last met: Spurs 3–1 Fulham · Apr", or "Reverse fixture: Fulham 1–0 Spurs · Sep" for this season (PREVIEW, this match excluded); "First Premier League meeting" when the clubs have never met in the PL. 7. "Last · W 2–1 v Fulham" when under 72 h old. Key-player zone: top scorer (ClubLeaders), with an availability mark if FPL flags him; hidden while his total is 0 | Bell (followed clubs' matches have every alert already, §6.1), ground, referee, all-time H2H, stats, news, a big kick-off numeral (the date reads better beyond 48 h), a "top scorer" on 0 goals |
| **S2** | 1. Kick-off "20:00" large + "in 3 h 12 min" ("in 42 min" under 1 h); "Kick-off due" / "Kick-off delayed" per §2.2. 2. Opponent, (H)/(A), ground; "Ref Paul Tierney" once appointed. 3. "Line-ups due about 18:55". 4. **Team news, both sides**: ours (Out / Suspended / Doubtful % / One booking from a ban, the S1 line's groups and sources), then theirs (Out and Suspended only), at most 3 names per side. 5. **Stakes**: "Win → 7th · Draw → 9th · Defeat → 12th", with the qualifier of A.2 Stakes, first that applies: "before today's other games" while any other match of the round kicks off today at or after our kick-off (a Saturday 13:55 or 14:59 card, six rivals still to start, even while the 12:30 is live); "if other results stand" while another match of the round is live and none is left to start; none when this is the round's last match (as here); "on today's table" otherwise. The line is hidden when all three give the same position. 6. Both forms. Key-player zone: top scorer, marked if doubtful; hidden while his total is 0 | Bell, previous meetings, H2H, season stats, news |
| **S3** | Applies once the followed side's XI is out; before that the card keeps the S2 layout (S3 Partial, §2.2). 1. "Kick-off 20:00 · in 1 h 5 min" (minutes only under 1 h; or Kick-off due / Delayed) + "4-3-1-2 v 4-2-3-1". 2. **"Spurs XI · 2 changes"** ("Spurs XI" with no count when there is no LastXI, A.2), then the XI by lines, GK first, from `formation.lineup`: "Kinsky; Porro, van Hecke, van de Ven (c), Udogie; Gray, Tonali, Espanha Fernandes; Gallagher; Marmoush, Williams-Barnett". Changed starters marked. 3. **Not starting**: "Kudus (bench), Odobert (injured)", plus the club's top scorer or usual captain if he is not in the XI ("Solanke on the bench"). 4. Opponent line: "Fulham 4-2-3-1 · 1 change: Iwobi in" (Partial: "Fulham XI not out yet", and Fulham's Out and Suspended names stay until it is). 5. Stakes, one line, same qualifier rule as S2 | Bell, our team-news list and the line-ups ETA (the real XI supersedes them), form, key-player zone (the XI block replaces it) |
| **S4 Early** | 1. Score "0–0" + clock. 2. "Kicked off 20:01 · 4-3-1-2 v 4-2-3-1". 3. Now line (below), once there is one | Momentum, xG, positions, countdown |
| **S4, S6** | 1. Score, clock, "+4" once announced, red-card marks; "Play stopped" when Suspended. 2. Scorers per side with minutes (§2.3), "(pen)", "(og)"; red cards with minute. 3. **Now line**: for 2 min after a goal or red card, its meaning ("Fulham lead · 5'", "Fulham equalise late · 90+1'", "Fulham down to 10 · 58'"), built from MATCH alone so it never waits for EVENTS (line 2 names the scorer). After that, the latest meaningful commentary line newer than that goal or red ("41' · Marmoush shot saved"; Appendix A.5); commentary older than the latest goal or red is never shown. 4. "As it stands: 12th ▼1", only when it differs from Baseline (when a goal brings the club back to its Baseline position, the line goes). 5. Momentum caption "Fulham on top · last 10 min", only when the Momentum rule holds (Appendix A.2: never before 10 entries) and Early is over. Key-player zone: the cut-out of the followed side's latest scorer with his surname only, beside line 2, which already carries the minutes (on the no-club hero of §2.4, the leading side's); otherwise the zone collapses | Countdown, ground, form, team news, last meeting, any per-player stat plate with zeros, goal minutes or a goal count in the key-player zone (the same goals twice on one card) |
| **S6 Late and close** | As S4/S6, with: line 3 the latest meaningful commentary line, corners included (A.5: a corner counts on the card's Now line only in Late and close), except that a goal or red under 2 min old still holds it; line 4 becomes the **Swing** string (A.2), shown even at the Baseline position, the same string as the Live tab's. One scenario (Baseline 11th; win → 7th, draw → 9th, defeat → 12th): level 1–1 "As it stands: 9th ▲2 · Spurs goal → 7th · Fulham goal → 12th"; ahead 2–1 "As it stands: 7th ▲4 · Fulham goal → 9th"; behind 1–2 "As it stands: 12th ▼1 · Spurs goal → 9th". The key-player zone collapses so line 3 stays visible | as above |
| **S5** | 1. Score + "Half-time · back about 21:02". 2. First-half scorers and red cards. 3. **Off injured** (followed side), only when true: "Off injured: Odobert 34'" (MOMENTUM `substitute[].subReason` "Injury", else commentary "because of an injury"). 4. "xG 1.24–0.31 · on target 4–1 · possession 58–42" (home–away like every pair on the line; MSTATS by side, Appendix C #13; missing and 0.0 both read as 0). 5. "As it stands: 9th ▲2", only when it differs from Baseline. Key-player zone: the followed side's latest scorer, cut-out and surname only (as S4/S6), else it collapses | Now line, momentum caption, goal minutes in the key-player zone |
| **S7** | 1. **Highlights tile** (+H), the moment one exists. 2. "Full time" + score + result word for the followed club ("Win", "Draw", "Defeat"). 3. Scorers and red cards. 4. **Table impact** (TableImpact, A.2): "Up to 7th ▲4 · 21 pts" / "Down to 12th ▼1" / "Stay 11th", plus "as it stands" per §2.2, recomputed on every current-round poll so it always matches A and the Table. 5. **Ban line**, one per banned followed player, only when true (A.2 BanWatch): yellow cards "Ban: van de Ven misses Arsenal · 5th booking"; red cards "Ban: Bassey misses the next match · second yellow" or "Ban: Disasi · straight red (serious foul play) · usually 3 matches" (a red-card ban can be served in a domestic cup, so it never names the PL opponent). Once FPL shows the player with status `s`, FPL's `news` text replaces the line. 6. **Off injured** (followed side), only when true: "Off injured: Odobert 34'". 7. "Top performer: Marmoush · 2 goals · FPL bonus 3 (provisional)" (followed side's highest BPS; hidden without FPL). 8. "xG 1.84–0.62". 9. "Next · Sun 6 Dec · 16:30 · Arsenal (H)". Key-player zone: the line-7 player (the line isn't repeated as text); without FPL, the followed side's scorer with most goals (latest on a tie); else it collapses | Clock, bell, countdown, form, team news, any "highlights coming" placeholder |
| **S8** | 1. **Highlights tile** (+H). 2. "FT yesterday · Win · Spurs 2–1 Fulham · Marmoush 23', 67'" (relative day "FT today", "FT yesterday", "FT Sun", then the date; result word for the followed club). 3. The final TableImpact, never a table arrow: "Up to 7th ▲4 · 21 pts" ("as it stands" while its London day still has matches to finish), then "After Thu 3 Dec: up to 7th ▲4 · 21 pts" once that day has ended. The value never changes overnight and always matches the FT notification. 4. Top performer line ("provisional" until bonus is final, Appendix A.1). 5. **Off injured**, as S7 line 6. 6. **Ban line**, as S7 line 5, so "who misses the next game?" survives the morning after. 7. Next line with relative date, directly under the ban line. Key-player zone as S7 | Live strip, stats, bare table arrows (they belong to tables) |
| **S9 Postponed** | 1. "Postponed · Spurs v Fulham". 2. "Was Thu 3 Dec · 20:00 · new date to be confirmed". 3. **Why**: the title of the match's Postponement item (A.3), one line, linking to it, when one exists. Then the next real match as a second card in the form of its own state (S0, S1 or S2; compact while L has rows). 24 h after the postponement was first seen, the S9 card is demoted to the one-line row under the next match's card (§2.4 rule 4) | Score, countdown, bell, team news for the dead date |
| **S9 Abandoned** | 1. "Abandoned after 67' · Spurs 1–0 Fulham". 2. Scorers so far. 3. "Awaiting a decision". Then the next real match as a second card in the form of its own state (S0, S1 or S2; compact while L has rows); demoted to the row 24 h after it was first seen, as Postponed | Table impact |
| **S9 Not played** | Never a focus card: the one-line row "Thu v Fulham · not played · awaiting update" under the next match's card (§2.4) | Score, countdown, bell |

### 3.5 Live now rows

- **Row:** clock "67'", "HT" or "Stopped"; crests; short names; score; red-card glyph with count per side. For 3 minutes after a goal or red card, a sub-line "Goal · Saka 71'" / "Red card · Rice 58'" (minutes per §2.3; the name from EVENTS, fetched on the score or red-card change, §7.2; "Goal · Arsenal" until it arrives). A goal ruled out turns the sub-line into "Goal ruled out" (§2.3).
- **Order**, computed **per kick-off slot at that slot's kick-off**; a later slot's rows are appended below the earlier ones. Rows are **never re-sorted on goals**:
  0. followed clubs' matches that have no focus card, not counted against the cap (in the Match centre they sit in the strip under the header instead, §4.1);
  1. belled matches (bell glyph);
  2. AffectsYou (tag "Affects you");
  3. involves a club in positions 3–6 or 16–19 (the race lines);
  4. kick-off, then home name.
- **Finished rows stay.** A match that ends keeps its slot, now reading "FT 2–1", until every match of its kick-off slot has ended, or until the user leaves Today. Then the slot's rows move to D together.
- At most 6 rows besides followed clubs' rows, then "All live (8)" → Matches.
- A goal rolls the score digit in place; the row does not move.

### 3.6 Concurrency

| Case | Today | Notifications |
|---|---|---|
| **Sat 15:00: Spurs live, 5 others live, the 12:30 finished, a 17:30 to come** | F (Spurs, live) → L (5 rows, Affects you first; a 15:00 game that finishes stays as an FT row until the last 15:00 game ends) → A (if a neighbour is playing) → D (the 12:30) → C ("Later today": 17:30). No news, no stats | Spurs only. One Live Update |
| **Spurs play Sun 16:30; Sat 15:00 matches live** | S1 league-day window: F compact (S1 strip, "As it stands: 9th ▲2" when it differs) → L (6 rows) → A ("As it stands" shows rivals moving before we play) → C (the 17:30 first, then the rest of the round) → D (the 12:30) → T hidden → N → G … Every row is at most 30 s old (§7.2, whatever Spurs' state) | None, unless a match is belled |
| **Spurs play Sat 15:00; Tuesday 09:00** (no PL match today) | S1 default order: F (the card, team news, last met) → D (the last 36 h's results) → N (press conference, injury updates) → T → C (Big game card, then "This matchweek · 9 matches" collapsed) → G → P\* | Team-news digest at 18:00 if anything changed |
| **Spurs kick off 17:30; the 15:00 matches are live** | F (S2/S3) stays full and first: it's our day. L directly under it. C drops the live matches (a match appears once per screen) | Spurs line-ups alert as usual |
| **Two followed clubs live at once** (Spurs main, Coventry) | Spurs' full live card, then Coventry's live compact card (§2.4: score, clock, one scorers line per side, "As it stands: Coventry 17th ▼1" when it differs from Baseline). L shows the others. A appears only for a non-followed match near Spurs. In each Match centre the other followed match is a strip under the header (§4.1) | Two match groups; two Live Updates (§6.4), neither listing the other in its subText; each ends on its own whistle |
| **Spurs in S2/S3, Coventry live** (Spurs 15:00 with line-ups out at 13:55; Coventry's 12:30 live) | Spurs' match-day card first and full (main club, our match day), then Coventry's live compact card, then O, L | Spurs line-ups alert; Coventry's Live Update and alerts |
| **Spurs FT 16:56, Coventry still in stoppage** | Spurs' result card stays first (main club in S7); Coventry's live card below it. No swap at either whistle | Spurs FT alert; Coventry's Live Update carries on |
| **Followed clubs play each other** | One card from the main club's side | One set of alerts |
| **Belled match live, no followed match live** | Belled match leads L with a bell glyph; it never becomes a focus card | Its alerts per §6.1; it may hold the Live Update |
| **Spurs finished at 14:25 (12:30 KO), 15:00 games live** | F (S7, "Up to 7th ▲4 · as it stands", recomputed on every round poll so it always equals Spurs' row in A) → L → A | FT alert says "as it stands"; rewritten silently whenever a round poll changes the value, and for the last time, without "as it stands", when the day's last match ends (§6.3) |
| **Spurs' Saturday match postponed; they play on Tuesday** | For 24 h after the postponement was first seen: the S9 card, then the Tuesday card in its own state's form. Then the Tuesday card leads, with "Sat v Fulham postponed · new date TBC" as a row under it until 24 h after the original kick-off. Tue: S2 → S7. Wed: the S8 result leads; it outranks any S9 match (§2.4), which would show only as a row under the card | Postponed alert; every other alert and job for Saturday is cancelled |
| **Next Saturday's match postponed on Monday; they play Wednesday first** | The Wednesday match leads (S1, then S2 on the day); "Sat v Fulham postponed · new date TBC" is a row under its card (§2.4 rule 4) | Postponed alert |
| **Spurs' match postponed on the day; 15:00 games live** | Subtitle "Spurs v Fulham off · 6 live". F: the postponed card with its Why line, then the next-match card compact → L (all six rows on the first screen) → A | Postponed alert with the reason in its BigText; the line-ups alert and Live Update for the day are cancelled |
| **Spurs' match never starts** (still `PreMatch` at 17:00 for 15:00) | Card "Kick-off delayed", from 15:45 "Delayed · awaiting update"; at 18:00 (KO + 3 h, S9 Not played) the next match leads, applied when Today is next opened, with the row "Sat v Fulham · not played · awaiting update" | Live Update cancelled at 17:00 (KO + 2 h); no alert until MATCH or SeasonIndex states what happened |
| **Midweek round** (Spurs Wed 19:30; weekend result Sun 18:20) | Mon until 18:20: S8 (Sunday's result, highlights first). From Mon 18:20 (applied when Today is next opened): S1 for Wednesday. Tuesday's 19:30 games: F compact, L under it. Wed: S2, D shows "Last night". Stakes include Tuesday's results | Matches opens on the midweek round (§5.1) |
| **International break** | F ("International break · Next · Sat 21 Nov") → N (5) → W (who's due back before the 21st) → T → P (often awarded in breaks) → G | Team-news digest only |
| **No followed club** | The hero (§2.4) with state logic, "Choose your club", then the order of the hero's state (§3.3), without A, W or N; L ranks belled, then the race lines, then kick-off | Belled matches only |

---

## 4. Match centre

The same screen for any match. "Followed" marks extras shown only when a followed club plays.

### 4.1 Header per state

| State | Content, most important first | Hide |
|---|---|---|
| **S0, S1 more than 48 h out** | Crests and names; "11th · 18 pts" per side (hidden per Season start); **date large** ("Sun 6 Dec"), time small; "in 3 days" (S1 card rule: "Tomorrow", "in n days"); info line: ground · referee (once appointed) · matchweek · "Rearranged · was Thu 3 Dec" or "Replay · abandoned Thu 3 Dec" when it applies; match control (below) | Score, clock, scorer lines, attendance |
| **S1 within 48 h, S2** | As above, but **time large** ("20:00"), date small; "Tomorrow" on the day before, "in 3 h 12 min" on the day; "Kick-off due" / "Kick-off delayed" per §2.2 | as above |
| **Time TBC** | Date "Provisionally Sat 20 Mar" large, time "TBC" | Countdown |
| **S3** | As S2 plus a "Line-ups out" chip (Partial: "Fulham XI out") and the formations that are out under the crests ("4-3-1-2"); countdown in the S2 format ("in 1 h 5 min", minutes only under 1 h) | Line-ups ETA once the followed side's XI is out |
| **S4, S6** | Score; clock with "+4" board once announced ("Play stopped" when Suspended); scorers per side (surname, minutes per §2.3, "(pen)", "(og)" from `goalType`; a ruled-out goal is dropped, §2.3); red cards. In S6 a small "HT 1–0". Match control | Kick-off time, countdown, positions (they live in As it stands), form |
| **S5** | Score; "Half-time"; "Back about 21:02"; scorers; red cards; match control | Clock |
| **S7, S8** | Score; "Full time"; "HT 1–0"; scorers; red cards; info line: date · matchweek · ground · attendance · referee ("Thu 3 Dec · MW 13 · Tottenham Hotspur Stadium · 61,212 · Ref Paul Tierney"). S8 Archived and Other season: the status reads "FT · Thu 3 Dec" | Clock, live chip, countdown, bell |
| **S9** | "Postponed" with the original date struck through; "Abandoned after 67'" with the score; "Not played · awaiting update" with the date | Score (postponed, not played), countdown, bell |

**Match control** (S0–S6). An unfollowed match shows the bell (filled when belled). A followed club's match already gets every alert (§6.1), so it shows no bell; its control is "Mute this match" (the match's alerts off, line-ups included; the Live Update stays, with its own Unpin), and "Muted" with an undo once set.

**Other followed match strip.** While another followed club's match is live (S4–S6), a one-line strip sits directly under the header on every tab: "Coventry 1–0 Hull City · 67'" (tap → that match). It is not repeated in Elsewhere.

### 4.2 Tabs, order and default per state

| State | Tabs in order | Opens on | Why |
|---|---|---|---|
| S0, S1, S2 | **Preview** · Line-ups · Table | Preview | Team news and stakes are the question. With no LastXI (a club's first PL match of the season, A.2): Preview · Table until S3, so the tab is never a lone banner |
| S3 | **Line-ups** · Preview · Table, once the followed side's XI is out (either side's for a neutral match). Before that (S3 Partial) the S2 tabs and default stay | Line-ups | The XI is the news |
| S4 (incl. Early), S5, S6 | **Live** · Stats · Line-ups · Commentary · Table | Live | Stats exists from its trigger: the first non-zero value among shots, corners, fouls or xG (missing and 0.0 both count as 0) |
| S7, S8 | **Summary** · Stats · Line-ups · Commentary · Table | Summary | Live is renamed Summary in the same slot |
| Other season (§2.2) | **Summary** · Stats · Line-ups · Commentary | Summary | Built from MATCH alone; no table of another season |
| S9 Postponed, S9 Not played | **Info** · Table | Info | — |
| S9 Abandoned | **Summary** · Stats · Line-ups · Commentary | Summary | As at abandonment (§4.10) |

- **Never yank** (Principle 8). When the state changes while the screen is open, the selected tab stays selected and its content doesn't move. A tab that no longer belongs to the new set (Preview after kick-off, whether selected or not) stays in the row until the screen is left; it never vanishes under the user's eyes. A tab that is already in the row stays in its order (Line-ups at 18:55 doesn't jump ahead of Preview). A newly default tab gets a "new" dot. **Live at kick-off is inserted first** in the row, with a "new" dot: the most important tab at the most important moment must not sit 4th to 6th, possibly off-screen in a scrollable row; the selected tab stays selected and the existing tabs keep their order relative to each other. Every other tab that appears while the screen is open (Commentary at kick-off, Stats at its trigger) is appended at the end with a "new" dot; from the next open each takes its slot. Defaults apply to new opens.
- **Deep links** (`plbox://match/{id}?section=`): goal, red card, penalty (incl. overturned) → `live` (or `summary` after FT) scrolled to the event; line-ups → `lineups`; half-time → `live`; full time and highlights → `summary`; postponed and not played → `info`; abandoned (and result stands) → `summary`; kick-off moved, time confirmed, rearranged and replay → `preview`. Add `table` and `info` to the section names.

### 4.3 Preview (S0–S2; second tab in S3)

| # | Block | Data | Rule |
|---|---|---|---|
| 0 | "Reports say postponed · awaiting confirmation" with the Why link (§2.2), when it applies. Then "Line-ups due about 18:55 · Notify me" (switch bound to this match's line-ups alert) | — | The line-ups row: S2, and S3 Partial while the followed side's XI is not out; hidden when that alert is already on |
| 1 | **Team news**, both sides (followed club first, else home first). Rows: player, status (Out / Doubtful 75% / Suspended until 13 Dec / One booking from a ban), detail ("Knee · back 6 Dec"), "updated 2 d ago". Max 6 per side, then "+n". Link to the club's team-news article when one exists. "No reported absences" for a side with none. FPL's status and `chance_of_playing_next_round` describe the next FPL gameweek, so the full block (with percentages) shows only when this match is that club's **next PL match**. For any later match (S0 more than one match ahead, or a second match within 7 days) the block is headed "Current availability" and lists Out and Suspended only, without percentages or Doubtful | FPL_BOOT ⋈ SQUAD; BanWatch; CONTENT team-news class | In S3, hidden for a side whose XI is out (Line-ups has "Not in squad"), kept for a side whose XI isn't (S3 Partial). Hidden when FPL is unreachable, except BanWatch's Suspended rows |
| 2 | **Table and stakes**: both positions, points, the gap. S2–S3, followed: the stakes line (qualifier per A.2) | STANDINGS or AsItStands (never PREVIEW: its `seasonPerformance` moves live); Stakes | Hidden per Season start |
| 3 | **Form**: last 5 per side, each with opponent crest, score, H/A | TEAMFORM | Hidden per Season start |
| 4 | **Previous meetings**: up to 5, newest first, this match excluded; a meeting this season is labelled "Reverse fixture". Each opens its match: one from another season as Other season (§2.2) | PREVIEW.previousMeetings | With no PL meeting (no previous meetings and an all-zero H2H), blocks 4 and 7 become one line in this slot: "First Premier League meeting" (the absence is the news) |
| 5 | **Venue form and season**: the home side's home record vs the away side's away record (W-D-L, GF–GA, pts); then xG, goals for, goals against, clean sheets with league rank | STANDINGS home/away; PREVIEW.seasonPerformance for xG and clean sheets only; CLUB_LB | Season numbers hidden until both clubs have played 3 |
| 6 | **Key players**: each side's top scorer (goals, xG) and top assister; penalty taker (FPL `penalties_order` = 1); marked when FPL flags them | ClubLeaders (A.2), PSTATS, FPL_BOOT | A tile whose value is 0 is hidden (Season start: no "top scorer" on 0 goals); the block is hidden when no tile is left |
| 7 | **Head to head**, all-time PL | H2H | Folded into block 4's line when the clubs have never met in the PL |
| 8 | **Officials and managers**: referee, assistants, fourth official, VAR (appointed about 5 days out); managers from each club's last LINEUPS until this match's arrive | OFFICIALS, LINEUPS.managers | Hidden when empty |
| 9 | **Reading**: up to 3 items, Team news then Preview (A.3), newest first | CONTENT, classified | Never the "Report" shell or the live blog |

### 4.4 Line-ups

| State | Blocks in order |
|---|---|
| **S0–S2** | 1. Banner: "Official line-ups about an hour before kick-off" (S2: "due about 18:55"). 2. **Last starting XI** per side, labelled "Last PL starting XI · v Brentford (D 1–1) · 29 Nov · 4-3-3", drawn from that match's LINEUPS `formation.lineup`, with FPL overlays on each player (injured, doubtful %, suspended) when this is that club's next PL match; for a later match only injured and suspended marks, no percentages (§4.3 block 1). Followed side expanded, the other collapsed (neutral match: both expanded). No bench. 3. "Also unavailable": FPL-flagged squad players not in that XI. A side with no LastXI shows only its block 3; when neither side has one, the tab is absent until S3 (§4.2) |
| **S3** | 1. **Changes** per side: "2 changes · In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)", or "Unchanged"; absent for a side with no LastXI. 2. Pitch with both XIs, formations, captains, a "new" mark on changed starters; a side not out yet reads "Fulham XI not out yet" (Partial). 3. Benches. 4. **Not in squad**: players who started the previous PL match or started ≥ 50% of the club's PL matches (FPL `starts` ÷ STANDINGS played), in neither XI nor bench, with the FPL reason or "no reason given". 5. Managers |
| **S4–S6** | 1. Pitch with live marks: goals, assists, yellow, red, the minute subbed off (§2.3; half-time changes "46'"). 2. Benches, used subs first with "on 62'". 3. Not in squad, collapsed. The Changes block is gone. Line-ups first seen after kick-off land here directly (no alert) |
| **S7, S8** | As live, final, plus FPL bonus marks 3/2/1 with a legend "FPL bonus" ("provisional" until bonus is final, Appendix A.1) |

### 4.5 Live

Blocks have one fixed order for S4 and S6, including late drama. Blocks appear or leave by their own rule, in their own slot; nothing ever moves.

| # | Block | Data | Rule |
|---|---|---|---|
| 1 | **Now**: the 3 newest meaningful commentary lines (Appendix A.5, corners included here in every state), rendered short, with minute. A goal or red card under 2 min old is pinned at the top. When the MATCH score changes before COMMENTARY or EVENTS catch up, the top line reads "Goal · Fulham · scorer to follow" and is filled in place when the entry arrives. A goal ruled out replaces its pinned line with "Goal ruled out · Marmoush 23' · VAR" for 2 min (§2.3). Commentary older than the latest goal or red never sits above it | MATCH; COMMENTARY `_sort=timestamp:desc` | 5 lines in Late and close |
| 2 | **Starting XIs** as text, one line per side: formation and surnames by line, changes marked → Line-ups | LINEUPS | First half until 15', whatever happens (a goal at 2' doesn't take it away from a fan tuning in late) |
| 3 | **Momentum**: the match so far, goal and red markers, a now-line. Caption only when the Momentum rule holds (A.2: never before 10 entries): "Fulham on top · last 10 min". Late and close: the last 20 minutes are emphasised and a **Pressure** line is added: "Last 10 min: Spurs 4 attempts, 3 corners · Fulham 1 attempt, 0 corners" (corners credited per A.2 Pressure), plus the "+5" board once announced | MOMENTUM (60 s); COMMENTARY for Pressure | From the end of S4 Early (10', or the first goal or red) with at least 5 entries. Never labelled win probability |
| 4 | **As it stands**: 5 rows around the main club with live chips, plus the line "As it stands: 9th ▲2". Late and close: the line becomes the **Swing** string (A.2), exactly the card's: "As it stands: 9th ▲2 · Spurs goal → 7th · Fulham goal → 12th" | AsItStands, Swing | Followed club playing, or either club is AffectsYou; and some position in the 5 rows differs from Baseline (Principle 5). In Late and close the Swing line shows regardless, without the rows when they equal Baseline. A short block, so it sits above the long list |
| 5 | **Key events, newest first**: goals (scorer, assist, running score; a ruled-out goal stays, struck through, "Ruled out (VAR)", §2.3), red cards with reason (MOMENTUM `cardReason`), penalties (incl. overturned), VAR decisions, woodwork, yellows, subs with reason (MOMENTUM `substitute[].subReason`: "Injury", "Tactical"; commentary text "because of an injury" as the fallback), staff cards ("Arsenal bench booked 39'"), "+N added", period chips. Sorted per §2.3 | EVENTS, TIMELINE, MOMENTUM, COMMENTARY | From the first event after kick-off; the latest 12, then "All" |
| 6 | **Key stats**: xG, shots (on target), big chances, possession, corners → Stats | MSTATS (missing or 0.0 = 0) | Once S4 Early has ended and the Stats tab exists. Hidden during S4 Early |
| 7 | **Elsewhere**: other live matches as Live now rows, ranked per §3.5, at most 5. A followed club's live match is in the strip under the header (§4.1), not here | MATCHES | Other matches live |

**Half-time (S5).** Block 1 is removed and the **HT card** is inserted at the top; the rest keep their order:
1. HT card, stats only (the header directly above already shows the score, scorers, cards and "Back about 21:02"): xG, shots (on target), possession, corners, as home–away columns; threat share "Spurs 62% of the threat" (Appendix A.2); then, only when true, "Off injured: Odobert 34'" for either side's injury substitutions (the header doesn't show subs).
2. Momentum, first half, complete.
3. As it stands.
4. Key events, newest first.
5. Elsewhere (most at HT too).

Key stats are hidden at HT: the HT card carries them.

At the second-half kick-off the HT card leaves and Now returns at the top.

**Full time with the screen open.** The tab label changes to Summary in place; Now leaves; As it stands is swapped in place for What it means. Key events keep their newest-first order and the scroll position is kept. Highlights, when they land, are inserted at the top only if the list is scrolled to the top. The Summary order (§4.6) and oldest-first key events and commentary apply from the next open or a pull-to-refresh.

**Hidden in every live layout:** Preview content, team news, form, H2H, countdown, line-ups ETA, season stats, news, attendance.

### 4.6 Summary

**S7 (0–3 h after FT), on a new open**

| # | Block | Data |
|---|---|---|
| 1 | **Highlights** tile, only once published (+H; thumbnail from `leadMedia`, our own title "Highlights · Spurs 2–1 Fulham"; tap opens `hotlinkUrl`) | CONTENT highlights class |
| 2 | **What it means**. Followed: "Spurs beat Fulham 2–1 · up to 7th ▲4 · 21 pts" (+ "as it stands", recomputed on every current-round poll, A.2 TableImpact), mini table ±2 (AsItStands: the same rows as A and the Table), "Next · Sun 6 Dec · 16:30 · Arsenal (H)". Neutral: both clubs' new positions | TableImpact, AsItStands, SeasonIndex |
| 3 | **Key events, chronological** (§2.3 order): goals with assist, pen, og (ruled-out goals struck through), reds with reason, VAR, penalties overturned or missed, **injury substitutions** ("Odobert off injured 34'", MOMENTUM `subReason` "Injury"), period chips with the HT score. Other subs and yellows folded under "Show all" | EVENTS, TIMELINE, COMMENTARY, MOMENTUM |
| 4 | **Top performers**: BPS top 3 across both teams, each with a reason ("2 goals", "6 saves, clean sheet"), labelled "FPL bonus · provisional" until bonus is final (Appendix A.1) | TopPerformers |
| 5 | **Momentum**, full match, with goal and red markers | MOMENTUM |
| 6 | **Key stats** + "All stats" | MSTATS (refetched at FT + 15 min, then cached forever) |
| 7 | **Report and reaction**, at most 3, ranked per A.3 (the Report, then Reaction newest first); no roundups, no live blog, no "Report" shell | CONTENT |
| 8 | **Elsewhere**, compact | Only while other matches are live |
| 9 | **Match info**: ground, attendance, referee and VAR, managers | MATCH, OFFICIALS, LINEUPS |

**S8:** the same order. S8 starts at FT + 3 h, often before its London day ends (a 12:30 match enters S8 at about 17:25, before the 17:30 and 20:00 matches). **Until that day's last match has finished**, block 2 behaves exactly as in S7: TableImpact "as it stands", the mini table from AsItStands, the same rows as A, T and the Table screen. **From the day's last FT**, TableImpact is final (§6.3) and the mini table is DayTable(match day), headed "After Sat 5 Dec". Block 4 drops "provisional" once bonus is final. Block 8 is gone.

Highlights for any S8 or Other-season match: when the Match centre opens on a match with no cached highlights item, the match's own feed (`text/EN?references=SDP_FOOTBALL_MATCH:{id}`) is fetched once and classified (A.3); a highlights item found is cached forever. The followed-match and league-wide queries (§7.2) stop after a day or so, so without this an older or neutral match would never get block 1.

**S8 Archived**: the story comes first, then where it left us:
1. Highlights.
2. Key events, chronological.
3. Top performers.
4. Momentum.
5. Key stats.
6. "After Thu 3 Dec: up to 7th ▲4 · 21 pts" (the one TableImpact formatter, A.6) with the DayTable(match day) mini table. No Next line and no later result: it would spoil a match the fan may not have seen.
7. Report and reaction.
8. Match info.

**Other season** (§2.2), the one list: Summary = 1. Highlights (when the match's CONTENT has them), 2. Key events, chronological, 3. Momentum, 4. Key stats, 5. Match info; then the Stats, Line-ups and Commentary tabs. No What it means, top performers, report, Next line or Table tab.

**S9 Abandoned**: under the banner "Abandoned after 67' · awaiting a decision" (§4.10): 1. Key events, chronological, 2. Momentum, as far as it went, 3. Key stats, 4. Match info. No highlights, top performers (FPL's fixture is unfinished), What it means or report. The Line-ups tab shows the XIs and subs as at abandonment.

**Hidden after FT on every match surface:** Preview, team news, form, H2H, countdown, Now, the now-line, live chips, line-ups ETA, stakes, bell.

### 4.7 Stats (from its trigger, §4.2)

Order: xG (and xG on target); possession; shots, on target, big chances created, big chances missed; corners, touches in the opposition box, offsides; passes and accuracy; tackles won, interceptions, clearances, saves; fouls, yellows, reds.
- MSTATS returns `[]` before kick-off. Live, zero stats come as 0.0 and a few keys can be missing (2645324 at 42': `saves`, `wonCorners`, `hitWoodwork` 0.0; home `expectedGoalsOnTarget` absent). Treat missing and 0.0 as 0.
- MSTATS entries are keyed by `side` ("Home"/"Away") and `teamId`; their order is not guaranteed (2645324 lists Away, teamId 54, first). Map by side or teamId, never by index. Pairs are written home–away ("possession 58–42").
- Possession and shots always show; xG shows once either side has a shot; every other row shows once either side is above 0.
- Rare rows (woodwork, errors leading to a goal, penalties won) only when non-zero.
- At HT the caption reads "First half". There are no per-half splits, so there is no toggle.

### 4.8 Commentary (S4 onwards)

- Live: newest first, chips "Key | All". Key types (Appendix A.4): goal, own goal, penalty goal, penalty won, penalty lost, penalty saved, penalty miss\*, red card, secondyellow card, yellow card, substitution, post, attempt saved, added time, start, end 1, end 2, end 14, contentious referee decisions (VAR), and any entry whose text contains "VAR".
- After FT: oldest first, with a "Latest first" toggle, from the next open. A screen open at the whistle keeps newest first and its scroll position.
- Never shown before kick-off (it holds only "Lineups are announced…").
- **Live blog** (A.3), S4–S6 only: one link at the bottom, with our own label "Premier League live blog" (its title is rewritten during play). Never shown before kick-off or after FT.

### 4.9 Table tab

| State | Content |
|---|---|
| S0–S7 | The table in the Table screen's mode at that moment (§5.2), both clubs highlighted. S2–S3 followed: the stakes line on top. During the day window that means "As it stands" with live chips and Baseline arrows, then "Final for today" |
| S8 before its London day's last FT | As S7: the Table screen's day-window mode ("As it stands · 2 live" or "· 1 to play"), so it agrees with Summary block 2, A and T |
| S8 from its day's last FT (Archived included) | Opens on DayTable(match day), labelled "After Thu 3 Dec", arrows vs that day's start, so it agrees with Summary and the FT notification; a "Now" toggle shows the current table in the Table screen's mode |
| S9 Postponed, S9 Not played | The Table screen's current mode (§5.2), both clubs highlighted |
| Other season, S9 Abandoned | No Table tab |

### 4.10 Info (S9 Postponed, S9 Not played)

1. Status and original date and time ("Not played · awaiting update" for S9 Not played).
2. Why: the title of the match's Postponement item (A.3), one line, linking to it, when one exists.
3. "New date to be confirmed".
4. The club's next match card.

When SeasonIndex gives the match a new kick-off it leaves S9: the tabs and blocks of its new state return (Preview in S0–S2), with "Rearranged · was Thu 3 Dec" on the info line. **Abandoned**: Summary as it stood (§4.6 S9 Abandoned), under the banner "Abandoned after 67' · awaiting a decision"; no table impact. **Replay**: when an abandoned match gets a new kick-off, it takes the tabs and blocks of its new state with "Replay · abandoned Thu 3 Dec" on the info line (§2.2); the void match's score, key events, momentum, stats and line-ups are dropped everywhere at that moment, and the Abandoned notification is updated (§6.3). **Result stands**: a `FullTime` first seen more than 24 h after the abandonment means the result stands. The match goes straight to S8 (no S7, no "Full time" alert); the banner reads "Abandoned after 67' · result stands"; the Abandoned notification is replaced silently ("Result stands · Spurs 1–0 Fulham").

### 4.11 Hide matrix (● shown · – hidden · ◐ conditional)

| Block | S0 | S1 | S2 | S3 | S4 Early | S4/S6 | S5 | S7 | S8 | S9 |
|---|---|---|---|---|---|---|---|---|---|---|
| Countdown | ● (days) | ● | ● | ● | – | – | – | – | – | – |
| Bell (unfollowed matches) / Mute this match (followed) | ● | ● | ● | ● | ● | ● | ● | – | – | – |
| Team news (FPL) | ◐ (full when it is that club's next PL match, else "Current availability": Out and Suspended only) | ◐ (same rule) | ◐ (FPL reachable; always the next match) | ◐ (side not out) | – | – | – | – | – | – |
| Stakes | – | – | ● followed | ● followed | – | – | – | – | – | – |
| Last starting XI | ◐ (has a LastXI) | ◐ | ◐ | – | – | – | – | – | – | – |
| Official XI, changes | – | – | – | ● (followed side out) | XIs as text | XI + marks (text until 15') | XI + marks | final | final | – |
| Previous meetings, venue form, key players, H2H | ● | ● | ● | ● (2nd tab) | – | – | – | – | – | – |
| Momentum | – | – | – | – | – | ● (after Early, ≥ 5 entries) | 1st half | ● | ● | – |
| Key stats (Live) | – | – | – | – | – | ◐ (Stats exists) | – (HT card) | ● | ● | – |
| Key events | – | – | – | – | ◐ | newest first | newest first | oldest first (injury subs unfolded) | oldest first (injury subs unfolded) | abandoned only |
| Stats tab | – | – | – | – | ◐ | ◐ | ● | ● | ● | abandoned only |
| Commentary tab | – | – | – | – | ● | ● | ● | ● | ● | abandoned only |
| As it stands | – | – | – | – | – | ◐ (≠ Baseline) | ◐ (≠ Baseline) | → What it means | final for the day | – |
| HT card | – | – | – | – | – | – | ● | – | – | – |
| Elsewhere | – | – | – | – | ◐ | ◐ | ◐ | ◐ | – | – |
| Highlights | – | – | – | – | – | – | – | ◐ | ◐ (fetched on open, §4.6) | – |
| Top performers | – | – | – | – | – | – | – | ◐ | ◐ | – |
| Off injured line (card, HT card, FT alert) | – | – | – | – | – | – | ◐ | ◐ | ◐ (until the hold end) | – |
| Ban line | – | ◐ (one booking from a ban; Suspended in team news) | ◐ (team news) | – | – | – | – | ◐ | ◐ (until the hold end) | – |
| Attendance | – | – | – | – | – | – | – | ● | ● | – |

---

## 5. Other surfaces

### 5.1 Matches list

**Pages are rounds.** A round is the date block of one matchweek (Appendix A.2 Round). Page label: "Matchweek 12 · Fri 27 – Sun 29 Nov". Every match is listed on the page whose dates contain the day it is actually played, tagged "MW 29" when its matchweek differs from the page's. SeasonIndex is keyed by matchId, so a match the API moves to another matchweek is listed once.

- **Moved matches.** The page of the matchweek a match was originally scheduled in keeps a one-line pointer: "Aston Villa v Liverpool · moved to Wed 17 Feb", and once played "played Wed 17 Feb · 2–2". A postponed match with no new date stays at its original date as "P–P · new date TBC".

**Row per state** (row layout per `design.md` D13)

| State | Centre | Under the centre / sub-line | Trailing | Never shown |
|---|---|---|---|---|
| S0–S2 | "15:00" (device time), "TBC" when Time TBC; "Rearranged" or "Replay" tag when it applies | Followed or belled rows under 6 h away: "in 2 h" | Bell on unfollowed rows (filled when belled); followed rows tinted, no bell | Score, ground, positions |
| S3 | "20:00" + an "XI" tag on every row whose LINEUPS has a side out (polled per §7.2 for every match of the day); tapping the row opens the match on its default tab (§4.2) | Followed or belled rows: "in 42 min" | Bell (unfollowed rows) | Score |
| Kick-off due, Delayed (S2, S3; every row, followed or not) | The time until kick-off + 5 min, then "Delayed" in place of the time | Followed or belled rows: "Kick-off due" from kick-off to + 5 min | Bell (unfollowed rows) | Score |
| S4, S6 | Score in live style + "67'" / "45+2'" ("Stopped 67'" when Suspended) | "Goal · Saka 71'" or "Red card · Rice 58'" for 3 min, then removed; "Goal ruled out" per §2.3 | Red-card glyph per side; bell (unfollowed rows) | Kick-off time |
| S5 | Score + "HT" | — | Red cards; bell (unfollowed rows) | — |
| S7, S8 | Score + "FT"; winner Medium weight, loser Regular | — | Play glyph once highlights exist (league-wide query, §7.2); red cards | HT score, clock, scorers, bell |
| S9 | "P–P" with "New date TBC"; abandoned: the score with "Abandoned 67'"; not played: "Not played". Row at 60% opacity | — | — | Kick-off time, bell |

- **Order within a day:** kick-off, then followed club first within a slot, then home name. Chronological by design (the exception in Principle 2). Live rows never re-sort.
- **Day headers:** "Today · 2 live", "Tomorrow", "Sunday 6 December".
- **Page subtitle:** before: "Starts Sat 5 Dec, 12:30"; during: "4 played · 2 live · 4 to come"; after: "Complete · 27 goals · 3 red cards" (totals over the page's matches).
- **Default page, by date:** the round containing today when any PL match is live or due today; else the round of the next unplayed match, **unless** the last completed round finished under 24 h ago and that next match is more than 24 h away, in which case the completed one. S9 Postponed and S9 Not played matches never count as unplayed for this rule.
- **Opening position:** the first live match, else today's group, else the first unplayed day.

### 5.2 Table screen

One table mode per moment, shared by every table in the app (Table screen, Match centre Table tab, Today's A and T, mini tables, the Club page's Table ±2), with the one club-centred exception below:

- **Day window** = from the first kick-off of a London date with PL matches until 06:00 London the next morning. Its date (the window's date, §2.3) is the date of that first kick-off, also after midnight. Inside it every table is **AsItStands with arrows vs Baseline**, headed "As it stands · 1 live", "As it stands · 3 to play" (between kick-off slots) or, after the day's last FT, "Final for today" ("Final for Thu 3 Dec" after midnight). A toggle "Live | Before today" is shown for the whole window. Playing clubs show "1–0 67'" (or "Stopped 67'") in place of form. Abandoned matches are excluded.
- **Outside the window:** the official STANDINGS with arrows vs RoundStart, the arrows labelled under the header: "▲▼ since Tue 1 Dec" (the date of the round's first kick-off); no toggle.
- **Club-centred tables after a result** (Today's T, the Club page's Table ±2): outside a day window, while that club's focus is a result (S8 until the hold end, §2.4), they show the current STANDINGS with arrows vs the match day's Baseline, headed "Since Thu 3 Dec", so the club's arrow equals its TableImpact on the card and in the FT notification. At the hold end they switch to RoundStart (applied per Principle 8). The Table screen and the Match centre Table tab keep the modes above.
- **Before the season:** "Before the season", clubs alphabetical, no positions, arrows or form.
- Ties share "=" only when points, GD and goals for are all equal.
- **Columns:** Pos, arrow, club, P, GD, Pts, form 5. Tap a row: W, D, L, GF, GA and "Next · Arsenal (H) · Sun" (from SeasonIndex). Toggle Overall | Home | Away.
- **Followed rows** are tinted. The screen opens with the main club in view; when it scrolls off, a sticky mini row of it sits at the bottom.
- **Zones:** 1–4 and 18–20 only.

### 5.3 Club page: Overview order per state of the club's focus match

**Header in every state:** crest, full name, "11th · 18 pts · GD −1", form 5, manager (from the last LINEUPS `managers`), Follow toggle, plus a status chip that opens the match: "Live 1–0 67'", "HT 1–0", "FT 2–1 · W", "Next · Sun 16:30", "Postponed" or "Abandoned 67'".

| # | S0, S1 | S2, S3 | S4–S6 | S7, S8 | S9 |
|---|---|---|---|---|---|
| 1 | **Next match** card (S1 adds the team-news line and ban line) | **Match-day card**: S2 countdown, team news both sides, stakes, line-ups ETA; S3 the XI and changes, once the followed side's XI is out (S3 Partial keeps the S2 card) | **Live card**: score, clock, scorers, Now line → Live. At half-time (S5): Today's S5 lines (score with "Half-time · back about 21:02", scorers and reds, Off injured, As it stands) | **Result card**: score, scorers, the final TableImpact ("Up to 7th ▲4 · 21 pts", "as it stands" while its day has matches to finish, "After Thu 3 Dec: up to 7th ▲4 · 21 pts" once the day has ended; never a table arrow), top performer, Off injured, the ban line (S7 line 5); highlights first when published | **Postponed** card (with its Why line) or **Abandoned** card, while it is the focus (§2.4 rule 4) |
| 2 | Last result (S0 always; S1 if under 72 h) | S2: **More squad news**, only Squad watch entries the card doesn't show (Back in contention, One booking from a ban when not on the card, players beyond the card's 3 names); hidden when there are none. S3: Not in squad | As it stands ±2 | Next match card | Next match card |
| 3 | Squad watch ("Full squad available" when empty) | Form | Fixtures shortcut | Table ±2 (as it stands → final; "Since Thu 3 Dec" arrows outside the day window until the hold end, §5.2) | Squad watch |
| 4 | Form | Table ±2 | — | News (report and reaction first, A.3) | Form |
| 5 | Table ±2 | News (team-news and line-up articles first) | — | Form (with this result) | Table ±2 |
| 6 | News | Season numbers | — | Season numbers | News |
| 7 | Season numbers | Top performers | — | Top performers | Season numbers |
| 8 | Top performers | Home and away, Season path | — | Home and away, Season path | Top performers, Home and away, Season path |
| 9 | Home and away, Season path | — | — | Squad watch | — |

- **S9 row:** in every state, an S9 match in its window that isn't the club's focus shows its one-line row directly under row 1, as on Today (§2.4): "Thu v Fulham postponed · new date TBC", "Thu v Fulham · not played · awaiting update".
- Live shows only the match, the table around us and the way to the fixtures: the page is a launch pad to the match.
- **Close season:** the season-over card, final Table ±2, Season numbers, Season path, News.
- **Squad section:** each card gains an availability badge: injured with return date, doubtful %, suspended, "4 yellows".
- **Matches section:** while live, the live row sits at the top of Fixtures.

### 5.4 Player page order

1. **Header** (name, number, position, club, flag, age).
2. **Availability banner**, only when not fully available: "Thigh injury · expected back 20 Dec", "75% chance of playing", "Suspended until 13 Dec", "Unavailable · not included in squad". Before FPL shows a ban, BanWatch's own (A.2): "Suspended · misses Arsenal" (yellow cards) or "Suspended · straight red · usually 3 matches". Plus "One booking from a ban" when BanWatch says so. (FPL_BOOT, BanWatch)
3. **This match**, only while his club's focus is that match, from S3 to the hold end (§2.4): S3 "Starting v Fulham" / "On the bench" / "Not in squad (knee)"; live "On since 62' · goal 71' · yellow 80'"; FT "90 min · 2 goals · FPL bonus 3 (provisional)". (LINEUPS, EVENTS, FPL_FIX)
4. **Season card** with rank chips ("6th in the Golden Boot race"). (PSTATS, PLAYER_LB paged)
5. **Recent matches**: his last 5 finished PL matches, newest first, each: opponent and score, "Started" / "Sub" / "Did not play", minutes, goals and assists, cards, FPL bonus. The match shown in "This match" is excluded for as long as block 3 is visible (S3 to the hold end, finished or not), so it never appears twice. Without FPL: "Fulham's last 5", results only. (FPL_PLAYER `history[]`; FPL `fixture` → PL matchId through FPL_FIX `code`. Never PMATCHES: it returns the club's matches, not his, with no minutes or events, and includes the match in progress.)
6. **Discipline and set pieces**: "4 yellows · one more before Spurs' 19th match = 1-match ban"; reds; "Penalties: 1st choice · Corners: 2nd". Each line hidden when zero or null. (FPL_BOOT, `LeagueRules`)
7. **BioStrip** (height, foot, joined).
8. **Career**.
9. **News mentioning him**: CONTENT items with an `SDP_FOOTBALL_PLAYER:{id}` reference from the last 60 days, sorted by date on the client (the feed returns old items and isn't strictly sorted); classified per A.3; hidden when none.

Hidden: the season card with no minutes ("No Premier League minutes this season" replaces it); keeper tiles for outfielders and attacking tiles for keepers; any per-90 figure under 270 minutes.

### 5.5 News and Stats tabs

- **News tab:** "Your clubs" first in every state; content classified per Appendix A.3.
- **Stats tab:** unchanged; no "live" claims (PLAYER_LB doesn't update during matches).
- **On Today:** per §3.3. Summary:

| Item | S0 | S1 | S2 | S3–S6 | S7 | S8 | S9 |
|---|---|---|---|---|---|---|---|
| Club news | after D (5 items; after C and D in the league-day window) | after D (3; after C, D and T in the league-day window) | — | — | — | after D (3, report first; after C and D in the league-day window) | after live (why first) |
| Match reading | — | — | last (≤ 2: team news, then preview) | — | last (≤ 2: report, then reaction) | — | — |
| Highlights (own match) | — | — | — | — | first in F (+H) | first in F (+H) | — |
| Golden Boot, Player of the Month | yes | yes | — | — | — | yes | yes (P promoted after O when ours) |

---

## 6. Notifications

### 6.1 Channels and defaults

Keep the existing channel ids; rename display names; add `news`.

| Channel id (display name) | Importance | Carries |
|---|---|---|
| `goals` ("Goals and red cards") | High | Goal, goal ruled out, penalty (incl. overturned), red card |
| `events` ("Match status") | Default | Kick-off, half-time, full time, abandoned, result stands |
| `prematch` ("Line-ups and fixtures") | Default | Line-ups, kick-off moved, time confirmed, postponed, rearranged, replay |
| `news` ("Team news and highlights") | Low (silent) | Team-news digest, ban triggered, highlights, Player/Manager of the Month |
| `live` ("Live score") | Low, ongoing | The Live Update |

**Every event, its Alerts row and its channel** (the Alerts rows of Appendix C #10; each row is one independent switch):

| Event | Alerts row | Channel | Main club | Other followed club | Belled match |
|---|---|---|---|---|---|
| Live Update | Live score | `live` | On | On | On |
| Line-ups | Line-ups | `prematch` | On | On | Off |
| Kick-off | Kick-off | `events` | On | On | Off |
| Goal, goal ruled out | Goals | `goals` | On | On | On |
| Penalty awarded / overturned / saved / missed | Penalties | `goals` | On | On | Off |
| Red card | Red cards | `goals` | On | On | On |
| Half-time, full time | Half-time and full-time | `events` | On | On | Off (HT), On (FT) |
| Abandoned, result stands | Fixture changes | `events` | On | On | On |
| Postponed, rearranged, replay, time confirmed, kick-off moved | Fixture changes | `prematch` | On | On | On |
| Ban triggered | Team news | `news` | On | On | — |
| Team-news digest | Team news | `news` | On | Off | — |
| Highlights | Highlights | `news` | On | On | Off |
| Player/Manager of the Month | Awards | `news` | On | On | — |

"Mute this match" (§4.1) and the Live Update's "Mute until full time" silence every row for that match except Live score; the FT notification still posts, without sound, so the match leaves its one card in the shade (Principle 12).

No league-wide alerts. The pre-match reminder is removed: the line-ups alert and the Live Update replace it.

### 6.2 Copy rules

- **Short names.** Every piece of copy (notification titles and text, rows, Now lines, chips, cards) uses `design.md`'s curated short names keyed by TEAMS `abbr` ("Palace", "Forest", "Hull City"), never an endpoint's `shortName`: MATCH, MATCHES and PREVIEW return "Crystal Palace" (14 characters) and "Nott'm Forest" (13) (verified, matchweek 13).
- **In-match events** (goal, ruled out, penalty, red card): **title = the score line** with short names, home–away: "Spurs 1–1 Fulham". **Text starts with what it means**, then who and when: "Fulham equalise · Iwobi 61' · assist King". The title is never truncated (short names ≤ 11 characters) and the meaning is on the lock screen's one text line.
- **One template per fact** (Appendix A.6): the card and the notification word the same fact the same way.
- **One phrase for the live table:** "As it stands: 9th ▲2" everywhere (card, Live tab, goal and HT alerts, Live Update), with one condition everywhere: shown only when the position differs from Baseline. When a goal brings the club back to its Baseline position the line is omitted on every surface. Late and close extends it into the one Swing string (A.2), the same on the card and in the Live tab. Notification text adds the club ("As it stands: Spurs 9th ▲2"). "Up to / down to / stay" appear only in TableImpact copy (S7 and S8 cards, the Club result card, What it means, FT alert).
- Minutes "67'", "90+4'", per §2.3. Scores with an en dash. No exclamation marks, no emoji.
- Large icon: the scorer's or carded player's cut-out, else the acting club's crest (`design.md` §5.1).
- `setOnlyAlertOnce` for every silent correction.

### 6.3 Catalogue

| Event | Fires when | Title | Text (collapsed) | Expanded / extras | Tag, tap |
|---|---|---|---|---|---|
| **Line-ups** | The followed club's LINEUPS first has ≥ 11 players while `period = PreMatch`. Line-ups first seen after kick-off: no alert (the XI goes to the Line-ups tab and the Live Update) | "Spurs XI · 2 changes" / "Spurs XI · unchanged" / "Spurs XI" (no LastXI, A.2) | "In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)" | BigText: "4-3-1-2: Kinsky; Porro, van Hecke, van de Ven (c), Udogie; Gray, Tonali, Espanha Fernandes; Gallagher; Marmoush, Williams-Barnett" / "Not in squad: Richarlison" / "Fulham 4-2-3-1 · 1 change: Iwobi in" (appended silently when their XI lands). Action "See line-ups" | `lineups:{match}` → Line-ups |
| **Kick-off** | `period` → `FirstHalf`, whether or not the Live Update is shown: the pin appears at kick-off − 15 min, so at 15:00 nothing new would otherwise appear (its chip silently turns from countdown to "0–0") | "Kick-off · Spurs v Fulham" | "Tottenham Hotspur Stadium · Ref Paul Tierney" | Posted into the match group; cancelled silently at the first goal alert of the match or at HT, whichever comes first | `ko:{match}` → Live |
| **Goal** | MATCH score rises (fast path), enriched from EVENTS | "Spurs 1–0 Fulham" | Phrase (table below) + "· Marmoush 23' · assist Gallagher". Variants: "· Marmoush 23' (pen)"; "· own goal, Bassey 34'"; scorer unknown after the poll: "· 23' · scorer to follow", filled in silently later | Line 2, followed, only when the position differs from Baseline (§6.2): "As it stands: Spurs 9th ▲2". Action "Mute until full time" | `goal:{match}:{n}`, n = the match's goal-alert counter: +1 for each goal alerted, persisted, never derived from the score. EVENTS goals map to their n by (team, player, period, time) → Live at the event |
| **Several goals in one poll** | ≥ 2 new goals in one poll | Each goal: its own notification and tag, score line as at that goal | Each goal's own text | Only the last posts with sound; the others post silently. The group summary carries the combined line "Spurs 2–1 Fulham · 2 goals" | one `goal:` tag per goal |
| **Goal ruled out** | MATCH score drops (the cancelled goal is the side's latest alerted goal), or an alerted goal is missing from EVENTS for 2 polls | New score: "Spurs 0–0 Fulham" | "Goal ruled out · Marmoush 23'" + " · VAR" when commentary mentions VAR | **Replaces** the notification of the goal it cancels (that goal's tag) and alerts. The counter is not decreased: the next real goal gets a new n. The app and the Live Update undo the goal at the same moment (§2.3) | same tag → Live |
| **Penalty** | COMMENTARY entry of type `penalty won` (the other side's entry is `penalty lost`; verified). Held one commentary poll (about 30 s) before posting; if a `contentious referee decisions` entry matching /No Penalty/ arrives in that time, nothing posts | Score line | "Penalty to Spurs · won by Gallagher · 67'" | Scored (`penalty goal`) → this notification is cancelled and the goal alert posts. Saved (`penalty saved`) / missed (/^penalty miss/) → same tag, alerts: "Penalty saved · Kinsky denies Iwobi · 68'" / "Penalty missed · Marmoush · 68'". **Overturned**: a `contentious referee decisions` entry matching /No Penalty/ within 3 min of the `penalty won` → same tag, alerts (the earlier alert was wrong): "Penalty overturned · VAR · 67'" | `pen:{match}:{n}` → Live |
| **Red card** | MATCH `redCards` for a side rises (fast path, the same poll that gives the card its "Fulham down to 10" Now line). EVENTS then fills in the name and "second yellow" silently under the same tag (`StraightRed`, or `SecondYellow`, which comes as Yellow + SecondYellow for the same playerId and counts once). In all 129 finished matches of 2026/27, MATCH `redCards` equalled the player reds in EVENTS; no staff red has been seen yet (Appendix C #14). If EVENTS shows the rise was a staff card (`playerId` null), the notification is cancelled silently. Staff cards never alert | Score line | "Red card · Fulham down to 10 · 58'", then "Red card · Fulham down to 10 · Bassey 58' (second yellow)"; "down to 9" for a second red on one side | Large icon: the club crest, then the player | `red:{match}:{side}:{count}` (count = the side's new `redCards`) → Live |
| **Ban triggered** (followed club's player) | His live PL yellow count (BanWatch) crosses a threshold | "van de Ven will miss Arsenal" (the club's next PL match, where the ban is served; "the next two PL matches" at 10, "three" at 15) | "5th Premier League booking · one-match ban · 71'" | Silent. Cancelled at FT; its line moves into the FT BigText | `ban:{player}` → Player |
| **Half-time** | `period` → `HalfTime`. In the background, MSTATS and the current round's MATCHES are fetched first (wait at most 20 s) | "Half-time · Spurs 1–0 Fulham" | Each club named, home first, then stats: "Spurs: Gallagher 38' · Fulham: Iwobi 5' · xG 0.81–0.64 · on target 3–2" (+ " · Fulham down to 10"). Without MSTATS in time: scorers only ("Spurs: Gallagher 38' · Fulham: Iwobi 5'"); no goals: "No goals", followed by the stats when they arrived in time | Line 2, followed, only when it differs from Baseline: "As it stands: Spurs 9th ▲2". BigText adds, only when true, "Off injured: Odobert 34'" (followed side) | `ht:{match}` → Live (HT layout) |
| **Full time** | `period` → `FullTime` | "Full time · Spurs 2–1 Fulham" | Followed: "Win · up to 7th ▲4" (+ " · as it stands"), "Draw · stay 11th", "Defeat · down to 12th ▼1". Belled: scorers "Saka 23', Havertz 70' · Palmer 51' (pen)" | BigText, one line per fact in the card's order and the card's words (A.6): result line + "· 21 pts" / "Spurs: Marmoush 23', 67'" / "Fulham: Iwobi 61'" / "Red: Bassey 58'" / "Ban: van de Ven misses Arsenal · 5th booking" (red cards: "Ban: Bassey misses the next match · second yellow", "Ban: Disasi · straight red (serious foul play) · usually 3 matches") / "Off injured: Odobert 34'" / "Next · Sun 6 Dec · 16:30 · Arsenal (H)". **Silent updates** (`setOnlyAlertOnce`): while other matches of the London day are live or to play, TableImpact is recomputed on every current-round poll (background every 5 min, §7.2) and the text rewritten whenever it changes ("Win · up to 8th ▲3 · as it stands"), so the shade agrees with the app; the rewrite at the day's last FT is final and drops "as it stands". Scorer fixes at FT + 15 min (EVENTS and MATCH refetched). Large icon: winner's crest (followed club's on a draw) | `ft:{match}` → Summary |
| **Highlights** | A highlights item references a followed club's match | If the FT notification is still showing: it gains the action "Watch highlights" and the text suffix " · Highlights ready", silently. Otherwise post: "Highlights · Spurs 2–1 Fulham" | "Tap to watch" | Tap opens `hotlinkUrl` | `ft:{match}` or `hl:{match}` |
| **Kick-off moved** | SeasonIndex diff keyed by matchId across all 38 matchweeks: a followed or belled match's kick-off **instant** changes, neither value is a placeholder, and the move isn't a postponement (below). A new matchweek alone (the API re-filing a match on the same date and time) is silent | "Kick-off moved · Hull City v Spurs" | "Now Mon 14 Dec · 20:00 (was Sat 12 Dec · 15:00)" | — | `fx:{match}` → Preview |
| **Time confirmed** | A match leaves its placeholder instant, or stays on it when the instant drops below 6 matches (§2.2 Time TBC). Several in one diff → one notification | "Time confirmed · Spurs v Forest" / "3 Spurs fixtures confirmed" | "Sun 14 Mar · 16:30" / one line per match in BigText | — | `fx:{match}` / `fx:batch` → Club, Matches section |
| **Postponed** | State → S9 Postponed (MATCH or SeasonIndex; a news item alone never fires it). Also a move, within 7 days before the stored kick-off, to a real instant more than 7 days later (§2.1 notes). Cancels every other notification and scheduled job for the original date: line-ups alert, Live Update (Pre phase included), kick-off alarm, the team-news digest timed for that date | "Postponed · Spurs v Fulham" | "Was Thu 3 Dec · 20:00 · new date to be confirmed"; for a move: "Was Thu 3 Dec · 20:00 · now listed for Wed 13 Jan · 19:30" | BigText adds the Postponement item's title when one is known ("Why: Waterlogged pitch at Tottenham Hotspur Stadium"), appended silently if it arrives later. Later, same tag, when a new kick-off appears: "Rearranged · Spurs v Fulham" / "Wed 13 Jan · 19:30" | `off:{match}` → Info (Preview once rearranged) |
| **Abandoned** | State → S9 Abandoned | "Abandoned · Spurs 1–0 Fulham" | "Abandoned after 67' · awaiting a decision" | Cancels the Live Update and the match's other notifications. **Result stands** (§4.10): replaced silently, same tag, "Result stands · Spurs 1–0 Fulham"; no FT alert. **Replay**: when a new kick-off appears, same tag, alerting: "Replay · Spurs v Fulham" / "Wed 13 Jan · 19:30" | `off:{match}` → Summary (Preview once a replay is set) |
| **Team-news digest** | The main club's FPL statuses or news changed since the last digest. At most one a day: at 18:00 local on any day without a match for the club (the day before a match included), and on match day only at kick-off − 3 h, which replaces the 18:00 one. Suppressed from kick-off − 75 min until FT, and dropped for a postponed date. S9 Not played and Reported postponed change nothing here | "Spurs team news" | "Tel back in contention · Mudryk out (ankle, return unknown)" | — | `tn:{club}` → Preview team news if the next match is within 7 days, else Club |
| **Player/Manager of the Month** | A new AWARDS entry for a followed club's player or manager | "Player of the Month · Marmoush" | "Spurs · November" | — | `award:{date}` → Player |

**Goal phrase** (S = scoring club; own goals count for the benefiting club; "late" = `SecondHalf`, minute ≥ 85, stoppage included):

| Before → after, from S's side | Phrase | Late |
|---|---|---|
| Level → ahead | "Spurs lead" | "Spurs go ahead late" |
| Behind by 1 → level | "Fulham equalise" | "Fulham equalise late" |
| Ahead → further ahead | "Spurs extend the lead" | same |
| Behind by 2+ → still behind | "Fulham pull one back" | same |

### 6.4 The Live Update (pinned live notification)

Rules: promoted ongoing, ProgressStyle (MetricStyle can't place goals), not colorized, no custom views, never part of a group. **At most 2 at once**: main club's match first, then another followed club's, then belled (earliest kick-off). Any further watched live match goes into a subText; a match that has its own Live Update is never listed in another's subText. Two status chips both read bare scores and can't be told apart at a glance; accepted, because two followed clubs live at once is rare and the shade shows the names. If the user dismisses one, it is not reposted for that match (`setDeleteIntent`). **Actions:** "Mute until full time" (alerts muted; the pin stays), "Unpin" (required by Android for sports). Tap → Live.

**Android 12–15 (API 31–35, minSdk 31):** no promoted Live Updates. The same content posts as a standard ongoing, silent, low-importance notification on `live`, with the same phases and lifecycle.

| Phase | Title | Text | Status chip (≤ 6 characters: Android shows the whole text only under 7) | Progress | subText |
|---|---|---|---|---|---|
| **Pre** (kick-off − 15 min → `FirstHalf`, S9, or kick-off + 2 h) | "Spurs v Fulham" | Followed: "Kick-off 20:00 · 4-3-1-2, 2 changes" once the followed side's XI is out (S3); before that, the S2 form "Kick-off 20:00 · Tottenham Hotspur Stadium", even when only the opponent's XI is out (S3 Partial). Belled: "Kick-off 20:00 · 4-3-3 v 4-2-3-1" (home formation v away formation, once both are out; no change count), else the S2 form | `setWhen(kick-off)` countdown ("12min"); no short text | Empty, two 45-minute segments; start/end icons = home/away crests | "Matchweek 13" |
| **Kick-off due** (kick-off → + 5 min) | same | "Kick-off due" | None; no chronometer | as Pre | same |
| **Delayed** | same | "Kick-off delayed"; from kick-off + 45 min "Delayed · awaiting update" | "Delay"; no chronometer | as Pre | same. Cancelled at kick-off + 2 h (Android: no Live Update for a past event); nothing replaces it until the match starts or MATCH or SeasonIndex says what happened |
| **S4 Early** | "Spurs 0–0 Fulham" | "4' · kicked off 20:01" | "0–0" | Minute; tracker = ball | as below |
| **S4, S6** | "Spurs 1–0 Fulham" | "67' · Marmoush 23'" (the latest goal or red: "67' · Bassey sent off 58'"); "67' · Spurs goal 23'" until EVENTS names the scorer, filled in silently; "· Fulham 10 men" appended when a red isn't the latest. A ruled-out goal leaves the text at once (§2.3) | "1–0" | Two segments. The first is 45 long, grows to 45 + the announced added time once announced, and further if the clock runs past that (2645256: 6 min announced, first half 55 min); at HT it is fixed at the first half's real length (MOMENTUM `period[0].lengthMin`, else `FIRST_HALF_END`, else the last first-half clock). Position: first half = `MATCH.clock` (45+3' maps to 48); second half = clock + (first-half length − 45) (2645324: 47 min, so 46' sits at 48); the second segment grows the same way. The tracker never moves backwards. Points at goals in the scorer's colour and at reds, newest 4 kept; a ruled-out goal's point is removed | Other watched live matches without their own Live Update, max 2: "ARS 1–0 CHE 64' · LIV 0–0 MCI HT"; if none, followed: "As it stands: Spurs 9th ▲2" when it differs from Baseline; else "Matchweek 13" |
| **Suspended** | same | "Play stopped 67' · Marmoush 23'" | "1–0" | Held | same |
| **Stoppage** | same | "90+3' (+5) · Marmoush 23'" | "1–0" | The current segment grows with the announced time and the clock (above) | same |
| **S5** | "Spurs 1–0 Fulham" | "Half-time · back about 21:02" | "HT 1–0" | Frozen at the end of the first segment, i.e. the first half's real length (47 for 2645324), never back at 45 | same |
| **S7** | — | Cancelled the moment `FullTime` is seen; the FT alert posts at once. If another watched match is live, its Live Update carries on | — | — | — |
| **S9** | — | Cancelled; the status alert posts (S9 Not played: already cancelled at kick-off + 2 h; no alert) | — | — | — |

S6 Late and close changes nothing here: the subText already carries "As it stands" when it differs.

### 6.5 Grouping, lifecycle and corrections

- **Group** per match `match:{id}`; summary "Spurs 2–1 Fulham · 78'". Newest first.
- **At FT:** cancel the match's line-ups, kick-off, goal, penalty, red, HT and ban notifications. The FT notification is the only one left and its BigText holds every goal, red card and triggered ban. Two followed matches → two groups, one FT card each.
- **At S9 Postponed or Abandoned:** cancel every notification and scheduled job for the match except the Postponed (or Abandoned) notification. S9 Not played cancels nothing beyond the Live Update and posts nothing.
- **Corrections** reuse the tag: a corrected scorer, assist or minute updates silently; a ruled-out goal and an overturned penalty alert.
- **Same poll:** events seen in the same poll each keep their own notification and tag; only the last one alerts.
- **Catch-up** after Doze or offline: events more than 10 min old are not alerted one by one; they are folded silently into the group and the Live Update. If the match finished while offline, only the FT notification posts: with sound when FT is under 10 min old, silently when older, and not at all from FT + 3 h (S8: the card and Summary carry the result).
- **Keys:** every posted tag and the goal counter are stored per match, so a restart never re-alerts and never reuses a goal number.

---

## 7. Transitions and freshness

### 7.1 What changes at each transition (the recorded match)

| Time (Thu 3 Dec) | Transition | Today | Match centre | Notifications |
|---|---|---|---|---|
| 00:00 | S1 → S2 | Card becomes the match-day card: countdown, team news both sides, stakes, line-ups ETA. N, P, G leave; M may appear. Clock-driven: applied when Today is next opened, or on pull-to-refresh (Principle 8) | Preview gains the "Line-ups due" row and stakes; header switches to time large (next open) | Team-news digest was due 18:00 the day before |
| 17:00 | — | — | — | Team-news digest if anything changed since |
| 18:55 | S2 → S3 | Both XIs land together here. Card shows "Spurs XI · 2 changes" and the XI; team-news lines and the line-ups ETA leave; M leaves. (Had Fulham's come first, the card would have kept its S2 layout plus "Fulham XI out · 1 change: Iwobi in" until ours, §2.2 S3 Partial) | Default becomes **Line-ups** for new opens. On an open screen the selected tab stays, Line-ups keeps its place in the row and gets a "new" dot. Preview drops team news | Line-ups alert; pre-match yellow counts frozen (BanWatch); the team-news digest is suppressed from 18:45 |
| 19:45 | — | — | — | Live Update appears (Pre); MATCH every 60 s, foreground and background, until `FirstHalf` |
| 20:00 | Kick-off due | "Kick-off due" replaces the countdown | same in the header | Live Update text "Kick-off due" |
| 20:01 | S3 → S4 Early | Card shows "0–0 · 1'". Countdown, stakes, XI leave | On an open screen: Live is inserted first in the tab row with a "new" dot, Commentary appended at the end; the selected tab (Line-ups) stays selected and its content doesn't move; Preview stays in the row until the screen is left. From the next open: Live first, then Line-ups, Commentary, Table. Stats, when its trigger fires with the screen open, is appended at the end (2nd from the next open) | Kick-off alert (cancelled at the first goal or at HT); Live Update "0–0" |
| 20:10 | S4 Early → S4 | Momentum caption possible once MOMENTUM has 10 entries | Momentum and Key stats appear in their slots | — |
| 20:15 | 15' | — | XI text block leaves | — |
| ~20:48 | S4 → S5 | HT digest and "back about 21:02" | HT card inserted at the top of Live; Now removed | HT alert (after MSTATS, ≤ 20 s); Live Update "HT 1–0", frozen |
| ~21:03 | S5 → S6 | Now line returns | HT card leaves; Now returns | Live Update resumes; no alert |
| 21:40 (85') | S6 → Late and close | Swing line | Now 5 lines, Pressure line, Swing | — |
| ~21:52 | S6 → S7 | The card becomes the result card in place; the S7 section order (T, M) applies from the next open. This is the round's last match, so TableImpact is final at once (no "as it stands") | On screen: tab renamed **Summary** in place, Now leaves, As it stands → What it means; newest-first order and scroll kept. On the next open: Summary order, oldest first | Live Update cancelled; FT alert; earlier alerts (ban included) cancelled |
| ~22:07 | FT + 15 min | Scorer fixes, in place | Final stats cached | FT alert rewritten silently if a scorer or minute changed |
| 21:52 + n | +H | Highlights tile becomes line 1 of the card | Highlights inserted as Summary block 1 | FT alert gains "Watch highlights" |
| ~00:52 | S7 → S8 | S8 default order (Friday has no PL match): D (Wednesday's and Thursday's other results) then N (report first); P, G return; card line 2 becomes "FT yesterday · Win · …". Clock-driven: applied when Today is next opened | Table tab opens on DayTable(Thu 3 Dec), headed "After Thu 3 Dec" (Thursday's last match has finished), from the next open | — |
| Fri 06:00 | Day window closes | The card still reads "After Thu 3 Dec: up to 7th ▲4 · 21 pts" (TableImpact, unchanged); T becomes the current table headed "Since Thu 3 Dec", Spurs "7th ▲4", the same arrow as the card (§5.2 club-centred tables); the Table screen switches to RoundStart arrows labelled "since Tue 1 Dec" | — | The FT notification, still saying "up to 7th ▲4", agrees with the card and T |
| Fri ~21:52 | Hold end (FT + 24 h, earlier than Arsenal KO − 24 h) | The Arsenal match leads, with "Last · W 2–1 v Fulham"; T and the Club page's Table ±2 switch to RoundStart arrows ("since Tue 1 Dec"); the S8 ban and Off injured lines leave with the result card (the S1 team-news line now lists "Suspended: van de Ven"). Applied when Today is next opened | — | — |

### 7.2 Polling per state

Background polling only for watched matches (followed clubs and belled). Foreground follows what is on screen. FPL and CONTENT failures never block anything. SeasonIndex diffs are keyed by matchId across all 38 matchweeks (Appendix A.2).

**Current-round poll** = MATCHES for every matchweek that has a match on the day window's date (§2.3; from SeasonIndex, so a rearranged matchweek-24 match played on a matchweek-13 date is included), merged by matchId; outside a day window, the matchweeks of the round containing today, else of the next round. Every "current round" below means this.

**Rules that don't depend on any club's state** (they apply in S0, S1 and S8 as much as on our match day):
- **Live round.** Whenever any match of the current round is live and a surface listing it is on screen (Today's L or A, the compact F strip, Matches, the Live tab's Elsewhere, any table), the current-round poll runs every 30 s. In the background it runs only while a watched match is live (60 s). The round list carries score, clock and `redCards` only, no scorers (verified, matchweek 13).
- **Events on change.** A match's EVENTS is fetched once each time its score or `redCards` changes in a poll (for the "Goal · Saka 71'" sub-lines of L, Matches and Elsewhere), and once more at its FT, then cached forever (D's scorer lines).
- **XI tag.** While Today or Matches is on screen, LINEUPS is polled for each match of the day without an XI every 10 min from kick-off − 70 min until found (one fetch on opening the screen, then every 10 min), for the S3 "XI" tag on every row.
- **Highlights, league-wide.** In the foreground, every 30 min, `content/premierleague/text/EN/?tagNames=Highlights&pageSize=30`, matched to matches by `SDP_FOOTBALL_MATCH` reference, while any match that finished less than 14 h ago has no highlights item yet, whatever the day: it feeds the play glyph on Results and Matches rows for every match (verified 3 Dec: it returns the matchweek 13 highlights with their match references; the API caps a page at 30). Matched items are cached forever.
- **Highlights, one match.** Opening the Match centre on an S8 or Other-season match with no cached highlights fetches that match's feed once (§4.6).

| State | Foreground | Background |
|---|---|---|
| **S0** | Current round 10 min (30 s under the live-round rule); CONTENT on open (10 min TTL); FPL_BOOT 6 h | SeasonIndex all future matchweeks daily (Kick-off moved / Time confirmed / Rearranged); FPL_BOOT 6 h (digest). Close season: from 1 June, a daily check for season+1 (TEAMS, MATCHES(1)) |
| **S1** | As S0; OFFICIALS 6 h until filled; PREVIEW 24 h; FPL_BOOT 3 h | As S0; FPL_BOOT 3 h from kick-off − 2 days; **from the day before kick-off, that match's MATCH hourly** (period, resultType, `kickoff`) and its CONTENT hourly (Reported postponed, §2.2); MATCH every 5 min once a Postponement item is seen |
| **S2** | FPL_BOOT 1 h; CONTENT (match) 30 min; MATCH hourly, every 5 min after a Postponement item, every 60 s from kick-off − 15 min until `FirstHalf` | MATCH hourly (every 5 min after a Postponement item) until kick-off − 15 min, then every 60 s until `FirstHalf` (the Live Update Pre phase is running; without it the Kick-off alert and first goals would wait for the hourly poll); CONTENT (match) hourly; alarm at kick-off − 80 min starts the service: LINEUPS every 2 min until both sides are found |
| **S3** | LINEUPS 2 min until both sides (Partial); MATCH as S2 | LINEUPS every 2 min until both sides are found; MATCH and CONTENT exactly as S2 background. On entry: freeze each followed player's PL yellow count (BanWatch) |
| **S4, S6** | MATCH and EVENTS 20 s; COMMENTARY 30 s; MSTATS and MOMENTUM 60 s; current round 30 s (other live scores, As it stands) | MATCH and EVENTS 30 s; COMMENTARY 30 s (penalties, VAR, added time, stoppages); current round 60 s (subText, As it stands) |
| **S5** | MATCH 30 s; MSTATS once at HT | MATCH 60 s; on entering `HalfTime`, MSTATS and the current round once, before the HT alert |
| **S7** | At FT: final EVENTS, MSTATS, MOMENTUM, TIMELINE; again at FT + 15 min, then cached forever. STANDINGS every 2 min until `played` rises (cap 60 min). Current round 60 s while other matches of the London day are live (TableImpact, A; 30 s under the live-round rule), else 10 min until the day's last FT. FPL_FIX and FPL_STATUS every 15 min (cap 3 h). CONTENT highlights every 10 min | Current-round MATCHES every 5 min until the London day's last FT: TableImpact is recomputed and the FT alert rewritten when it changes, finally without "as it stands". EVENTS and MATCH once at FT + 15 min (scorer fixes). CONTENT highlights every 30 min until found or FT + 14 h (highlights land 2–7 h after FT, sometimes the next morning) |
| **S8** | Current round as S0; on resume (10 min TTL) the club feed `references=SDP_FOOTBALL_TEAM:{club}` (N) and, until the hold end, the match feed `references=SDP_FOOTBALL_MATCH:{id}` (report, reaction, highlights); FPL_STATUS on resume (TTL 1 h) until bonus is final, then FPL_FIX once | Highlights poll continues as above; FPL_BOOT 3 h until the hold end (FPL status `s` replaces our ban lines) |
| **S9** | MATCH and SeasonIndex (all matchweeks) on open | SeasonIndex daily, until a new kick-off appears. S9 Not played: MATCH and its matchweek every 30 min for 24 h, then daily |

### 7.3 Staleness and failure

- Live surfaces show "Updated 2 min ago" when the last good MATCH poll is over 90 s old; offline shows the `design.md` StaleBanner.
- The clock extrapolates at most 2 min past the last poll, then holds.
- FPL down: team news (Out, Doubtful), top performers and availability banners are absent; red-card ban lines still show (MOMENTUM), and a yellow-card ban already derived while FPL was up stays; nothing else moves.
- Highlights never get a "coming soon" placeholder.

---

## Appendix A. Data this spec adds

### A.1 FPL aliases (optional source; add to `docs/sources.md`)

Base `https://fantasy.premierleague.com/api/`. Verified on 3 Dec 2026.

| Alias | Path | Fields used | Cache |
|---|---|---|---|
| FPL_BOOT | `bootstrap-static/` | `teams[].code` (= PL team id); `elements[]`: `code` (= PL player id; also `opta_code` "p223340"), `team_code`, `status` (a, d, i, s, u, n), `chance_of_playing_next_round`, `news`, `news_added`, `goals_scored`, `assists`, `yellow_cards`, `red_cards`, `starts`, `minutes`, `penalties_order`, `corners_and_indirect_freekicks_order`, `direct_freekicks_order`; `events[]` (`id`, `is_current`, `finished`) | 1–6 h by state |
| FPL_FIX | `fixtures/?event={gw}`; `fixtures/` for every gameweek (the fixture `id` → `code` map) | `id`, `code` (= PL matchId), `event`, `finished`, `stats[]` by `identifier`: `goals_scored`, `assists`, `own_goals`, `penalties_saved`, `penalties_missed`, `yellow_cards`, `red_cards`, `saves`, `bonus`, `bps`, `defensive_contribution` (each with `h` and `a` lists of {element, value}; checked on 2645324, FPL fixture 130) | 15 min after FT until bonus is final |
| FPL_PLAYER | `element-summary/{fplId}/` (fplId = FPL_BOOT `elements[].id` of the player whose `code` is the PL id) | `history[]`: `fixture`, `round`, `kickoff_time`, `was_home`, `team_h_score`, `team_a_score`, `minutes`, `starts`, `goals_scored`, `assists`, `yellow_cards`, `red_cards`, `saves`, `bonus`, `bps` (checked: Muniz, 13 rows, round 13 included while live) | 6 h; on opening the Player page |
| FPL_STATUS | `event-status/` | `status[].bonus_added` per date | 15 min after FT; 1 h TTL on resume in S8 |

**Status filter.** Show `i`, `d`, `s`, `n`. Show `u` only when `news` is not a transfer or loan (drop news matching "has joined", "loan", "permanently", "left the club"). Verified: Vicario, Romero, Sarr are `u` because they left; Richarlison is `u` with "not included in squad." and **must** show.

**Bonus is final** when FPL_FIX shows the fixture `finished` (or the FPL event `data_checked`); `bonus_added` was never seen to flip (1–3 Dec all false), so it is not relied on. Also final when the fixture's gameweek is before the current FPL event (`event-status` covers only the current gameweek), or FPL_FIX shows the fixture `finished` with bonus filled. `bonus_added` takes days, not hours (3 Dec: still false for the 1 and 2 Dec dates).

**FPL updates during play.** Bonus and BPS are provisional and swing until FT (3 Dec, 69': Muniz already showed 67 min, 1 goal, bonus 3). History rows for a match in progress are excluded from Recent matches (§5.4).

**Yellow cards update live.** FPL `yellow_cards` already includes a booking from the match in progress (3 Dec, 20:45: van Hecke, booked at 10', shows 3, and his element-summary history already has round 13 with 1 yellow). BanWatch handles this.

### A.2 Derived values

All "today" values use the London date, and inside a day window the window's date (§2.3).

| Value | Computation |
|---|---|
| **TableAt(t)** | STANDINGS with the counted result of every match that kicked off at or after t removed (a club's result is counted when `played` includes it: compare `played` with the club's FullTime count in SeasonIndex), re-ranked by points, GD, goals for. The one primitive behind every arrow; no snapshots are kept |
| **Baseline** | TableAt(first kick-off of the day window's date): today's London date, or until 06:00 the previous date whose window is still open (§2.3) |
| **RoundStart** | TableAt(first kick-off of the latest round that has started). Cross-check: STANDINGS `overall.startingPosition` matched MW_STANDINGS(N−1) on 3 Dec (TOT 8 in both) |
| **DayTable(d)** | TableAt(00:00 London on the day after d), with any of d's finished results that STANDINGS doesn't count yet added as in AsItStands: the table at the end of London date d. Used by S8 Summary and the S8 Table tab once d's last match has finished, and by S8 Archived; before that they use AsItStands (§4.6) |
| **Arrows** | One rule per moment, the same on every surface. Arrows appear only on tables and table rows, and in the As it stands, Swing and TableImpact lines; a bare position elsewhere (card lines, headers, the Club header) carries none. Tables: inside the day window (§5.2) they compare with Baseline; outside it with RoundStart, labelled "since Tue 1 Dec". Exception: the club-centred tables (Today's T, the Club page's Table ±2) compare with the match day's Baseline, headed "Since Thu 3 Dec", while that club's focus is a result outside the day window (until the hold end, §5.2), so a club's row and its card never show two different movements. As it stands, Swing and TableImpact always compare with their match day's Baseline, so a result's arrow never changes overnight. DayTable views compare with TableAt(first kick-off of that day) |
| **AsItStands** | STANDINGS; for each match live or finished today whose result `played` doesn't yet count, add the current score (3/1/0 points, GD, GF). Abandoned matches are excluded; Suspended ones count at their score. Rank by points, GD, goals for (STANDINGS is `live:false` and doesn't move during play, verified) |
| **Stakes** | AsItStands with the focus match set to 1–0, 0–0, 0–1 from the club's side → three positions. Qualifier, first that applies: "before today's other games" while any other match of the round kicks off today at or after our kick-off (AsItStands counts them as unplayed, which is not a forecast; this holds even while an earlier match is live); "if other results stand" while another match of the round is live and none is left to start at or after ours; none when this is the round's last match; "on today's table" otherwise. Hidden when all three are equal |
| **Swing** | AsItStands with one more goal for each side, written as one string used on the card and in the Live tab alike: "As it stands: {pos}{arrow vs Baseline, when it differs} · Spurs goal → {pos} · Fulham goal → {pos}". Level: both goal clauses. Ahead: only the opponent's clause. Behind: only ours. A clause whose position equals the current one is dropped; with no clause left, the plain As it stands rule applies. The goal clauses carry no arrows (→ already marks the move). Example, Baseline 11th: "As it stands: 9th ▲2 · Spurs goal → 7th · Fulham goal → 12th" |
| **TableImpact** | Position under AsItStands vs Baseline, after FT: "Up to 7th ▲4", "Down to 12th ▼1", "Stay 11th". While any other match that London day is live or still to play it carries "as it stands" and is recomputed on every current-round poll, so the S7 card, What it means, the Club result card, A and the Table always agree. The value at the day's last FT is final: S8, the Club result card and the FT notification keep it, dated ("After Thu 3 Dec: …") once that day has ended |
| **ResultWord / headline** | "Win" / "Draw" / "Defeat"; "Spurs beat Fulham 2–1" / "Spurs draw 1–1 with Fulham" / "Spurs lose 2–1 to Fulham" (winner's score first, prose only) |
| **Round** | For each matchweek, its *core days* are the London dates of its matches after setting aside displaced ones (kick-off more than 3 days from the matchweek's median kick-off). Round N covers the dates from the day after round N−1's last core day up to round N's last core day. A match belongs to the round whose dates contain its kick-off. "The round's last match", round totals, "This matchweek", "No Premier League match this round", the subtitle's matchweek, the next round and Matches pages all use rounds. Polls of "the current round" fetch every matchweek with a match on the date concerned (§7.2), since the MATCHES API is per matchweek |
| **Placeholder** | §2.2 Time TBC |
| **LastXI** | LINEUPS of CLUB_FORM `form[0].matchId`: starting XI, `formation.lineup`, date, result. None for a club's first PL match of the season (CLUB_FORM is per season): then no XIChanges, no change count ("Spurs XI"), no "new" marks, and no pre-match Line-ups tab when neither side has one (§4.2) |
| **XIChanges** | In = this XI − LastXI; Out = LastXI − this XI, each with a reason: on the bench (in `subs`), injured / suspended / doubtful (FPL), else "not in squad" |
| **BanWatch** | `PreCount` = each followed player's FPL `yellow_cards`, frozen when his match enters S3. Live count = PreCount + his `Yellow` cards in this match's EVENTS (a player with a `SecondYellow` was sent off; that pair is a red, not a caution towards a ban). Thresholds per `LeagueRules`: 5 by the club's 19th PL match → 1 match; 10 by the 32nd → 2; 15 → 3 (PL cautions only; served in the club's next PL matches). "One booking from a ban" = 4 with the next match ≤ 19th, 9 with the next ≤ 32nd, or 14. The ban alert fires only when the live count crosses a threshold, and never without a frozen PreCount (app started mid-match). After FT, once FPL_FIX shows the fixture finished, plain FPL `yellow_cards` is used again. Staff cards (`playerId` null) are excluded. **Derived suspension** (feeds the S7/S8 ban line, the S1 team-news "Suspended" group, the Player banner and Squad watch before FPL updates): a threshold reached in a finished match suspends the player for the club's next 1, 2 or 3 PL matches; a **red card** (MOMENTUM `card[].type` "Y2C" for a second yellow, "RC" with `cardReason`, verified on 2645256: "Violent Conduct" and "Y2C"; "Serious Foul" reported by the third review's checks of 5 red-card matches) suspends him from the next domestic match: second yellow → "misses the next match · second yellow"; "Violent Conduct" → "straight red (violent conduct) · usually 3 matches"; "Serious Foul" → "straight red (serious foul play) · usually 3 matches"; any other reason → "sent off · ban to be confirmed" (the denial-of-a-goal-chance string is unverified, Appendix C #14). Red-card bans never name the PL opponent: they can be served in a domestic cup. One entry per player, merged with FPL status `s`; once FPL shows `s`, its `news` text replaces ours |
| **AffectsYou** | A match involving a club within ±3 places of the main club at Baseline, or the main club's next opponent. Empty when there is no followed club |
| **Momentum rule** | Caption "{Club} on top · last 10 min" when the sign of MOMENTUM `Combined` favoured that club in at least 7 of the last 10 entries. Never before there are 10 entries, so "last 10 min" is always true |
| **Threat share** | Σ Home ÷ Σ (Home + Away) over the half's MOMENTUM entries: "Spurs 62% of the threat" |
| **Pressure** | Over the last 10 match minutes, per team: attempts (COMMENTARY types attempt saved, miss, attempt blocked, post, goal, penalty goal) credited to `team1`; own goal credited to the benefiting side; corners credited to `team2`, which is the side awarded the corner (`team1` is the side that conceded it, A.4), or, when `team2` is missing, to the club named in the text "Corner, {club}." |
| **TopPerformers** | FPL_FIX `bps` for the fixture, top 3 across both teams, mapped to PL ids through FPL_BOOT `code`. Reason from his FPL_FIX stats, in this order: goals ("2 goals"), assists, penalties saved, saves with a clean sheet for keepers ("6 saves, clean sheet", the sheet from the score), defensive contribution; else his BPS. "provisional" until bonus is final (A.1). Shown only after FT |
| **ClubLeaders** | A club's top scorer and top assister, count and rank from one source: PLAYER_LB (`goals`, `goal_assists`) paged with `_next` (100 rows a page) until the club has a row (it has no team filter: `team`, `teamId`, `team_id`, `teams`, `clubId` are all ignored). Only when PLAYER_LB is unreachable: FPL_BOOT `goals_scored` / `assists` by `team_code`, rank computed across FPL. Never mixed in one render: FPL updates live and PLAYER_LB lags after FT, so mixing gives "Marmoush · 11 · 6th" under a top 3 on 10, 10 and 9. A leader on 0 is no leader: every surface hides him (§3.4, §4.3) |
| **KickoffMoved / TimeConfirmed / Rearranged / Replay** | Daily diff of SeasonIndex keyed by matchId across all 38 matchweeks, the newest fetch winning. Same matchId with a new kick-off instant → KickoffMoved (a new matchweek alone only re-files it, silently); from a placeholder, or the placeholder instant dropping below 6 matches → TimeConfirmed; from S9 Postponed → Rearranged; from S9 Abandoned → Replay; within 7 days before the stored kick-off, onto a placeholder or out of the index → S9 Postponed, onto a real instant more than 7 days later → a Postponed alert with the new date (§2.1 notes), never KickoffMoved. A matchId that leaves a matchweek is removed there |
| **LineupsEta** | Kick-off − 65 min |
| **RestartTime** | §2.3 |

### A.3 CONTENT classes

`references=SDP_FOOTBALL_MATCH:{id}` also returns roundups, votes and the league injury roundup (verified). Classify every item: drop it, or mark it Live blog, or give it the first of Highlights, Team news, Line-up article, Postponement, Preview, Report, Reaction whose rule fits. Match-specific is the test those classes build on (roundups fail it), not a class shown on its own:

| Class | Rule |
|---|---|
| Always drop | Promotions: items with no tags whose `hotlinkUrl` carries `utm_campaign=app` or points to an app store (`play.google.com`, `apps.apple.com`), and titles starting "Download" (checked: "Download the Official Fulham FC app", no tags, a `SDP_FOOTBALL_TEAM:54` reference, a utm app link). `content-type:game`, `label:Gaming`, `series:gaming`, `label:Giveaways`, titles starting "Win " (giveaways tagged `label:Club News`, e.g. "Win a Fulham shirt signed by Rodrigo Muniz"), `series:fantasy`, `label:Fantasy Premier League`, tag "SubtitleTheme - FPL", award votes (an `*-award` tag and a title starting "Vote", "Pick", "Choose" or "Select"), blank titles. **Shells**: items with no `summary`, no `description`, no `hotlinkUrl`, no `leadMedia` **and no `body`** (a filled match report has only a `body`: 4771167 for 2645324, filled 11 min after FT; keep it). Every match has one: type `text`, tag "Match Report", title "Report", dated about 4 days **before** kick-off and still empty after the match (2645314: 25 Nov for 29 Nov; 2645320: 25 Nov for 2 Dec) |
| **Live blog** | Title starting "LIVE" or `hotlinkUrl` ending in `/blog` (2645324: "LIVE: Bergvall levels for Spurs against Fulham", 1 match reference, dated 2 Dec 17:30 for a 3 Dec match, title rewritten during play, `hotlinkUrl` …/matchweek/2026_13/blog). Offered only in S4–S6, as one link with our own label (§4.8); dropped in every other state, never shown with its own title |
| Match-specific | References this match, has at most 2 `SDP_FOOTBALL_MATCH` references, and was published between 7 days before and 2 days after kick-off ("Rueda joins Fulham as assistant manager" fails the window) |
| **Highlights** | Type `text`, tag `Highlights` or `label:Match highlights`, references the match; `hotlinkUrl` is a YouTube or club URL (verified: the `video` feed doesn't carry them). Display our own title "Highlights · Spurs 2–1 Fulham", never the item title (verified: emoji and all-caps clickbait) |
| Team news | Tag `ClubTeamNews` or `franchise:injury-news`, or a title containing "team news" ("Spurs team news: Latest on Maddison, Bergvall and Tosin" carries no team-news tag) |
| Line-up article | Match-specific, published within 10 min of the line-ups first appearing ("De Zerbi makes FIVE changes against Fulham - See Spurs' line-up", 18:54). Used by the Club page's S2/S3 News order; ranks as Team news |
| Postponement | Match-specific (so at most 2 match references), "postpon" in the title, published within 72 h before the stored kick-off and after the match's last kick-off change, and the title doesn't say the match is on or already has a date ("not be postponed", "new date", "rearranged", "return after"). It **never changes a state or alerts**: it adds the "Reports say postponed" line (§2.2) and is the "Why" link and line once MATCH or SeasonIndex confirms |
| Preview | Match-specific, published before kick-off, and none of the above |
| Report | Match-specific, published between FT and FT + 6 h, tagged "Match Report" or titled with "report", and not a shell. None was found in the feeds of five finished matches (2645305, 2645314, 2645315, 2645317, 2645320): their post-match items were highlights and club reaction. The class stays for when one appears |
| Reaction | Match-specific, published after FT, and none of the above. An item that also references a later match belongs to that match (2645317: "Arteta reveals his plan for Saliba's minutes", published the morning after, 2 references, tagged `matchweek:14`, is matchweek 14's Team news) |

**Ranking.** "Report and reaction first" = the Report, then Reaction items newest first. "Team-news and preview items" = Team news (line-up articles included), then Preview, newest first. Within N, the ranked match items come first, then the club's other items newest first.

### A.4 COMMENTARY

Entries carry `type`, `time` ("90'+7'"), `team1`, `team2`, `player1`, `player2`, `comment` (verified). `_sort=timestamp:desc` returns newest first, at most 100 per page.

**What `team1`, `team2` and `player1` mean depends on the type** (checked on the live 2645324 commentary, 3 Dec):

| Type | `team1` | `team2` | `player1` |
|---|---|---|---|
| goal, own goal, penalty goal, miss, attempt saved, attempt blocked, post | the attacking side | — | the shooter |
| corner | the side that **conceded** the corner | the side **awarded** it | the player who conceded it. "Corner, Tottenham Hotspur. Conceded by David Affengruber." has `team1` 54 (Fulham), `team2` 6, `player1` 442299 (Affengruber); the 42' "Corner, Fulham" has `team1` 6. All seven corners up to 68' follow this |
| free kick won / free kick lost | the named player's side | — | the named player |
| start delay, end delay | the side the delay concerns (the treated player's) | — | — |

A unit test built from the 2645324 commentary pins this table: credit corners to `team2` (else the club in "Corner, {club}."), and never name `player1` on a corner line.

**Types seen** (this season's matches, including the red-card matches): lineup, start, end 1, end 2, end 14, goal, own goal, penalty goal, penalty won, penalty lost, penalty saved, miss, attempt saved, attempt blocked, post, corner, offside, free kick won, free kick lost, yellow card, secondyellow card, red card, substitution (text adds "because of an injury"), added time, start delay, end delay, contentious referee decisions (text "VAR Decision: …"; 2645256: "VAR Decision: No Penalty Liverpool." 43 s after a `penalty won`). **Not yet seen:** a missed penalty; match the pattern /^penalty miss/.

### A.5 The Now line and Now block

Meaningful types and their short form (names resolved from `player1`/`player2`, else taken from the text):

| Type | Short form |
|---|---|
| goal / own goal / penalty goal | "Goal · Marmoush (Spurs)" (+ " (pen)", "(og)") |
| penalty won | "Penalty to Spurs" |
| penalty saved / penalty miss\* | "Penalty saved" / "Penalty missed" |
| red card, secondyellow card | "Bassey sent off" |
| yellow card | "Gallagher booked" |
| substitution | "Spurs: Kudus on, Gray off" (+ " (injury)", from MOMENTUM `subReason`, else the text) |
| post | "Marmoush hits the woodwork" |
| attempt saved / miss / attempt blocked | "Marmoush shot saved" / "Marmoush off target" / "Marmoush shot blocked" ("header" when the text says so) |
| corner | "Corner, Fulham" (the club from `team2`, else from the text; never `player1`, who conceded it, A.4). Meaningful in the Live tab's Now block in every state, but on the card's one-line Now line only in S6 Late and close, where a corner is tension; elsewhere the card skips it for the next meaningful line ("6' · Corner, Spurs" never reads on an early card) |
| added time | "+5 added" |
| contentious referee decisions, or text contains "VAR" | first sentence of the text, verbatim ("VAR Decision: No Penalty Liverpool.") |

Excluded: penalty lost (its `penalty won` twin carries it), free kick won/lost, offside, lineup, start/end delay. Fallback: the first sentence of `comment`, cut at 60 characters.

### A.6 Copy templates (one per fact, app and notifications alike)

One formatter per fact; the card, the Club page, the Match centre and the notification call the same one. A template is capitalised only when it starts a line. Dates are "Sun 6 Dec", times "16:30", joined by " · ".

| Fact | Template | Used by |
|---|---|---|
| Next match | "Next · Sun 6 Dec · 16:30 · Arsenal (H)" | S7/S8 cards, Club result card, What it means, FT BigText |
| Last result | Short: "Last · W 2–1 v Fulham" (bridging lines, O rows); long: "Last · W · Leeds 1–2 Spurs · Marmoush 2" (S0 card, home–away) | S0/S1 cards, O, Club page |
| Table impact | "Up to 7th ▲4 · 21 pts" / "Down to 12th ▼1 · 17 pts" / "Stay 11th · 19 pts", + " · as it stands" while the day has matches to play; once the day has ended "After Thu 3 Dec: up to 7th ▲4 · 21 pts" | S7/S8 cards, Club result card, What it means, S8 Archived, FT alert (which leads with the result word: "Win · up to 7th ▲4") |
| As it stands | "As it stands: 9th ▲2" (notifications add the club: "As it stands: Spurs 9th ▲2") | Cards, Live tab, compact strip, goal and HT alerts, Live Update subText |
| Yellow-card ban | "Ban: van de Ven misses Arsenal · 5th booking" | S7/S8 cards, Club result card, FT BigText |
| Red-card ban | "Ban: Bassey misses the next match · second yellow" / "Ban: Disasi · straight red (serious foul play) · usually 3 matches" | as above |
| Ban warning | "van de Ven is one booking from a ban" | S1 card, Squad watch, Player page |
| Injury off | "Off injured: Odobert 34'" | S5/S7/S8 cards, HT card, HT and FT BigText |
| Red card in a result | "Red: Bassey 58'" | FT BigText, result cards |
| Scorers in a result | "Spurs: Marmoush 23', 67'" | FT BigText, HT text ("Spurs: Gallagher 38' · Fulham: Iwobi 5'") |
| Abandoned | "Abandoned after 67'" (+ " · awaiting a decision" / " · result stands") | Card, header, banner, Abandoned notification, rows ("Abandoned 67'") |
| Postponed | "Was Thu 3 Dec · 20:00 · new date to be confirmed" / "… · now listed for Wed 13 Jan · 19:30" | S9 card, Info tab, Postponed notification |
| Rearranged / replay label | "Rearranged · was Thu 3 Dec" / "Replay · abandoned Thu 3 Dec" | Card date line, info line, rows ("Rearranged", "Replay") |
| Kick-off moved | "Now Mon 14 Dec · 20:00 (was Sat 12 Dec · 15:00)"; card "Moved from Sat 15:00" for 72 h | Notification, S1 card |
| Goal ruled out | "Goal ruled out · Marmoush 23'" (+ " · VAR") | Card Now line, Live Now block, notification text; rows "Goal ruled out" |
| Mute action | "Mute until full time" | Goal alerts, Live Update |

---

## Appendix B. Decisions where the proposals disagreed

| # | Topic | Decision | Why |
|---|---|---|---|
| B1 | S3 trigger | LINEUPS ≥ 11 players (data), no clock window | Line-ups land at about KO − 65 (verified); a clock trigger shows an empty state |
| B2 | S2 start | Local match day **or** < 12 h | Covers devices outside the UK |
| B3 | Late threshold | 80' with \|diff\| ≤ 1 | Two of three proposals; 75' fires too often |
| B4 | Kick-off delayed | At KO + 5 min ("Kick-off due" before that) | MATCH is polled every 60 s pre-match and the period lags |
| B5 | Result hold | FT + 24 h or next KO − 24 h, floor 08:00 next morning | 18 h dropped Sunday-night results before breakfast; 36 h overlapped midweek rounds |
| B6 | Card ranking | Main club first while it is in S2–S7 or S9; state tier orders the others and lifts one above the main club only when the main club is in S0, S1 or S8 | A live second club matters more than the main club playing tomorrow, but never more than our own match day or result |
| B7 | Belled matches | Never a focus card | Bells are per match, not identity; Live now and alerts cover them |
| B8 | Live now | Always vertical rows | 6–7 matches at 15:00 must be readable without swiping |
| B9 | As it stands snippet | Only when another live match involves a neighbour and a position differs from Baseline | Otherwise the card's line says it; avoids a duplicate block and a table identical to Baseline |
| B10 | Team news on Today | A line in the card in S1–S2, a section only in S0 | One place per state; the full list is one tap away in Preview |
| B11 | Live tab order | Now → Momentum → As it stands → Key events → Key stats → Elsewhere, fixed through late drama | The header already shows score, scorers and reds; Now and Momentum answer "what's happening, who's on top"; short blocks above the long list; late drama changes content, never order (no yank) |
| B12 | Stats tab | Appears with the first non-zero shots, corners, fouls or xG | No empty or all-zero stats tab |
| B13 | Summary | Highlights first once published, on the card too | It is why people come back; the FT alert already gave the table impact |
| B14 | H2H after FT | Dropped | Past its moment |
| B15 | Commentary after FT | Oldest first with a toggle, from the next open | Story order after FT, without yanking a reader at the whistle |
| B16 | Highlights source | CONTENT `text` tagged Highlights, our own title | Verified; the `video` feed lacks them and titles carry emoji |
| B17 | Bonus | After FT only, labelled "FPL bonus", "Top performer" (not "Star man") | Bonus is provisional and swings until FT (FPL updates live: Muniz showed bonus 3 at 69' on 3 Dec); "star man" implies a judgement the data doesn't make |
| B18 | Stakes | S2–S3 only; hidden when all equal | Too much can change before match day; "whatever happens" is low value |
| B19 | Arrows | Baseline inside the day window, RoundStart outside, both computed with TableAt (A.2) | One rule per moment on every surface; the live day reads as the day's story; no snapshot needed |
| B20 | Notification titles | Score line home–away; meaning first in the text | Keeps the home–away rule and an untruncated score; the meaning still reaches the lock screen |
| B21 | Live Update start | KO − 15 min | Android: Live Updates only when the event is imminent; the line-ups alert covers earlier |
| B22 | Live Update end | Cancelled at FT | Android: past events must not be Live Updates; the FT alert carries the result |
| B23 | Status chip | "1–0" / "HT 1–0" (≤ 6 characters) | Android shows the whole chip text only under 7 characters; "1–0 34'" is 7 |
| B24 | Concurrent pins | Up to 2 Live Updates | Each match keeps its own goal dots; simpler than a Switch action |
| B25 | Kick-off alert | On for followed clubs, even when the Live Update is shown; cancelled at the first goal or at HT; its own Alerts row (third review) | The pin appears at kick-off − 15 min, so at kick-off nothing new would appear: the fan would never get a kick-off ping |
| B26 | HT alert | Sounds (default channel) | Unanimous on content; two of three wanted it audible |
| B27 | Penalty alert | On for followed, from a `penalty won` entry, held one poll, corrected on a VAR "No Penalty" | Types now verified; a VAR reversal follows within a minute |
| B28 | Ban alert | "will miss {next PL opponent}" | PL cautions count, and are served, in the PL only, in the club's next PL match (VAVEL, FourFourTwo; the FA discipline page was unreachable) |
| B29 | Team-news digest | On, silent, main club, fixed times | Predictable; 6-hourly batches were noisy; opt-in hid a strength |
| B30 | FPL `u` | Filter by news text | "not included in squad" is real news (verified) |
| B31 | Placeholder kick-offs | The matchweek's shared instant while ≥ 6 matches share it, at any distance, MW38 excepted; "Provisionally … · time TBC"; "Time confirmed" alert, also for matches left on the instant when it drops below 6 | Matchweeks 24–38 have all 10 on one instant, confirmed matchweeks 1–23 at most 5 (verified); `tbc` is 0 on them |
| B32 | Default Matches page | By date: the round with live or next matches; a completed round held 24 h when the next is > 24 h away | Rearranged matches sit in other matchweeks; Sunday-night results stay the default on Monday |
| B33 | Row sub-line | "Goal · Saka 71'" for 3 min | Text beats a glyph |
| B34 | Positions in rows | Not shown | Noise; the Big game tag covers it |
| B35 | Player of the Month | 10 days (3 after O if ours) | Middle of 7/10/14 |
| B36 | Table section in Match centre | Added | As it stands lives there during play |
| B37 | Postponed | Info tab | Preview content is for a date that no longer exists |
| B38 | Line-ups alert lifetime | Cancelled at FT with the rest | One card per match after FT |

---

## Appendix C. Changes to `design.md` and `api.md`

1. **design.md §0.4 "Deliberately absent"** is out of date. Available: injuries, suspensions and set-piece takers (FPL), FPL bonus (labelled, not "player of the match"), manager names (LINEUPS `managers`), six officials incl. fourth and VAR (OFFICIALS), commentary types (COMMENTARY `type`), added time (COMMENTARY, MOMENTUM `announcedInjuryTime`), card and sub reasons (MOMENTUM `cardReason`, `substitute[].subReason`: "Injury", "Tactical"), big chances and woodwork (MSTATS), VAR decisions (COMMENTARY `contentious referee decisions`). Still absent: odds, predicted XIs, win probability. Ratings, UK TV, per-player touches/passes/shots (365Scores) and shot xG with coordinates (ESPN core plays) are available from optional sources; see `docs/sources.md`.
2. **§0.1 aliases:** add FPL_BOOT, FPL_FIX, FPL_STATUS, FPL_PLAYER. COMMENTARY reads `type`, `time`, `team1`, `team2`, `player1`, `player2`, with the per-type meaning of A.4 (corners: `team2` is the side awarded it). LINEUPS reads `formation.lineup` and `managers`. MATCHES placeholder rule (A.2). `v2/matches/{id}` does carry `kickoff` and `tbc` (correct §0.2's "MATCH does not carry kickoff"; SeasonIndex stays the kick-off source; `tbc` is 0 on placeholders and is not used). EVENTS `time` follows the event-minute rule (§2.3).
3. **§0.2 SeasonIndex:** key it by matchId, newest fetch wins. Never freeze a matchweek that contains a non-FullTime match (a postponed one included). When a matchId leaves a matchweek, remove it there. "Matchweek date ranges" become rounds (A.2). The season id comes from `LeagueRules.season` and rolls over per §2.2 Close season (api.md's `2026` is the current value only).
4. **§0.3:** the commentary minute comes from `time`, not from timestamps. "Table movement" and "Followed club's position change after full time (snapshot)" are replaced by A.2 Arrows and TableImpact (TableAt, no snapshot). `overall.startingPosition` equalled MW_STANDINGS(N−1) on 3 Dec (TOT 8): usable as a cross-check (update D9). Add the Appendix A.2 values.
5. **§3.1 Today:** per-state section order (§3.3) replaces the fixed order; focus cards are stacked, never a `HorizontalPager`; two compact forms: the non-live strip (about 120 dp) per §3.3, and the live compact card (about 140 dp: crests, score, clock, red marks, one scorers line per side, optional As it stands line) per §2.4; Live now is a vertical list, not a carousel, with FT rows held per slot; **Results (D6) become rows, one per match with one scorer line per side, not a `HorizontalUncontainedCarousel`, and without the "HT 1–0" score**; add As it stands, Squad watch, Match reading; Golden Boot and Player of the Month only in S0, S1, S8, S9; the no-club hero per §2.4; the hero's "Which match" uses §2.4 (never NEXT); the key-player table: live and at HT = the followed side's latest scorer, cut-out and surname only, no minutes or goal count (line 2 has them), else nothing (no captain plate, no live per-player shots); hidden while a "top scorer" has 0 goals; the zone gives way to the XI block in S3. Focus cards of followed clubs carry no bell (§3.4); S0 and S1 cards may carry the ESPN other-competition line (§3.4 line 1a).
6. **§3.2 Matches:** pages are rounds (A.2); rows tagged "MW 29" when moved and pointer rows on the original page; row content per §5.1; default page by date; drop the HT score from FT rows.
7. **§3.3 Table:** one mode per moment (§5.2): As it stands for the day window, official table outside it; arrows per A.2; "Before the season"; sticky own row.
8. **§3.6 / §3.7:** Club overview per §5.3 (live: Live card, As it stands ±2, Fixtures shortcut only); Table ±2 and Squad watch blocks; availability badges; Player page order per §5.4 (BioStrip moves below the season card).
9. **§3.8 Match centre:** state-dependent tabs (§4.2) with Line-ups default in S3 once the followed side's XI is out; on an open screen Live is inserted first at kick-off and Commentary and Stats are appended at the end, and obsolete tabs stay until the screen is left; the header bell only on unfollowed matches, "Mute this match" on followed ones (§4.1); no pre-match Line-ups tab without a LastXI; S1 header date large beyond 48 h; FT info line with date and matchweek; the other followed match strip under the header (§4.1); Other season matches (§2.2); add Table and Info sections; Preview order per §4.3 (team news first, not H2H); pre-match Line-ups shows the last starting XI, not an EmptyState; Live order per §4.5; Summary per §4.6, with the in-place FT behaviour; Commentary hidden before kick-off.
10. **§3.10 Alerts:** rows become Live score (the Live Update switch, on by default), Goals, Red cards, Penalties, Line-ups, Half-time and full-time, Kick-off, Fixture changes, Team news, Highlights, Awards, each an independent switch; every event maps to one row and one channel per the §6.1 table (Ban → Team news; Postponed, Rearranged, Replay, Time confirmed, Kick-off moved, Abandoned, Result stands → Fixture changes; Goal ruled out → Goals; Penalty overturned → Penalties). Kick-off is on by default and no longer depends on the live score. Remove Reminder.
11. **§5 Notifications:** copy per §6.2–6.3 (red card from MATCH `redCards`, the name filled in from EVENTS; HT text names each club); chip text per B23; Live Update from KO − 15, cancelled at FT, actions "Mute until full time" and "Unpin", subText per §6.4; ongoing-notification fallback below API 36; FT collapses the group.
12. **conventions.md deep links:** add `section=table` and `section=info`. Replace `plbox://table?after=<mw>` with `plbox://table?after=<yyyy-mm-dd>`: DayTable of that London date, headed "After Thu 3 Dec" (§4.9, A.2), because rearranged matches are played outside their matchweek. In `design.md` the route becomes `table?after={date}` and the Matches past-page footer reads "Table after Thu 3 Dec" (the round's last day).
13. **api.md:** EVENTS assist field is `assistPlayerId` (not `assistId`); `goalType` ∈ Goal, Penalty, Own; card `type` ∈ Yellow, SecondYellow, StraightRed (a second yellow appears as Yellow + SecondYellow for the same playerId; count it once in red-card counts); `playerId` is null for staff cards; `time` is minutes elapsed, first-half stoppage past 45. STANDINGS is `live:false` during play. MSTATS is `[]` before kick-off and returns 0.0 (not null) for zeros while live, with some keys missing. PREVIEW `seasonPerformance` moves live (Fulham 15th, 14 pts at 42' while STANDINGS said 17th, 11). PLAYER_LB has no team filter and pages at 100 rows. Rearranged matches move matchweek (Everton v Liverpool 2024/25: MW15 → MW24; 2025/26 matchweeks hold 7–13 matches). Attendance only from FT. MOMENTUM is momentum, not win probability, and is `{}` before kick-off. Add the highlights rule (A.3). MSTATS entries are keyed by `side`/`teamId` and their order is not guaranteed (2645324: `[Away, Home]`). COMMENTARY `team1`/`team2`/`player1` meanings per type (A.4): on corners `team1` and `player1` are the side and player that conceded it. `v1/competitions/8/seasons/2026/players/{id}/matches/all` returns the **club's** matches (Muniz: all 13 Fulham matches, the live one included) with no minutes, goals or cards: it is not the player's log. CONTENT: pages cap at 30 items; each match has an empty "Report" shell item dated before kick-off; the PL live blog is an item titled "LIVE: …" whose title changes during play; club feeds carry app promotions ("Download the Official Fulham FC app"). MATCHES, MATCH and PREVIEW `shortName` is "Crystal Palace", "Nott'm Forest", "Hull": never used in copy (§6.2). The round list (`v2/matches?…matchweek=N`) carries score, clock and `redCards` but no scorers. MOMENTUM `card[]` has `type` YC / Y2C / RC and `cardReason` ("Foul", "Dissent", "Violent Conduct"; 2645256); `matchDetails.period[].lengthMin` is the real half length (2645256: 55 and 51). **ESPN** also serves club schedules in other competitions: `soccer/eng.league_cup/teams/{espnId}/schedule` (verified 3 Dec: Spurs' two 2026/27 League Cup ties, v Charlton and at Liverpool); used only for the S0/S1 "League Cup · Wed 19:45 v Liverpool" line (§3.4), mapped to PL clubs through the curated club table.
14. **Open verification:** record the first real postponed, abandoned and suspended MATCH payloads and pin the `period` / `resultType` strings (§2.1); record a missed-penalty COMMENTARY type; record the first staff red card and check that it leaves MATCH `redCards` unchanged (none among the 129 finished 2026/27 matches; staff yellows don't touch it); record the first real postponement article's title and tags (none in the last 150 PL articles); record the MOMENTUM `cardReason` strings for a straight red for denying a goal-scoring opportunity and for offensive language (A.2 BanWatch maps only "Violent Conduct", "Serious Foul" and Y2C); check the ESPN schedule slugs for the FA Cup (`eng.fa`) and the UEFA competitions before the S0/S1 line uses them (only `eng.league_cup` is verified); record the first real replay of an abandoned match (same matchId or a new one).

---

## Appendix D. Acceptance checks (replay scenes)

| Scene | Must appear | Must not appear |
|---|---|---|
| `pre-early` (S2) | Today card: "in … h … min", "Line-ups due about 18:55", team news for both sides, stakes without a qualifier (last match of the round); Match centre opens on Preview with the time large | "0–0", Golden Boot, Player of the Month, club news, "predicted", Vicario or Romero in team news |
| `pre` (S3) | "Spurs XI · n changes" on Today and in the line-ups notification; Match centre opens on Line-ups; Live Update Pre phase; header countdown "in 1 h 5 min" form; "Mute this match" in the header | "Line-ups due", the team-news list on Today, Stats and Commentary tabs, a countdown in minutes over 60, a bell on the Spurs card or header |
| S3 Partial, opponent first (synthetic: only Fulham's LINEUPS filled) | Card keeps the S2 layout (our team news, "Line-ups due" or "Spurs XI not out yet") plus "Fulham XI out · 1 change: Iwobi in"; Match centre opens on Preview | The Line-ups default, "Spurs XI · …" anywhere, a Spurs line-ups alert |
| `live1` (S4) | Card score + clock + Now line (the goal's meaning for 2 min after it); Live tab Now first; the XIs-as-text block before 15' even after a goal; Live Update chip shows the score only (e.g. "0–1"); a Kick-off alert at 20:01 although the pin was already shown, gone at the first goal. Synthetic goal ruled out (score 0–1 → 0–0): header and card scorers drop it, Now line "Goal ruled out · … · VAR", key events keep it struck through, Live Update text and goal point gone, the goal notification replaced | Countdown, Preview tab on a new open, news on Today, momentum or key stats during Early, a momentum caption before 10 entries, A or the As it stands rows while every position equals Baseline, a zero-stat player plate, the same goal twice on the card (goal minutes in the key-player zone included), "6' · Corner, …" on the card's Now line, attendance; after the ruled-out goal: "Fulham lead", the goal's sub-line or its Live Update point |
| `ht` (S5) | "Back about HH:MM" (never "Second half about"); HT card first in Live, stats only; possession written "58–42"; chip "HT 0–1"; HT alert "Spurs: … · Fulham: …", home first, xG and on target; "Off injured: … 34'" on the card, HT card and HT BigText when an injury sub happened; Live Update progress frozen at the first half's real length | Now block; "As it stands" when unchanged; the score or scorers repeated in the HT card; goal minutes in the key-player zone; the tracker jumping back to 45 |
| `live2` (S6) | "+N" once announced; at 80'+ with a one-goal margin or level: Pressure line and the Swing string, character for character the same on the card and in the Live tab; corners in Pressure equal MSTATS `wonCorners` per side; after a synthetic ruled-out goal, the Swing string and the next goal's phrase use the corrected score | Any block reordering compared with `live1`; a corner credited to the side that conceded it |
| `ft` (S7) | Summary default on a new open; with the screen open at the whistle, the same order and scroll kept; "What it means" with "Up to / Down to / Stay"; injury subs unfolded in Key events and "Off injured: …" on the card and in the FT BigText when one happened; a ban line, yellow or red, worded identically on the card and in the FT BigText (A.6); one FT notification in the shade; no Live Update | Preview, countdown, Now, team news, H2H, a highlights placeholder, a separate ban notification, the PL opponent named in a red-card ban, the "Report" shell or the live blog in Report and reaction |
| S7 with others live (synthetic: Saturday 12:30 FT, 15:00 games live) | The card's TableImpact equals Spurs' row in A on every poll; the FT notification text follows it | Two different positions for Spurs on one screen |
| S8 next morning (synthetic, Fri 07:00) | Card "FT yesterday · Win · …" and "After Thu 3 Dec: up to 7th ▲4 · 21 pts", the ban line directly above "Next · Sun 6 Dec · 16:30 · Arsenal (H)"; T headed "Since Thu 3 Dec" with Spurs "7th ▲4", the same arrow as the card; S8 default order (D, then N, then T); Table tab opens on "After Thu 3 Dec" | "7th ▲1" or any RoundStart arrow on the card or in T; a card that disagrees with the FT notification; C above D or N |
| Saturday 15:00 (synthetic) | Every live match visible as a row within one scroll, Affects you first; a finished 15:00 game stays as an FT row until the last 15:00 game ends; with Spurs playing on Sunday (S1), rows and A at most 30 s old and goal sub-lines with scorer names; "XI" tags on the 15:00 rows from about 13:55 | A carousel; a row moving to Results while others in its slot are live; "Updated n min ago" on L while the app is open and online |
| S1 non-league day (Tue 8 Dec 09:00; Hull City v Spurs Mon 14 Dec 20:00) | Subtitle "Tuesday 8 December · Matchweek 15"; S1 card "Mon 14 Dec · 20:00 · in 6 days"; order F → O → D → N → T → C (Big game card, then "This matchweek · 9 matches" collapsed) → G | Nine fixture rows above the club news; "Tomorrow" or hours on the card |
| S8 at 17:30 (synthetic: Spurs Sat 12:30 FT 14:25; 17:30 and 20:00 to come) | Card TableImpact "… · as it stands"; Summary block 2 and the Table tab in the day-window mode ("As it stands · 1 live"), the same rows as A and T; S8 league-day order (L, A, C before D and N) | "After Sat 5 Dec" anywhere before the 20:00 match ends; a DayTable that leaves out the 17:30 and 20:00 results |
| Postponed (synthetic) | "Postponed", original date, the Why line when an article exists, the next match card under it in its own state's form; Info tab with the Table tab in the Table screen's mode; only the Postponed notification; with 15:00 games live, subtitle "Spurs v Fulham off · 6 live"; 24 h after it was first seen, the next match leads with the one-line postponed row under it, on Today and on the Club page | Any score for the match; a line-ups alert or Live Update for the dead date; the S9 card still leading on day 2 |
| Postponement article only (synthetic: a CONTENT item titled "… postponed", MATCH still `PreMatch`) | "Reports say postponed · awaiting confirmation"; line-ups alert and Live Update still scheduled | S9, a Postponed alert, cancelled jobs |
| Never starts (synthetic: `PreMatch` at KO + 3 h) | "Delayed · awaiting update" from KO + 45; Live Update gone at KO + 2 h; at KO + 3 h the next match leads with the "not played" row | A Live Update after KO + 2 h; any alert claiming a postponement |
| Old match (Leeds v Spurs, Sat 7 Nov, MW 10, opened on 3 Dec) | Header "FT · Sat 7 Nov" and the info line "Sat 7 Nov · MW 10 · …"; the match's CONTENT fetched once on open, so Highlights is block 1; Summary order Highlights → Key events → Top performers → Momentum → Key stats → "After Sat 7 Nov: up to …" (the TableImpact formatter) → Report and reaction → Info; Table tab "After Sat 7 Nov" with a "Now" toggle | Countdown, Preview tab, a "Next" or "Then" line, today's table in Summary, "After Sat 7 Nov: 7th ▲4" without "up to" |
| Previous meeting from 2025/26 (opened from Preview) | Other season, the one list: tabs Summary · Stats · Line-ups · Commentary; Summary = Highlights (when its CONTENT has them) → Key events → Momentum → Key stats → Match info | Table tab, What it means, top performers, report, a Next line |

---

## Sources

Android Developers, [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) (promotion rules, chip text under 7 characters, Unpin action for sports, no repost after dismissal, no Live Update for past events). Yellow-card rules and when bans are served: [Premier League: players close to a ban](https://www.premierleague.com/en/news/4425344), [VAVEL: yellow-card rules and cut-offs (Nov 2026)](https://www.vavel.com/en/football/2026/11/19/premier-league/1279795-premier-league-yellow-card-suspension-rules-bookings-cut-off-dates.html) (5 by match 19, 10 by match 32, PL cautions served in the club's next PL match), [FourFourTwo: five-yellow cut-off](https://www.fourfourtwo.com/competition/when-is-the-premier-league-cut-off-for-five-yellow-cards-leading-to-a-suspension-deadline-revealed-for-at-risk-players), [The Analyst: PL suspension rules](https://theanalyst.com/articles/do-premier-league-suspension-rules-need-changing); the [FA discipline page](https://fadiscipline.thefa.com/support/solutions/articles/77000395983-first-team-accumulated-cautions-pl-efl-national-league-wsl-and-wsl-2-) could not be reached. Payloads checked while writing and reviewing this spec: FPL `bootstrap-static`, `event-status` and element-summary (3 Dec), matchweeks 14/20/24/30/38 (placeholder kick-offs), the 2024/25 and 2025/26 match lists (760 matches: rearranged matches moved between matchweeks), MATCH 2645425 (`tbc` 0), CONTENT highlights and club feeds, COMMENTARY for 2645198, 2645256, 2645317, 2645319 and the live 2645324, EVENTS for 2645233 and 2645256, TIMELINE for 2645201, 2645320, 2645324, live MSTATS and PREVIEW for 2645324. For the second review (3 Dec, 21:30): live MATCH, COMMENTARY (corner `team1`/`team2`, start and end delay) and MSTATS (`[Away, Home]`) for 2645324; EVENTS of all 129 finished 2026/27 matches against MATCH `redCards`; CONTENT for 2645305, 2645314, 2645315, 2645317, 2645320 and 2645324 ("Report" shells, the live blog, post-match items) and the league-wide `tagNames=Highlights` query; FPL `fixtures/?event=13` and `element-summary` (Muniz); all 38 matchweeks of 2026/27 (example dates, break gaps). For the third review (3 Dec, after FT): MATCH 2645324 at FT (`FullTime`, clock 95); the shared kick-off instant of all 38 matchweeks (matchweeks 1–23 at most 5 matches on one instant, 24–38 all 10); the matchweek 13 round list (fields: no scorers; `shortName` "Crystal Palace", "Nott'm Forest", "Hull"); MOMENTUM 2645256 (`card[]` YC / Y2C / RC with `cardReason`, `subReason` Injury and Tactical, `period[].lengthMin` 55 and 51 with 360 s announced); ESPN `soccer/eng.league_cup/teams/367/schedule` (Spurs v Charlton, Liverpool v Spurs).

---

## Decisions

### First review (3 Dec)

All findings were applied except the ones below, which were rejected or applied differently.

| Finding | Decision |
|---|---|
| One arrow rule everywhere vs MW_STANDINGS(N−1), Baseline only in As it stands chips | Partly rejected. Tables use Baseline inside the day window and RoundStart outside it (A.2 Arrows), as the one-mode-per-day finding proposed. With round arrows throughout, the running example (matchweek 13 began on Tuesday) would show Spurs ▲1 in A directly under a card reading "As it stands: 7th ▲4". The hold-end and §3.6 midweek fixes were applied |
| Old match: "After matchweek 13" from MW_STANDINGS(N) | Applied with DayTable(match day) and the label "After Thu 3 Dec". Rearranged matches are played outside their matchweek, so MW_STANDINGS(N) can't describe them. The date-based numbers also match the FT alert |
| Line-up article class is unused | Rejected: the Club page's S2/S3 News order uses it. Today stays free of reading from S3 to S6 (Principle 3) |
| Exclude Suspended matches from AsItStands | Rejected: a stopped match usually resumes, so it counts at its score with a "Stopped" chip. Abandoned matches are excluded as proposed |
| S4–S6 above S9 | Applied for Postponed. S9 Abandoned stays first: the kick-off guard removes the stale-flag risk, and an abandonment must override the live layout even if `period` still reads a live value |
| "Moved to" row only while the match isn't listed elsewhere | Replaced by a one-line pointer on the original page until and after the match is played. A pointer isn't a duplicate row; it explains the gap in that round |
| Reserve the Stats tab slot from kick-off | Not chosen: an empty tab breaks Principle 5. A Stats tab that appears on an open screen is appended at the end instead |
| Live key-player zone: add FPL_LIVE for per-player xG | Not chosen. The captain fallback is dropped instead: the zone shows the followed side's latest scorer or collapses. This also settles the zero-stat plate finding |
| Captain plate only after a shot; a goal in line 2 means line 3 shows commentary | Merged with the Now-line lag finding. For 2 min, line 3 shows the goal's meaning (not its scorer again); after that, only commentary newer than the goal |
| Distinguish two Live Update chips by icon or short text | Rejected as not feasible within 6 characters. Accepted and stated in §6.4 |
| Close season: "Fixtures out Thu 17 Jun" | Dropped: no data source gives the fixture-release date. The card says "New season fixtures to come" |
| BanWatch alternative: FPL_BOOT minus `event/{gw}/live` yellows | Not chosen. Freezing the count at S3 needs no extra alias. With no frozen count (app started mid-match) there is no ban alert |
| Ban timing unverified: say "one-match ban" | Checked: the ban is served in the club's next PL match (VAVEL, FourFourTwo, The Analyst). The opponent stays named |
| S0: move C after A on a league day | Applied, and D moves with it: today's results are as perishable as today's fixtures (Principle 3) |
| The P-after-O duplicates (two findings) | Merged into one rule (§3.2 P, §3.3) |

### Second review (3 Dec, evening)

All findings were applied except the ones below, which were rejected, merged or applied differently. Weekdays in the examples were corrected against the real 2026/27 SeasonIndex.

| Finding | Decision |
|---|---|
| CONTENT can postpone a match (two findings) | Merged and applied in the strict form: a news item never changes a state or alerts. The "at minimum" variant (keep CONTENT as a trigger with tighter rules) was not chosen; its rules now define the Postponement class, which only drives the soft "Reports say postponed" line and the Why link |
| A lone far-off kick-off within 7 days of the match is S9 | Applied differently. The alert is Postponed ("now listed for …"), not Kick-off moved, as proposed; but the match takes its new date with the Rearranged label instead of S9. SeasonIndex can't tell a parked date from a real midweek rearrangement, and S9 leaves on exactly such a date, so S9 would have no exit. Placeholder and leaving the index stay S9 |
| International break = no PL kick-off in [today − 3 d, today + 7 d] | Rejected: on the real 2026/27 calendar it labels only 12–13 Nov of the 13-day November break. Replaced by "today lies in a gap of at least 12 days between PL match dates" (the three breaks are 13, 20 and 21 days; every other gap is 10 or less). The "No match this round" eyebrow and its S1 use were applied |
| S8 card line 3: "As it stands: 7th" in the day window, "7th ▲4 this round" outside | Superseded by the finding that S8 must show the final TableImpact: the card reads "After Thu 3 Dec: up to 7th ▲4 · 21 pts", which never changes overnight and matches the FT notification. Line 2's "FT yesterday · Win · …" was applied |
| Big game in S9: drop it (one finding) vs S9 behaves like S1 (another) | S9 behaves like S1 for league-wide content: Big game in C, G, and P (promoted when ours). Our match is off but the round goes on, and the fan has time for it |
| Possession on the HT card as "Spurs 58%" (one finding) vs "58–42" (another) | "58–42", home–away, like every other pair on the S5 card line. The HT card has home–away columns, so whose share it is is already clear |
| FT notification while other matches play: word it "at full time", or rewrite silently | Silent rewrites, on every round poll that changes the value (background every 5 min), so the shade never disagrees with the app for longer than one poll; the last rewrite drops "as it stands" |
| Stakes at 14:59: new qualifier or hide when ≥ 3 rivals start within 15 min | The qualifier "before today's other games": the stakes still answer "what's at stake" for our match |
| Momentum caption before 10': require 10 entries or say "since kick-off" | Require 10 entries: a 7-minute sample is noise, and "since kick-off" would be a second caption form |
| Matchweek 1 without LastXI: hide the tab or fall back to last season's XI | Hide the pre-match Line-ups tab and the change count. Last season's XI is from another squad after a summer window, and labelling it would still read as a prediction (Principle 10) |
| Previous meetings from other seasons: Archived from MATCH, or not tappable | Tappable, as "Other season" built from MATCH alone: the fan's natural tap on "Spurs 3–1 Fulham · Apr" should show that match |
| Red-card alert from MATCH `redCards` | Applied. Staff reds are still unverified (none in 129 matches), so a rise that EVENTS shows was a staff card cancels the notification silently, and the check stays open (Appendix C #14) |
| Other followed club's live score in the Match centre: a strip under the header or at the top of Live | Under the header, on every tab: the fan may be on Stats or Line-ups when Coventry score |
| Main club in S2/S3 while another followed club is live: compact live card, or cap the XI at two lines | The compact live card. The XI is our match day's news and stays whole |
| Highlights query `pageSize=40` | Applied with `pageSize=30`: the API caps text pages at 30 (verified). A round is 10 matches, so it still fits |
| Define a Report class and "report and reaction first" | Applied, with a note: no report item exists in five finished matches' feeds (only highlights and club reaction), so in practice the ranking means reaction. The empty "Report" shell is dropped |
| One Swing string with "the same arrows on both surfaces" | The As it stands part keeps its Baseline arrow on both surfaces; the goal clauses carry none, since → already marks the move and the line must fit two lines on a card |
| HT alert example "Kudus 38' · Iwobi 5'" | Kudus is on the bench in the S3 example, so the example scorer became Gallagher: "Spurs: Gallagher 38' · Fulham: Iwobi 5'" |

### Third review (3 Dec, after FT)

All findings were applied except the ones below, which were rejected, merged or applied differently. The data claims were rechecked where cheap (see Sources).

| Finding | Decision |
|---|---|
| S1 split by "today has PL matches"; S8 league-day order only from 2 h before the first kick-off or while L has rows | Merged into one **league-day window** (2 h before today's first kick-off until its last FT, and while L has rows) used by S0, S1 and S8 alike. "Today has PL matches" alone would put Saturday's 12:30 rows above the club news at 08:00, the same fault the S8 finding describes. S0's "today or tomorrow" went with it, and S0 and S8 default orders now start with D, so today's results stay high after the window closes |
| S8 default: "F → N → D → T" or "D before N" | D before N: the other results are what happened last; the card already carries our own result and table impact |
| T in S8: DayTable(match day) (one finding) vs the current table with arrows since the match day's Baseline (another) | The second, headed "Since Thu 3 Dec": it equals DayTable while nothing else has been played and stays current when something has. The Table screen keeps RoundStart, labelled "since Tue 1 Dec" |
| Live tab at kick-off: insert first, or a header chip "Kicked off · Live" | Inserted first. The selected tab and its content don't move, so Principle 8 holds; a chip would be one more element on the busiest header of the day |
| Kick-off alert: post it even with the pin, or say plainly that no signal is given | Posted, on its own Alerts row, cancelled at the first goal or HT. Belled matches default Off: the pin is their signal |
| Demote the S9 card 24 h after the alert or at original kick-off − 24 h, whichever is earlier | 24 h after the postponement was first seen. "Kick-off − 24 h, whichever is earlier" would demote an on-the-day postponement the moment it is announced, while the fan is still asking "is it off?" |
| Key-player zone while live: no minutes, or drop the zone | No minutes or goal count; the cut-out and surname stay beside line 2. The photo is the card's identity; only the repeated goals were the fault |
| Off injured on S5, S7, the HT card and the FT BigText | Also on the S8 card (until the hold end) and in the HT alert's BigText: Sunday morning is when the fan asks whether he misses the next game |
| Red-card ban line: "Disasi · straight red (serious foul play) · usually 3 matches" | Applied for the two reasons seen ("Violent Conduct", "Serious Foul") and Y2C; any other reason reads "sent off · ban to be confirmed" until its string is recorded (Appendix C #14), rather than guessing a length |
| XI tag on every row: poll LINEUPS for each match, or show it only on watched rows | Polled, foreground only, while Today or Matches is on screen: about 10 requests per 10 min, and the tag is the one S3 signal on a neutral row |
| Time TBC: keep TBC at any distance while ≥ 6 share the instant, or treat the first change after the 5-week mark as Time confirmed | The first, after checking all 38 matchweeks (confirmed ones never exceed 5 on one instant). Added: when the instant drops below 6, the matches left on it are confirmed too, so an unpicked Saturday 15:00 gets "Time confirmed" rather than silence |
| Alerts mapping: Postponed and Abandoned to Fixture changes | Applied for both rows. Channels follow the event's urgency, not the row: Postponed, Rearranged and Replay move to `prematch` ("Line-ups and fixtures"); Abandoned and Result stands stay on `events` ("Match status") with half-time and full time, because they end a match the fan may be watching |
| Example "Coventry · Sat 12:30 · Hull (A)" | Written "Hull City", `design.md`'s curated short name; the API's "Hull" is exactly the kind of endpoint name the short-name rule bans |
| S1 relative copy | Applied; the Match centre header uses the same "Tomorrow" rule, and "in 3 h 12 min" stays for match day |
| S1 Tuesday scene "Tuesday 1 December · Matchweek 14" | Replaced by a real non-league Tuesday (8 Dec, Hull City v Spurs on Mon 14 Dec): 1 Dec is a matchweek 13 match day, so the finding's own subtitle could not occur |

### Third update (3 Dec, night): docs/sources.md verified

- **Larger photos:** `premierleague25/photos/players/500x500/{id}.png` serves 500×500 transparent PNGs.
  - It is a tighter head-and-shoulders crop, and sometimes shows an **old kit** (checked: Saka in an older Arsenal shirt, while the 220×280 file shows the current one).
  - Use it for **circular avatars and head crops** (crisp at 40–56 dp, kit barely visible).
  - Keep the 220×280 file (current kit, half body) for cut-out panels and lower thirds.
  - Both need the same placeholder, because youth players have no photo.
- **Managers:** names and ids come from the SDP managers list (`activelyManaging == teamManaged.id`). Photos are in the players folder under the manager id for 18 of 20.
- **Ratings and UK TV** come from 365Scores (optional, labelled); see principle 10.
- **Filled match reports** carry only a `body`, so they are no longer treated as shells (A.3).
- **Bonus is final** once FPL `fixtures[].finished` is true (A.1).

### Fourth update (4 Dec): slots for the optional enrichments

The premium critics of round 1 found that fans expect ratings, a shot map, where to watch, real photography and
playable video, and `docs/sources.md` verified open sources for each. They are **optional enrichments**, under the
same rules as FPL (principle 10): labelled with their source, cached, and when a source fails its block or line is
simply absent and nothing else moves. None of them may push a higher-priority block down in its state: each slot
below is the lowest position that still makes sense. Ids map per `sources.md` §0. All fetches go through OkHttp
(so replay scenes can record them) with the app's generic User-Agent; never send personal data.

| # | Enrichment | Source (`sources.md`) | Slots (state → place) | Rules |
|---|---|---|---|---|
| E1 | **Player ratings** | 365Scores match (§2d): `lineups.members[].ranking`, `hasHighestRanking` | **Line-ups** S4–S8: a rating chip after each name on the pitch and on bench rows of players who came on; caption under the pitch "Live ratings · 365Scores" (S4–S6) / "Ratings · 365Scores" (S7+); the higher of the two `hasHighestRanking` players gets a star. **Summary** S7/S8: block 4 becomes **Top rated**: the two sides' top-rated players (cut-out, rating, the reason from their stats: "1 goal · 3 key passes"), then the FPL bonus line underneath as today. **Today** S7 line 7: "Top rated: Bergvall 7.5 · 365Scores" (followed side's best), falling back to the FPL line. **Player page**: the rating chip on each recent PL match row, when its match payload is cached | Read ratings only when `statusGroup` is 3 or 4 (a scheduled game's `ranking` is a probable-XI value, not a rating). Never say "player of the match". Chip bands: ≥ 8.0 deep green, 7.0–7.9 green, 6.0–6.9 neutral, < 6.0 amber; one decimal. Hidden before 15' or while all ratings are empty |
| E2 | **UK TV** | 365Scores `tvNetworks` (`userCountryId=166`, `countryId` 166), else LiveScore `Media["112"]` (§8) | **Match header** info band S1–S6: TV glyph + primary channel ("Sky Sports Main Event"). **Today** S1–S3 focus card: on the kick-off line ("20:00 · Sky Sports Main Event"). **Matches** rows for unplayed matches of the current and next round: the channel as the row's sub-line ("Sky Sports", "TNT Sports", "Prime Video", "BBC"), shortened to the broadcaster. **Preview** block 8 (officials and managers) gains a first row "On Sky Sports Main Event · also Sky Sports Premier League" | UK only (the app is for a UK fan). 15:00 Saturday blackout and unknown channels show nothing, never "No TV". Dropped from S7 on |
| E3 | **Shot map** | 365Scores `chartEvents.events[]` (§5d), else ESPN core plays (§5a) | **Stats** tab S4–S8: a "Shot map" block directly after the top rows (xG, possession, shots): one pitch, each side attacking its own end in its data colour (A.2 data pair), dot area by xG, goals filled with the ball glyph, on target ringed, blocked/off target faint; header "Shot map · xG 1.24–0.31"; caption "Shots · 365Scores"; tapping a dot shows "Muniz 21' · xG 0.29 · Goal · right foot" in a chip under the pitch; filter chips All / Spurs / Fulham | Hidden until either side has a shot. Coordinates per source; a side's shots always plotted toward the goal it attacks |
| E4 | **Match photography** | PL content photos (§6b) `references=SDP_FOOTBALL_MATCH:{id}` | **Summary** S7/S8: a "Photos" carousel (newest 8, 3:2, title under each, opens a full-screen pager with pinch-zoom) after Key events (block 3); **Key events** goal rows use a photo whose title names the scorer and "scores"/"celebrates" as their thumbnail. **Live** S4–S6: the Now line's latest-goal card uses that photo once it exists | Personal-use editorial photos: no download or share button |
| E5 | **Venue photo** | TheSportsDB venue `strThumb/medium` (§6a) | **Info** tab: a 16:9 hero photo at the top with the ground's name, city and capacity (attendance from S7). **Club** Overview: a "Ground" card (photo, name, capacity, opened) after the club's season blocks | Hidden when TheSportsDB fails. Never in the header (the club colours own it) |
| E6 | **Playable video** | PL content video (§9) `additionalInfo.mediaKindStreamingUrl` (HLS, Media3) | **Preview** S0–S3: block 9 (Reading) may lead with one "Press conference" tile (a club-referenced video from the last 3 days whose title has "press conference"). **Summary** S7/S8: block 7 (Report and reaction) may include up to 2 reaction videos. **News** and **Club news**: any video item with a streaming URL plays in-app. Player: full-screen Media3 HLS player, opened with a shared-element expand from the tile; back collapses it | Highlights stay YouTube hotlinks (rights holders' videos) and open outside the app as now. Never autoplay; never play with sound in a list |
| E7 | **Weather at kick-off** | MET Norway locationforecast (compact; venue `strMap` lat/lon from §6a) | **Info** tab S1–S3 within 48 h of kick-off: "Forecast at kick-off · 6° · light rain · wind 18 km/h" under the venue photo | Within 48 h only; dropped at kick-off |

Appendix D additions: E1 chips absent before 15' and in S0–S3; E2 absent on 15:00 Saturday matches and after FT; E3
block absent until the first shot; E6 never autoplays; every enrichment block carries its source label.
