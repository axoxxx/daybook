# Daybook

![Daybook, a private money diary for Android](docs/flyer.png)

A private money diary for Android: spending, income, budgets, loans, savings goals, investments, family support, tours with shared costs, to-dos, reminders and invitation cards with your own photo. Native Kotlin and Jetpack Compose, with a Room (SQLite) database on the phone. No accounts, no internet permission.

Developed by Adnan.

## Screens

All names and amounts are samples.

| | | | |
| --- | --- | --- | --- |
| ![Home](docs/1-home.png) | ![Add an expense](docs/2-add.png) | ![Insights](docs/3-insights.png) | ![People](docs/4-people.png) |
| ![Tours](docs/5-tours.png) | ![Invitation cards](docs/6-cards.png) | ![Pinned reminders](docs/7-reminders.png) | ![Theme colours](docs/8-colours.png) |

## Build

Open the folder in Android Studio, or run:

    ./gradlew :app:assembleRelease

The APK lands in `app/build/outputs/apk/release/`. Needs JDK 17 or newer and Android SDK 36.
Run the tests with `./gradlew :app:testDebugUnitTest`.

## Signing

The private signing key lives in `signing/`, which `.gitignore` keeps out of this repository. Without it the release build comes out unsigned; use your own key, or run the debug build. Keep the original key safe: Android installs an update over the existing app, and keeps its data, only when both are signed with the same key.

## Where things are

All code is in `app/src/main/java/app/daybook/expenses/`.

| File | What it holds |
| --- | --- |
| `data/Types.kt` | Expense types and the choices inside them, payment methods, income sources, tour costs, asset kinds. Add a type here. |
| `data/Database.kt` | Every record and every query |
| `data/Settings.kt` | Settings, and the ready theme colours (`Tone`) |
| `logic/` | Money, calendar periods, dashboard figures, balances, loans, goals, tour cost sharing |
| `backup/` | The backup file, email, spreadsheet and restore |
| `phone/` | Reminders and pinned reminders, two home screen widgets, app lock, receipt photos, PDF report, invitation card |
| `ui/` | Screens. Type is in `Theme.kt`, theme colours in `Tones.kt`, the glass effect in `Glass.kt`, the clock in `ClockDial.kt`, dragging in `Arrange.kt`, pull to refresh in `Pull.kt` |

The database on phones is version 2. To change a table, raise the number in `data/Database.kt` and add an upgrade; never edit version 2 itself, or phones that already have it will not open.

## Credits

- Inter typeface by The Inter Project Authors, SIL Open Font License (`licenses/OFL-Inter.txt`)
- Anek Bangla typeface by Ek Type, for the taka sign, SIL Open Font License (`licenses/OFL-Anek.txt`)
- Arimo typeface by The Arimo Project Authors, for the PDF report, SIL Open Font License (`licenses/OFL-Arimo.txt`)
- Icons from Phosphor, MIT License (`licenses/Phosphor-MIT.txt`), plus a rickshaw and a CNG drawn to match
