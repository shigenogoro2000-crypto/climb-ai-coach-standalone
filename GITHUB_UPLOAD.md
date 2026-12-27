# Upload this project to GitHub (browser only)

1. Download and extract `Climb_AI_Coach_v0_5_AutoObserver.zip`.
2. Open the GitHub repository's **Code** tab.
3. Choose **Add file → Upload files**.
4. Upload the project contents directly into the repository root. Do not upload the ZIP as one file and do not create an extra parent folder.
5. Make sure `.github/workflows/build.yml` is present at the repository root. If your file picker hides dot-folders, create this path manually in GitHub using **Add file → Create new file** and paste the contents of `.github/workflows/build.yml` from the extracted package.
6. Commit the changes to the `main` branch.
7. Open **Actions** and select **Build Climb AI Coach Automatic Observer APK**.
8. When the run succeeds, download artifact `climb-coach-auto-observer-apk` and extract `app-debug.apk`.

## If replacing an earlier version
Upload the updated `android/`, `.github/`, `docs/`, `README.md`, `RUN.md`, `CHANGELOG.md`, and `GITHUB_UPLOAD.md` paths, replacing files with the same paths. Add new files such as `SideDetectionStabilizer.kt` and the Android unit tests. Keep the folder paths exactly as shown.

The Android APK uses the offline Kotlin engine and does not call the Python backend. The `backend/` folder is retained for development/reference tests only.
