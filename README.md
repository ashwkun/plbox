# plbox

A personal Premier League tracker for Android: today's matches, fixtures, the table, a match centre with
stats and line-ups, and alerts for the clubs you follow, including a pinned live score (an Android 16
Live Update).

Built with Kotlin, Jetpack Compose and Material 3 Expressive. Data comes from the Premier League's own
public API (the one premierleague.com uses; see `docs/api.md`), plus optional open sources such as Fantasy
Premier League injury news (`docs/sources.md`); there is no backend.

## Install on your phone

1. Get `plbox.apk` (a release build signed with the debug key) onto the phone.
2. Open it and allow "Install unknown apps" for whichever app you opened it from.
3. Open plbox, go to **Alerts**, pick your club and allow notifications.
4. On Android 16, tap **Allow** under Live Update to let the score pin to the status bar and lock screen.

Build it yourself:

```bash
./gradlew :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. You need JDK 21 and the Android SDK with platform
`android-37.2`.

## How alerts work

- A background job looks ten days ahead and sets an exact alarm shortly before each match you follow
  (or have belled).
- The alarm starts a foreground service that polls the Premier League API every 30 seconds while the match is on. It
  posts goals, red cards, kick-off, half-time and full-time, and keeps the live score pinned.
- The service stops itself once every watched match has finished. Event keys are stored so nothing
  alerts twice, even if Android restarts the app.

The API can trail the TV by up to a minute.

## Tests

```bash
./gradlew :app:testDebugUnitTest
```

Parser tests run against recorded Premier League responses in `app/src/test/resources`. `ShotsTest`
renders the real app to PNG (live data or a recorded replay scene) and only runs when you pass
`-Dplbox.shots=<dir>`; see "Rendering" in `docs/conventions.md`.

## Notes

- Personal use only. Club names, crests, player photos and the Premier League name belong to their owners;
  crests and photos are loaded from the Premier League's CDN at runtime and are not bundled.
- Google Sans Flex is included under the SIL Open Font License.
