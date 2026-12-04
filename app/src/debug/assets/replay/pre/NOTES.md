# 365Scores payload (`365_game@gameId=4741972.json`)

Scene time 19:54 (before kick-off, line-ups out). Derived.

Base: the **15'** sample turned back to `statusGroup` 2 (scheduled): no `chartEvents`, scores -1, line-ups kept without ratings, stats or substitutions. The app reads only `tvNetworks` here (UK TV, E2): Sky Sports Main Event, also Sky Sports Premier League, as 365Scores listed them for this match.

Real samples it comes from:
- **15'**: `app/src/test/resources/ext/365scores/game_4741972_tot_ful_live15min_ratings.json`, fetched live at 15' (ratings at 15', one shot).
- **FT**: the game fetched after full time (4 Dec 2026, 03:39 UTC), saved as fetched in the scene `ft` (`ft/365_game@gameId=4741972.json`).

