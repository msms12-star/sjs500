# SJS 500 MEET — Web, Android APK & iOS Setup Guide

## 1. Host the Website (1 Codebase = Web + App Synced)
1. Upload `index.html`, `manifest.json`, and `sw.js` to **GitHub Pages** or **Firebase Hosting**.
2. **Important for Google Sign-In**: Open Firebase Console (`sjs500quiz-58d7d`) → **Authentication** → **Settings** → **Authorized domains** → add your live domain (for example, `msms12-star.github.io` or your custom domain).

## 2. Get a Downloadable Android `.apk` (2 Easy Ways)
### Option A: 1-Click Cloud Build via GitHub Actions (Included)
1. Push all files in this folder (including `.github/workflows/build-apk.yml`) to a GitHub repository.
2. Open the **Actions** tab in GitHub → select **Build SJS 500 MEET Android APK** → download `SJS-500-MEET-APK` (`app-debug.apk`).

### Option B: Zero-Code APK via PWABuilder
1. Open [pwabuilder.com](https://www.pwabuilder.com/), paste your hosted `https://...` URL, and click **Package for Stores → Android → Download** to get a signed `.apk` / `.aab`.
   *(Tip: If you set `"server": { "url": "https://YOUR-SITE-URL" }` in `capacitor.config.json`, any future website edit updates the installed Android & iOS app automatically without rebuilding the APK.)*

## 3. Build for iOS (iPhone / iPad)
1. On a Mac with Xcode installed, run:
   ```bash
   npm install && npm run build
   npx cap add ios && npx cap sync ios && npx cap open ios
   ```
2. Enable **Camera** (`NSCameraUsageDescription`) and **Microphone** (`NSMicrophoneUsageDescription`) in `Info.plist`, then Archive/Run in Xcode.
