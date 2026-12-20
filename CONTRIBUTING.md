# Contributing to MeterProbe

Thank you for helping improve **MeterProbe (BLEDiagnosticConsole)**!

## Getting Started

1. Fork the repository and create a branch from `main`:
   ```bash
   git checkout -b feat/my-feature
   ```
2. Build and verify locally:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
3. Ensure no secrets, private keystores, or `local.properties` files are staged.

## Code Guidelines

- **Language & UI**: Kotlin + Jetpack Compose with Material 3 and the shared components in `ui/components/NeumorphicComponents.kt`.
- **Architecture**: Follow **MVVM + Repository** (`ViewModel` + `StateFlow`, single source of truth via `BleRepository`).
- **Accessibility**: Maintain `48.dp` minimum touch targets on interactive elements and meaningful `contentDescription` values on icons.
- **BLE Safety**:
  - Never perform automatic characteristic writes without explicit user interaction.
  - Always route `BluetoothGatt` operations through `BleManager`'s serialized queue (`awaitGate`).
  - Keep Android 13+ (`Build.VERSION_CODES.TIRAMISU`) overloads paired with API 26–32 fallbacks.
- **Commit Messages**: Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `refactor:`, `chore:`, `ci:`).

## Pull Request Checklist

- [ ] Project compiles cleanly (`./gradlew assembleDebug`)
- [ ] New UI follows the dark soft-neumorphic theme tokens in `ui/theme/`
- [ ] No hardcoded API keys or signing secrets
- [ ] Updated `CHANGELOG.md` / `docs/` when changing user-facing behavior
