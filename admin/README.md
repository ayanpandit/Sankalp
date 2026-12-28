# Sankalp Admin 2.0

Install the private APK and enter your Admin password. Both Android apps use Neon over HTTPS with any internet connection. No Mac, IP entry, USB or local server is needed to manage accounts. Keep Android System WebView current.

Search by ID or name to edit a profile’s plan, notes, quiet time and reminders. Settings lets you rename the profile, revoke sessions by resetting its password or delete it by typing its name. Cloud deletion cannot erase offline devices or exported files.

## Access and security

The APK bundles the React console. It derives a database credential from the typed password with PBKDF2-HMAC-SHA256, 600,000 iterations and a public per-installation salt. Neon verifies the credential. The dedicated role can execute `sankalp.mobile_manage` without direct table access. Treat this password as full administrative access. Use a long, unique password and protect the device. There is no second factor.

Sign out when finished. The console locks when Android stops the activity or after five minutes without a tap or keypress. Screenshots, cleartext HTTP, backups, autofill and external navigation are disabled. The separate browser admin token stays on the server.

## Provision and build

1. Complete [Neon setup](../docs/sync.md), then run `npm ci` inside `web` with Node 24. Set ANDROID_HOME to the Android SDK.
2. Create a private, mode-600 `admin/app/.env` with ADMIN_PASSWORD and ADMIN_SALT. Use a password manager for the password and `openssl rand -hex 32` for the salt. Keep the root DATABASE_URL pointed at the intended Neon project.
3. From the repository root run `node admin/cloud/provision.mjs`. It provisions the restricted login and management function and generates the local settings encryption key if absent. Back up both private files securely.
4. Run `android/app/gradlew -p admin/app lintRelease exportApk`. Install `admin/output/Sankalp-Admin.apk`. The private build uses the local debug signing key for compatibility with existing installations. Never distribute it publicly.
5. To rotate the password, update only ADMIN_PASSWORD and rerun provisioning. Changing the salt, settings key or database endpoint also requires rebuilding and reinstalling Admin.

## Database and Gemini

The app encrypts service settings with AES-GCM and wraps the key using RSA-OAEP. Only the public key ships in the APK. The web service checks queued changes at startup and once per minute while running. It uses the private `admin/app/settings.key`, validates Neon and Gemini and stores accepted overrides in private `web/.runtime.json`. Refresh Accounts to check the result. Blank secrets preserve existing values.

Changing the service database does not migrate data or redirect installed apps. Provision and rebuild both clients for a new database. Browser-only Admin uses the separate web token and can apply settings directly.
