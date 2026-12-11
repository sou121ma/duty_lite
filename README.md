# Duty Lite (Android)

**Duty Lite** is an ultra-lightweight native Android (Kotlin) WebView application that wraps `https://sou121ma.thsite.top/duty/` in a fast, full-screen standalone mobile experience.

- **App Name:** Duty Lite
- **Version:** `1.1` (`versionCode = 2`)
- **Platform:** Android (minSdk 24, targetSdk 36)
- **Automated Releases:** GitHub Actions (`.github/workflows/android-release.yml`)

---

## Features

- Launches directly into `https://sou121ma.thsite.top/duty/` with no splash screen, home dashboard, or browser controls.
- Full-screen `MATCH_PARENT` edge-to-edge WebView with immersive status/navigation bars (swipe from edge to temporarily reveal system bars) and safe display-cutout / soft-keyboard (`adjustResize`) handling.
- JavaScript, DOM storage, cookies & third-party cookies, file uploads (zero-permission system picker), and file downloads (`DownloadManager`).
- Smart Android Back button handling (navigates WebView history when available; exits normally on the root page) and state preservation across portrait/landscape rotations.
- Instant offline / network error screen with a **Retry** button.
- Minimal dependencies with R8 code shrinking and resource shrinking enabled for release builds.

---

## Project Structure

```text
.
├── .github/
│   └── workflows/
│       └── android-release.yml
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── ui/
│       │   │   │   ├── DutyLiteScreen.kt
│       │   │   │   └── theme/
│       │   │   └── webview/
│       │   │       ├── DutyUrlPolicy.kt
│       │   │       ├── DutyWebViewFactory.kt
│       │   │       ├── DutyWebViewModel.kt
│       │   │       └── NetworkStatus.kt
│       │   └── res/
│       └── test/
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── settings.gradle.kts
└── README.md
```

---

## Local Build Instructions

### Prerequisites
- JDK 21
- Android SDK (API 36)

### Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Release APK
Provide a signing keystore via environment variables:
```bash
export KEYSTORE_PATH="$PWD/my-upload-key.jks"
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

./gradlew :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

---

## Uploading the Project to GitHub

1. Create a new empty repository on GitHub (do **not** initialize with a README or `.gitignore`).
2. From the project root directory, run:
   ```bash
   git init
   git add .
   git commit -m "Initial Duty Lite v1.1 Android app"
   git branch -M main
   git remote add origin https://github.com/<YOUR_USERNAME>/<YOUR_REPO>.git
   git push -u origin main
   ```

*(Optional — Persistent Signing Key for Updates)*: To sign every release with the same upload key across versions, add these repository secrets under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`: Base64-encoded contents of your `.jks` keystore (`base64 -w 0 my-upload-key.jks`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password (for alias `upload`)

If these secrets are not set, the workflow automatically generates a release signing key at build time so releases succeed with zero manual setup.

---

## Creating the `v1.1` Tag and Publishing a Release

### Option 1: Push a Version Tag (Automatic)
```bash
git tag v1.1
git push origin v1.1
```
GitHub Actions will automatically:
1. Run unit tests.
2. Build the optimized release APK.
3. Rename the APK to `Duty-Lite-v1.1.apk`.
4. Create the **Duty Lite v1.1** GitHub Release with release notes, SHA-256 checksum, and the attached `Duty-Lite-v1.1.apk`.

### Option 2: Manual Trigger (`workflow_dispatch`)
1. Open your repository on GitHub and click the **Actions** tab.
2. Select **Android Release Build**.
3. Click **Run workflow**, enter `v1.1` (default), and click **Run workflow**.
