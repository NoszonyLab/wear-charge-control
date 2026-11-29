# wear-charge-control

A Wear OS app and Tile that cap the battery charge of a Galaxy Watch 4 (SM-R870) at 80, 85, 90 or
95 %, so the watch can sit on its charger without being held at 100 %.

It drives the charge limit of the custom kernel from
[gw4-oneui6-downgrade](https://github.com/NoszonyLab/gw4-oneui6-downgrade) (kernel patch `0008`). The
stock Samsung kernel has no such limit, and the app does nothing without that kernel.

| App | Limit off | Tile |
|---|---|---|
| ![App holding the charge at 80 %](docs/app.png) | ![App with the limit off](docs/app-off.png) | ![Tile](docs/tile.png) |

## Requirements

- A Galaxy Watch 4 (SM-R870) running the kernel from gw4-oneui6-downgrade with patch `0008`. It
  adds `batt_full_capacity` and `batt_full_capacity_hyst` to `/sys/class/power_supply/battery/`.
- Root through Magisk. The nodes are writable only by root, and the app writes them with `su`.
  Magisk 31.1 for Wear OS shows no grant prompt, so allow the app ahead of time: switch it on in
  Magisk's **Superuser** tab, or as root:

  ```sh
  uid=$(pm list packages -U dev.jmc.chargecontrol | sed 's/.*uid://')
  magisk --sqlite "REPLACE INTO policies (uid,policy,until,logging,notification) VALUES($uid,2,0,1,1)"
  ```

Without root, or on a kernel without the limit, the app says so instead of showing the controls.

## What it does

The kernel stops charging when the battery reaches `batt_full_capacity` percent. It resumes when
the level has fallen by `batt_full_capacity_hyst`. While the limit holds, `status` reads
`Not charging` and `batt_misc_event` has bit `0x01000000` set. The kernel does not keep either
value across a reboot: it starts with `100`, which means no limit.

The app keeps the setting itself:

- **The setting:** the limit is on or off, at 80, 85, 90 or 95 %. Off writes `100`. The hysteresis
  is always `5`, so charging resumes at the limit minus 5.
- **Writing it:** a change writes both nodes and reads them back in the same `su` call. The app
  stores the setting only once the kernel has taken it.
- **After a reboot:** the setting is kept in the app's device-protected storage, which can be read
  before the watch is unlocked. A boot receiver writes it to the kernel at `LOCKED_BOOT_COMPLETED`,
  and again at `BOOT_COMPLETED` in case the first attempt came too early for `su`. If the app ever
  finds the kernel without the setting, it writes it again.

The battery state on screen (level, charging or paused by the limit, charger connected) is read
from the same sysfs nodes. The app refreshes on every battery broadcast; it does not poll.

### The Tile

The **Charge limit** Tile shows the four limits as buttons and turns the limit on or off from its
edge button. It handles taps itself, without opening the app. Add it from the watch's tile list.

On One UI 6 Watch the tile host sends the last tapped button again in later refreshes, which would
turn the limit on and off by itself. Each rendering of the Tile therefore gives its buttons fresh
ids, and the app acts on each id only once.

### Why there is no quick-settings toggle

The app includes an Android quick-settings tile (`TileService`), but One UI Watch never shows it.
Samsung's quick panel is a fixed list of Samsung's own controls:

- Its edit mode offers only Samsung's items.
- `cmd statusbar check-support` prints `false`.
- `cmd statusbar add-tile` is accepted, but the service is never bound.

The Wear OS Tile is the quick toggle on this watch.

## Install

Download the APK from the [latest release](../../releases/latest) and install it with adb:

```sh
adb install wear-charge-control-v1.0.0.apk
```

Grant root as described above, open **Charge limit** once, and pick a limit.

Release APKs are signed with this project's release key. If you installed a locally built
(debug-signed) copy, uninstall it first (`adb uninstall dev.jmc.chargecontrol`); Android refuses to
update an app signed with a different key. Uninstalling also removes the app's stored setting and
its Magisk root grant, so grant root and pick the limit again afterwards.

## Build

You need JDK 21 and the Android SDK (`ANDROID_HOME`) with platform 37.1 and build-tools 37.0.0.

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`, signed with the debug key. To sign it with a
release key, set `RELEASE_KEYSTORE` (path), `RELEASE_KEYSTORE_PASSWORD` (also the key password) and
`RELEASE_KEY_ALIAS`.

Releases are built by GitHub Actions (`.github/workflows/release.yml`) when a `v*` tag is pushed,
with the release key from repository secrets.

## Code layout

| Path | What |
|---|---|
| `backend/KernelSysfsBackend.kt` | reads and writes the kernel nodes through `su` |
| `backend/PrefsConfigStore.kt` | the stored setting (device-protected storage) |
| `BootReceiver.kt` | writes the setting to the kernel again at boot |
| `ui/` | the app screen (Compose for Wear OS, Material 3) |
| `tile/` | the Wear OS Tile |
| `qs/` | the quick-settings tile (not shown by One UI Watch) |

All paths are under `app/src/main/kotlin/dev/jmc/chargecontrol/`. The charge limit sits behind the
`ChargeLimitBackend` interface, so another mechanism can be added next to the kernel one.

## License

GPL-3.0-or-later, see [`LICENSE.md`](LICENSE.md). Third-party components are listed there.
