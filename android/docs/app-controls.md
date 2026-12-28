# App controls and usage history

## Set up an app

1. In **Profile → App controls**, tap **Choose an app** or **Add app**. Search by name or package and choose a launcher app in the current Android profile. You can save a limit with all permissions off.
2. Enter a daily limit and a reminder interval in minutes. Both accept 1 to 1,440. Set **From** and **Until** to the hours when you want alerts. Matching times mean all day. A window can cross midnight. Turn off **Usage alerts** to keep totals without reminders. Tap **Save**.
3. For screen time, opens and usage alerts, turn on **Profile → Permissions → Usage Access** and confirm in Android Settings. If the direct link is unavailable, look for **Special app access → Usage access**. The planner works without this access.
4. For audible reminders, also enable **Notifications** in **Profile → Permissions** and check the **App alert channel**. Tap an app card to edit or remove its rule.

App controls shows today’s foreground time and opens. **Profile → Reports** uses the same selected apps for daily, weekly and monthly summaries. Android may supply usage from before selection. The day resets at local midnight. Time during quiet periods and outside alert hours counts toward the daily limit.

## Daily limits and Android app timers

Sankalp reminds you when you reach a limit. You can keep using the app. Existing rules from earlier releases retain their limits, intervals and alert choices. Sankalp no longer returns you to the Home screen.

Tap **+5m**, **+15m** or **+30m** on a card to increase today’s reminder limit. Grants stack up to 1,440 minutes including the base limit and reset at local midnight. `Extensions.kt` records grants per date and package. Reports show extra minutes and actual foreground time separately. Removing a rule or resetting the planner clears its extension history.

To have Android pause an app, tap **Android app timer** on its card. On supported devices Sankalp opens [Android’s usage settings for that app](https://developer.android.com/reference/android/provider/Settings#ACTION_APP_USAGE_SETTINGS). If the shortcut is unavailable, Sankalp opens Settings. Look for [Digital Wellbeing → App timers](https://support.google.com/android/answer/9346420?hl=en), select the app and set a timer there. Availability varies by device and profile. Android manages this timer separately. Editing a Sankalp limit or granting extra time leaves it unchanged.

## When alerts arrive

For a 25-minute limit and a ten-minute interval, the first alerts come at 10, 20 and 25 minutes of actual use. If you continue, reminders follow at 30, 40 and subsequent ten-minute marks.

Crossing several thresholds between checks produces one summary. Quiet time and each app’s alert hours suppress delivery. The latest unreported threshold can trigger a summary after the pause. Android may defer checks while the screen is off. Alerts use the shared notification sound and respect Android’s channel, volume and Do Not Disturb settings. Tapping an alert opens App controls.

## What the numbers mean

- `DeviceUsage.kt` reads recent events from Android’s [UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager). `Usage.kt` measures one foreground app at a time. It merges activity transitions within the same app up to one second apart and stops counting on a lock, screen off or shutdown. An open counts when a visit begins inside the period. The reader looks back one hour for visits already underway and clips time to the requested range.
- `UsageHistory.kt` stores completed local days as time and opens per selected package. It drops days older than three months when saving a new day. A missed check, a time zone change, split-screen use, a session already underway more than an hour before a boundary or incomplete system events can affect the numbers.
- `usageBetween(context, from, until)` reads on an I/O dispatcher. The range includes `from` and excludes `until`, both in epoch milliseconds. Results stop at the current time. An empty list means no apps are selected. A null result means usage data is unavailable.
- For missing days the reader tries recent events from the last week, then Android’s daily [UsageStats](https://developer.android.com/reference/android/app/usage/UsageStats) summaries. It skips time buckets that cross the range or overlap measured time. Android may retain only a few days of detail. Older summaries provide time alone, so totals may be incomplete and opens may be lower than actual use.

## Device storage and scheduling

`AppControls.kt` refreshes on resume, after edits and once a minute while visible. Queries run off the UI thread. `UsageAlerts.kt` stores rules and delivery thresholds in device-private preferences. One non-waking RTC timer serves all selected apps. It checks at the earliest possible threshold or alert window, with a minimum one-minute interval during active use. With alerts disabled, a daily check saves the previous day’s totals. The receiver restores scheduling after boot and clock changes. Revoking Usage Access cancels scheduling on the next check.

Usage Access exposes device-wide activity events to Sankalp. Unselected app names are discarded after detecting a switch. Rules and totals stay out of Neon and Gemini. A report you choose to share may include usage details. Removing an app clears its rule, saved totals and active notification. Reset also cancels pending checks. Android retains its own system records.

## Verification

Run `UsageTest`, `UsageAlertsTest` and `AppControlsUiTest` for time windows, foreground transitions, notification thresholds, date ranges, history, permission changes and the small-screen picker. On a phone, set a two-minute limit and one-minute interval. Use the app, compare App controls with today’s report and tap an audible alert to verify its destination. Check quiet time, notification denial, removal and Usage Access revocation separately.

With Usage Access off, save a rule and check that the limit appears without any permission prompt. Tap **Android app timer** and check the app-specific or general Settings route. If Digital Wellbeing is available, set a timer and verify that adding five minutes in Sankalp leaves it unchanged. Check the next day’s limit and the previous day’s extension total.
