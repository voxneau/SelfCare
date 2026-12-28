# SelfCare

A tiny, native Android app for dietary monitoring and workout tracking.

- **Diet** — log meals with calories and protein, quick-add common foods,
  and track progress against a daily calorie goal you can change.
- **Workouts** — log sessions with duration and calories burned, with
  quick-add presets.
- **Summary** — today's eaten / protein / workout / net calories at a glance.
- Data is stored on-device only (SharedPreferences). No account, no server.

## Tech

- Pure native Android UI: Java + Material 3 components (Material Components
  for Android). No Node.js, no React Native/Flutter, no WebView, no Compose.
- One Activity, programmatic Material UI, minified + resource-shrunk release
  build to keep the APK small.
- Min SDK 26 (Android 8.0), target/compile SDK 34.

## Build (GitHub Actions)

Every push to `main` runs the **Build Android APK** workflow, which builds
the app on GitHub's runners and uploads the result as the `SelfCare-APK`
artifact. Download it from the workflow run page and install it on your phone.

You can also trigger a build manually from the **Actions** tab
(**Build Android APK → Run workflow**).

## Build locally

Requires JDK 17, the Android SDK (platform 34), and Gradle 8.9:

```sh
gradle assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

## Signing note

The release build is signed with the debug key so the Actions artifact can be
installed directly for personal use. Before publishing anywhere, generate a
real release keystore, keep it out of the repo, and wire it up via GitHub
Actions secrets.
