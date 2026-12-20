## Summary

Describe the change, why it is needed, and link any related issues (e.g., `Fixes #12`).

## Type of Change

- [ ] Bug fix (non-breaking change fixing an issue)
- [ ] New feature (non-breaking change adding functionality)
- [ ] UI / accessibility / theming update
- [ ] Hardware / BLE / Classic BT transport change
- [ ] Documentation or CI/CD update
- [ ] Breaking change

## Testing Performed

- [ ] `./gradlew assembleDebug testDebugUnitTest` passes locally or in CI
- [ ] Verified on a physical Android device (Model / Android API: ______)
- [ ] Tested runtime Bluetooth & Location permissions (granted and denied states)
- [ ] Confirmed UI touch targets (`>= 48.dp`), dark neumorphic theme tokens, and content descriptions

## Screenshots / Screen Recordings (if UI changed)

Attach before/after screenshots if this PR modifies Compose layouts or themes.

## Checklist

- [ ] No API keys, keystores, APKs, or personal device logs are committed
- [ ] User-facing strings live in `res/values/strings.xml`
- [ ] Documentation (`README.md`, `docs/`, or `CHANGELOG.md`) updated if behavior changed
