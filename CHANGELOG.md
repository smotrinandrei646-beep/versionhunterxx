# Changelog

## 13.50 — Final feature update
- Added six result sorting modes: newest, largest, smallest, name, stars and source.
- Added a filter for entries with a published SHA-256 digest.
- Added five accent color presets alongside Material You dynamic colors.
- Expanded full backup/restore to include selected sources and most app preferences; API tokens are excluded.
- Enabled all public APK sources by default and added a one-tap select-all action.
- Added strict owner/repo validation for custom repositories.
- Added HTTPS-only and .apk filename checks before downloads, plus safe output filenames.
- Fixed concurrent source-error collection during multi-source searches.
- Set Android versionName to 13.50 and versionCode to 13.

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
