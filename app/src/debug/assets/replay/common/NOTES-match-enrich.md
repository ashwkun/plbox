# Match enrichments (content.md E1–E3) in `common`

- `365_games@startDate=03-12-2026&endDate=03-12-2026.json`: 365Scores' Premier League games list for 3 Dec, cut from the real 3–5 Dec list (`app/src/test/resources/ext/365scores/games_20261203-05_comp7.json`) to the one game that day (Spurs v Fulham, 4741972). The app reads it only for the game id.
- `livescore_stage_soccer_england_premier-league_0.json`: LiveScore's season list for the Premier League, fetched 4 Dec 2026 03:39 UTC, trimmed to what the app reads (each event's id, start, status, teams and its `Media["112"]` TV items; the league table and other media dropped). UK TV for the Matches rows, and the fallback when 365Scores has no UK channel.
- The 365Scores game itself is per scene (see each scene's NOTES.md). ESPN plays are not recorded: 365Scores has the shots in every scene, so the ESPN fallback is never asked. Any enrichment call a scene lacks answers 404 (`Replay.optional`), so its block is simply absent.
