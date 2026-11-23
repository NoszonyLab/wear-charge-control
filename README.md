# gw4-charge-control

Wear OS app for the Galaxy Watch 4 (SM-R870, rooted with Magisk) that controls the charge cap of
the `charge-limit` Magisk module (gw4-magisk-modules repository).

## What it controls

The module stops charging at `LIMIT` percent by switching the battery driver's slate mode. The app
writes its config file `/data/adb/charge-limit/config` as root and reads the live state:

- `ENABLED`: the cap on or off (off = the watch charges to 100 %).
- `LIMIT`: 80, 85, 90 or 95 %. Any other value found in the file is shown as the nearest of these
  four; the app writes only these four.
- `RESUME` is left to the module (`LIMIT`−5). An explicit `RESUME` is kept while it stays below the
  new limit, and other lines in the file are kept as they are.

The file is written to a temporary file in the same directory and renamed over the old one, so the
module (which reacts to inotify events) never reads half a file. The state shown comes from
`/dev/charge-limit/status`, the battery's sysfs nodes and the Magisk module flags (`disable`,
`remove`), all read in one `su` call.

Surfaces:

- **App**: battery level and state (charging, paused by the cap, full, on charger), the cap switch
  and four buttons for the limit. It refreshes on every battery broadcast, without polling.
- **Wear OS Tile** "Charge limit": the same four limits and the cap switch on the edge button. Tile
  clicks are load actions, so the tile changes the config itself without opening the app. The tile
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
superuser list by hand. If the module is missing, disabled in Magisk or not running, the app says
that too.

The backend sits behind `ChargeLimitBackend`; `MagiskModuleBackend` is the only implementation. A
kernel backend (sysfs `batt_full_capacity`) can be added as a second one.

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
