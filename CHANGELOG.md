# Changelog

All notable changes to **MeterProbe (BLEDiagnosticConsole)** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.5.0] - 2026-12-20

### Added
- **Custom Adaptive App Icon** with cyan-to-emerald radar emblem and full multi-density launcher PNGs (`mdpi`–`xxxhdpi`).
- **Dark Soft-Neumorphic Material 3 Design System** featuring raised beveled cards, inset payload wells, ambient gradient canvas, and bundled local Google Fonts (`Space Grotesk`, `Inter`, `JetBrains Mono`).
- **Classic Bluetooth Discovery & RFCOMM SPP Console** (`ClassicConsoleScreen`) with live inquiry discovery, device class labeling, ASCII/HEX streaming, optional `\r\n` terminator, and session logging.
- **State Snapshot Screen** (`SnapshotScreen`) for bulk-reading all readable GATT characteristics with live progress, smart decoding, and `.txt` export via `MediaStore`.
- **Deep Hardware Radio Layer** on `DeviceScreen`:
  - One-tap & live-polling **Remote RSSI**
  - **MTU Negotiation** (`23` / `128` / `247` / `517` B)
  - **LE PHY Switcher** (`1M` / `2M High` / `Coded LR`)
  - **Connection Interval Priority** selector (`Low Power` / `Balanced` / `High Speed`)
  - **GATT Cache Refresh** (`gatt.refresh()` + rediscovery)
  - **Bond State Tracking** and pairing action
- **Characteristic Renaming** in GATT Explorer persisted per device in Room.
- **Protocol Suggestion Hints** and favorite deletion in Protocol Lab.
- **Persistent Settings** (`AppPreferences`) wired directly to scan mode, MTU, GATT queue delay, auto-reconnect, logging level, data viewer format, and retention policy.
- **GitHub Repository Suite**: CI/CD APK & Release workflows, architecture/hardware/release docs, issue & PR templates, Dependabot, MIT License, Security Policy, and Contributing Guide.

### Fixed
- **Serialized GATT Queue Gate**: Awaits actual async `BluetoothGattCallback` completion (with timeout and configurable spacing delay) to prevent Error 133 collisions.
- **Android 13+ (API 33+) GATT API Compatibility**: Uses modern byte-array callback/write overloads with API 26–32 fallbacks.
- **GATT Handle Leak**: Properly closes `BluetoothGatt` handles on disconnect.
- **Timeline Filter Bug**: Fixed `"INTERNAL"` filter chip mismatch (previously checked `"EVENT"`).
- **PacketLogEntity Alignment**: Resolved missing/mismatched fields across `LogViewModel`, `TimelineScreen`, `TimelineViewModel`, and `ProtocolLabViewModel`.
- **Deprecated APIs**: Replaced `toLowerCase(Locale.US)`, `BluetoothAdapter.getDefaultAdapter()`, `statusBarColor`, and `ExposedDropdownMenu` anchor deprecations.
- **Placeholder Icons**: Replaced placeholder `ArrowBack`/`MoreVert` icons in `LogScreen` with proper Bluetooth/Schedule Material icons and enforced 48dp accessible touch targets across controls.

## [1.0.0] - 2026-03-22

### Added
- Initial MeterProbe BLE scanner, GATT explorer, write console, packet log database, and session timeline.
