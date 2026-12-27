# Notifications and Quiet scheduling

## Task notifications

Open **Profile → Notifications**. Grant notification access in **Profile → Permissions**, choose an interval and tap **Save settings**. Android may delay delivery without exact timing access. Select **Notification sound** for music and volume. Under **Reminder windows → Choose a task**, save an individual lead time. Both sound and window changes have their own Save action.

`alarm/CheckIns.kt` calculates the next check-in across unfinished tasks. An open window normally waits one interval. An upcoming window can trigger sooner, at its start. If a newly posted task would expire before the first interval, a check-in is scheduled halfway to its deadline. A valid pending time survives edits and reopening the app. There is no daily start or end hour.

One notification lists up to four eligible tasks in deadline order, then a count of any others. It includes time since posting when known, time left and [a humorous line](quotes.md). Tap to open all tasks. Completed and overdue tasks leave the digest. Quiet, disabled notifications and an empty list of eligible tasks suppress delivery. A task change clears a stale digest. The notification never starts the ringing service.

## Quiet time

Set **Ring at the end** and alarm audio in **Profile → Alarms**. Start and stop a pause on **Quiet**. A pause cancels task notifications and suppresses [app alerts](app-controls.md). A silent pause ends without playback. A ringing pause can wake you even with task reminders switched off. The stored end instant survives time zone changes. Setting the system clock manually can change the remaining duration.

`alarm/Alarms.kt` reconciles the latest local planner after relevant edits and on resume. The receiver also handles boot, app updates, changes to the clock or time zone, and exact alarm grants. One pending intent delivers the task digest. A different one ends Quiet. Receivers read the latest state off the UI thread. A stale delivery cannot end a newer pause early.

A ringing pause uses [AlarmManager.setAlarmClock](https://developer.android.com/develop/background-work/services/alarms) when allowed. Check-ins and silent pauses use one-shot scheduling. Android may defer inexact events or cancel scheduled exact events if access is revoked. Opening the app checks access again. Only a due Quiet broadcast starts [foreground playback](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start). The alarm channel itself is silent. The service loops the [selected sound](audio.md), stops on request and times out after five minutes.

The phone needs notification access and an enabled alarm channel so you can stop playback. If Android blocks service startup, Sankalp attempts to show a notice. Recovery after reboot requires the first unlock. A wake-up more than 15 minutes late is discarded. Force-stop, battery restrictions, a powered-off phone, muted volume and Do Not Disturb can prevent sound. Reopen Sankalp after a force-stop.

## Verify on the phone

1. Create two tasks. Give one a deadline more than 24 hours away. Set a ten-minute interval, lock the phone and check that only the nearer task appears. Change the other task’s window in Profile and check the next digest. Complete both and confirm alerts stop.
2. Save different alarm and notification clips. Start a one-minute audible pause offline. Lock the screen, check the system’s next alarm and verify only the selected alarm excerpt repeats. Tap **Stop alarm**.
3. Repeat silently and then cancel early. Verify check-ins resume and no alarm rings.
4. Reboot during a longer pause, unlock before its deadline and verify the alarm returns. Change time zones and check the wake-up instant.
5. Deny notifications and exact timing separately. Confirm the Profile → Permissions links work, and check the phone’s alarm volume, notification volume and Do Not Disturb behavior.
