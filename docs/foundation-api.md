# Foundation API

The shared navigation, components and helpers every screen is built from. Use these instead of re-inventing components; see docs/conventions.md for rules and render commands.

## Public APIs

### Navigation (`ui/nav/Navigator.kt`)
**`LocalNavigator: AppNavigator`**
- `openMatch(id, section = null, from = null)`
- `openClub(id, section = null, from = null)`
- `openPlayer(id, from = null, hint: PlayerHint? = null)`, where `PlayerHint(clubId: String?, shirt: Int?, name: String?)`
- `openAlerts()`, `openSearch()`
- `openTable(after = null)`, `openMatches(mw = null)`, `openStats(board = null)`
- `openTab(tab)`, `back()`

How the stack behaves:
- Opening a detail that is already on the stack pops back to it rather than pushing a copy.
- `openTab` on the tab that owns the stack pops to its root; at the root it signals a reselect.
- `openTable(after)` / `openMatches(mw)` from inside that tab replace the root.

**`LocalAppActions: AppActions`**
- `setMatchAlerts(match, on)` replaces `toggleBell`. A followed club's match is muted or unmuted; any other match is belled or unbelled.
- `toggleFollow(clubId)`, `setMainClub(clubId)`, `setTheme(ThemePref)`.

**`LocalSettings: Settings`**
- `alertsOn(match)` is what every bell shows.
- `followsEither(match)`.
- `main`: the picked main club if still followed, else the lowest followed id.
- Also `muted`, `belled`, `theme`.

### Shared elements (`ui/nav/Transitions.kt`)
- Every key takes `from`, the origin of the tap, and is null when `from` is null (then nothing flies):
  - `SharedKeys.clubCrest(teamId, from)`
  - `SharedKeys.matchCrest(matchId, home, from)`
  - `SharedKeys.scoreBug(matchId, from)`
  - `SharedKeys.player(playerId, from)`
  - `SharedKeys.newsPhoto(id, from)`
- Modifiers, each with an optional `animatedScope`:
  - `sharedElement(key, animatedScope, clip)`
  - `sharedBounds(key, animatedScope, resize = SharedResize.Scale | Remeasure, clip)`
  - `sharedCrest`, `sharedCutout(key, clip)`, `sharedScoreBug`
  - `aboveSharedElements()`
- Rule: pass the same origin string to components (`sharedFrom =`) and to the navigator (`from =`), and give each list its own origin.
  - Origins used so far: `"today-bar"`, `"today-week"`, `"club-next"`.
  - Destinations read `from` from their route.

### Chrome (`ui/nav/Chrome.kt`)
- **`RootScaffold(title, modifier, subtitle, actions, banner, scroll = rememberRootScroll(), content: (PaddingValues))`**
  - `RootScroll` has `list`, `atTop` and `suspend toTop()`.
  - Root screens follow this pattern: `val scroll = rememberRootScroll(); OnReselect(Tab.X) { scroll.toTop() }`, then use `scroll.list`.
- **`DetailScaffold(...)`**
  ```kotlin
  DetailScaffold(sections, section, header, compactBarFill, compactBar: RowScope.() -> Unit, modifier,
      headerOnColour = true, headerLuminanceLight = true, fab = null, onSectionChange = null,
      page: (DetailSection, PaddingValues))
  ```
  Paging is by key, and the current section survives recreation.
- **`Sections`**
  - Members: `preview`, `lineups`, `live`, `stats`, `commentary`, `overview`, `matches`, `squad`, `news`.
  - `Sections.forMatch(m)`: abandoned gives summary, stats, lineups, commentary.
  - `Sections.club`.
- **Compact bars:**
  - `RowScope.MatchCompactBar(match)`
  - `RowScope.ClubCompactBar(club, fill)`
  - `RowScope.PlayerCompactBar(playerId, name, palette, fill, shirt, personName)`
- **Other:**
  - `SectionToolbar(sections, selected, onSelect, modifier, expanded, fab)`
  - `ImmersiveHeader(modifier, background, content)`
  - `StatusBarIcons(light)`: writes the destination's request; the shell applies it when the destination resumes.
  - `OnReselect(tab) { }`
  - `LocalBottomBarPadding`

### Components (`ui/components`)
- **`ClubCrest`**
  ```kotlin
  ClubCrest(club, size, modifier, plate = Auto, reservePlate, clickable, sharedKey, celebrate,
      contentDescription, sharedFrom)
  ```
  On dark neutral, only crests of 40 dp or less get the Circle plate (`CrestDefaults.resolve(plate, backdrop, dark, size)`).
- **Bells**
  - `BellToggle(on, onToggle, modifier, size = 40.dp, label, onIcon, offIcon, onLongClick, testTag = "bell")`
  - `BellFab(on, onToggle, modifier, label)` for the toolbar's FAB slot.
