# Architecture Overview

MeterProbe follows clean **MVVM + Repository** architecture built on Kotlin Coroutines, `StateFlow`/`SharedFlow`, Room, and Jetpack Compose (Material 3).

```
UI Layer (Jetpack Compose + Neumorphic M3 Components)
  ├── DashboardScreen / DashboardViewModel
  ├── ScanScreen / ScanViewModel (BLE + Classic BT)
  ├── DeviceScreen / DeviceViewModel (Hardware HUD)
  ├── GattExplorerScreen / GattExplorerViewModel
  ├── SnapshotScreen (Bulk Read & Decode)
  ├── ProtocolLabScreen / ProtocolLabViewModel
  ├── ConsoleScreen / ConsoleViewModel
  ├── ClassicConsoleScreen (RFCOMM SPP)
  ├── LogScreen / LogViewModel
  ├── TimelineScreen / TimelineViewModel
  └── SettingsScreen / SettingsViewModel
          │
          ▼
Repository Layer
  └── BleRepository (Unified BLE + Classic + Room + AppPreferences)
          │
     ┌────┴──────────────────────┐
     ▼                           ▼
Hardware Layer              Persistence Layer
  ├── BleManager              ├── AppDatabase (Room)
  │    ├── Serialized Queue   │    ├── SessionEntity
  │    ├── API 26–35 GATT     │    ├── PacketLogEntity
  │    ├── PHY / MTU / RSSI   │    ├── FavoriteProtocolEntity
  │    └── Adapter Receiver   │    ├── DeviceProfileEntity
  └── ClassicBluetoothManager │    └── GattLabelEntity
       ├── RFCOMM SPP Socket  └── AppPreferences
       └── Inquiry Receiver        (SharedPreferences)
```

## Key Design Decisions

### 1. Serialized GATT Operation Queue (`BleManager`)
Android's `BluetoothGatt` stack allows only **one in-flight operation** at a time. Issuing overlapping calls causes dropped reads/writes and **GATT Error 133**. `BleManager` routes every GATT call through a single-consumer `Channel` paired with a `CompletableDeferred<Unit>` gate that completes inside the real async `BluetoothGattCallback` (with a 4s safety timeout and configurable spacing delay).

### 2. Android 8.0–15 (API 26–35) Compatibility
- **API 33+ (`TIRAMISU`)**: Uses byte-array overloads for `writeCharacteristic`, `writeDescriptor`, `onCharacteristicRead`, `onCharacteristicChanged`, and `onDescriptorRead`.
- **API 26–32**: Cleanly falls back to legacy value-based methods.
- **BroadcastReceivers**: Registered with `RECEIVER_NOT_EXPORTED` on API 33+.

### 3. Enriched Protocol Layer
`BleRepository.enrichedGattServices` combines runtime-discovered services with:
- Standard Bluetooth SIG 16-bit Service/Characteristic/Descriptor names (`GattUtils`)
- Proprietary meter UUID prefix labels (`5f78df94`, `64b4e8b5`, `42c3dfdd`, `b7de1eea`)
- User-authored per-device labels persisted in Room (`GattLabelEntity`)

### 4. Scoped Storage Exports
All `.txt` and `.csv` exports use `MediaStore.Downloads` on Android 10+ (API 29+) and never require `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`.
