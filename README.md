# VersionHunterX 14.3 — APK Radar

Native Android app built with Kotlin, Jetpack Compose and Material 3.

## Built-in app updater
- Checks the repository's GitHub Releases API for stable releases newer than the installed app version.
- Automatically checks when Settings is opened and also provides a manual check button.
- Shows release version, notes, APK filename and file size.
- Downloads the APK using Android DownloadManager and its standard notification.
- Android asks the user to confirm installation; the app never silently installs an APK.
- A release must have a numeric version tag/name newer than the installed version and contain an APK asset.
- To publish an update, create a GitHub Release with a tag such as `v14.4` and attach the release APK.

## Existing functionality
- Searches APK assets from public GitHub, Codeberg and GitLab releases, plus F-Droid.
- Release filters, prerelease toggle, date filters, architecture labels, sorting and CSV export.
- Favorites, search history, Android DownloadManager, download queue and SHA-256.
- External VirusTotal hash lookup; APK files are not uploaded by the app.
- Material 3 customization: themes, accent palettes, card styles, density and text scaling.
- Optional modified-version search panel with editable external search shortcuts.
- JSON backup and restore for supported app data.

## Security and compatibility
- SHA-256 identifies a file; it is not an antivirus scan and does not prove that a file is safe.
- Architecture is inferred from filenames and is not a guarantee of compatibility.
- Third-party APKs should be reviewed before installation.
- Minimum Android 5.0 (API 21); compile/target SDK 34; Java/Kotlin target 17.
- Release APKs must be signed with the same signing key as the installed app to install as an in-place update.
