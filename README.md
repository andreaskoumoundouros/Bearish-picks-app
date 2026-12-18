# Tech Picks (Android widget)

Home-screen widget for the stonks project's daily bullish and bearish lists. Kotlin, Jetpack Glance, minSdk 31.

## What it shows

App (tap the bear icon):
- Today: index moves after the close, the morning note, and the Bullish, Bearish and Watch lists with each pick's
  intraday price line, % move, last price and range, and headline. Tap a pick to open it on Yahoo Finance.
- Record: running results over every evaluated day (avg bullish day, bullish minus tech, days bullish beat tech,
  bearish and watch averages), a by-day chart and table.
- Gear icon: default widget settings, optionally applied to every placed widget.

Widget:
- Hero: average move of the first list shown (Bullish by default), from the open or open to close.
- Under it: the other lists' averages and, after the close, the tech average.
- Rows per list: ticker, price line since the open (dashed = open), % move; taller sizes add price/range and headline.
- Tap a row to open the ticker; tap the refresh icon to refresh now.

## Widget settings

Set when you add the widget; change later by long-pressing it and tapping the settings (pencil) icon.
- Background: Red, Black, Navy, Green or Wallpaper (Material You), with a 0-100% strength slider.
- Text: color Auto / Light / Dark, size Compact / Normal / Large.
- Lists: show or hide Bullish, Bearish and Watch, and reorder them.
- Row details: price line, price and range, headline.

Android doesn't let widgets blur the wallpaper, so the background is a plain see-through tint.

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
