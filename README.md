# wear-charge-control

A Wear OS app and Tile that stop charging the watch at 80, 85, 90 or 95 %.

| App | Limit off | Tile |
|---|---|---|
| ![App holding the charge at 80 %](docs/app.png) | ![App with the limit off](docs/app-off.png) | ![Tile](docs/tile.png) |

## Requirements

- Wear OS 3 or later (Android 11, API 30).
- Root through Magisk.
- A kernel with a charge limit in `/sys/class/power_supply/battery/`:

| Node | Meaning |
|---|---|
| `batt_full_capacity` | stop charging at this level; `100` means no limit |
| `batt_full_capacity_hyst` | resume charging this far below the limit |

Any kernel with both nodes will do. One that has them is
[gw4-kernel-4.19](https://github.com/NoszonyLab/gw4-kernel-4.19). Without root or the limit, the app
says so instead of showing the controls.

## Install

Download the APK from the [latest release](../../releases/latest) and install it:

```sh
adb install wear-charge-control-v1.0.0.apk
```

Allow the app in Magisk's **Superuser** tab. If Magisk on the watch has no such tab and shows no
prompt, do it as root:

```sh
uid=$(pm list packages -U dev.jmc.chargecontrol | sed 's/.*uid://')
magisk --sqlite "REPLACE INTO policies (uid,policy,until,logging,notification) VALUES($uid,2,0,1,1)"
```

Open **Charge limit**, pick a limit, and add the Tile if you want it.

A debug-signed build has to be uninstalled before installing a release. That also removes the
setting and the root grant.

## How it works

The app writes both nodes through `su` and stores the setting only once the kernel has taken it.
Charging resumes 5 % below the limit. The setting is written again at every boot, because the
kernel does not have to keep it. The app does not poll; it refreshes on battery broadcasts.

The Tile handles taps itself, without opening the app. There is also a quick-settings tile for
watches that show one; One UI Watch does not.

## Build

Needs JDK 21 and the Android SDK (`ANDROID_HOME`) with platform 37.1 and build-tools 37.0.0.

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The APK is in `app/build/outputs/apk/release/`, signed with the debug key. For a release key, set
`RELEASE_KEYSTORE`, `RELEASE_KEYSTORE_PASSWORD` (also the key password) and `RELEASE_KEY_ALIAS`.

## License

GPL-3.0-or-later, see [`LICENSE.md`](LICENSE.md).
