# Google Play Data Safety Draft

Use this for the Google Play build prepared for VK Ads / myTarget rewarded ads.

## Data Collection

Does the app collect or share any of the required user data types?

Answer: Yes, because the app includes an advertising SDK and declares `AD_ID`.

Local-only app data:

- game progress
- settings
- board size
- language
- sound/vibration options
- best score

These are stored only on the user's device through Android SharedPreferences.

Advertising SDK data:

- Device or other IDs: Advertising ID / app identifiers
- App activity: ad interactions and app interaction signals used by the ad SDK
- Diagnostics: crash/performance/SDK diagnostics if collected by the ad SDK
- Approximate location may be inferred by the advertising platform from network signals when ads are requested

Current `vkAdsRewardedSlotId=0` means the app does not request ads yet. Once a real VK Ads slot ID is configured, use the advertising disclosures above.

## Security Practices

- Data encrypted in transit: Yes, for SDK network traffic.
- Data deletion request: local game data can be deleted by clearing app storage or uninstalling the app. Advertising data is controlled by the ad network and platform advertising settings.
- Independent security review: No.

## App Content

- Ads: Yes.
- App access: No restricted access; all functionality is available without account login.
- Target audience: General audience, not specifically directed to children.
- News app: No.
- COVID-19 contact tracing/status app: No.
- Government app: No.
- Financial features: No.
- Health features: No.
