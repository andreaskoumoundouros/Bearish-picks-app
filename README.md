# Tech Picks (Android widget)

Home-screen widget for the stonks project's daily bullish and bearish lists. Kotlin, Jetpack Glance, minSdk 31.

## What it shows

- Hero: average move of the bullish picks. From the open during the session, open to close once the evening run has the result.
- Rows, bullish first then bearish: ticker, 5-minute price line since the open (dashed line = open), % move. Taller sizes add last price and day low/high; large adds the top headline.
- Under the hero: the bearish average and, after the close, the tech-universe average.
- Tap a row to open the ticker on Yahoo Finance. Tap the refresh icon to refresh now.

## Background strength

Set when you add the widget, and later by long-pressing it and tapping the settings (pencil) icon.
0% is fully clear, 100% is solid red. Opening the app from the launcher sets the default for widgets that have no own value.
Android doesn't let widgets blur the wallpaper, so this is a plain see-through tint.

## Data

- Picks: `picks.json` in the public repo `andreaskoumoundouros/Stonks-feed`, written by the Claude scheduled task
  "Bearish Picks feed" on weekdays at 9:11 and 17:11 Eastern. URL is `FEED_URL` in `app/build.gradle.kts`.
- Prices: `https://query1.finance.yahoo.com/v8/finance/chart/<SYM>?interval=5m&range=1d` (unofficial, no key).
- Refresh: WorkManager every 15 minutes (Android's minimum) while a widget is placed, network required.

Feed format:

```json
{
  "at": "2026-12-17T22:11:30Z",
  "date": "2026-12-17",
  "done": true,
  "tech": 2.032,
  "lists": [
    {"name": "Bullish", "avg": -1.294, "picks": [
      {"sym": "ACN", "headline": "Accenture (ACN) Q1 Fiscal 2027 Earnings Beat Estimates, Bookings Reach $21.5B", "close": -5.781}
    ]},
    {"name": "Bearish", "avg": 2.173, "picks": [
      {"sym": "CSCO", "headline": "Cisco Warns of Actively Exploited Critical Firewall Flaw", "close": 2.639}
    ]}
  ]
}
```

`done` is false until the after-close result exists; then `tech`, each list's `avg` and each `close` (open-to-close %) are filled.
The first list is the hero (bullish). The older bearish-only format (`bear` and `picks` at the top) still parses.

## Build

Open the folder in Android Studio (Ladybug or newer), let it sync, and Run on your phone. Or:

```
./gradlew installDebug
```

Dependency versions in `gradle/libs.versions.toml` are pinned to known-good releases; Android Studio may offer newer ones.
