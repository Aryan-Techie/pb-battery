<p align="center">
  <img src="docs/media/hero.webp" alt="A phone on a desk stand shows a clock. A popup says: Phone battery 80%, disconnect the charger." width="100%">
</p>

# PB Battery

A small Android app for a phone that lives on your desk. When the battery is low, a large popup asks you
to connect the charger. When it is charged enough, another one asks you to disconnect it.

It is made for phones that show a clock or a dashboard all day, where the normal battery warning is easy
to miss. The popups are in the style of [PhoneBox](https://github.com/ersinkoc/phonebox), but the app works
on its own and does not need it.

## The three popups

| Low | Cable moved | Charged |
|---|---|---|
| ![Popup: Phone battery 20%, connect the charger](docs/media/popup-low.png) | ![Small popup: Phone is charging, reminder at 80%](docs/media/popup-charging.png) | ![Popup: Phone battery 80%, disconnect the charger](docs/media/popup-high.png) |
| At 20%. If nobody reacts, again at 15, 10 and 5%. | After a reminder, a short confirmation that the cable is in, or out. | At 80%. If nobody reacts, again at 90 and 100%. |

- **Tap** a popup to close it, or **drag** it away. Reminders close by themselves after 20 seconds.
- A reminder comes **one minute after** the limit is reached. A smart plug may switch by itself at the same
  level, and a loose cable may flicker. In both cases there is nothing for you to do, so the app waits first.
- If the popup cannot be seen because the phone is locked, the screen is off or the permission is missing,
  you also get a **normal notification**.

The pictures show the app's own demo, with sample numbers.

## Settings

<img src="docs/media/settings.png" alt="The settings screen: battery level, on/off, both limits, three permissions and a demo button" width="100%">

Both limits move in steps of 5: 5 to 50% for connecting, 55 to 100% for disconnecting. A change works at once.

## Install

There is no ready-made download yet, so you build it. That takes a few seconds and needs a JDK (tested with
17), the Android SDK with `platforms;android-36` and build tools, and `zip`.

```sh
git clone https://github.com/Aryan-Techie/pb-battery.git
cd pb-battery
adb devices                   # shows the SERIAL of your phone
./build.sh install SERIAL
```

You can also run `./build.sh build` and copy `build/pb-battery.apk` to the phone.

Then, in the app:

1. **Popups → Allow.** On newer Android versions you pick PB Battery from a list first.
2. **Notifications → Allow.**
3. **Battery optimisation → Turn off**, so Android does not stop the app.
4. **Show demo** to see all three popups.

The first build makes a signing key in `~/.config/pb-battery`. Keep a copy of that folder: Android only
installs an update that is signed with the same key.

## Permissions, and why

| Permission | Why |
|---|---|
| Display over other apps | The popups. Without it you only get notifications. |
| Notifications | The backup when a popup cannot be seen, and the quiet status entry. Android 13+ asks. |
| Ignore battery optimisation | Optional. Makes it less likely that Android stops the app. |
| Foreground service, "special use" | Listening for battery changes while other apps are open. [Why this type](docs/android.md#why-specialuse). |
| Run at startup | Continue after the phone restarts. |
| Keep awake | Stay awake for the one minute before a reminder, and light the screen for it. |

## Privacy

Nothing leaves the phone. The app has no network permission, so Android would not let it send anything.
There are no analytics, no accounts and no libraries. It saves your settings, the last reminder and when the
cable last moved, only on the phone.

## Known limits

- It reminds you. It cannot switch the charger on or off.
- Popups are not visible on the lock screen. Android does not allow it. You get the notification there.
- "Per hour" and "Full in" are averages since the cable last moved. They appear after ten minutes, and are
  missing if the level hardly changed.
- The current in mA is what the phone reports. Some phones do not report it, then the app leaves it out.
- Some phone makers stop background apps more strictly than Android does. If reminders stop coming, look for
  a setting like "auto-start" or "unrestricted battery" for PB Battery.
- Android 15 and later may block "Display over other apps" for an app installed from a file. In that case, open
  the app's info page in Android's settings, and choose "Allow restricted settings" in the menu at the top.
- The app is in English only.

## Tested

| | Result |
|---|---|
| Android 17 (API 37), emulator | Works. Both limits, cable in and out, tap, drag, changed limits, phone restart, app update, crash, screen off, lock screen, missing permission. |
| Android 10 (API 29), emulator | Works. Both limits, cable in and out, tap, drag, phone restart, crash, screen off, missing permission. |
| A real phone | **Not tested yet.** This includes battery saving by phone makers, and the numbers for speed and current. |
| Android 8, 9, 11 to 16 | Not tested. The app is written to support them. |

The reminder rules have their own tests that run on a computer: `./build.sh test`.

## Uninstall

Uninstall it like any app, or run `adb uninstall io.github.aryan_techie.pbbattery`. Nothing stays behind on
the phone. On your computer, delete `~/.config/pb-battery` if you do not want to build updates any more.

## More

[Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Android versions and choices](docs/android.md)

The first picture is a photo of a real phone. The desk was tidied up with an image generator, and the app's own popup was put on the screen.

PB Battery is an independent project. It is not affiliated with PhoneBox or Google. Android is a trademark of
Google LLC.

[MIT](LICENSE) © 2026 Aryan-Techie
