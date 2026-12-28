# Sankalp Admin

This private Android console loads the [server’s admin interface](../web/README.md) in a restricted WebView. It needs a running server. The APK contains no database password, Gemini key or admin token. Screenshots are disabled.

## Connect

Start the server on the Mac. For a USB-connected development phone, run `adb reverse tcp:4180 tcp:4180` and accept the default loopback address in Admin. Otherwise enter the HTTPS origin of your own trusted deployment. Never enter the token into an unfamiliar server. The console remembers the server address. Use the root `.env` value of `ADMIN_TOKEN` to unlock it. Sign out to clear the in-memory token. To revoke access change the token and restart the server.

Search by account ID or name. Select a profile to manage tasks, notes, quiet time and reminders. Settings lets you rename the profile, reset its password or delete it by typing its name. Reset revokes all cloud sessions. On Android use **Sign in again** if sync pauses. Deletion cascades to sessions. Offline copies, device settings, exported images and provider backups are outside the cloud database.

**Database & Gemini** shows the connected host and model. Enter a replacement owner URL for an already provisioned Neon database, model or key. Blank secret fields preserve current values. **Test and apply** requires a working database and a successful Gemini batch. Overrides persist in the ignored, mode-600 `web/.runtime.json`. To restore the root environment configuration, stop the service, move the override file to a private backup and restart. Switching databases changes the service and Admin. It does not migrate accounts or redirect an existing Android build. Rebuild Android with the corresponding restricted client login.

## Build

Set ANDROID_HOME to your Android SDK. From the repository root run `android/app/gradlew -p admin/app exportApk`. The private build uses the local debug signing key and writes `admin/output/Sankalp-Admin.apk`. Keep both APKs out of Git.
