# SelfCare

A tiny, native Android app for dietary monitoring and workout tracking.

- **Diet** — log meals with calories and protein, quick-add common foods
  (values are estimates for the stated serving), and track progress against
  a daily calorie goal you can change.
- **Workouts** — log sessions with duration and estimated calories burned,
  with quick-add presets.
- **Summary** — today's eaten / protein / workout / net calories at a glance.
- **History** — switch to "all days" to review or delete older entries,
  with undo.
- Data is stored on-device only (SharedPreferences), excluded from Android
  cloud backup and device transfer. No account, no server. Clearing the
  app's storage or uninstalling deletes the log.

## Tech

- Pure native Android UI: Java + Material 3 components (Material Components
  for Android). No Node.js, no React Native/Flutter, no WebView, no Compose.
- One Activity, programmatic Material UI, minified + resource-shrunk release
  build to keep the APK small.
- Min SDK 26 (Android 8.0), target/compile SDK 34.

## Build (GitHub Actions)

Every push to `main` runs the **Build Android APK** workflow, which builds a
debug APK on GitHub's runners and uploads it as the `SelfCare-Debug-APK`
artifact. Download it from the workflow run page and install it on your phone.
The debug build uses a `.debug` application ID suffix, so it installs
alongside any release build without touching its data.

You can also trigger a build manually from the **Actions** tab
(**Build Android APK → Run workflow**).

## Build locally

Requires JDK 17, the Android SDK (platform 34), and Gradle 8.9:

```sh
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Signing note

Release builds are **not** signed with a throwaway debug key: each CI runner
would generate a different one, which breaks in-place updates and risks the
on-device log. To produce an installable release, supply a stable, backed-up
keystore via environment variables (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS`, `KEY_PASSWORD`) — ideally from GitHub Actions secrets in a
protected release job — and run `gradle assembleRelease`. Never commit a
keystore to the repo.
