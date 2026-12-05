# Engineering conventions

These rules keep parallel work mergeable and the app consistent.

## Sources of truth (in order)

1. **`docs/content.md`** decides *what* is shown, *where*, and *in which order* for every match state (before, during and after a match). If a layout in `design.md` disagrees with it, `content.md` wins.
2. **`docs/design.md`** covers the visual language: colour, type, shape, motion, components and screen layouts.
3. **Data references:**
   - `docs/api.md` is the official Premier League API.
   - `docs/sources.md` lists extra open sources, such as Fantasy Premier League injuries. They are optional and must never block a screen.

## Toolchain and commands

- Toolchain: AGP 9.5, Kotlin 2.5, Compose BOM 2026.12 (material3 1.5, so `MaterialExpressiveTheme`, `MaterialShapes` and friends are available). JDK 21. minSdk 31.
- Compile: `./gradlew :app:compileDebugKotlin -q`
- Unit tests: `./gradlew :app:testDebugUnitTest -q` (Robolectric). These must pass before you commit.
- Release build: `./gradlew :app:assembleRelease` (R8). Keep it building.
- Screenshots: see "Rendering" below. Look at every screen you touch, in light and dark, in every match state that applies.

## Package layout

| Package | What lives there | Editing rule |
|---|---|---|
| `model/` | Domain types (`Match`, `MatchEvent`, `Club`, `Images`, `AppClock`, …) | Add fields or types additively; never rename |
| `data/` | `League` (repository with caches), `pl/PlApi`, `pl/PlDtos`, `pl/PlMappers`, `Prefs`, `Replay` | Prefer **new files** (`data/<Feature>.kt`, e.g. extension functions on `League`). Keep edits to existing files small and additive. |
| `live/` | Alerts service, notifier, scheduling | Changes need the alert tests (`AlertEngineTest`, `AlertCopyTest`) to pass |
| `ui/theme/` | Colour, type, shape and motion tokens | Tokens only; no screen-specific values |
| `ui/components/` | Shared components, one file per family | New components get their own file; changes to an existing one must keep every caller's look |
| `ui/nav/` | Routes, deep links, app shell, shared-transition scopes | Every new route gets a deep link and a test in `DeepLinkTest` |
| `ui/<screen>/` | One package per screen (`today`, `matches`, `table`, `stats`, `news`, `match`, `club`, `player`, `alerts`) | Screen code stays in its package |
| `ui/ViewModels.kt`, `ui/Feed.kt` | View-models on the PL data | Add new view-models in the screen package rather than editing these |

## Rules

- **Time:** use `AppClock.now()` and `AppClock.today()`, never `Instant.now()` or `LocalDate.now()`. Replay scenes depend on this.
- **Data:** `context.app.league` is the repository.
  - Screens get data through view-models built on `Feed`, which polls on its own schedule.
  - Never fetch inside a composable.
- **Images:**
  - Coil 3 (`AsyncImage`). Crests are SVG (`Images.badge(id)`).
  - Player photos are transparent cut-outs (`Images.player(id)`, 220×280 px). Some ids return 403, so always provide a fallback (shirt number or initials on the club colour).
  - Flags: `Images.flag(iso)`. News images: `Images.sized(url, widthPx)`.
  - Every image slot has a fixed size and final shape so nothing jumps when it loads.
- **Never show an empty shell.** If a section has no data in the current state it is hidden, or shows a purposeful empty state that `content.md` names. Loading uses shaped placeholders of the final size.
- **Navigation and shared elements:**
  - Navigate only through `LocalNavigator` (`openMatch(id, section, from)`, `openClub(id, section, from)`, `openPlayer(id, from, hint)`, `openTable(after)`, …), never a NavController.
  - `from` is the origin of the tap: a short string naming the list or card it came from (`"today-week"`, `"club-next"`, `"table"`). Pass the same string to the components (`sharedFrom =`) and to the navigator, and give every list on a screen its own origin. Only the tapped element then flies into the destination header; a null origin (deep links, notifications, a second copy of the same match on screen) never flies.
  - The destination reads `from` back from its route and passes it to its header (`SharedKeys.*(id, from)`).
- **Bells:** every match alert toggle shows `settings.alertsOn(match)` and writes `actions.setMatchAlerts(match, on)`. A followed club's match is muted or unmuted; any other match is belled or unbelled. (`Prefs.toggleBell` is gone from the UI.)
- **Copy:**
  - Sentence case; no exclamation marks.
  - Scores use an en dash, `2–1`. Minutes are `67'` and `90+4'`. Times are 24-hour local.
  - Days are "Today", "Tomorrow" or "Sat 5 Dec".
- **Accessibility:**
  - Touch targets are at least 48 dp.
  - Text contrast is at least 4.5:1 (3:1 for large numerals).
  - Every icon-only button has a content description.
