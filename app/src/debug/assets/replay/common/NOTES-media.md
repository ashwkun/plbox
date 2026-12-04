# Media enrichment payloads in this scene

Added for content.md "Fourth update" E4–E7 (photos, venue, video, weather). TheSportsDB venues and the match's
video list are real and live in `common/` (static, or recorded after full time). Images are never replayed.

- `tsdb_lookupvenue@id=*.json`: TheSportsDB venues for all 20 clubs' grounds (E5), real, recorded on 4 Dec 2026
  ~04:00Z, 3 s apart. Static data.
- `content_video_EN@pageSize=20&references=SDP_FOOTBALL_MATCH-2645324.json`: the match's PL videos (E6), real,
  recorded on 4 Dec 2026 ~04:00Z: empty (the PL published no video referenced to 2645324), so the Summary has no
  reaction videos in replay. The club video lists (`…SDP_FOOTBALL_TEAM-6/-54`) were already here; none of their
  titles says "press conference", so the Preview has no press conference tile either.
