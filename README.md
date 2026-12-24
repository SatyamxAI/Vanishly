<div align="center">

<img src="docs/banner.png" alt="Vanishly — Clean. Save. Keep." width="100%" />

<br />

# Vanishly

**Clean. Save. Keep.**
Lightweight, privacy-first WhatsApp Media Cleaner, Document Organizer & Status Saver built with Kotlin & Jetpack Compose.

<p>
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android-34D399?style=for-the-badge&logo=android&logoColor=0B100F" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-10B981?style=for-the-badge&logo=kotlin&logoColor=white" />
  <img alt="Material 3" src="https://img.shields.io/badge/Design-Material%203-0F1715?style=for-the-badge" />
  <img alt="Storage" src="https://img.shields.io/badge/Privacy-100%25%20Local-34D399?style=for-the-badge" />
  <img alt="Min SDK" src="https://img.shields.io/badge/Min%20SDK-API%2024-0F1715?style=for-the-badge" />
</p>

<p>
  <a href="https://github.com/SatyamxAI/vanishly/releases/latest">Latest Release</a> ·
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

### 🧹 Smart WhatsApp Media Cleaner
- Clean, real-time storage breakdown for **WhatsApp** and **WhatsApp Business** media.
- Supports all categories: **Images**, **Videos**, **Audio**, **Documents**, **Video Notes**, **Voice Notes**, **Stickers**, **Wallpapers**, and **GIFs**.
- Automatic **Duplicate** and **Large File (> 5 MB)** detection straight from Home insights.
- Sort by largest, newest, or oldest, multi-select to delete, and open documents/audio directly with installed Android apps.

### 🗂️ Document Organizer (`Documents/Vanishly/`)
- Dedicated organizer for PDFs, Word docs, PPTs, Excel sheets, TXT, and ZIP files received via WhatsApp.
- Import directly via Android's **Share Sheet** ("Share to Vanishly") or **SAF Browse & Import** (`OpenMultipleDocuments`).
- Create nested folders, rename, move, favorite, search, and copy files effortlessly.
- **Public Storage First**: All folders and imported documents are saved in shared internal storage (`Documents/Vanishly/`), visible in your native File Manager, with a lightweight `.vanishly_meta.json` sidecar so you can **Sync / Reconnect** after clearing app data or reinstalling.

### 📥 Status Saver & Auto Catch
- View **All**, **Images**, and **Videos** statuses together in one clean grid.
- **Saved** tab with simple filtering (`All`, `Images`, `Videos`, `Gallery`), fullscreen preview, share, gallery export, and **multi-select bulk remove**.
- Optional lightweight **Auto Catch** toggle to automatically catch new viewed statuses with zero continuous background drain.

### ⚡ Lightweight, Private & Polished
- **No accounts, no ads, no analytics, no cloud storage.**
- Uses **Android Storage Access Framework (SAF)** and **MediaStore** — zero broad storage permissions required.
- Fast **R8-shrunk** release build (`~3.0 MB` single `classes.dex`).
- **4 themes**: Dark, AMOLED pure black, Light (adaptive dark Vanishly mark), and System default.
- Independent **floating sliding-pill navigation bar** with large icons, horizontal expanding active label, and swipe-to-switch pager gestures.
- Manual **on-demand GitHub Releases update checker** (the only time the app uses internet permission).

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Kotlin |
| UI Framework | Jetpack Compose + Material 3 |
| Architecture | MVVM (`ViewModel` + `StateFlow` / Coroutines) |
| Local Index & Metadata | Room + DataStore Preferences |
| Background Tasks | WorkManager (optional Auto Catch only) |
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
4. Grant access to `Android/media/com.whatsapp/WhatsApp` (or WhatsApp Business) once from the Home screen to start scanning locally.

### Build Release & Run Tests

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:minifyReleaseWithR8
```

---

## 🔒 Privacy

- All scanning, duplicate checks, status saving, and `Documents/Vanishly/` organization happen **100% locally on your device**.
- Private WhatsApp chat databases and backups are **never** accessed or modified.
- No files in `Documents/Vanishly/` are silently deleted when clearing cache, removing folders from the app UI, or resetting.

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
