# Permissions and weather

Open **Top-right profile picture → Permissions**. This is the only place that requests phone permissions. Each switch reflects Android’s current state. Some switches open a system page where Android requires you to confirm a change. The screen checks again on return. **Open Android app settings** is a fallback on phones that group permissions differently.

| Control | What it enables |
| --- | --- |
| Notifications | Task reminders, usage alerts and a visible alarm stop action. Review sound and vibration for each channel here. |
| Exact alarms | Precise scheduling on Android 12 and newer. Earlier versions grant this automatically. |
| Usage Access | Foreground time and opens for selected apps. Required for [limits and reports](app-controls.md). |
| App blocking | Optional Android accessibility service for returning Home at an enabled app’s limit. Android may restrict this on a sideloaded APK. |
| Approximate location | A foreground location fix for weather. Precise and background location are never requested. |

The audio picker and image export use Android’s document picker, private files and MediaStore. They need no broad storage or media permissions.

## Choose a place

For a manual location, enter at least two characters under **Plan weather**, tap **Find city** and select the matching city and region. This works with location permission off. The search sends the text to [Open-Meteo geocoding](https://open-meteo.com/en/docs/geocoding-api), which uses GeoNames. For automatic weather, allow approximate location and choose **Use phone location**. The phone’s geocoder supplies the place label when available. If the phone has no fix or the location service is unavailable, choose a city instead.

Plan shows temperature in Celsius, place and condition after a successful request. **Turn off weather** clears the selected place and cached reading. It leaves the phone’s permission unchanged. No weather is invented before setup.

## Implementation and checks

- `weather/Weather.kt` requests current temperature, weather code, day flag and wind speed from [Open-Meteo](https://open-meteo.com/en/docs). Automatic coordinates are rounded to two decimal places. No task, note, account, usage or key accompanies a request.
- While Plan is visible, the app refreshes after 15 minutes. A failed request retries after three minutes. A cached reading expires after an hour. Place and forecast are device-local. Check provider terms and attribution before distributing commercially.
- `weather/Atmosphere.kt` draws noninteractive effects over the page. They leave taps and scrolling available. `ui/Panda.kt` shares vector art with PNG export. Tap the panda for a wave, jump or wiggle. Rain and snow change its hat.
- Verify manual search, denial, automatic selection, revocation and offline expiry. Compare a real phone’s current conditions with the provider. `WeatherTest` checks WMO categories. `PlannerUiTest` renders a cached rainy day and checks deletion of local weather data.
