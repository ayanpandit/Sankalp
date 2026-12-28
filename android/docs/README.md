# Android guide

## Install the personal build

Copy **Sankalp 3.1 (build 5)** from `android/output/Sankalp.apk` to a phone running Android 8.0 or newer. Open the file and follow Android’s installer. To update an existing installation in place, use the same signing key.

[Google’s Play Protect guidance for India](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/) explains why declaring an Accessibility service can trigger an installation block before a user grants access. Version 3.1 removes that service. Play Protect still evaluates the APK. If Android blocks installation, keep protection enabled and check the exact message against [Google’s warning and appeal guide](https://developers.google.com/android/play-protect/warning-dev-guidance).

## First launch

Tap **Start** and choose **Use offline for now** or create a cloud profile if configured. Save your cloud ID and password for recovery. Tap the top-right profile picture to find reports and settings. Tap **About app** six times to reveal Developer.

- Start with tasks and notes without granting permissions. Use **Profile → Permissions** when you want notifications, exact alarms, automatic local weather or selected-app usage. Android confirms access.
- Set check-ins in **Profile → Notifications** and wake-ups in **Profile → Alarms**. Test a one-minute alarm with the phone locked before relying on it for sleep. See the [physical device checklist](alarms.md).
- In [App controls](app-controls.md), set limit reminders or extend today’s allowance. To have Android pause an app, use **Android app timer** to set a separate timer in Digital Wellbeing on supported phones.

## Build from a checkout

Open `android/app` as the Gradle root. Use JDK 17 or 21, Android SDK platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` or create an ignored `android/app/local.properties` containing `sdk.dir=/absolute/path/to/Android/sdk`.

For a cloud-enabled build, follow [Neon setup](../../docs/sync.md) first. With no generated client properties the build starts in local mode. A working configured URL can be added under Profile → Developer. The Gradle script reads only the restricted client properties. Never put the owner URL in this file.

From the repository root run

```sh
cd android/app
./gradlew testDebugUnitTest lintDebug exportApk
```

The wrapper pins Gradle 8.13 and checks the distribution hash. First build and test runs need the network to populate Gradle and Robolectric caches. The debug JVM tests include actual Compose screen interactions using Robolectric. Local renderings appear in `build/screenshots`, test reports in `build/reports/tests` and lint output in `build/reports`. They do not verify hardware audio, manufacturer battery controls or Android Keystore behavior on your device.

`exportApk` builds the optimized, resource-shrunk `personal` variant and replaces `../output/Sankalp.apk`. It uses this machine’s debug keystore for private installation. Keep that key if you want to install later updates over the same app. Changing signing keys generally requires uninstalling the previous app, which erases local data. Save your account ID and verify sync first. The configured APK contains a limited SQL login. Keep it private and out of Git.

## Development map

- [Whole project](../../docs/handoff.md) and [product behavior](../../docs/product.md)
- [Local storage, dates and time calculations](data.md)
- [Permissions and automatic weather](permissions.md)
- [Scheduler, wake-up behavior and phone checks](alarms.md)
- [MP3 clips, previews and audio troubleshooting](audio.md)
- [Gemini key setup and offline quotes](quotes.md)
- [App selection, usage limits and alert hours](app-controls.md)
- [Report calculations, PNG download and sharing](reports.md)
- [Database setup, access limits and cross-client protocol](../../docs/sync.md)

The app uses Nunito under its [SIL Open Font License](Nunito-LICENSE.txt), custom vector avatars and original illustrated scenes. The illustrations are bundled locally for offline use.
