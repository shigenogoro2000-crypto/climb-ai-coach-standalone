# Changelog

## v0.4.0 — Standalone Android prototype

- Bundled the 40-Icon Patch 5.1 JSON database into Android assets.
- Ported the lightweight draft ranking and doctrine suggestion logic to Kotlin.
- Removed the Server URL and API key fields from the Android app.
- Removed the Android app's Internet permission and API client.
- Updated GitHub Actions to `android-actions/setup-android@v4` to avoid the deprecated SDK `tools` package.
- Kept the Python backend as a developer/reference implementation, not an Android runtime dependency.
- Clarified that the user still confirms each pick/ban manually; OCR does not yet verify selection states.
