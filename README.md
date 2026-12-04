# VersionHunterX 13.60 — APK Radar

VersionHunterX is a native Android application built with Kotlin, Jetpack Compose and Material 3. It searches for **APK release files only**.

## Current functionality

- Search APK release assets on GitHub, Codeberg and GitLab.
- Search the F-Droid repository index for APK packages.
- Search exact GitHub/Codeberg repository names using `owner/repo`.
- Select one or several sources.
- Hide or include prereleases.
- Filter results by filename, repository or source.
- Sort by release date, APK size, filename or source.
- Limit results to the last 30, 90 or 365 days.
- Save and remove favorites.
- Keep recent search queries locally.
- Download APK files through Android DownloadManager.
- View download status, cancel downloads and open completed APKs.
- Calculate and copy SHA-256 hashes after successful downloads.
- Open a VirusTotal lookup by SHA-256 when a hash is available.
- Configure Wi-Fi-only downloads and local search-history behavior.

## Important limitations

- Search is limited to public APIs and public release assets.
- GitHub, Codeberg and GitLab APIs may apply rate limits.
- F-Droid index search can take longer because the public index is downloaded.
- GitCode and Gitee are not enabled in this build because their public release APIs are not implemented here.
- SHA-256 identifies a file; it is not a malware scan and does not prove that an APK is safe.
- VirusTotal opens an external lookup page. VersionHunterX does not upload APK files to VirusTotal.

## Build APK with GitHub Actions

1. Open the repository's Actions tab.
2. Select **Build VersionHunterX APK**.
3. Download the `VersionHunterX-apk` artifact from a successful run.
4. The artifact contains debug and release APKs. The release APK is unsigned unless signing secrets are configured.

The workflow uses JDK 17 and Gradle 8.7.

## Compatibility

- Minimum Android version: Android 5.0 (API 21).
- Compile / target SDK: 34.
- Java / Kotlin bytecode target: 17.
