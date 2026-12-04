# 365Scores payload (`365_game@gameId=4741972.json`)

Scene time 20:22 (22', Spurs 0-1 Fulham). Derived.

Base: the **15'** sample (ratings and line-ups as at 15'; the nearest real sample). Its single shot (8') is topped up with the FT copy's shots to 22' (14', and Muniz's goal at 21'), so the shot map agrees with the score.

Real samples it comes from:
- **15'**: `app/src/test/resources/ext/365scores/game_4741972_tot_ful_live15min_ratings.json`, fetched live at 15' (ratings at 15', one shot).
- **FT**: the game fetched after full time (4 Dec 2026, 03:39 UTC), saved as fetched in the scene `ft` (`ft/365_game@gameId=4741972.json`).

Every derived copy: `statusGroup` 3 (live), `gameTime`/`gameTimeDisplay`/scores set to the scene's moment (from the PL payloads of this scene), `chartEvents.events` cut to the shots taken by then, and the fields the app never reads that would carry later facts dropped (`events`, `playByPlay`, `topPerformers`, `widgets`, `heatMap`, `recentMatches`, predictions). Substitutes who come on after the scene's minute lose their `substitution`, `ranking` and `stats` (not on yet); `hasHighestRanking` is set again on each side's best rating left. No player, rating or shot is invented: every value is from one of the two real samples.

# Media enrichment payloads in this scene

Added for content.md "Fourth update" E4–E7 (photos, venue, video, weather). TheSportsDB venues and the match's
video list are real and live in `common/` (static, or recorded after full time). Images are never replayed.

- `content_photo_EN@pageSize=30&references=SDP_FOOTBALL_MATCH-2645324.json`: PL content photos for 2645324 (E4). Derived from the real
  50-photo list captured on 4 Dec 2026 at 03:34Z (pages 0 and 1), keeping only the 10 photos published by
  the scene's moment (20:22:10Z), newest first, 30 a page as the API pages them. Newest: 4782837
  "Alvaro Arbeloa, Fulham". Nothing added or edited: titles, ids, times and URLs are the API's.
