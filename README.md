# Order Reminders 💊

An Arabic Android app for pharmacies: record customer orders, follow missing items, and get reminded when each order is due.

## Features

- **Reminders that hold**: one exact alarm per order. They come back after a reboot, an app update or a clock change, even without internet. Done, snooze and call from the notification.
- **Orders**: delivery or pickup, priority (normal, urgent, shortage), items with their supply status and warehouse, notes, "customer contacted".
- **Find things fast**: search by customer, item or phone; filter by priority; grouped into late, today, tomorrow, later.
- **Medicine name suggestions** while typing, in Arabic and English.
- **Works offline**: changes are saved on the phone and uploaded when internet returns.
- **Glass design**, light and dark. Real blur on Android 12 and newer, a solid fallback on older phones.
- **Reminder check** on the pharmacy screen: shows what may block reminders on this phone and offers a test.

## Tech

Kotlin, Android Views with Material 3, Firebase Authentication and Cloud Firestore, AlarmManager and WorkManager. Android 7.0 (API 24) and newer.

| Where | What |
|---|---|
| `reminder/` | Which alarms to set, cancel or show. `ReminderPlanner` is plain Kotlin and unit tested |
| `repository/` | Firestore access. Do not rename the stored fields: existing orders depend on them |
| `ui/` | Glass surfaces, background and blur |
| `src/debug/` | Offline demo mode, not part of release builds |

## Build and test

Needs JDK 17 or 21.

```
./gradlew assembleRelease          # APK in app/build/outputs/apk/release
./gradlew testDebugUnitTest        # unit tests
./gradlew connectedDebugAndroidTest # on a device or emulator
```

To try the debug build with sample orders, no account and no internet:

```
adb shell am start -n com.example.orderreminders/.DemoActivity --ei due 60
```

## Author

Khaled Akram, [@khaledakram2323](https://github.com/khaledakram2323)
