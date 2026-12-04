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
