# 🚀 SupinoRatcher — Modular 20-Mode Android App Engine

**SupinoRatcher** is a production-ready, zero-extra-dependency Android Master Template built with **Kotlin**, **Jetpack Compose**, and **Material 3**. It serves as the core compilation and runtime engine for **[TeriBono](https://github.com)**, enabling instant generation of customized, white-label Android applications with automated GitHub Actions release builds.

---

## ✨ Key Highlights

- **20 Complete Ready-to-Use App Modes:** Switch the entire app's functionality via `{{APP_MODE}}`—from WebView & News/RSS readers to Islamic Toolkit, WhatsApp Catalog Store, AES-256 Password Vault, PDF Tools, Media Players, and Utilities.
- **White-Label Brand Identity:** 4 distinct visual UI skins (`Soft Elevated`, `Clean Flat`, `Glass Modern`, `Bold Contrast`), 3 header styles, 3 typography personalities, custom brand taglines, and adaptive launcher icons.
- **Zero Extra Dependencies:** Built strictly on core Android SDK APIs (`PdfRenderer`, `PdfDocument`, `VideoView`, `MediaPlayer`, `WallpaperManager`, `SensorManager`, `AndroidKeyStore`, `FileProvider`) + Compose Material 3, OkHttp, and Coil—ensuring fast, reliable CI builds.
- **Automated CI/CD Release Pipeline:** Pre-configured `.github/workflows/build.yml` (Gradle `9.3.1`, AGP `9.1.1`, Kotlin `2.2.10`, SDK `36`, JDK `21`) with auto-versioning, keystore signing, and automatic GitHub Releases publishing.
- **Universal Ecosystem Modules:** Built-in GitHub Releases Auto-Updater, Remote Maintenance/Announcement banner, 3-page welcome onboarding, daily reminders, live theme switcher (*System / Light / Dark*), JSON backup/restore, and an in-app crash log viewer.

---

## 📱 Supported App Modes (`{{APP_MODE}}`)

| Category | Modes |
| :--- | :--- |
| **Web & Documents** | `WEBVIEW` • `NEWS_BLOG` • `PDF_READER` • `DOCUMENT_SCANNER` |
| **Media & Gallery** | `VIDEO_PLAYER` • `AUDIO_PLAYER` • `GALLERY` |
| **Social & Learning** | `QUOTES` • `QUIZ` • `FLASHCARDS_STUDY` |
| **Utilities & Security** | `EXPENSE_TRACKER` • `QR_SCANNER` • `CALCULATOR_SUITE` • `PASSWORD_VAULT` |
| **Lifestyle & Commerce** | `ISLAMIC_TOOLKIT` • `RECIPE_BOOK` • `HABIT_FITNESS` • `EVENT_COUNTDOWN` • `CATALOG_STORE` • `DASHBOARD` |

---

## 🛠️ Tech Stack

- **Language:** Kotlin `2.2.10`
- **UI Framework:** Jetpack Compose (`BOM 2024.09.00`) + Material 3
- **Build System:** Gradle `9.3.1` • AGP `9.1.1` • `compileSdk 36` • `minSdk 24`
- **CI/CD:** GitHub Actions (`ubuntu-latest`, JDK 21)

---

## ⚙️ How It Works

1. **Use as Template:** Click **"Use this template"** (or generate automatically via **TeriBono**).
2. **Placeholder Injection:** Template placeholders (`{{APP_NAME}}`, `{{PACKAGE_NAME}}`, `{{APP_MODE}}`, `{{UI_SKIN}}`, `{{PRIMARY_COLOR_HEX}}`, etc.) are replaced and relocated into the target package path.
3. **Automated APK Build:** Pushing to `main` triggers GitHub Actions to compile, sign, and publish a release APK directly under **Releases**.

---

## 📄 License

This template is open for building personal and commercial Android applications.
