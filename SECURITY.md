# Security Policy

## Hardware & Protocol Safety Guarantees

MeterProbe interacts directly with physical Bluetooth Low Energy and Classic Bluetooth hardware, including smart utility meters. To protect connected equipment:

- **Zero Automatic Writes**: Connecting, discovering services, or opening screens never triggers a characteristic write.
- **Explicit Confirmation**: Safe Mode (enabled by default) displays a confirmation dialog showing the exact payload before any write is transmitted.
- **Scoped Permissions**: Exports use Android `MediaStore.Downloads` without requesting broad external storage permissions.
- **Local-Only Persistence**: Capture logs, sessions, favorites, and labels are stored strictly on-device in Room.

## Supported Versions

| Version | Supported |
|---|---|
| `2.5.x` | Yes |
| `< 2.5.0` | No (upgrade recommended) |

## Reporting a Vulnerability

Please **do not** open a public issue for security vulnerabilities. Email **praisetechzw@gmail.com** with:

- A description of the issue and affected component
- Steps to reproduce
- Device model and Android version
- Potential impact on device safety or data privacy

You will receive an acknowledgment within 72 hours.