- **Performance:**
  - `LazyColumn`/`LazyRow` items have stable `key`s and `contentType`.
  - No allocation-heavy work in composition; use `remember` for derived lists.
  - Animations use the theme's `MotionScheme`.

## Test tags (the emulator script taps these)

The app root sets `Modifier.semantics { testTagsAsResourceId = true }`. Apply these tags exactly:

| Tag | On |
|---|---|
| `nav-today`, `nav-matches`, `nav-table`, `nav-stats`, `nav-news` | Bottom-bar items |
| `search` | The Search action |
| `match-row` | Every tappable match card or row that opens a match |
| `club-row` | Every tappable club row, crest or header that opens a club |
| `player-row` | Every tappable player element that opens a player |
| `bell` | Every match alert toggle |
| `focus-card` | The wrapper around Today's focus card (the card inside stays `match-row`); `ci/capture.sh`'s open-match clip taps it |
| `match-screen` | The Match centre's root; `ci/capture.sh` checks for it before recording the open-match clip |

A node carries one tag, so a card that opens a match is `match-row` even when it is also something more specific (the Club page's focus cards, Today's hero). Rows that only expand (a Table row) are not `club-row`; their crest and "Open <club>" button are.
| `section-<name>` | Detail-screen section toggles (floating toolbar), e.g. `section-stats`, `section-lineups`, `section-table`, `section-squad` |
| `back` | The top-bar back button |

## Deep links

| Link | Opens |
|---|---|
| `plbox://tab/<today\|matches\|table\|stats\|news>` | A root tab |
| `plbox://match/<id>` | Match centre on its state's default tab |
| `plbox://match/<id>?section=<name>` | Match centre on a given section: `live`, `summary`, `stats`, `lineups`, `commentary`, `preview`, `table`, `info` (a section the match's state doesn't have opens its default tab) |
| `plbox://club/<id>[?section=<name>]` | Club page (sections per design.md 3.6) |
| `plbox://player/<id>` | Player page |
| `plbox://alerts` | Alerts |
| `plbox://search` | Search |
| `plbox://table?after=<mw>` | Table as it stood after a matchweek (time machine) |

Debug builds only:

| Link | Does |
|---|---|
| `plbox://debug/follow/<clubId>` | Follows a club |
| `plbox://debug/testgoal` | Posts a test goal alert |
| `plbox://debug/replay/<scene>` | Plays a recorded match state |
| `plbox://debug/replay/off` | Returns to live data |
| `plbox://debug/live-sample` | Posts a sample Live Update (Man Utd 3–1 Coventry) to check the status chip |
| `plbox://gallery` | The component gallery (ignored by release builds) |

## Replay scenes (recorded Spurs v Fulham, PL match 2645324, 3 Dec 2026)

Scenes live in `app/src/debug/assets/replay/<scene>/`. A scene answers the match's own calls plus matchweek 13, standings and team form, all as they were at that moment, and it pins `AppClock` to that moment. Every other call the app makes (the season's fixtures, FPL, the player and club leaderboards, news, highlights, club and player pages, the site's current matchweek) is answered from one frozen snapshot shared by every scene, `app/src/debug/assets/replay/common/`, recorded after full time on 4 Dec 2026. So renders are the same on every run, but **FPL, the leaderboards and news are post-match in every scene** (a `pre` render's top scorers already count the night's goals).

Replay covers the SDP API, CONTENT (`footballapi.pulselive.com`), FPL (`fantasy.premierleague.com`) and the site config; file names come from `Replay.key` (`v2_matches@matchweek=13`, `content_text_EN@pageSize=30&tagNames=News`, `fpl_fixtures@event=13`). Images are never replayed.

On a device, `plbox://debug/replay/<scene>` pins the clock first, drops every cache, reloads every open screen and logs `plbox: scene ready: <scene>` once they have settled; `ci/capture.sh` waits for that line. Stepping back in time (a scene earlier than the last one, or from live data into any scene) also forgets the alert engine's memory and clears the shade, so a rewind never posts "Goal ruled out".

| Scene | State |
|---|---|
| `pre-early` | Match day morning, no line-ups yet |
| `pre` | About 5 minutes before kick-off, line-ups out |
| `live1` | First half in play |
| `ht` | Half-time |
| `live2` | Second half in play |
| `ft` | Just finished |
| `next-morning` | 07:00 the next day (S8): the `ft` payloads with only the clock moved (`"base": "ft"` in its `scene.json`) |

`goal-before` / `goal-after` are captured either side of a goal, if one was scored, for the score-change animation.

Follow Spurs (club 6) to see the followed-club versions.

## Rendering

