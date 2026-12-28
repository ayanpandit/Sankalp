# Reports and image export

Open **Profile → Reports** for a read-only summary. Configure the apps to include in **Profile → App controls**. Task reports also work without Usage Access or a cloud connection.

## Calendar and counts

Choose **Day**, **Week** or **Month**. Arrows move by one period. Tap the date heading on an earlier period to jump back to the current one. Weeks begin on Monday. Months follow the calendar. Each period runs from local midnight up to the next period’s midnight, excluding that endpoint. A local day can be shorter or longer than 24 hours.

| Metric | How it is counted |
| --- | --- |
| Created | Tasks posted during the period |
| Completed | Currently completed tasks whose most recent completion falls in the period |
| On time | Those completions at or before the task’s deadline |
| Due | Tasks with a deadline in the period, including upcoming deadlines |
| Overdue | Tasks due in the period whose deadline has passed and which are still open |
| Screen time | Sum of available foreground time for the selected apps on this phone |
| Extra time | Sum of extensions granted to selected apps, whether or not the full allowance was used |
| Recorded opens | Visits Android usage events allow Sankalp to identify |

A task posted on Monday, finished Tuesday and due Wednesday appears in three different daily counts. Expand **Completed tasks** to see its name, completion time and whether it was late. Reopening, deleting or changing a deadline can change a past report. The app keeps the current planner and does not retain deleted task text. Undated legacy events cannot be assigned to a period.

Usage rows rank all selected apps by foreground time. The current period refreshes while visible. A missing permission leaves the task report available. Older usage may be partial. See [app history and retention](app-controls.md). The short verdict is computed locally from the counts. It never embeds private titles or app names.

## PNGs

Tap **Save or share report**. The preview freezes the figures for that period. Play with the panda here. The downloaded or shared PNG shows the panda sitting still. **Hide app names** replaces names with numbered labels and preserves their times. Check the image before sending it. It omits the account, task titles and note text. With app rows it is 1080 × 1350 and displays the top three plus totals across the selection, including any extra minutes granted. A task-only image is 1080 × 1080.

- **Download** saves to Downloads/Sankalp on Android 10+. Android 8 and 9 open a document picker for the destination.
- **Share** opens the system chooser with one PNG and temporary read access. Select a messaging or social app there. No post is sent automatically.

`Report.kt` defines dates and counts. `Reports.kt` joins them to device usage. `ReportImage.kt` renders the report off the UI thread. `ReportActions.kt` places the live panda over the preview and uses the same report data, privacy selection and mascot coordinates for the final PNG. `ReportExport.kt` publishes completed downloads through MediaStore and shares private cache files through a narrowly scoped FileProvider. The next export prunes cached images older than a day.

`ReportTest` covers midnight, leap years, daylight saving, reopens, late work and rankings. `ReportImageTest` covers PNG rendering, masking, share grants, download publishing and failed-write cleanup. Check Android’s chooser and a real recipient app on a device before sharing sensitive information.
