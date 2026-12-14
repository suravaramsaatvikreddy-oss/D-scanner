# Wireless Devices Scanner (Kotlin + Jetpack Compose)

An Android app built in Kotlin + Jetpack Compose that discovers active devices on your local Wi-Fi network (by scanning the local `/24` subnet concurrently and resolving hostnames / common ports) and compiles into an APK via GitHub Actions.

## How to Build the APK on GitHub
1. Create a new repository on GitHub and upload all files from this ZIP (including `.github/workflows/build-apk.yml`).
2. Go to **Actions -> Build Android APK -> Run workflow** (or push to `main`).
3. Download **`app-debug-apk`** from **Artifacts** to get `app-debug.apk`.
