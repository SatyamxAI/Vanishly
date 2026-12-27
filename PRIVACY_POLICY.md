# Privacy Policy for Vanishly

**Effective Date:** December 27, 2026  
**Last Updated:** December 27, 2026  
**App Name:** Vanishly  
**Package Name:** `com.satyamxai.vanishly`  
**Developer:** Satyam  
**Contact Email:** [dev.satyam@proton.me](mailto:dev.satyam@proton.me)

---

## 1. Overview

Vanishly ("the App", "we", "our") is an Android utility designed to help you clean media folders, save temporary statuses, and organize documents directly on your device. Your privacy matters to us. This Privacy Policy explains how Vanishly handles files, permissions, and information when you use the App.

By downloading or using Vanishly, you agree to the practices described in this Privacy Policy.

---

## 2. Information & Files Processed on Your Device

Vanishly requires access only to the folders and files you explicitly choose to manage. All core file operations—scanning, filtering, duplicate/blur detection, status saving, and document organization—take place locally on your device.

### A. User-Selected Folders (Storage Access Framework)
When you grant folder access through Android's system Storage Access Framework (SAF), Vanishly reads file metadata (file name, type, size, modification timestamp, and folder path) and thumbnails solely to:
- Display media, statuses, and documents inside the App.
- Help you identify large files, duplicate files, sent vs. received media, older media, and similar/blurry images.
- Move or delete files only when you explicitly confirm an action.
- Detect secondary account subfolders inside the folder you grant access to, when present.

### B. Saved Statuses & Organized Documents
- Statuses you choose to save (or capture automatically when you enable **Auto Catch**) are copied into local app storage or the device gallery folder (`Pictures/Vanishly` or `Movies/Vanishly`) when exported.
- Documents you share to or import into the Document Organizer are stored in `Documents/Vanishly/` on your device.
- Vanishly stores a local index (file names, folders, favorites, and app preferences) on your device using Android Room (`vanishly.db`) and `SharedPreferences` (`vanishly_prefs`).

### C. Local Cache
Temporary thumbnails and preview files may be cached locally in the App's internal cache directory to make browsing faster. You can clear this cache from Settings at any time.

---

## 3. Information We Do Not Collect

In the current version of Vanishly (v1.0.0):
- We do **not** require account creation, login, email, phone number, or personal identity details.
- We do **not** upload your photos, videos, statuses, documents, or file names to any external server.
- We do **not** access your private messaging chat history, encrypted message databases, contacts, call logs, SMS, microphone, camera, or location.
- We do **not** sell or trade your personal data or files to third parties.

---

## 4. Permissions Used

Vanishly requests only the permissions necessary for its features:

- **Storage Access Framework (SAF) / MediaStore:** Used only to access the specific folders you select and to save/export files you choose to keep. Vanishly does not request broad all-files access (`MANAGE_EXTERNAL_STORAGE`).
- **Notifications (`POST_NOTIFICATIONS`, Android 13+, Optional):** Used only if you enable **Auto Catch** and allow notifications so the App can notify you about newly saved statuses. You can disable this anytime in Android Settings or inside the App.
- **Background Job Scheduling (`JobScheduler`):** Used only when **Auto Catch** is turned on to periodically check your granted status folder for new media.

---

## 5. Third-Party Services & Future Updates

The current release does not transmit your media files to external servers. If you tap optional external links inside Settings (such as the developer's **Ko-fi**, **GitHub**, **Email**, or **Privacy Policy** links), those links open in your external browser or email app and are governed by their respective privacy policies.

Future updates of Vanishly may introduce optional third-party services such as advertising or anonymized crash/analytics SDKs to support ongoing development. If any such services are added:
- They will only collect the minimum data permitted by their policies and Google Play requirements (such as device/advertising identifiers).
- This Privacy Policy and the **Google Play Data Safety** declaration will be updated before those features are released.

---

## 6. Data Retention, Control & Deletion

Because Vanishly keeps your data on your device, you stay in full control:
- **Delete individual items:** Remove saved statuses, organized documents, or scanned media directly inside the App.
- **Revoke folder access:** Remove granted folder permissions anytime from Android Settings or inside the App.
- **Stop Auto Catch:** Turn off Auto Catch from the Status Saver header or Settings at any time.
- **Clear all App data:** Clear storage/cache in **Android Settings → Apps → Vanishly → Storage**, or uninstall the App. Note that files you exported to public folders (such as `Documents/Vanishly/` or your Gallery) remain on your device until you delete them manually.

---

## 7. Children's Privacy

Vanishly is a general-purpose utility app and is not directed to children under the age of 13. We do not knowingly collect personal information from children. If you believe a child has provided personal information through any external support channel, please contact us so we can delete it.

---

## 8. Security

We follow Android platform security best practices, including scoped storage via SAF and MediaStore, and avoid unnecessary permissions. Please note that no device storage is immune to unauthorized access if your phone itself is unlocked or compromised; keeping your device locked and updated helps protect your local files.

---

## 9. Changes to This Privacy Policy

We may update this Privacy Policy from time to time to reflect app updates, new features, or legal/store requirements. Any changes will be posted at this URL with an updated **Last Updated** date. Continued use of Vanishly after an update indicates acceptance of the revised policy.

---

## 10. Contact Us

If you have any questions, feedback, or privacy concerns regarding Vanishly, please contact:

- **Developer:** Satyam  
- **Email:** [dev.satyam@proton.me](mailto:dev.satyam@proton.me)  
- **Repository:** [github.com/SatyamxAI/vanishly](https://github.com/SatyamxAI/vanishly)
