# Planner storage and time

## Planner document

`data/Planner.kt` serializes one JSON document with defaults included. The current format is 2. Use the same model for local storage and [Neon](../../docs/sync.md). Times are epoch milliseconds and IDs are strings. New tasks and notes get independent random UUIDs.

| Field | Meaning |
| --- | --- |
| `tasks` | Title, description, posting instant, deadline, reminder lead, completion state, completion instant and ID |
| `notes` | Title, body and ID. The most recently saved note comes first. |
| `quiet` | Null or an activity label, absolute end instant and legacy ring flag |
| `remindersEnabled`, `intervalMinutes` | Global task notification preference and cadence in 1–1,440 minutes, initially on and hourly |
| `revision` | Monotonic local counter for disk and sync coordination |
| `format` | Planner schema version, independent of the APK version and database schema marker |

A task has a nonblank `title` and optional `description`. `createdAt` is captured on save. The default `dueAt` is exactly 86,400,000 ms later, even across midnight or a daylight-saving change. A custom deadline is resolved in the phone’s current time zone. Editing preserves the creation instant and ID. Crossing off a task sets `done` and `completedAt`. Reopening clears the completion instant. An older completed task with no timestamp keeps its completion status.

`remindBeforeMinutes` defaults to 1,440 and accepts 1–525,600. A reminder window starts at the later of posting or the deadline minus that lead. It excludes the deadline. See [scheduling](alarms.md) and [report calculations](reports.md).

## Older installations

A formatless planner with `startHour` uses the original day-based model. `Migration.kt` keeps task IDs, checkmarks and notes. It combines category and note in the description and maps each date to the last millisecond before the next local midnight. Unknown posting and completion times remain unknown. Previous focus sessions, unfinished timers and manually logged distractions are preserved in a **Previous time log** note when present. Existing Quiet and cadence values are retained. Obsolete daily windows and estimates no longer control scheduling.

Migration runs in memory on read. The next write persists the new shape. Upgrade every client before syncing edits. Older builds may reject the updated document.

## Writes and recovery

`Store.kt` keeps `planner.json` under Android’s private no-backup directory. The file is plain JSON inside the app sandbox. A shared lock protects reads and mutations across the UI and receivers. The store flushes a temporary file before an atomic rename. A remote replacement succeeds only if the local revision is unchanged. A failed read never silently replaces the file with an empty plan.

A successful **Reset DB** replaces this profile’s planner with an empty one, cancels active alerts, clears app rules, archived totals, custom sounds and cached exports. It keeps the account and Gemini preferences. Already downloaded or shared images are outside this reset. The local planner is lost on uninstall unless synced. Keep the profile ID and password before changing phones.