- **Score bugs and rows**
  - `ScoreBugRow(match, modifier, belled, hangLabel, sharedFrom, moment, label = BugText.label(match), backdrop)`
  - `ScoreBugMini(match, modifier, onClick = null)`: tagged `match-row` when clickable.
  - `ScoreBlock(match, modifier, subline = defaultSubline(match), amplitude, moment, sharedFrom)`
  - `ScoreLineRow(...)`:
    ```kotlin
    ScoreLineRow(match, modifier, shape, container, sharedFrom = null, tag = null,
        subLine = BugText.subLine(match), subLineColor, dimmed = state == Postponed, onClick = null)
    ```
- **`rememberGoalMoment(match, armed = true)`:** pass `armed = match.isLive` on headers.
- **`BugText`:** `label`, `subLine`, `spoken`, `time`.
- **Live and status**
  - `LiveChip(minute, modifier, stopped = false)`, `StatusChip`, `LiveDot`
  - `LiveProgress(match, modifier, color, trackColor, amplitude)`
- **Panels**
  - `ClubPanel(palette, modifier, shape, fill, onFill, stripes, watermark, stroke = true, content)`
  - `InkPanel`
  - `LowerThirdPlate(text, ring, modifier, value, glyph)`
  - `PlayerCutoutPanel(..., sharedFrom, clubId)`
- **Players**
  - `PlayerCutout(playerId, size, modifier, name, shirt, halo, clickable, sharedFrom, sharedKey, contentDescription, clubId)`
  - `PlayerAvatar(playerId, size, palette, modifier, shirt, name, clickable, sharedFrom, sharedKey, contentDescription, clubId)`
- **Text, news and form**
  - `AutoName(text, modifier, style, min, color, fontWeight, textAlign, maxLines = 1)`
  - `NewsImage(url, modifier, aspect, shape, contentDescription, requestWidth, sharedKey)`
  - `FormPills(results, modifier, size)`
- **Stats**
  - `StatRow`, `StatBar`, `CountUpNumber`, `MomentumBars`
  - `rememberReveal(delayMs, key): State<Float>`: read `.value` in the draw phase.
- **States**
  - `Skeleton`, `SkeletonLine`, `Modifier.skeletonPulse()` (one shared phase through `LocalSkeletonPhase`)
  - `ErrorCard(message, onRetry)`, `EmptyState(icon, text, modifier, actionLabel, onAction)`, `StaleBanner`
- **Colours (`ClubColors`):** `dataPair(home, away, surface, dark, fallback)` now requires `distinct()`: ΔE at least 25, and either ΔE at least 40, ΔL* at least 20, or contrast at least 1.5.

## Stub signatures to fill
- Detail screens:
  - `MatchScreen(matchId: String, section: String?, from: String? = null)`: already wired with the header, BellFab and compact bar.
  - `ClubScreen(teamId: String, section: String?, from: String? = null)`
  - `PlayerScreen(playerId: String, from: String? = null, hint: PlayerHint? = null)`: the hint fills the header before data loads.
- Root screens:
  - `TodayScreen()`: has `internal todaySubtitle(matchweek, live)`.
  - `MatchesScreen(matchweek: Int?)`, `TableScreen(after: Int?)`, `StatsScreen(board: String?)`, `NewsScreen()`.
- Each section of the Match centre and the Club page has its own file under `ui/match/` and `ui/club/`.

## Render commands
These are documented under "Rendering" in docs/conventions.md.
```bash
./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -Dplbox.shots=/tmp/shots -Dplbox.screens=gallery
./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -Dplbox.shots=/tmp/shots \
    -Dplbox.screens=today,match:2645324,club:6 -Dplbox.scenes=live,pre -Dplbox.insets=true
```
- New `plbox.insets` property:
  - `true` gives a 24 dp status bar and a 48 dp navigation bar; `<top>,<bottom>` sets them in dp.
  - Mock status-bar icons and a gesture handle are drawn in the colours the app asked for.
- The gallery canvas is now 13200 dp, because the old 10400 cut off the Chrome, AutoName and NewsImage sections.
- PNGs are tall: crop them to about 2400 px before reading.

## Tests added
- `ShellNavigatorTest`: 8 tests on a real NavHost.
- `SettingsTest`: 5 tests.
- `ClubColorsTest`: 2 new, including TOT/FUL and AVL/CHE in light and dark.
- `PlMappersTest`: 2 new, for abandoned and suspended.

## Known limitations
- The PL API strings for abandoned and suspended matches are guessed: the mapper matches "abandon" or "suspend" in `period` or `resultType`. There is no recorded payload yet (content.md §14).
- On a tall canvas, elevation shadows are drawn far below their element (the FAB in the gallery). That is the harness, not the app.
- On dark neutral surfaces, crests larger than 40 dp have no plate, as the spec says. Spurs, Newcastle and Fulham are then nearly invisible; the spec only uses them on colour or ink.
- A replay scene answers its own calls as they were at that moment; everything else comes from the shared `common` snapshot recorded after full time on 4 Dec 2026. For example, the Club page's next match, FPL and the leaderboards read as after the match in every scene.
- README no longer mentions ESPN.
