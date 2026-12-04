# 365Scores payload (`365_game@gameId=4741972.json`)

Scene time 21:19 (61', Spurs 1-1 Fulham, Bergvall 60'). Derived.

Base: the **FT** copy (nearest real sample; full-time ratings). Shots up to 61' (Bergvall's goal included); the 64'+ substitutes not on yet.

Real samples it comes from:
- **15'**: `app/src/test/resources/ext/365scores/game_4741972_tot_ful_live15min_ratings.json`, fetched live at 15' (ratings at 15', one shot).
- **FT**: the game fetched after full time (4 Dec 2026, 03:39 UTC), saved as fetched in the scene `ft` (`ft/365_game@gameId=4741972.json`).

Every derived copy: `statusGroup` 3 (live), `gameTime`/`gameTimeDisplay`/scores set to the scene's moment (from the PL payloads of this scene), `chartEvents.events` cut to the shots taken by then, and the fields the app never reads that would carry later facts dropped (`events`, `playByPlay`, `topPerformers`, `widgets`, `heatMap`, `recentMatches`, predictions). Substitutes who come on after the scene's minute lose their `substitution`, `ranking` and `stats` (not on yet); `hasHighestRanking` is set again on each side's best rating left. No player, rating or shot is invented: every value is from one of the two real samples.
