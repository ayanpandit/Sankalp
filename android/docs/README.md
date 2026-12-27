# Android guide

## Install the personal build

Copy `android/output/Sankalp.apk` to your Android 8.0 or newer phone, open it and allow installation from the app you used to open the file if prompted. With an authorized USB debugging device, you can also run `adb install -r android/output/Sankalp.apk` from the repository root.

For an update, install over the existing app with the same signing key. Keep your data in place. For a first launch, open Sankalp, tap **Start** and choose a password, or choose offline mode. Tap the top-right picture on Plan to open Profile. Keep a copy of your account ID for recovery. Open **Profile → Notifications** for check-ins and **Profile → Alarms** for timed wake-ups. Use **Profile → Permissions** for notification and alarm access, weather location, usage history and optional blocking. Tap **About app** six times in Profile to reveal Developer. Before relying on the app for sleep, try a one-minute alarm with the phone locked. Follow the [physical device checklist](alarms.md).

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
- [Permissions, weather location and interactive scenes](permissions.md)
- [Scheduler, wake-up behavior and phone checks](alarms.md)
- [MP3 clips, previews and audio troubleshooting](audio.md)
- [Gemini key setup and offline quotes](quotes.md)
- [App selection, usage limits and alert hours](app-controls.md)
- [Report calculations, PNG download and sharing](reports.md)
- [Database setup, access limits and cross-client protocol](../../docs/sync.md)

The app uses Nunito under its [SIL Open Font License](Nunito-LICENSE.txt), custom vector avatars and original illustrated scenes. The illustrations are bundled locally for offline use.
