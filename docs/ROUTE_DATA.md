# Route data and appearance

The Android app includes stop sequences retrieved from https://gt.kh.ua/uk/routes on 18 December 2026. The individual route pages are linked in the app. Patterns are available for 93 surface routes. Other routes retain their archived stop data.

The archived timetable comes from the existing routes.json dataset. Trolleybus 1 weekday data is dated 19 August 2025 and weekend data 23 August 2025. The newer route page lists stops and an approximate service interval, and does not publish a complete minute-by-minute timetable. Times are attached only to matching stop names. Stops without a match show an unavailable message. No live vehicle positions are provided.

To refresh the stop sequences, run PowerShell 7 with ./docs/import-patterns.ps1 -Root <absolute project directory>. Review the resulting patterns.json before release.

Theme and language preferences are stored locally on the device.
