<p align="center">
  <img src="docs/assets/banner.png" alt="ninety: the Premier League, live, on Android" width="100%">
</p>

<p align="center">
  <a href="https://github.com/boxcreate/ninety/releases/latest/download/ninety.apk"><img alt="Download APK" src="https://img.shields.io/badge/Download-APK-D8FF45?style=for-the-badge&logo=android&logoColor=160A33&labelColor=160A33"></a>
  <a href="https://github.com/boxcreate/ninety/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/boxcreate/ninety?style=for-the-badge&color=5A2BD6&labelColor=160A33"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-D8FF45?style=for-the-badge&labelColor=160A33">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.5-5A2BD6?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=160A33">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack_Compose-Material_3_Expressive-5A2BD6?style=for-the-badge&logo=jetpackcompose&logoColor=white&labelColor=160A33">
</p>

**ninety** is a Premier League app for Android. Live scores, a full match centre, the table and alerts for the
clubs you follow, in club colours, with the live score pinned to the status bar on Android 16.

No account, no ads, no backend. Data comes straight from the Premier League's public API, with optional open
sources for ratings, injuries, TV listings and weather.

## Download

**[Download ninety.apk](https://github.com/boxcreate/ninety/releases/latest/download/ninety.apk)** (latest release) · [All releases](https://github.com/boxcreate/ninety/releases)

1. Open the APK on your phone and allow installs from the app you opened it with.
2. Open ninety, tap the settings gear and pick your clubs.
3. Allow notifications. On Android 16, allow the live score to pin to the status bar and lock screen.
4. Under **Will alerts arrive?**, fix anything listed (exact alarms, battery, and Autostart on Xiaomi phones) so
   alerts reach you with the app closed.

Requires Android 12 or later.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/assets/screens/today.png" width="200" alt="Today"><br><sub><b>Today</b></sub></td>
    <td align="center"><img src="docs/assets/screens/matches.png" width="200" alt="Matches"><br><sub><b>Matches</b></sub></td>
    <td align="center"><img src="docs/assets/screens/match-centre.png" width="200" alt="Match centre"><br><sub><b>Match centre</b></sub></td>
    <td align="center"><img src="docs/assets/screens/line-ups.png" width="200" alt="Line-ups"><br><sub><b>Line-ups</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screens/table.png" width="200" alt="Table"><br><sub><b>Table</b></sub></td>
    <td align="center"><img src="docs/assets/screens/club.png" width="200" alt="Club"><br><sub><b>Club</b></sub></td>
    <td align="center"><img src="docs/assets/screens/news.png" width="200" alt="News"><br><sub><b>News</b></sub></td>
    <td align="center"><img src="docs/assets/screens/settings.png" width="200" alt="Settings"><br><sub><b>Settings</b></sub></td>
  </tr>
</table>

## Features

| | |
|---|---|
| **Today** | Your club's next match or live game first, then your other clubs, must-watch games, today's fixtures, news and the table as it stands. |
| **Match centre** | Key events, momentum, stats with a shot map, line-ups on a pitch with live ratings, commentary, what the result means for the table, and the venue. |
| **Matches** | Every matchweek, day by day, with derbies and top-four clashes leading each day. |
| **Table** | The live table with form and moves, player and club stats, a points race and a time machine for any past matchweek. |
| **Clubs and players** | Club pages with form, squad, availability and season numbers; player pages with season stats and recent matches. |
| **News** | Premier League news and video, your clubs first, with in-app video playback. |
| **Alerts** | Line-ups, kick-off, goals, red cards, half-time and full time: one notification per match, in its club colours. |
| **Live Update** | On Android 16 the score pins to the status bar and lock screen (with both clubs' crests on Xiaomi phones) and a progress bar that marks every goal and red card. |

## How alerts work

- A background job looks ten days ahead and sets an exact alarm shortly before each match you follow or have
  belled, with a backstop a minute after kick-off.
- The alarm starts a foreground service that polls the Premier League API every 30 seconds while the match is on,
  posts each event and keeps the live score pinned. A watchdog alarm restarts it if the system stops it.
- The service stops once every watched match has finished. Events are keyed, so nothing alerts twice, even after
  a restart.

The API can trail the TV by up to a minute.

## Built with

Kotlin · Jetpack Compose · Material 3 Expressive · Navigation with shared-element transitions · OkHttp ·
kotlinx.serialization · Coil · Media3 · WorkManager · DataStore · Android 16 Live Updates
(`Notification.ProgressStyle`).

## Build from source

You need JDK 21 and the Android SDK with platform `android-37.2`.

```bash
./gradlew :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`.

```bash
./gradlew :app:testDebugUnitTest
```

Parser tests run against recorded Premier League responses in `app/src/test/resources`. `ShotsTest` renders the
real app to PNG (live data or a recorded replay scene) when you pass `-Dplbox.shots=<dir>`; see "Rendering" in
[docs/conventions.md](docs/conventions.md).

## Documentation

| Document | What it covers |
|---|---|
| [content.md](docs/content.md) | What each screen shows, where and in which order, for every match state |
| [design.md](docs/design.md) | Visual language, components and screen layouts |
| [api.md](docs/api.md) | The Premier League API endpoints the app uses |
| [sources.md](docs/sources.md) | Optional open data sources |
| [conventions.md](docs/conventions.md) | Package layout, deep links, replay scenes, rendering and Git |
| [foundation-api.md](docs/foundation-api.md) | Shared navigation, components and helpers |

## Notes

- ninety is an independent project and is not affiliated with or endorsed by the Premier League or any club.
  Club names, crests, player photos and the Premier League name belong to their owners; crests and photos are
  loaded from the Premier League's CDN at runtime and are not bundled.
- Google Sans Flex and Archivo are included under the SIL Open Font License.

## License

Source-available under the [PolyForm Strict License 1.0.0](LICENSE): noncommercial use only, no redistribution or
derivative works.

<p align="center"><sub>A <a href="https://aswin.cx/boxcreate">box.create</a> project</sub></p>
