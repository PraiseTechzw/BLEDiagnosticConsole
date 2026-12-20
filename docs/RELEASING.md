# Releasing, Tagging & APK Publishing

This repository uses **GitHub Actions** to build APKs and publish GitHub Releases automatically whenever a version tag matching `v*` is pushed.

## Automated Workflow

- **Workflow**: `.github/workflows/release.yml`
- **Trigger**: Push any tag starting with `v` (e.g., `v2.5.0`) or manually via **Actions → Release APK → Run workflow**.
- **Outputs attached to the GitHub Release**:
  - `MeterProbe-<tag>-debug.apk` (always built and installable immediately)
  - `MeterProbe-<tag>-release.apk` (signed if signing secrets are configured) or `MeterProbe-<tag>-release-unsigned.apk` (if unsigned)
  - `SHA256SUMS.txt` (SHA-256 verification checksums for every APK)

## Creating a Release Tag

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` if cutting a new version.
2. Update `CHANGELOG.md`.
3. Commit and push to `main`:
   ```bash
   git add -A
   git commit -m "chore(release): prepare v2.5.0"
   git push origin main
   ```
4. Create and push an annotated Git tag:
   ```bash
   git tag -a v2.5.0 -m "Release v2.5.0"
   git push origin v2.5.0
   ```
5. Check **GitHub → Actions → Release APK**. When finished, the release and APK downloads appear under **GitHub → Releases**.

## Optional: Signing Release APKs in CI

To produce signed release APKs without committing your keystore, add these **Repository Secrets** under **Settings → Secrets and variables → Actions**:

| Secret Name | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded `.jks` / `.keystore` file (`base64 -w0 release.jks`) |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Key alias |
| `RELEASE_KEY_PASSWORD` | Key password |

If these secrets are not configured, the workflow still succeeds and attaches both the installable debug APK and an unsigned release APK.
