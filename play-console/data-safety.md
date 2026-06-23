# Google Play Data Safety Draft

Use this for the current no-ads Google Play build.

## Data Collection

Does the app collect or share any of the required user data types?

Answer: No.

Reason: game progress, settings, board size, language, sound/vibration options, and best score are stored only on the user's device through Android SharedPreferences. The app has no `INTERNET` permission and does not transmit user data off device.

## Security Practices

- Data encrypted in transit: Not applicable, no user data is transmitted.
- Data deletion request: Not applicable, no server-side user data is stored. Users can delete local data by clearing app storage or uninstalling the app.
- Independent security review: No.

## App Content

- Ads: No.
- App access: No restricted access; all functionality is available without account login.
- Target audience: General audience, not specifically directed to children.
- News app: No.
- COVID-19 contact tracing/status app: No.
- Government app: No.
- Financial features: No.
- Health features: No.
