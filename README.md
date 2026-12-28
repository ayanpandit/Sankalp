# Sankalp

Sankalp 4.0 (build 6) is an Android planner for tasks, notes and quiet time. Open **Plan** to check deadlines, see your progress and play with the panda. Tap your profile picture for reports and settings.

Start offline without granting permissions. In **Profile → Permissions**, opt in to notifications, exact alarms, app usage tracking or automatic local weather. Daily app limits send reminders. Android’s Digital Wellbeing can pause apps separately on supported phones.

- [React and Vite planner and Gemini service](web/README.md)
- [Private Android admin console](admin/README.md)
- [What the app does](docs/product.md)
- [Project structure and handoff](docs/handoff.md)
- [Install, build and verify Android](android/docs/README.md)
- [Neon setup and sync](docs/sync.md)

Open `android/app` as the Gradle project. A fresh checkout works offline. Run `./gradlew exportApk` there to create `android/output/Sankalp.apk` locally. Keep a configured APK private because it contains a restricted database login. Git excludes credentials and generated builds. The `mac` folder is reserved for a future client.
