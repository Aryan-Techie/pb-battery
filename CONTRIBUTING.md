# Contributing

Bug reports and small, focused pull requests are welcome.

## Reporting a bug

Please include the phone, the Android version, both limits, and what you expected. The app logs every
decision it makes, and nothing personal:

```sh
adb logcat -d -s PBBattery
```

## Working on the code

You need a JDK (tested with 17), the Android SDK with `platforms;android-36` and any recent build tools,
and `zip`. There is no Gradle and nothing to download.

```sh
./build.sh test                 # rules, on your computer, about a second
./build.sh build                # build/pb-battery.apk
./build.sh install SERIAL       # build and install on one device
test/emulator.sh emulator-5554  # the whole app on an emulator, about four minutes
```

`test/emulator.sh` clears the app's settings and fakes the battery level. It refuses to run on anything
that is not an emulator.

| File | What it does |
|---|---|
| `Rules.java` | Decides what to say and when. No Android code. |
| `Pace.java` | Charging speed and time left. No Android code. |
| `Watch.java` | The service: listens to the battery and shows what the rules say. |
| `Card.java`, `BatteryIcon.java`, `Look.java` | The popup and its look. |
| `Main.java` | The settings screen. |
| `Reading.java`, `Store.java`, `Boot.java`, `Demo.java` | One battery reading, saved state, restart, demo. |

## What fits this app

- Keep it small. No libraries, no network permission, no analytics.
- A change to when a reminder appears needs a test in `test/Tests.java`.
- A change to the popup or the service needs a run of `test/emulator.sh`.
- Texts live in `res/values/strings.xml`. Translations are welcome as `res/values-XX/strings.xml`.
