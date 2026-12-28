# Sankalp product guide

Sankalp helps you decide what to finish, notice when you are drifting, and take a break without losing track of time. It works offline on Android 8 and newer. The Mac client is reserved for later.

## First launch

Tap **Start**. Shuffle the animal name and portrait if you like. With a configured database, choose a password to create a cloud profile. Save your ID from **Profile** and keep your password for another device. There is no email or password recovery. This phone opens directly next time. Anyone with access to the unlocked phone can open the planner.

**Use offline for now** starts a local profile. You can connect it later from Profile. Restoring another profile replaces the local plan after confirmation.

You can start planning without granting access. Tap your picture at the top right of any tab, then **Permissions**. Turn on only the features you want. Android confirms each request and Sankalp checks the result on return.

## Everyday use

| Where | What to do |
| --- | --- |
| Plan | Tap **New task**. Enter a title, optionally a description, and choose **In 24 hours** or **Set date & time**. The default starts when you save. Each task has its own elapsed time, deadline and status. |
| Notes | Tap **New note** for each thought. A title or body is sufficient. Search either field, tap a card to edit, or use its trash button to delete with confirmation. |
| Quiet | Choose Sleep, Riding or Other. Enter a duration or a date and end time. Review the calculated end, then start. End early to cancel. |
| Profile → Reports | Select Day, Week or Month. Browse earlier periods, expand completed tasks, compare selected apps and preview a report image. |
| Profile | Tap your picture at the top right of any tab to manage your account, settings and reports. |
| Profile → Permissions | Manage notifications, exact alarms, Usage Access and approximate location. |

The floating bar at the bottom switches between Plan, Notes and Quiet. With [approximate location enabled](../android/docs/permissions.md), Plan fetches local weather automatically while visible. The full-screen landscape changes with daylight, rain, snow, fog, wind and other conditions. The weather card shows the area and temperature. **Enable weather** opens Permissions. Without a location, the meadow is decorative.

Play with the panda on the welcome screen, Plan, Notes, Quiet, sound picker, Reports or report preview. Tap to cycle through six tricks. Double-tap to see it jump or juggle oranges, hold for a hug, or swipe left or right for a cartwheel. If you have a panda avatar, you can play with it too. A single tap on the top-right picture always opens Profile.

Tap **About app** in Profile to read the origin story. Tap the row six times to reveal Developer. A counter appears from the second tap. The unlock persists on this installation.

Plan starts with all tasks, unfinished first and ordered by deadline. Tap a date to filter by deadline. Tap it again, use **Show all tasks**, or reselect Plan to clear the filter and scroll to the top. Tap the date heading for more dates. The circle completes or reopens a task. Tap the card to edit or delete it. Progress counts each task once. Elapsed time measures time since posting, including breaks.

## Three different kinds of attention

- **Profile → Notifications** controls task check-ins. The default is hourly. Choose a preset or type a number of minutes. By default, check-ins include unfinished tasks due within 24 hours. Under **Reminder windows**, choose a specific task to change that lead time. The notification gives elapsed time, time left and a friendly jab at procrastination. Overdue tasks stay on Plan.
- **Profile → Alarms** controls whether Quiet ends with a repeating alarm. Quiet pauses task and app alerts from Sankalp. Other apps and phone settings are unaffected. Alarm and notification clips are independent. Each lets you pick, trim and preview an MP3. See [sound controls](../android/docs/audio.md).
- **Profile → App controls** lets you set a daily limit, reminder interval and alert hours for each selected app. Enable Usage Access for totals and Notifications for reminders. You can turn alerts off and keep an app in Reports. Extra minutes apply only today. To have Android pause an app, use **Android app timer** on its card and set a separate timer in Digital Wellbeing, if available. [Sankalp’s reminders and extensions](../android/docs/app-controls.md) leave that timer unchanged.

## Reading and sharing reports

The [report guide](../android/docs/reports.md) explains which tasks count, calendar boundaries and Android’s history limits. Sankalp measures foreground time in the apps you select. You decide how much of that was a distraction. There is no estimate of work time from the time between posting and finishing a task.

**Save or share report** previews a PNG. Hide app names if you prefer, then download it or choose an app from the Android Sharesheet. Task titles, descriptions, notes and profile details stay out of the image. Sharing is always initiated by you.

## Data boundaries

[Neon sync](sync.md) is optional. Tasks, notes, quiet end time and task reminder preferences travel together. Selected apps, usage, audio, alarm preferences, API keys and generated images stay on the device unless you share an image. Gemini gets a generic request for short jokes. Built-in lines work without a key. The planner is readable by the database owner.

**Profile → Developer → Reset DB** clears the current planner, usage rules, saved usage, private report cache and sound choices. A connected account must first accept the reset in the cloud. The profile, Gemini key, original music, downloaded files and Android’s own usage records remain.

**Profile → Delete account** asks for confirmation. A connected profile is deleted from the active database with its planner and all sessions. An offline profile is removed from this phone only. Deletion also clears device preferences, saved keys, sounds, weather, app rules, extensions and the report cache. It cannot recall exports, clear other installations’ local files or remove provider backups. See [deletion details](sync.md).
