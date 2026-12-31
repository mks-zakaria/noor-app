# Noor for Android

Jetpack Compose version of the iOS app in `../ios`. Same id (`com.zakaria.noor`), texts and prayer-time rules. No account, ads or tracking.

- `core/` prayer times, Ministry of Habous tables, Hijri dates, khatmah. No Android code; unit-tested.
- `data/` bundled texts (`Content`) and saved user data (`AppState`).
- `notify/` adhan and reminders. One alarm at a time; ringing sets the next. Exact alarms need the user's permission (off by default on Android 14+), without it the adhan can be late.
  `Ticker` redraws the widgets and the countdown notification at each prayer; `TasbihTile` is the Quick Settings tile.
- `widget/` home-screen widgets (Glance): next prayer, Ramadan, tasbih, verses.
- `ui/` screens.
- `src/main/assets/` is exported from the iOS sources by `tools/export_texts.swift`. Do not edit by hand.

## Test

    ./gradlew :app:testDebugUnitTest
    ./gradlew :app:connectedDebugAndroidTest    # ERASES the app's data on the device

`PlayThroughTest` uses the app through its screens (`useTheApp`, `extras`) and waits for a real adhan alarm (`adhanRings`).

Always launch the release build too: R8 has broken it twice (crash at launch, widgets showing the wrong content) while the debug build was fine.

## Network

Recitation audio, and map tiles from OpenFreeMap, requested only when the Qibla map is opened.

## Not in this version yet

Release signing (upload key) and the store listing.
