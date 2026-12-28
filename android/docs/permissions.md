# Permissions and weather

Open **Profile → Permissions** from the picture at the top right of Plan. Tap a switch to request access. Android may open a system settings page, and the switches update when you return. To change an existing grant, tap its switch or use **Open Android app settings**.

| Control | What it enables |
| --- | --- |
| Notifications | Task reminders, usage alerts and an alarm stop action. Review the sound and vibration for each channel here. |
| Exact alarms | Precise scheduling on Android 12 and newer. Earlier versions grant this automatically. |
| Usage Access | Foreground time and opens for selected apps. See [App controls](app-controls.md). |
| Approximate location | Local weather while Plan is open. Sankalp never requests precise or background location. |

The audio picker and image export use Android’s document picker, private files and MediaStore. They need no broad storage or media permissions.

## Local weather

Tap **Enable weather** on Plan to open Permissions, or go through Profile. Allow **Approximate location** and return to Plan. If Android already grants that permission, weather starts automatically. Plan shows the temperature in Celsius and current conditions. Android’s geocoder supplies the place name when available. If it cannot find a name, Plan shows **Nearby**.

- If the phone’s location service is off, turn on **Location** in Android settings and return to Plan.
- If the phone cannot get a new fix, Sankalp can use a phone location from the last 15 minutes. Try again after moving to a spot with better reception.
- If the forecast is unavailable, check the internet connection and retry. Plan refreshes every 15 minutes while open and retries failed requests after three minutes. It can show the last successful reading for up to one hour.
- To turn off weather, revoke the app’s location permission in Android settings. The next time Plan checks for weather, it clears the saved reading. Upgrades discard previously selected cities and their forecasts.

Sankalp rounds latitude and longitude to two decimal places before requesting the place name and [Open-Meteo forecast](https://open-meteo.com/en/docs). The forecast request includes no tasks, notes, account details or usage history. The app saves only the place label, temperature, condition, day or night flag and retrieval time on this phone.

## Checks

On a phone, check the first launch, granting and revoking access, switching the location service off and back on, and losing connectivity. Compare current conditions with the provider. Confirm that opening Plan with permission denied leaves Android’s permission dialog closed.

`WeatherTest` covers weather codes. `WeatherReadingsTest` covers cache migration and expiry, location access, fallback fixes, rounded coordinates, geocoder failure and offline results. `PlannerUiTest` renders sun, rain and night snow from cached readings, checks the permission shortcut and verifies that deleting the profile clears weather data.
