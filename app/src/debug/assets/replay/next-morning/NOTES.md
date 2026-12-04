# next-morning (S8)

DERIVED (A30): no payload of its own. `scene.json` names `"base": "ft"`, so every call is answered from the `ft`
scene's folder (the match, events, line-ups, stats, momentum, commentary, standings, form, photos and the 365Scores
game as they stood at 22:01:53Z on 3 Dec), then from `common/`. Only the clock differs: it is pinned to
2026-12-04T07:00:00Z, about nine hours after full time, so 2645324 is in S8 (full time at least 3 h ago, content.md
§2.1) and Today, Table, the match centre and News render the morning after.

What this does not capture: anything the API changed between 22:01Z and 07:00Z (later photos, an updated
commentary, re-published news). The `common/` snapshot (recorded after full time on 4 Dec) already reads as
post-match for FPL, leaderboards and news.
