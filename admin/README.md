# Sankalp Admin

This private Android console loads the [server’s admin interface](../web/README.md) in a restricted WebView. It needs a running server. The APK contains no database password, Gemini key or admin token. Screenshots are disabled.

## Connect

1. On a trusted network, set `ADMIN_LAN=1` in the root `.env`. Follow [web setup](../web/README.md) and run `npm start` from `web`. Keep the Mac awake and the server running.
2. Connect the phone to the same Wi-Fi. Install the private APK built on this Mac. Check that the address matches the HTTPS address printed after **Admin** and tap **Open secure console**. Enter the root `.env` value of `ADMIN_TOKEN` only on your trusted server. Sign out to clear it from memory. Rotate it by editing the environment and restarting.
3. If the Mac changes networks, restart the service and replace the address in the app. The app remembers successful connections. Allow incoming Node connections on the Mac firewall for the trusted network. Guest Wi-Fi may block connections between devices. Check that Android System WebView is current.
4. For USB debugging only, use `adb reverse tcp:4180 tcp:4180` and enter `http://127.0.0.1:4180`. Without port forwarding this address refers to the phone. A trusted hosted HTTPS origin also works.

The build and server share a private certificate authority in `web/.lan`. Keep that folder private. Only the public CA certificate is packaged. Rebuild and reinstall Admin if the CA changes. No phone-wide certificate installation is needed. Restart the service before its 90-day server certificate expires to renew it.

Search by account ID or name. Select a profile to manage tasks, notes, quiet time and reminders. Settings lets you rename the profile, reset its password or delete it by typing its name. Reset revokes all cloud sessions. On Android use **Sign in again** if sync pauses. Deletion cascades to sessions. Offline copies, device settings, exported images and provider backups are outside the cloud database.

**Database & Gemini** shows the connected host and model. Enter a replacement owner URL for an already provisioned Neon database, model or key. Blank secret fields preserve current values. **Test and apply** requires a working database and a successful Gemini batch. Overrides persist in the ignored, mode-600 `web/.runtime.json`. To restore the root environment configuration, stop the service, move the override file to a private backup and restart. Switching databases changes the service and Admin. It does not migrate accounts or redirect an existing Android build. Rebuild Android with the corresponding restricted client login.

## Build

Install Node 24 and OpenSSL on the server machine. Set ANDROID_HOME to your Android SDK. From the repository root run `android/app/gradlew -p admin/app exportApk`. The private build uses the local debug signing key and writes `admin/output/Sankalp-Admin.apk`. Keep both APKs out of Git.
