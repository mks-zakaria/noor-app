# Noor: Google Play submission

Package `com.zakaria.noor`, version 1.2.0 (1), account "Tamlo Apps". Texts are in `listing.json`.

| Field | Value |
|---|---|
| Default language | Arabic (ar); translations en-US, fr-FR |
| Type / price / category | App / Free / Lifestyle |
| Icon, banner, screenshots | `icon-512.png`, `feature-<language>.png`, `screenshots-<language>/` |
| Privacy policy | https://mks-zakaria.github.io/noor/privacy.html |
| Contains ads / advertising ID | No / not used |
| App access | All features available without an account |
| Target age | 13-15, 16-17, 18+ |
| News / health / finance / government app | No |

## Data safety

| Data | Collected | Shared | Purpose |
|---|---|---|---|
| Approximate location | Yes, processed ephemerally, optional | No | App functionality |

Why: the town name is looked up by Android's geocoder (Google) from a position rounded to about 1 km, and the
Qibla map loads the tiles around the user from OpenFreeMap. The developer receives nothing. Prayer times and the
compass are computed on the phone. Encrypted in transit: yes. Account creation: none. No ads or analytics.

## Permissions to explain

- `SCHEDULE_EXACT_ALARM`: the adhan must come at the minute of the prayer. The user allows it on Android's own page.
- Location: only while the app is open. There is no background location.

## Content rating (IARC)

Category: reference / utility. No violence, sexual content, bad language, drugs, gambling, user interaction,
location sharing between users, purchases or ads.

## Release

1. `./gradlew :app:bundleRelease` signs with the upload key described by `~/keys/noor-android/keystore.properties`
   (never commit it) and gives `app/build/outputs/bundle/release/app-release.aab`.
2. Turn on Play App Signing, upload to a closed test, 12 testers opted in for 14 days in a row.
3. Apply for production access.

Raise `versionCode` for every upload. `python3 store/make_pictures.py <folder of raw pictures>` rebuilds the pictures.
