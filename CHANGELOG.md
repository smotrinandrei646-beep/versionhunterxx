# Changelog

## 9.0
- Added GitCode and Gitee as additional APK release sources.
- Added exact owner/repo lookup for GitCode and Gitee.
- Added optional API-token support for sources that require authentication.
- Updated launcher icon with the search-plus mark.

## 8.0 — APK Radar hardening

- Hardened HTTPS requests with bounded timeouts, redirect handling and clearer API error messages.
- Limited concurrent source lookups to reduce request bursts.
- Tightened APK asset matching for GitHub, Codeberg and GitLab releases.
- Fixed custom repository filtering: a query with no match now returns an empty result.
- Increased Android versionCode to 7 and versionName to 8.0.
- Added explicit Material icons, AndroidX Core and Lifecycle dependencies.
- Added a GitHub Actions workflow for debug/release APK builds and tagged releases.
- Reworked project documentation and safety notes.

## 7.0

- Native Android app using Kotlin, Jetpack Compose and Material 3.
- Multi-source APK search, favorites, search history, downloads, release comparison, settings and quick-search widget.
