# Sankalp

An Android planner for tasks, notes and quiet time. Set a deadline, get a friendly nudge while work remains, and see how your day, week or month went. Tap the panda to play. Open the profile picture on Plan for reports, weather, permissions and settings.

- [What the app does](docs/product.md)
- [Project structure and handoff](docs/handoff.md)
- [Install, build and verify Android](android/docs/README.md)
- [Neon setup and sync](docs/sync.md)

Open `android/app` as the Gradle project. A fresh checkout works offline. Run `./gradlew exportApk` there to create `android/output/Sankalp.apk` locally. Keep a configured APK private because it contains a restricted database login. Git excludes credentials and generated builds. The `mac` folder is reserved for a future client.
