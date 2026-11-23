# gw4-charge-control

Wear OS app for the Galaxy Watch 4 (SM-R870, rooted with Magisk) that sets the charge limit of the
watch kernel built in gw4-oneui6-downgrade (patch `0008`).

## What it controls

The kernel stops charging at `batt_full_capacity` percent and resumes at that value minus
`batt_full_capacity_hyst`, both in `/sys/class/power_supply/battery/` and writable only by root.
While the limit holds, `status` reads `Not charging` and `batt_misc_event` has bit `0x01000000`
set. The kernel does not keep either value across a reboot (it starts at `100`, no limit).

So the app owns the setting:

- The cap on or off, and the limit: 80, 85, 90 or 95 %. Off writes `100`.
- The hysteresis is always `5`, so charging resumes at the limit minus 5.
- The setting is stored in the app's device-protected storage. A boot receiver writes it to the
  kernel at `LOCKED_BOOT_COMPLETED` and again at `BOOT_COMPLETED`, and the app writes it again when
  it finds the kernel without it.

A change writes both nodes and reads them back in the same `su` call; the setting is stored only
when the kernel took it. The state shown (capacity, status, the `batt_misc_event` bit, charger
online) comes from sysfs in one `su` call.

Surfaces:

- **App**: battery level and state (charging, paused by the cap, full, on charger), the cap switch
  and four buttons for the limit. It refreshes on every battery broadcast, without polling.
- **Wear OS Tile** "Charge limit": the same four limits and the cap switch on the edge button. Tile
  clicks are load actions, so the tile changes the setting itself without opening the app. The tile
  host on One UI 6 Watch repeats the last clicked id in later refreshes, so every rendering stamps
  its ids with a fresh nonce and an id is acted on only once.
- **Quick-settings tile** (`android.service.quicksettings.TileService`): implemented, but One UI 6
  Watch does not show third-party quick-settings tiles. Its quick panel is a fixed list of Samsung's
  own items (`quick_setting.xml` in the system UI's preferences), its edit mode offers only
  Samsung's own items, `cmd statusbar check-support` prints `false`, and `cmd statusbar add-tile`
  is accepted but never binds the service. The service stays in the app in case a later firmware
  shows such tiles.

Root comes from plain `su` (one process per read or write, no library). Without root the app says
so; the current Magisk build has no grant prompt, so allow `dev.jmc.chargecontrol` in Magisk's
superuser list by hand. On a kernel without `batt_full_capacity` the app says so.

The backend sits behind `ChargeLimitBackend`; `KernelSysfsBackend` is the only implementation.

## Build

JDK 21 and the Android SDK (`ANDROID_HOME`) with platform 37.1.

```sh
JAVA_HOME=/path/to/jdk-21 ./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The release APK is signed with the debug key (there is no release keystore) and lands in
`app/build/outputs/apk/release/`.

## Install

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

Then allow the app in Magisk (Superuser), open it once, and add the "Charge limit" tile from the
tile list.
