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
- Version code: `26`
- Target SDK: `36`
- Permissions: `VIBRATE` plus AndroidX internal receiver permission
- Ads SDK: none
- Internet permission: none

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

This restored Play build does not include:

- GitHub/RuStore self-update flow
- `REQUEST_INSTALL_PACKAGES`
- `INTERNET`
- myTarget rewarded ads

That keeps the first Play upload simpler. If monetized ads are needed, add a Google Play compliant ad SDK and update Data Safety/Ads declarations before release.

## Current Suggested Play Console Answers

- Ads: No, the app does not contain ads.
- App access: All functionality is available without login.
- Data Safety: No user data is collected or shared. Game progress and settings are stored only on device.
- Privacy policy URL: `https://al93zv-arch.github.io/privacy-policy/`
- Target audience: general audience, not specifically directed to children.
- Category: Game / Puzzle.
