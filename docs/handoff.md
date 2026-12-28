# Project handoff

Read [the product guide](product.md) and [Android setup](../android/docs/README.md). Android is a single Kotlin module. The web service and Admin share the same Neon profiles. The Mac client is reserved for later.

## Where to work

| Path | Responsibility |
| --- | --- |
| `android/app` | Gradle root, wrapper, build variants and dependencies |
| `android/app/src/main` | Android manifest, Kotlin code and local art, icons, font and styles |
| `android/app/src/test` | JVM domain tests, Android component checks and Compose interaction tests |
| `android/app/cloud` | Node provisioning script, PostgreSQL schema and rollback checks |
| `android/docs` | Android installation, behavior, troubleshooting and license |
| `android/output` | Latest locally exported private build |
| `docs` | Product, handoff and cross-client sync contract |
| `web` | [React and Vite planner, Node API and Gemini delivery](../web/README.md) |
| `admin` | [Private Android management console](../admin/README.md) |
| `mac` | Empty destination for a later native client |

## Kotlin packages

All paths below start at `android/app/src/main/java/app/sankalp`.

| Entry | Responsibility |
| --- | --- |
| `MainActivity.kt`, `ui/Sankalp.kt` | Single activity, alert destinations, navigation, saved tab state and clock |
| `PlannerModel.kt` | Lifecycle, serialized disk changes, alarm reconciliation, profile and cloud conflict handling |
| `data` | [Tasks, notes, migration and atomic storage](../android/docs/data.md) |
| `ui` | Compose screens, profile, centralized permissions, shared theme and interactive panda |
| `weather` | [Foreground approximate location, weather cache and animated scenery](../android/docs/permissions.md) |
| `alarm` | [Task delivery and quiet scheduling](../android/docs/alarms.md), [audio import, rendering and playback](../android/docs/audio.md) |
| `quotes` | [Gemini settings, prompt, response filtering, cache and offline humor](../android/docs/quotes.md) |
| `usage` | [App picker, usage history, reminders, extensions and Android timer shortcut](../android/docs/app-controls.md) |
| `report` | [Calendar summaries, app rankings, PNG rendering, preview and export](../android/docs/reports.md) |
| `cloud`, `security` | [Neon transport and encrypted credentials](sync.md), Android Keystore for the sync session |

## Rendering and interaction

`ui/Sankalp.kt` owns the tab and scroll state. The clock updates once a second for an active Quiet countdown and less often elsewhere. The weather collector runs only on a visible, resumed Plan. Returning from another tab reuses the last scene while refreshing the reading.

`ui/Artwork.kt` decodes local illustrations off the UI thread into a bounded 14 MiB cache. `weather/Atmosphere.kt` draws the light and weather particles at different depths behind the list. `ui/PandaIsland.kt` projects a small seasonal platform under the Plan mascot. `ui/Panda.kt` handles touch, accessible actions and drawing on its own layer. Both animated scenes and the panda respect Android’s disabled animation scale.

`PandaTest` covers gesture handling and scroll handoff. `PlannerUiTest` exercises navigation, compact layouts, long lists, weather, settings and report previews. Inspect the generated screenshots and verify scrolling, battery use and frame pacing on a phone.

## Change flow

A screen sends an immutable edit to `PlannerModel.change`. The store serializes it with background updates. Task and reminder changes reschedule check-ins. Changes to Quiet also refresh app alerts. A note edit needs neither scheduler. The model publishes the saved planner and coalesces writes to Neon. A broadcast can complete a pause while the activity is closed. Resuming reloads the local copy, restores schedules and checks for remote changes. A conflict requires choosing a complete copy.

For a new persisted field, define a compatible default or migration, test the old document and update the [data contract](../android/docs/data.md). Do not reuse a local revision as a server revision. A new client must preserve the same task instants and avoid uploading device-only state. Decide which devices should ring before enabling multi-device alarms.

## Release checks

Run the [Android verification steps](../android/docs/README.md) and review the compact and standard phone renders. Exercise a real locked phone before relying on alarms. Rerun the provisioning checks after changing SQL. Keep configured APKs, owner credentials, restricted login, keys and build caches out of Git. A public release would need a server-side credential boundary, rate limits and a dedicated signing key.
