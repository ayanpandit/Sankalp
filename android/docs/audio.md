# Alarms and notification sounds

Use **Profile → Alarms** to turn **Ring at the end** on or off for this phone. It starts on. The switch also applies to a pause already in progress. Manage access in **Profile → Permissions** and check the phone’s alarm volume and Do Not Disturb settings before relying on an alarm.

Use **Profile → Notifications** to set the sound for task reminders and app usage alerts. The alarm and notification can each use a different file, section and volume. If an alert is silent, review the notification channels in **Profile → Permissions**.

## Select part of an MP3

1. Open **Alarm sound** or **Notification sound** and tap **Choose MP3**. Pick a playable file in Android’s document picker. The minimum length is one second and the maximum file size is 32 MiB.
2. For an alarm, drag the two handles to choose the section that repeats. For a notification, move **Start** anywhere in the song, then adjust **End**. Notifications play once. The initial selection is up to five seconds and can be adjusted to 1–30 seconds. The one-second buttons fine-tune each edge.
3. Set the level from 10% to 100% of the phone’s alarm or notification volume. **Preview** plays the section once. **Stop preview** ends playback. The phone’s audio decoder can round a seek to a nearby frame.
4. Tap **Save sound** to apply the change. Dismiss the sheet to discard edits. To return to the system sound, choose **Use phone alarm** or **Use phone sound**, then save.

Sankalp keeps a private copy on this phone for offline playback. The MP3, its name, trim points, level and local alarm switch stay out of cloud sync. Replacing or removing a sound deletes its saved copy. Resetting the planner clears both sounds. Your original file stays intact.

## Start a pause

Open **Quiet** and choose **Sleep**, **Riding** or **Other**. Sleep starts at seven hours and the other presets at 30 minutes. Use **Duration** for a relative interval or **Until** for a clock time. An earlier time today selects tomorrow. Tap the date to choose another day. Check the displayed end and duration, then tap **Start quiet time**. If access is missing, check **Profile → Permissions** or turn ringing off in **Profile → Alarms** for a silent pause. **End quiet time** cancels the pause early.

## Playback and device checks

`QuietTime.kt` converts clock times in the current time zone. Relative durations begin when confirmed. See [alarm scheduling](alarms.md) for reboot behavior. `ClipPlayer.kt` handles previews and alarm playback. `RingService.kt` falls back to the phone alarm and then an electronic tone if playback fails. Stop a ringing alarm in the app or from its notification. It stops automatically after five minutes.

For a custom notification, `NotificationAudio.kt` decodes the selected section to a private WAV when saved. A read-only provider exposes just that excerpt at a stable URI. Android plays it through a [notification channel](https://developer.android.com/reference/android/app/NotificationChannel#setSound(android.net.Uri,%20android.media.AudioAttributes)) for each alert category. Saving another clip reuses the channel. Muted channels and Android sound overrides take priority. The app never plays a second copy over the system notification.

On a phone, preview two distinct clips and save both. Lock the phone offline and test a one-minute pause. Verify only the alarm section loops, then stop it. Check a silent pause, a task reminder and an app usage alert. Repeat after restarting the phone, with a muted channel and with Do Not Disturb on. Automated tests cover storage, cut points, gain, preview timing, channel selection, access to the rendered file and alarm scheduling. Decoder accuracy, speaker output and manufacturer-specific battery behavior need a device check.
