# Noble Numbers Restore Status

Date: 2026-06-23

## Restored In This Folder

- Created a fresh Gradle Android project in `/Users/aleksandr/Documents/Noble Numbers`.
- Rebuilt the main Noble Numbers game as Kotlin/Jetpack Compose source.
- Ported core rules from the recovered APK decompilation.
- Copied recovered visual/audio assets from:
  `/Users/aleksandr/Desktop/Nn/2048/recovered_project/apktool/res`
- Added Gradle wrapper.
- Added local Google Play upload-key signing.
- Prepared VK Ads / myTarget rewarded ads behind `vkAdsRewardedSlotId`.
- Built debug APK and signed release AAB successfully.

## Validation

Commands run successfully:

```bash
./gradlew :app:assembleDebug
./gradlew :app:bundleRelease
```

Verified AAB:

- `app/build/outputs/bundle/release/app-release.aab`
- SHA-256: `d141cd4d12845bb4b70901ce4c460bbc53acf1904f744297fcc6dda52c7c8acc`
- package: `com.al93zv.noblenumbers`
- versionCode: `27`
- versionName: `1.0`
- upload key SHA-256 certificate fingerprint: `48:12:06:C9:EA:64:53:EE:3C:67:65:F4:E4:F2:81:14:63:FA:F1:96:44:1D:96:16:31:DF:09:55:4E:51:E6:73`

## Not Yet Done

- Runtime device/emulator test: no Android device was connected when checked with `adb devices`.
- Exact pixel-perfect recreation of every old Compose screen: original Kotlin sources were not found, so UI was rebuilt from APK assets and recovered behavior.
- VK Ads real rewarded slot ID: not available yet. Current build uses `vkAdsRewardedSlotId=0`, so ad requests are disabled until VK allows creating the placement.
- The myTarget SDK contributes billing client classes transitively, but `com.android.vending.BILLING` permission is removed from the final manifest because the app does not sell in-app products.

## GitHub

- `https://github.com/al93zv-arch/Numble-Numbers` was checked and confirmed as a release-only repository with APK assets, not source code.
- `https://github.com/al93zv-arch/privacy-policy` was updated for the no-ads Google Play build.
- Published privacy policy URL: `https://al93zv-arch.github.io/privacy-policy/`
