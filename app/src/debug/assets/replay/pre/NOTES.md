# 365Scores payload (`365_game@gameId=4741972.json`)

Scene time 19:54 (before kick-off, line-ups out). Derived.

Base: the **15'** sample turned back to `statusGroup` 2 (scheduled): no `chartEvents`, scores -1, line-ups kept without ratings, stats or substitutions. The app reads only `tvNetworks` here (UK TV, E2): Sky Sports Main Event, also Sky Sports Premier League, as 365Scores listed them for this match.

Real samples it comes from:
- **15'**: `app/src/test/resources/ext/365scores/game_4741972_tot_ful_live15min_ratings.json`, fetched live at 15' (ratings at 15', one shot).
- **FT**: the game fetched after full time (4 Dec 2026, 03:39 UTC), saved as fetched in the scene `ft` (`ft/365_game@gameId=4741972.json`).

# Media enrichment payloads in this scene

Added for content.md "Fourth update" E4–E7 (photos, venue, video, weather). TheSportsDB venues and the match's
video list are real and live in `common/` (static, or recorded after full time). Images are never replayed.

- `metno_compact@lat=51.6044&lon=-0.0664.json`: MET Norway locationforecast/2.0/compact at Tottenham Hotspur Stadium (E7). DERIVED: no forecast
  was captured before kick-off, and MET keeps no past forecasts. The nearest real sample is the forecast
  fetched at 22:10Z on 3 Dec (`app/src/test/resources/ext/metno/…_20261203T2210Z_trimmed.json`); this file is
  that sample with its first step (22:00Z: 10.3 °C, cloudy, wind 2.6 m/s) copied to 20:00Z and 21:00Z so the
  kick-off hour has a step, and `meta.updated_at` set 20 min before the scene. The Info tab therefore reads
  "Forecast at kick-off · 10° · cloudy · wind 9 km/h": the conditions two hours after kick-off, not a
  forecast anyone published for 20:00Z.

# Head-to-head (`v2_competitions_8_teams_6_headtohead_54.json`)

DERIVED (A30): the scene's own `v2_matches_2645324_preview.json` `headToHead` object, copied as is. The shared
`common/` file was recorded after full time and already counts tonight's 1-1 (19-9-11, 57-39); before kick-off the
record is 19 Spurs wins, 8 draws, 11 Fulham wins (56-38), which is what Preview block 7 must read in S0-S3.