The Robolectric harness (`app/src/test/java/com/plbox/app/ui/ShotsTest.kt`) renders the real app — `AppShell` with its real view-models — at a start route, with live data or inside a replay scene, to PNG. It is skipped unless `plbox.shots` is set.

```bash
# Today (live data and the "pre" replay) and the TOT v FUL match centre, light and dark:
./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -Dplbox.shots=/tmp/shots \
    -Dplbox.screens=today,match:2645324 -Dplbox.scenes=live,pre -Dplbox.themes=light,dark

# The component gallery (every shared component, every state):
./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -Dplbox.shots=/tmp/shots -Dplbox.screens=gallery

# A followed-club version of one section, light only:
./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -Dplbox.shots=/tmp/shots \
    -Dplbox.screens=club:6:squad -Dplbox.scenes=live1 -Dplbox.themes=light -Dplbox.follow=6
```

| Property | Values | Default |
|---|---|---|
| `plbox.shots` | Output directory (required) | — |
| `plbox.screens` | `today`, `matches`, `matches:<mw>`, `table`, `table:<after mw>`, `stats`, `stats:<board>` (`stats:clubs-xg` for a club board), `news`, `search`, `search:<query>`, `story:<id>`, `alerts`, `gallery`, `match:<id>[:<section>]`, `club:<id>[:<section>]`, `player:<id>` | `today,matches,table,stats,news,alerts,gallery` |
| `plbox.scenes` | `live` (real network and clock) and/or a replay scene (`pre-early`, `pre`, `live1`, `ht`, `live2`, `ft`, `goal-before`, `goal-after`, `next-morning`) | `live` |
| `plbox.themes` | `light`, `dark` | both |
| `plbox.follow` | Club ids to follow, e.g. `6` or `6,54` | none |
| `plbox.height` | Canvas height in dp | 2400 (gallery 13200) |
| `plbox.insets` | Fake system bars: `true` (24 dp status bar, 48 dp navigation bar) or `<top>,<bottom>` in dp | off (zero insets) |
| `plbox.record` | A folder (`$PWD/app/src/debug/assets/replay/common`): fetch and save replay calls nobody recorded instead of failing | off |

With `plbox.insets` the insets are dispatched to the window, so edge-to-edge headers, the bottom bar's inset and the floating toolbar sit where they would on a phone. A mock status bar (clock and three icons) and gesture handle are drawn on top in the icon colours the app asked the window for, so you can check status-bar contrast over every header and the handle over every surface. Use it for anything with a header or a bottom edge:

```bash
./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -Dplbox.shots=/tmp/shots \
    -Dplbox.screens=today,match:2645324,club:6 -Dplbox.scenes=live,pre -Dplbox.insets=true
```

`--tests '*ShotsTest*'` also runs `StatsNewsShotsTest`, which renders only what the shell can't start on: the story reader (`story:<id>[:video|:nested]`) and a typed search (`search:<query>`); ShotsTest leaves those two to it. The Alerts screen with notifications allowed is `AlertsOnShots` (`--tests '*AlertsOnShots*'`), since Robolectric denies the permission to ShotsTest.

Files are named `<screen>[-<scene>][-dark].png`, with `:` in the screen written as `-`: `today.png`, `today-pre-dark.png`, `match-2645324-pre.png`. The canvas is 412 dp wide at xhdpi and tall, so a whole scrolling screen fits in one image; the bottom bar and the section toolbar sit at the bottom of it. A replay scene answers from its own folder, then from the shared `common` snapshot; nothing goes to the network. The shot is taken once no network call or image load has been in flight for 1.5 s. Gradle never skips or caches a run with `plbox.shots` set.

Inside a replay scene the render must not reach the network: a call that neither the scene nor `common` recorded fails the shot (after the PNG is written), with the missing file names. To add them to the snapshot, render the same screens once with `-Dplbox.record=$PWD/app/src/debug/assets/replay/common` (unrecorded calls are then fetched and saved; existing files are never overwritten) and commit the new files.

The PNGs are tall (the gallery is 824 × 26400 px): crop them into pieces about 2400 px high before reading them, for example with Python's PIL. Elevation shadows far down a tall canvas are drawn offset downwards (the light source is at the top of the canvas); that is the harness, not the app.

Check every render against `design.md` and `content.md` before merging.

The emulator (GitHub Actions, triggered by a commit message containing `[emu]`) captures the same screens on a real device image, plus screen recordings of interactions. They are published to the `ci-shots` branch.

## Git

- `main` is always releasable. Work happens on short-lived branches (`feature/<name>`, `fix/<name>`) merged by pull request.
- Commit messages are plain English in the imperative ("Add the points race card").
- Releases are tagged `vX.Y.Z`; the release build's APK is attached to the GitHub release.
