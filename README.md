# VersionHunterX 13.50 — APK Radar

VersionHunterX is a native Android app built with Kotlin, Jetpack Compose and Material 3. It searches for **APK files**, not generic project pages, across public release assets and the F-Droid package repository.

## What it does

### APK discovery
- Search GitHub, Codeberg, GitLab, GitCode and Gitee repositories by project/app name.
- Open an exact repository with `owner/repo` on supported source platforms.
- Search F-Droid packages.
- Add your own repositories to the **My repositories** source.
- Results contain APK assets only; source code archives and unrelated release files are ignored.
- View release version, date, file size, project description, stars and release notes when the source provides them.

### Organize and compare
- Favorites and recent searches.
- Search within results.
- Sort by release date, largest/smallest APK, project/file name, stars or source.
- Hide pre-releases and filter old releases (30/90/365 days).
- Filter results by text or show only entries with a published SHA-256 digest.
- Select all supported sources with one tap.
- Filter APK names by the device ABI when the asset name contains architecture information.
- Open up to 30 releases for a repository and compare two APK entries.

### Downloads and verification
- Download through Android DownloadManager.
- View download progress, cancel or remove completed downloads, and open the installer.
- Calculate SHA-256 for downloaded files and copy hashes.
- Open a VirusTotal lookup page when a SHA-256 hash is available.
- SHA-256 verifies file identity/integrity; it does **not** prove an APK is safe. VirusTotal results are external reputation information, not a guarantee.

### Personalization and convenience
- System, light, dark and AMOLED themes.
- Five selectable accent colors plus Material You dynamic colors.
- Material You dynamic colors on supported Android versions.
- Optional API token setting for supported services (GitHub token raises its unauthenticated API rate limit).
- Optional Wi-Fi-only downloads. The Android installer prompt after a download is disabled by default and can be enabled in settings.
- Optional background favorite-update checks.
- Backup and restore of favorites, search history, custom repositories, source selection and most preferences. API tokens are deliberately excluded from app backups and export files.
- Home-screen quick-search widget.
- Installed-app list with F-Droid version lookup.

## Build APK with GitHub Actions

1. Open the repository's **Actions** tab.
2. Select **Build VersionHunterX APK**.
3. Download the `VersionHunterX-apk` artifact from a successful run.
4. The artifact contains debug and release APKs. The release APK is unsigned unless signing secrets are configured.

The workflow uses JDK 17 and Gradle 8.7. Android Gradle Plugin downloads the required Android SDK components on the GitHub runner.

## Optional signed release

Add these repository secrets under **Settings → Secrets and variables → Actions**:

- `KEYSTORE_BASE64` — Base64-encoded keystore file.
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

When all signing values are available, the release build is signed. Keep the keystore and passwords private and make a secure backup.

## Compatibility

- Minimum Android version: Android 5.0 (API 21).
- Compile / target SDK: 34.
- Java / Kotlin bytecode target: 17.

## Important safety note

Only install APKs from sources you trust. Review the project, release notes, permissions and independent reputation information before installing. A matching SHA-256 hash only confirms that a file matches a known hash; it is not a malware scan.

## Version 13.50 final engineering updates

- Expanded sorting to six modes and added a SHA-256-availability filter.
- Added five accent-color presets and persistent preferences.
- Backup/restore now includes source selection and most settings (never API tokens).
- All supported public sources are enabled by default; one-tap source selection is available.
- Added stricter custom repository validation and HTTPS + `.apk` validation before downloads.
- Disabled Android automatic data backup to avoid copying locally stored API tokens to cloud/device backups.
- Sanitized downloaded filenames and fixed a concurrent search-error collection race.
- Bumped app version to 13.50 / versionCode 13.

## Version 9.0 engineering updates

- Added GitCode and Gitee as APK release sources, including exact `owner/repo` lookup and custom repository entries.
- Added source-specific token handling for GitCode and Gitee APIs.
- Expanded source selection to seven options, including the personal repository collection.

## Version 8.0 engineering updates

- More defensive HTTPS networking and clearer HTTP/API-limit errors.
- Bounded concurrent repository requests to reduce request bursts.
- Strict APK asset filtering for GitHub, Codeberg and GitLab releases.
- Corrected custom-repository search so an unmatched query returns no results instead of silently showing every saved repository.
- Explicit AndroidX Core, Lifecycle and Material icon dependencies.
- Version code increased for upgrade compatibility.
