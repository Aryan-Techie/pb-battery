# Android versions and choices

Why the app targets what it targets, and what that means in the code.

## Versions

| | Value | Why |
|---|---|---|
| `minSdkVersion` | 26 (Android 8.0) | First version with notification channels, `startForegroundService` and the overlay window type the popups use. One code path for all of them. |
| `targetSdkVersion` | 36 (Android 16) | The newest platform that is in the stable SDK and on GitHub's build machines. Targeting it means the app follows today's rules instead of running in a compatibility mode that will go away. |
| Compiled against | 36 | Always the same as the target. `build.sh` stops if that platform is missing. |

A lower target would have been easier: with 29, Android asks for no foreground service type and does
not draw the app under the system bars. But those exceptions are temporary, and each one would have to
be paid back later. So the app takes the rules of 36 and handles each one:

| Since | Rule | What the app does |
|---|---|---|
| 31 | `android:exported` must be written down | The screen is exported because launchers open it. The service and the boot receiver are not. |
| 31 | Pending intents must say if they can change | `FLAG_IMMUTABLE` on both. |
| 31 | Services cannot start from the background | The app only starts its service from its own screen, after a phone restart, and after an update. All three are allowed. If Android refuses after a crash, the app says so in a notification. |
| 33 | Notifications need permission | A button on the screen asks. The popups work without it. |
| 34 | A foreground service needs a type and a matching permission | `specialUse`, see below. |
| 34 | People can swipe away the status entry | It stays away until the app is opened again. |
| 35 | Apps draw under the system bars | The screen adds the bars and the camera hole as padding. |
| 35 | Some service types cannot start after a phone restart | `specialUse` can. |

## Why `specialUse`

Android has a list of reasons for a service that keeps running. Watching the battery level is not on
it. The nearest one, `dataSync`, is for transfers. Since Android 15 it is stopped after six hours a
day and cannot start after a phone restart. `specialUse` is the type meant for everything else. The
manifest says in one sentence what it is used for.

## Why a service at all

`ACTION_BATTERY_CHANGED` only reaches an app that is already running. Android's separate "battery low"
and "battery okay" messages use levels Android chooses, not the ones you choose. The service does nothing
between messages: no polling, and the processor is only kept awake for the one minute before a reminder.

## The popup window

The popups are `TYPE_APPLICATION_OVERLAY` windows. On Android 11 and later they are made with a window
context, as the platform asks. Such a window is hidden while the phone is locked. When the phone is locked, the
screen is off or the permission is missing, the reminder is also sent as a normal notification.
