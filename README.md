# cpuY for Android

An Android system information app inspired by [CpuY for macOS](https://github.com/cpuY-team/CpuY-MacOS), displaying detailed hardware and software specs for your device.

## Screenshots

> Coming soon

## Features

| Tab | Information shown |
|-----|-------------------|
| **CPU** | Chip model, core count, min/max frequency, supported ABIs, CPU feature flags, thermal zones |
| **Memory** | RAM usage, available/used/total, buffers, cached, active/inactive pages, swap details |
| **Battery** | Charge level, status, health, voltage, current (mA), power draw (W), temperature, cycle count |
| **Storage** | System / Data / Cache / External partitions with used/free/total and usage bar |
| **Network** | Active connection type, per-interface IPv4/IPv6/MAC, cumulative RX/TX bytes |
| **Display** | Resolution (px & dp), aspect ratio, pixel count, density (dpi + bucket), refresh rate, screen size (inches) |
| **System** | Manufacturer, model, Android version, API level, build number, security patch, kernel, bootloader, uptime, build fingerprint |

## Requirements

- Android 7.0 (API 24) or higher
- No root required

## Build

1. Clone the repo
2. Open in Android Studio
3. Sync Gradle and run on a device or emulator

```
git clone https://github.com/cpuY-team/cpuY-Android
```

## Tech stack

- Kotlin
- Jetpack Compose + Material 3
- No third-party dependencies beyond Androidx

## Known Issues

- **Values do not live-refresh** — screens read data on first load but the periodic refresh loop does not reliably trigger recomposition on all devices. Values are accurate at load time but will not update until the tab is revisited.

- **CPU usage removed** — real-time CPU usage was removed because `/proc/stat` is blocked by SELinux on Android 10+ without root, causing the value to always read 0%.

- **Thermal zones may be empty** — `/sys/class/thermal/` access is restricted on some manufacturer ROMs (ColorOS, MIUI, One UI). If the Thermal Zones section is missing, the device's SELinux policy blocks the read.

- **Per-core frequency removed** — `scaling_cur_freq` requires elevated permissions on Android 10+. Only the hardware min/max from `cpuinfo_min_freq` / `cpuinfo_max_freq` are shown.

- **Network interfaces may not appear** — cellular data interfaces (`rmnet_*`) are only listed when an active IP address is assigned. If the Network tab shows nothing, ensure mobile data or Wi-Fi is connected.

- **Cycle count shows 0 on some devices** — `BatteryManager.EXTRA_CYCLE_COUNT` requires Android 9+ and is not reported by all OEMs.

## Related

- [CpuY for macOS](https://github.com/cpuY-team/CpuY-MacOS)

## License

See [LICENSE](LICENSE).
