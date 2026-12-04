# VersionHunterX 16.0 — APK Radar

Native Android app built with Kotlin, Jetpack Compose and Material 3.

## Version 14.5 dashboard and search improvements
- Added a dedicated overview dashboard with live local counters for favorites, search history and SHA-256 records.
- Added device diagnostics: model, Android release, API level and supported ABIs.
- Added one-tap navigation from the dashboard to search, favorites, downloads and settings.
- Increased Codeberg release lookup from 10 to 30 releases per project.

## Search improvements in 14.4
- Searches up to 30 matching repositories per source and checks up to 30 releases per repository.
- F-Droid matching supports multi-word queries and normalizes case, punctuation, Cyrillic and Russian ё/е.
- Results are limited to actual APK assets in public releases and F-Droid packages.

## Built-in app updater
- Checks stable GitHub Releases newer than the installed app version.
- Automatically checks when Settings opens and has a manual check button.
- Shows version, release notes, APK filename and file size.
- Downloads with Android DownloadManager; Android asks for installation confirmation.
- In-place update requires the same signing key as the installed APK.

## Version 15.0 — APK Lab and portable backups
- Added a local APK inspector: reads package name, app label, version, target SDK, minimum SDK where available, file size and requested permissions.
- Calculates the selected APK SHA-256 locally and displays signing-certificate SHA-256 fingerprints when available.
- Added side-by-side APK comparison: package identity, version, signer fingerprint and permission changes.
- Added VirusTotal hash lookup without uploading the APK file.
- Added direct JSON backup save/restore through Android's system file picker.
- Inspection is local and does not install or execute the selected APK.

## Version 16.0 — Release Radar and exports
- Added a release watcher for favorited projects across GitHub, Codeberg, GitLab and F-Droid.
- Checks up to 8 unique favorite projects per run and offers one-tap download of a newer APK release.
- Added CSV file export for current search results using Android's system file picker; clipboard export remains available.
- Improved signing-certificate extraction using the platform signing-certificate flag on Android 9 and newer.

## Main features
- GitHub, Codeberg, GitLab and F-Droid search.
- Filters for prereleases, date, architecture and sorting.
- Favorites, search history, DownloadManager, download queue and SHA-256.
- External VirusTotal hash lookup; APK files are not uploaded by the app.
- Material 3 customization and editable modified-version search shortcuts.
- JSON backup and restore.

## Safety and compatibility
- SHA-256 identifies a file; it does not prove that the file is safe.
- Architecture is inferred from filenames and is not a compatibility guarantee.
- Minimum Android 5.0 (API 21), target SDK 34, Java/Kotlin 17.
