# VersionHunterX 14.2 — APK Radar

Native Android app built with Kotlin, Jetpack Compose and Material 3. VersionHunterX searches **APK files attached to public releases** and APK packages in the F-Droid repository index.

## Search sources
- GitHub public releases.
- Codeberg public releases.
- GitLab public releases.
- F-Droid repository index.
- Parallel search across selected sources; one failed source does not erase results from the others.
- Exact `owner/repo` lookup where supported.
- Search by repository or app name; F-Droid matches package ID and app name.
- Only HTTPS APK files ending in `.apk` are returned.

## Search controls
- Include or hide prereleases.
- Release date windows: all, 30, 90 or 365 days.
- Filter the current result list by filename, repository or source.
- Filter by Universal, ARM64, ARMv7, x86_64 or x86 labels inferred from filenames.
- «Для моего устройства» filter uses Android's reported supported ABIs. Universal and files with no ABI marker remain visible because their compatibility cannot be established from the filename.
- Sort by date, size, name, source or stars.
- Export the currently visible result list as CSV to the clipboard.
- Search history with quick repeat.

## APK result cards
- Repository, source, release version, date, file size and stars.
- Filename-based architecture label.
- Expandable release notes.
- Add/remove favorites.
- Open the repository page.
- Copy or share the direct APK URL.
- Download through Android DownloadManager.

## Library and download tools
- Local favorites.
- Download queue with progress/status.
- Cancel or remove downloads.
- Open completed APKs using Android's package installer.
- SHA-256 digest calculated after a completed download.
- Copy the digest and open an external VirusTotal hash lookup.
- Export and restore a validated JSON backup of supported settings, favorites, search history and saved SHA-256 values. Restore merges with existing data.

## Settings
- Prerelease visibility.
- Wi-Fi-only downloads.
- Search history saving.
- Download completion notifications.
- Show/hide architecture labels and release notes.
- JSON backup export/import.

## Security and limitations
- The app does not claim that every APK is safe.
- SHA-256 identifies a file; it is not an antivirus scan and does not prove that a file is safe.
- VirusTotal opens an external hash lookup. The app does not upload APK files to VirusTotal.
- Architecture is inferred from filenames and is not a guarantee of compatibility.
- Search uses public APIs and public release assets; API rate limits may apply.
- GitCode and Gitee are not implemented in this build.
- Release APKs are unsigned unless signing secrets are configured in GitHub Actions.
- Backups are manual. Store copied JSON somewhere safe.

## Compatibility
- Minimum Android: 5.0 (API 21).
- Compile / target SDK: 34.
- Java / Kotlin bytecode target: 17.

## Build
GitHub Actions workflow: **Build VersionHunterX APK**. A successful run publishes the `VersionHunterX-apk` artifact containing debug and release APKs.


## Version 14.1 — Mod discovery and quick panel
- Optional modified-version search panel controlled from Settings.
- External search shortcuts for 5play, GitHub, Modrinth, CurseForge and general web search.
- Editable quick-search buttons: add custom title/query/provider and remove entries.
- Search opens in the browser; this app does not fetch or install modified APKs.
- Fixed the 14.0 build error: the Search page now obtains its Compose clipboard manager before CSV export.
- Third-party modified APKs are unverified; inspect permissions and source before considering installation.


## Version 14.2 — Full interface customization
- Live theme selection: dark, AMOLED black, light and Android system.
- Six accent palettes: purple, lavender, blue, teal, pink and orange.
- Gradient accent preference, logo visibility, navigation style, animation and divider toggles.
- APK card shape and density controls.
- Global text scale from 85% to 125%.
- One-tap appearance reset.
- Appearance preferences and mod-search preferences are included in JSON backup.
