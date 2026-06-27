# Noble Numbers

Recovered Android/Kotlin project for the Noble Numbers puzzle game.

## What Was Recovered

- Native Android project using Kotlin and Jetpack Compose.
- Core 2048-style game rules from the recovered APK:
  - board sizes: 4x4, 5x5, 8x8
  - default board: 5x5
  - target tile: 64
  - frozen mode after reaching the target
  - frozen tiles last 3 moves
  - up to 3 shuffles after game over
- PNG, launcher icons, and sound assets from the recovered APK.
- Google Play oriented manifest without GitHub APK updater permissions.
- VK Ads / myTarget rewarded-ad integration prepared behind `vkAdsRewardedSlotId`.
- Release signing through local `keystore.properties` that is ignored by Git.

## Build

```bash
./gradlew :app:assembleDebug
./gradlew :app:bundleRelease
```

Generated files:

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release AAB: `app/build/outputs/bundle/release/app-release.aab`

If `keystore.properties` exists, `bundleRelease` produces a signed AAB for Google Play upload.

## VK Ads

The project is prepared for VK Ads rewarded video on the Game Over Shuffle action.

Current default:

```properties
vkAdsRewardedSlotId=0
```

With `0`, the app does not request ads and Shuffle remains available without an ad. After VK Ads allows creating the placement, replace `0` with the real rewarded slot ID and rebuild the release AAB.

## Current Android Identity

- `applicationId`: `com.al93zv.noblenumbers`
- `versionCode`: `27`
- `versionName`: `1.0`
- `targetSdk`: `36`

The old recovered APK used `com.example.noblenumbers` and `versionCode=11`. For a new Google Play listing, the package name is permanent, so confirm the current `applicationId` before the first upload.

## Release Key

The Google Play upload key is stored outside the repository:

- `/Users/aleksandr/Documents/NobleNumbersKeys/noble-numbers-upload.p12`

The local signing properties are in `keystore.properties`, which is intentionally ignored by Git. Back up both files securely before uploading the first release.
