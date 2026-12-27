<div align="center">

<img src="docs/banner.jpg.png" alt="Vanishly — Clean. Save. Keep." width="100%" />

<br />

# Vanishly

**Clean. Save. Keep.**
Lightweight, privacy-first Media Cleaner, Document Organizer & Status Saver built with Kotlin & Jetpack Compose.

<p>
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android-34D399?style=for-the-badge&logo=android&logoColor=0B100F" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-10B981?style=for-the-badge&logo=kotlin&logoColor=white" />
  <img alt="Material 3" src="https://img.shields.io/badge/Design-Material%203-0F1715?style=for-the-badge" />
  <img alt="Storage" src="https://img.shields.io/badge/Privacy-On--Device-34D399?style=for-the-badge" />
  <img alt="Version" src="https://img.shields.io/badge/Version-1.0.0-34D399?style=for-the-badge" />
  <img alt="Min SDK" src="https://img.shields.io/badge/Min%20SDK-API%2024-0F1715?style=for-the-badge" />
</p>

<p>
  <a href="https://github.com/SatyamxAI/vanishly/releases/latest">Latest Release</a> ·
  <a href="PRIVACY_POLICY.md">Privacy Policy</a> ·
  <a href="https://github.com/SatyamxAI/vanishly/issues">Report a Bug</a> ·
  <a href="https://ko-fi.com/devsatyam">Support on Ko-fi</a>
</p>

</div>

---

## 📸 Screenshots

<div align="center">

| Home Dashboard | Media Cleaner | Document Organizer | Status Saver |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.jpg" alt="Vanishly Home Dashboard" width="210" /> | <img src="docs/screenshots/cleaner.jpg" alt="Vanishly Media Cleaner" width="210" /> | <img src="docs/screenshots/docs.jpg" alt="Vanishly Document Organizer" width="210" /> | <img src="docs/screenshots/status_saver.jpg" alt="Vanishly Status Saver (status thumbnails blurred for privacy)" width="210" /> |


</div>

---

## ✨ Features

### 🏠 Smart Home & Auto-Detected Dual Accounts
- Clean storage dashboard with separate tabs for **WA**, **WA Business**, and custom folders.
- **Auto-Detected Account Switching**
- A compact account switch icon with a badge appears in the top bar **only when 2 or more accounts are detected**.

### 🧹 Smart Media Cleaner
- Clean, real-time storage breakdown across **Images**, **Videos**, **Audio**, **Documents**, **Video Notes**, **Voice Notes**, **Stickers**, **Wallpapers**, and **GIFs**.
- **Top-Bar Filter Sheet**: Keep the browsing view uncluttered while switching between:
  - **All / Received / Sent** folder filter to reclaim space from sent media fast.
  - **Date-Range Cleaner**: Filter media older than **3 months** or **6 months**.
  - **Similar / Blurry Photo & Meme Detector**: On-device perceptual hashing groups near-duplicates and forwarded clutter.
  - **Large Files (> 5 MB)** and **Exact Duplicates**.
- Sort by largest, newest, or oldest, **swipe left/right** in fullscreen media preview, multi-select to delete, move documents directly into the **Document Organizer**, and open files with installed Android apps.

### 🗂️ Document Organizer (`Documents/Vanishly/`)
- Dedicated organizer for PDFs, Word docs, PPTs, Excel sheets, TXT, and ZIP files.
- Import directly via Android's **Share Sheet** ("Share to Vanishly"), **SAF Browse & Import** (`OpenMultipleDocuments`), or straight from the **Media Cleaner**.
- Compact folder list view with nested folders, rename, move, copy, favorites, and instant search.
- **Public Storage First**: All folders and imported documents are saved in shared internal storage (`Documents/Vanishly/`), visible in your native File Manager, with a lightweight `.vanishly_meta.json` sidecar so you can **Sync / Reconnect** after clearing app data or reinstalling.

### 📥 Minimal Status Saver & Auto Catch
- Clean **Statuses** and **Saved** underline tabs with a distraction-free, full-bleed thumbnail grid.
- Minimal status cards with only the video play indicator, selection checkbox, and one-tap **Save** button.
- **Swipeable Fullscreen Preview**: Swipe smoothly between statuses and view relative time (e.g., *2h ago*), file size, share, and export options right inside the preview.
- Clean borderless **Auto Catch** icon button in the top bar (with an active indicator dot) powered by native `JobScheduler`.
- **Saved** tab with quick filters (`All`, `Images`, `Videos`, `Gallery`), gallery export, and multi-select bulk remove.

### ⚡ Lightweight, Private & Polished
- **No accounts required and no personal files uploaded.**
- Uses **Android Storage Access Framework (SAF)** and **MediaStore** — zero broad storage permissions required.
- Fast **R8-shrunk** release build (`~2.7 MB` single `classes.dex`).
- **4 themes**: **AMOLED** pure black (default), Dark, Light, and System default.
- Independent **floating sliding-pill navigation bar** with auto-hide on scroll, crisp labels, and swipe-to-switch pager gestures.

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI Framework | Jetpack Compose + Material 3 |
| Architecture | MVVM (`ViewModel` + `StateFlow` / Coroutines) |
| Local Index & Metadata | Room (`vanishly.db`) + `SharedPreferences` (`vanishly_prefs`) |
| Background Tasks | Native `JobScheduler` (optional Auto Catch only) |
| File & Media Access | Storage Access Framework (SAF) & MediaStore |
| Shrinking & Build | Gradle Kotlin DSL, KSP, R8 (`isMinifyEnabled` + `isShrinkResources`) |

---

## 🚀 Getting Started

1. Clone this repository:
   ```bash
   git clone https://github.com/SatyamxAI/vanishly.git
   ```
2. Open the project in **Android Studio** (latest stable version recommended).
3. Sync Gradle and run the app on a device or emulator running **Android 7.0 (API 24) or higher**.
4. Grant access to your media folder once from the Home screen to start scanning locally.

### Build Release & Run Tests

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:minifyReleaseWithR8
```

---

## 🔒 Privacy

- All scanning, duplicate/similarity checks, status saving, and `Documents/Vanishly/` organization happen locally on your device.
- Private messaging chat databases and backups are **never** accessed or modified.
- No files in `Documents/Vanishly/` are silently deleted when clearing cache, removing folders from the app UI, or resetting.
- Read the full [Privacy Policy](PRIVACY_POLICY.md) for details.

---

## 💖 Support the Developer

If **Vanishly** helps keep your phone clean and organized, consider supporting development:

- **Ko-fi**: [ko-fi.com/devsatyam](https://ko-fi.com/devsatyam)
- **UPI ID**: `satyamnayak@jio`
- **Bug Reports / Feedback**: [dev.satyam@proton.me](mailto:dev.satyam@proton.me)

---

<div align="center">

Made with ❤️ by **Satyam** · Open Source

</div>
