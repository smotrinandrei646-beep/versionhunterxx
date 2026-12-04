# VersionHunterX 13.80 — APK Radar

VersionHunterX is a native Android application built with Kotlin, Jetpack Compose and Material 3. It searches **APK files attached to public releases** and the F-Droid repository index.

## Search and discovery

- Search public APK release assets on GitHub, Codeberg and GitLab.
- Search APK packages in the F-Droid repository index by package ID or app name.
- Search exact repositories with `owner/repo` where supported by the source.
- Run searches across multiple selected sources in parallel.
- Keep results from working sources even if another selected source is unavailable.
- Display a clear error if every selected source fails.
- Hide or include prereleases.
- Filter found APKs by filename, repository and source.
- Filter architecture labels inferred from APK filenames: universal, ARM64, ARMv7, x86_64 and x86.
- Sort by release date, file size, filename, source or repository stars.
- Limit results to the last 30, 90 or 365 days.
- Show result count and combined APK size.

## APK cards

- Show repository, source, release version, date, file size and stars.
- Show the architecture label inferred from the APK filename.
- Expand release notes.
- Add or remove a result from favorites.
- Open the repository page.
- Copy or share the direct APK URL.
- Download the APK through Android DownloadManager.

## Favorites, downloads and integrity

- Save favorite APK metadata locally in JSON format.
- View download status and progress.
- Cancel or remove downloads.
- Open completed APK files.
- Calculate SHA-256 after a successful download.
- Copy a SHA-256 hash and open an external VirusTotal lookup.

## Settings

- Select prerelease visibility.
- Enable or disable Wi-Fi-only downloads.
- Enable or disable local search history.
- Enable or disable completion notifications.
- Show or hide filename-based architecture labels.
- Show or hide release notes.
- Export a local JSON backup of settings, favorites, search history and saved SHA-256 values.
- Restore a validated VersionHunterX JSON backup without deleting existing local data.

## Important limitations

- Search is limited to public APIs and public release assets.
- GitHub, Codeberg and GitLab APIs may apply rate limits.
- If one source is unavailable, the other selected sources can still return results.
- F-Droid index search can take longer because the public index is downloaded.
- Architecture labels are inferred from filenames; they are not a guarantee of device compatibility.
- GitCode and Gitee are not enabled because their public release APIs are not implemented.
- SHA-256 identifies a file; it is not a malware scan and does not prove that an APK is safe.
- VirusTotal opens an external lookup page. VersionHunterX does not upload APK files to VirusTotal.
- Release APKs are unsigned unless signing secrets are configured in GitHub Actions.
- Backup export is manual: the app copies JSON to the clipboard; store it somewhere safe yourself.

## Build APK with GitHub Actions

1. Open the repository's Actions tab.
2. Select **Build VersionHunterX APK**.
3. Download the `VersionHunterX-apk` artifact from a successful run.
4. The artifact contains debug and release APKs.

The workflow uses JDK 17 and Gradle 8.7.

## Compatibility

- Minimum Android version: Android 5.0 (API 21).
- Compile / target SDK: 34.
- Java / Kotlin bytecode target: 17.
