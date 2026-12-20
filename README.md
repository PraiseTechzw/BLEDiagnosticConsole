# MeterProbe — BLE & Classic Bluetooth Diagnostic Console

[![Android CI](https://github.com/PraiseTechzw/BLEDiagnosticConsole/actions/workflows/android-ci.yml/badge.svg)](https://github.com/PraiseTechzw/BLEDiagnosticConsole/actions/workflows/android-ci.yml)
[![Release](https://github.com/PraiseTechzw/BLEDiagnosticConsole/actions/workflows/release.yml/badge.svg)](https://github.com/PraiseTechzw/BLEDiagnosticConsole/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-00E5FF.svg)](LICENSE)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-26%20(Android%208.0)-00E6A8.svg)](https://developer.android.com/about/versions/oreo)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-35%20(Android%2015)-4FC3F7.svg)](https://developer.android.com/about/versions/15)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-9C8CFF.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-00E5FF.svg)](https://developer.android.com/jetpack/compose)

Native Android hardware diagnostic console for deep exploration of **Bluetooth Low Energy (BLE)** peripherals, **Classic Bluetooth (RFCOMM SPP)** devices, and proprietary smart electricity meters.

Built with a precision-instrument **dark soft-neumorphic Material 3** interface using **Space Grotesk**, **Inter**, and **JetBrains Mono**.

---

## Features

### Radio Scanner (BLE & Classic Bluetooth)
- **Dual-Tab Scanner**: Switch between **BLE LE** active scanning and **Classic / Paired** RFCOMM devices.
- **Live Adapter & Permission Flow**: Automatically detects disabled Bluetooth adapters with an inline enable prompt and handles Android 12+ (`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`) vs legacy (`ACCESS_FINE_LOCATION`) runtime permissions.
- **Hardware Filters**: Search by name/MAC, filter by advertised Service UUID, toggle Connectable-only, and set a live minimum RSSI threshold slider.
- **Advertisement Inspector**: Expand any BLE device card to view TX Power level, advertising PHY (`1M` / `Coded`), Manufacturer ID & data, Service UUIDs, and raw advertisement HEX.
- **Classic Discovery**: Live inquiry scan (`ACTION_FOUND`) plus paired/bonded device classification.

### Device Hardware HUD
- **Serialized GATT Queue**: Every read, write, descriptor, MTU, and discovery operation waits on its real hardware callback (`CompletableDeferred` + timeout) to eliminate GATT Error 133 collisions.
- **Live Radio Controls**:
  - One-tap & live-polling **Remote RSSI** (`readRemoteRssi`)
  - **MTU Negotiation** (`23` / `128` / `247` / `517` bytes)
  - **LE PHY Switcher** (`1M`, `2M High Speed`, `Coded Long Range`)
  - **Connection Interval Priority** (`Low Power`, `Balanced`, `High Speed`)
  - **GATT Cache Refresh** (`gatt.refresh()` + automatic re-discovery)
  - **Pairing / Bonding** state tracking and `createBond()` trigger
  - **Auto-Reconnect** toggle persisted across sessions

### GATT Explorer
- Enriched **Bluetooth SIG 16-bit UUID dictionary** for standard services, characteristics, and descriptors (including Nordic UART & HM-10 serial UUIDs).
- **Custom Characteristic Labels**: Rename any characteristic and persist labels per device in Room.
- **Live Subscription Badges**: Clearly marks active `NOTIFY` / `INDICATE` streams.
- **Smart Payload Decoding**: Live decoded summary (Battery %, UTF-8 Device Info, Temperature, Humidity, CCCD state), HEX, printable ASCII, UInt/Int/Float (LE/BE), and binary view.

### State Snapshot
- One-tap bulk read across all readable GATT characteristics (prioritizing MeterProbe key meter UUIDs when present).
- Live progress bar, decoded values, and **Export Snapshot (`.txt`)** to device `Downloads/` via `MediaStore`.

### Protocol Lab & Write Console
- Send payloads in **HEX**, **ASCII**, or comma-separated **BYTES** with validation.
- Supports both **Write With Response (ACK)** and **Write Without Response (NO-ACK)**.
- **Safe Mode** (explicit confirmation dialog before every write) and **Expert Mode** toggle.
- Correlates incoming notifications/indications with TX commands in real time.
- Save, load, replay, and delete **Favorite Commands** in Room.
- Automatic **Protocol Suggestion** banners when bi-directional or UART services are detected.

### Classic RFCOMM SPP Console
- Connect directly to paired or discovered Classic Bluetooth serial devices (`00001101-0000-1000-8000-00805F9B34FB`).
- Send & receive **ASCII** (optional `\r\n`) or **HEX** streams with full session logging.

### Forensic Evidence Logs & Timeline
- Persistent Room database recording sessions, TX/RX packets, ACKs, MTU/PHY/RSSI changes, bond transitions, and GATT errors.
- Filter timelines by **ALL / TX / RX / INTERNAL** and by specific characteristic UUID.
- Human-readable GATT status code decoding (`GATT_ERROR_133`, `CONN_TIMEOUT`, `INSUFFICIENT_AUTH`, etc.).
- Export full logs (`.txt`) or per-session packets (`.csv`) to `Downloads/` using scoped `MediaStore` storage.

### Persistent Settings
- Backed by `AppPreferences` (`SharedPreferences`): Scan Mode, Preferred MTU, GATT Queue Spacing Delay, Auto-Reconnect, Logging Detail Level, Data Viewer Format, Auto-Snapshot, Retention Policy, and Clear Database.

---

## Documentation

| Guide | Description |
|---|---|
| [Architecture](docs/ARCHITECTURE.md) | MVVM + Repository layers, serialized GATT queue, Room schema, API 26–35 compatibility |
| [Hardware Guide](docs/HARDWARE_GUIDE.md) | Deep BLE / RFCOMM radio controls, PHY, MTU, RSSI, cache refresh, safety rules |
| [Releasing & APKs](docs/RELEASING.md) | Tagging releases, signing secrets setup, and GitHub Actions APK publishing |
| [Contributing](CONTRIBUTING.md) | Development setup, code style, and pull request workflow |
| [Security Policy](SECURITY.md) | Hardware safety guarantees and vulnerability reporting |
| [Changelog](CHANGELOG.md) | Release history and notable changes |

---

## Building Locally

### Requirements
- Android Studio Ladybug / Meerkat or newer
- JDK 17+ (CI uses JDK 21 Temurin)
- Android SDK 35

### Clone & Build

```bash
git clone https://github.com/PraiseTechzw/BLEDiagnosticConsole.git
cd BLEDiagnosticConsole

# Build Debug APK
./gradlew assembleDebug

# Run Unit Tests
./gradlew testDebugUnitTest
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`

> **Note:** On a fresh clone, if `debug.keystore` is missing, generate one in the project root:
> ```bash
> keytool -genkey -v -keystore debug.keystore -storepass android \
>   -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
>   -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
> ```

---

## Releases & APKs

Pre-built APKs are automatically built and attached to [GitHub Releases](https://github.com/PraiseTechzw/BLEDiagnosticConsole/releases) whenever a version tag (`v*`) is pushed:

```bash
git tag -a v2.5.0 -m "Release v2.5.0 — Neumorphic UI & Deep Hardware Diagnostics"
git push origin v2.5.0
```

See [docs/RELEASING.md](docs/RELEASING.md) for configuring release keystore signing secrets.

---

## Safety & Compliance

- **Zero Automatic Writes**: Never writes to any peripheral characteristic automatically—not even upon connection.
- **Explicit Write Confirmation**: Safe Mode requires manual confirmation prior to transmitting raw bytes.
- **No Broad Storage Permissions**: Uses scoped `MediaStore.Downloads` on Android 10+ for all exports.

---

## License

Released under the [MIT License](LICENSE) — © 2026 PraiseTechzw.
