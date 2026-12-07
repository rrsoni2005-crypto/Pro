# Complete Guide: Building and Publishing Your Android App to GitHub

This comprehensive, step-by-step guide walks you through preparing your Android project, generating signed release and debug APKs, setting up a GitHub repository, publishing via GitHub Releases or GitHub Actions, and avoiding common mistakes.

---

## 1. Preparing the Project

Before generating an APK for production or public release, ensure your project is properly configured and builds without errors.

### A. Verify Build Success in Android Studio
1. Open your project in Android Studio.
2. In the top menu, go to **Build > Make Project** (or press `Ctrl+F9` on Windows/Linux, `Cmd+F9` on macOS).
3. Check the **Build** output window at the bottom to ensure zero compilation or syntax errors.

### B. Check `build.gradle.kts` (or `build.gradle`)
Open your app-level build file (`app/build.gradle.kts`) and verify:
- **`compileSdk` and `targetSdk`**: Aligned with current Android requirements (e.g., API 34+ or 36).
- **`minSdk`**: Set appropriately for your target audience (e.g., API 24).
- **Dependencies**: All required libraries are declared without missing or conflicting versions.
- **Signing Configs**: For release builds, ensure your release signing configuration (`signingConfigs { create("release") { ... } }`) is correctly set up with your upload keystore (`.jks`), store password, key alias, and key password.

### C. Set Application ID and Versioning
In `app/build.gradle.kts` under `defaultConfig`:
```kotlin
defaultConfig {
    applicationId = "com.yourname.appname" // Unique identifier for Google Play / devices
    minSdk = 24
    targetSdk = 36
    versionCode = 1                        // Integer incremented for each update
    versionName = "1.0"                    // User-facing version string
}
```

---

## 2. Generating the APK

### A. Generating a Signed Release APK (For Distribution)
1. In Android Studio, go to **Build > Generate Signed Bundle / APK...**
2. Select **APK** and click **Next**.
3. **Key store path**: Click **Create new...** if you don't have a keystore. Choose a secure location, set a strong password, fill in key alias, validity (e.g., 25 years), and certificate details. *(Store your keystore file safely! If you lose it, you cannot update your app on Google Play).*
4. Select your keystore file, enter passwords, and click **Next**.
5. Choose build variant **`release`**.
6. Select signature versions **V1 (Jar Signature)** and **V2 (Full APK Signature Scheme)**.
7. Click **Finish**. Android Studio will compile and sign your APK.
8. **Location**: Find your signed release APK at:
   `app/build/outputs/apk/release/app-release.apk`

### B. Generating a Debug APK (For Testing)
If you just want a quick test build:
1. Go to **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
2. **Location**: Find your debug APK at:
   `app/build/outputs/apk/debug/app-debug.apk`

### C. Verifying the APK
- Transfer `app-debug.apk` or `app-release.apk` to an Android device or emulator.
- Install and launch the app to verify navigation, features, and performance before public release.

---

## 3. Creating a GitHub Repository

### A. Create Repository on GitHub
1. Log in to [GitHub](https://github.com) and click the **`+`** icon in the top-right corner -> **New repository**.
2. Enter your repository name (e.g., `pro-cut-studio`).
3. Set visibility to **Public** or **Private**.
4. Check **Add a README file**.
5. Under **Add .gitignore**, select **Android**.
6. Choose a license (e.g., MIT).
7. Click **Create repository**.

### B. Initialize Local Git Repository & Push
Open your terminal in the project root directory and run:

```bash
# 1. Initialize git repository
git init

# 2. Link remote GitHub repository
git remote add origin https://github.com/your-username/your-repo-name.git

# 3. Pull initial README and gitignore from GitHub
git pull origin main --allow-unrelated-histories

# 4. Stage all project source files
git add .

# 5. Commit changes
git commit -m "Initial commit: Pro-Cut Studio professional video editor Android app"

# 6. Push to GitHub main branch
git branch -M main
git push -u origin main
```

---

## 4. Publishing the APK on GitHub

You can make your APK easily downloadable for users using GitHub Releases or automate builds with GitHub Actions.

### Option A: Using GitHub Releases (Manual Upload)
1. Go to your repository on GitHub.
2. On the right sidebar, click **Releases** -> **Create a new release** (or *Draft a new release*).
3. **Tag version**: Enter a tag like `v1.0.0`.
4. **Release title**: Enter `Pro-Cut Studio v1.0.0 Release`.
5. **Description**: Add release notes, features list, and installation instructions.
6. **Attach binaries**: Drag and drop your compiled `app-release.apk` (or `app-debug.apk`) into the binaries attachment box.
7. Click **Publish release**. Users can now download the APK directly from the releases page!

### Option B: Using GitHub Actions (Automated Build on Push/Tag)
You can configure GitHub Actions to automatically build your APK whenever you push code or create a release tag.

Create a file named `.github/workflows/build-apk.yml` in your project root:

```yaml
name: Build Android APK

on:
  push:
    branches: [ "main" ]
    tags:
      - 'v*'
  pull_request:
    branches: [ "main" ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'

      - name: Set up Android SDK
        uses: android-actions/setup-android@v3

      - name: Grant execute permission for gradlew
        run: chmod +x gradlew

      - name: Build Release APK
        run: ./gradlew assembleRelease

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: pro-cut-studio-release-apk
          path: app/build/outputs/apk/release/*.apk
```

---

## 5. Common Mistakes and How to Avoid Them

1. **Forgetting to Sign the Release APK**: Unsigned release APKs cannot be installed on Android devices. Always use the Generate Signed Bundle / APK wizard with a valid keystore.
2. **Pushing Sensitive Files to GitHub**:
   - Never commit `local.properties`, `debug.keystore`, release `.jks` keystores, or `.env` files with secret API keys.
   - Ensure your `.gitignore` includes:
     ```gitignore
     # Built application files
     *.apk
     *.aab

     # Local files
     local.properties
     .idea/
     .gradle/
     build/
     app/build/
     *.iml
     *.jks
     *.keystore
     .env
     ```
3. **Missing Gradle Wrapper Executable Permission**: On Linux/macOS runners in CI/CD, `./gradlew` must have execution permission (`chmod +x gradlew`).
4. **Hardcoding API Keys**: Use `BuildConfig` fields or Secrets configuration to inject API keys securely at build time.
5. **Not Testing the APK**: Always install the exact generated APK on a physical device or emulator before sharing it publicly.

---

## 6. Verification Checklist

- [ ] Project builds successfully in Android Studio (`Build > Make Project`).
- [ ] Application ID, Version Code, and Version Name are properly configured in `app/build.gradle.kts`.
- [ ] Release APK is signed with a secure keystore.
- [ ] `.gitignore` correctly excludes `build/`, `.idea/`, `.gradle/`, and keystore files.
- [ ] Code is committed and pushed to GitHub.
- [ ] APK is uploaded to GitHub Releases or built successfully via GitHub Actions.
- [ ] APK successfully downloads and installs on a test Android device.
