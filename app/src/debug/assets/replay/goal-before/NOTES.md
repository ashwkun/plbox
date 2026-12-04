# 365Scores payload (`365_game@gameId=4741972.json`)

Scene time 21:16 (58', Spurs 0-1 Fulham, just before Bergvall's equaliser). Derived.

Base: the **FT** copy, the nearest real sample (ratings are the full-time ones for players on by 58'). Shots up to 58'; Fulham's 64', 71' and 84' and Spurs' 73' and 84' substitutes not on yet.

Real samples it comes from:
- **15'**: `app/src/test/resources/ext/365scores/game_4741972_tot_ful_live15min_ratings.json`, fetched live at 15' (ratings at 15', one shot).
- **FT**: the game fetched after full time (4 Dec 2026, 03:39 UTC), saved as fetched in the scene `ft` (`ft/365_game@gameId=4741972.json`).

Every derived copy: `statusGroup` 3 (live), `gameTime`/`gameTimeDisplay`/scores set to the scene's moment (from the PL payloads of this scene), `chartEvents.events` cut to the shots taken by then, and the fields the app never reads that would carry later facts dropped (`events`, `playByPlay`, `topPerformers`, `widgets`, `heatMap`, `recentMatches`, predictions). Substitutes who come on after the scene's minute lose their `substitution`, `ranking` and `stats` (not on yet); `hasHighestRanking` is set again on each side's best rating left. No player, rating or shot is invented: every value is from one of the two real samples.

# Media enrichment payloads in this scene

Added for content.md "Fourth update" E4–E7 (photos, venue, video, weather). TheSportsDB venues and the match's
video list are real and live in `common/` (static, or recorded after full time). Images are never replayed.

- `content_photo_EN@pageSize=30&references=SDP_FOOTBALL_MATCH-2645324.json` and `content_photo_EN@pageSize=30&page=1&references=SDP_FOOTBALL_MATCH-2645324.json`: PL content photos for 2645324 (E4). Derived from the real
  50-photo list captured on 4 Dec 2026 at 03:34Z (pages 0 and 1), keeping only the 31 photos published by
  the scene's moment (21:16:36Z), newest first, 30 a page as the API pages them. Newest: 4782927
  "Spurs' Lucas Bergvall heads at goal". Nothing added or edited: titles, ids, times and URLs are the API's.
