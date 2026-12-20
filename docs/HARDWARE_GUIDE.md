# Hardware Operating Guide

Practical reference for using MeterProbe's BLE and Classic Bluetooth diagnostic features against real hardware.

## BLE Connection & Radio Tuning

1. **Permissions**: On Android 12+, grant **Nearby Devices** (`BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`). On Android 8–11, grant **Fine Location**.
2. **Scanning**: Open **Scanner → BLE LE**, toggle filters to narrow by Service UUID, connectable-only advertising, or minimum RSSI dBm.
3. **Advertisement Inspection**: Tap the info icon (`i`) on any scan card to inspect TX Power, primary PHY, Manufacturer ID/data, and raw advertisement bytes.
4. **Hardware HUD** (after connecting):
   - **RSSI Probe**: Read signal strength once or enable **LIVE** polling every 2 seconds.
   - **MTU Negotiation**: Request `23`, `128`, `247`, or `517` bytes to maximize notification/write payload size.
   - **LE PHY**: Switch between `1M` (default), `2M` (higher throughput), and `Coded` (long range, hardware-dependent).
   - **Connection Priority**: Select `Low Power`, `Balanced`, or `High Speed` to adjust connection interval latency.
   - **Clear Cache**: Attempts best-effort `BluetoothGatt.refresh()` when peripheral firmware updates its GATT table.
   - **Pair / Bond**: Initiates OS-level bonding (`createBond()`) for encrypted characteristics.

## GATT Explorer & Smart Decoding

`GattUtils` automatically decodes common formats:

| UUID / Type | Decoded Output |
|---|---|
| `0x2A19` Battery Level | Percentage (`0–100%`) |
| `0x2A00`, `0x2A24`–`0x2A29` | UTF-8 Device Info strings |
| `0x2A07` Tx Power Level | Signed `dBm` |
| `0x2A6E` Temperature | Little-endian `°C` |
| `0x2A6F` Humidity | Little-endian `% RH` |
| `0x2902` CCCD | Notification / Indication enabled state |
| Generic Bytes | HEX, Printable ASCII, U8/I8/U16/U32/F32, Binary |

Tap the edit pencil on any characteristic to save a custom label for that device.

## Common GATT Status Codes

| Code | Name | Meaning / Fix |
|---|---|---|
| `0` | `SUCCESS` | Operation succeeded |
| `2` | `READ_NOT_PERMITTED` | Characteristic is write-only or encrypted |
| `3` | `WRITE_NOT_PERMITTED` | Characteristic is read/notify-only |
| `5` | `INSUFFICIENT_AUTH` | Trigger **Pair / Bond** in Device HUD |
| `8` | `CONN_TIMEOUT` | Device moved out of range or slept |
| `15` | `INSUFFICIENT_ENCRYPT` | Link must be bonded and encrypted |
| `19` | `PEER_TERMINATED` | Peripheral intentionally closed the connection |
| `133` | `GATT_ERROR_133` | Radio busy / collision; increase **GATT Queue Delay** in Settings |

## Classic Bluetooth (RFCOMM SPP)

1. Open **Scanner → Classic / Paired**.
2. Select a paired device or tap the scan button to run Classic inquiry discovery.
3. Open the **Classic SPP Console** (`UUID 00001101-0000-1000-8000-00805F9B34FB`), tap Connect, and exchange **ASCII** (with optional `\r\n`) or **HEX** frames.
