# App controls and usage history

## Set up an app

1. Open **Profile → Permissions → Usage Access**. In Android Settings, enable Usage Access for Sankalp. If your phone has no direct link, open **Special app access → Usage access**.
2. In **Profile → App controls**, tap **Choose an app** or **Add app**. Search by name or package and choose an installed launcher app in the current Android profile.
3. Enter a daily limit and an interval in minutes. Both accept 1 to 1,440. Set **From** and **Until** to the hours when you want alerts. Equal times mean all day. A window can cross midnight.
4. Save. Enable Notifications in Profile → Permissions for audible alerts. Turn off **Usage alerts** for an app to keep its totals without reminders. Tap an app to edit or remove it.

App controls shows today’s foreground time and opens. **Profile → Reports** uses the same selected apps for daily, weekly and monthly summaries. Android may supply usage from before selection. The day resets at local midnight. Time during quiet periods and outside alert hours counts toward the daily limit.

## Blocking and extra time

Enable **App blocking** in **Profile → Permissions**. Read the disclosure and enable **Sankalp app limits** in Android Accessibility. Keep Usage Access enabled. Edit only the apps you want to enforce and turn on **Block at limit** for each. This operates independently of the alert switch, hours and Quiet. The launcher, default dialer, Sankalp and protected system packages are excluded. If Android restricts accessibility access, tracking and alerts can still work.

`LimitService.kt` checks window package names and daily usage on this phone. It has no access to screen content. It returns the user Home when an opted-in app has used its allowance, including when reopened. Android may briefly show that app first. Split screen, system overlays, delayed usage statistics or a stopped service can affect enforcement. This is a voluntary focus tool and can be turned off.

Tap **+5m**, **+15m** or **+30m** on an app card. Grants stack up to 1,440 minutes including the base limit. The effective limit applies to alerts and blocking and resets at local midnight. `Extensions.kt` records the granted minutes per date and package. Reports show granted and actual foreground minutes separately. Removing a rule or resetting the planner clears its extension history.

## When alerts arrive

For a 25-minute limit and a ten-minute interval, the first alerts come at 10, 20 and 25 minutes of actual use. If you continue, reminders follow at 30, 40 and subsequent ten-minute marks. With blocking enabled, you need extra time to continue past the limit.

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

For enforcement, test a nonessential app with a one-minute limit. Try staying in it, reopening after the limit, adding five minutes and switching off blocking. Check the next day’s limit and the previous day’s extension total. The automated service test verifies the Home action with simulated Android usage events.
