# Google Play Release Notes

## Current Status

The project builds a release Android App Bundle:

```bash
./gradlew :app:bundleRelease
```

Current verified output:

- Path: `app/build/outputs/bundle/release/app-release.aab`
- Package: `com.al93zv.noblenumbers`
- Version: `1.0`
- Version code: `27`
- Target SDK: `36`
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID`, `VIBRATE`, plus AndroidX/internal SDK permissions
- Ads SDK: VK Ads / myTarget SDK `com.my.target:mytarget-sdk:5.47.1`
- Current rewarded slot ID: `0`, so ads are prepared but not requested yet

The generated AAB is signed with the local upload key at:

- `/Users/aleksandr/Documents/NobleNumbersKeys/noble-numbers-upload.p12`

## Before Uploading To Google Play

1. Confirm the package name in `app/build.gradle.kts`.
   Google Play package names are unique and permanent after app creation.

2. Back up the upload keystore and `keystore.properties`.
   If this key is lost after the first upload, future updates will require Google Play upload-key reset.

3. Upload the signed AAB in Play Console.

4. New apps and updates currently need target API level 35 or higher; this project targets 36.

5. Complete Play Console declarations:
   app access, ads status, content rating, target audience, data safety, privacy policy if required, store listing, screenshots, and closed testing if the account requires it.

## Google Play Variant Decisions

This restored Play build includes VK Ads SDK preparation, but still does not include:

- GitHub/RuStore self-update flow
- `REQUEST_INSTALL_PACKAGES`

When VK Ads allows creating the rewarded placement, set `vkAdsRewardedSlotId` in `gradle.properties` and rebuild. No code changes should be needed for the Shuffle rewarded flow.

## Current Suggested Play Console Answers

- Ads: Yes, the app contains or is prepared to contain ads.
- App access: All functionality is available without login.
- Data Safety: game progress and settings are stored locally. VK Ads SDK may process advertising identifiers, device/app information, diagnostics, and ad interaction data for advertising, fraud prevention, and measurement once ad loading is enabled.
- Privacy policy URL: `https://al93zv-arch.github.io/privacy-policy/`
- Target audience: general audience, not specifically directed to children.
- Category: Game / Puzzle.
