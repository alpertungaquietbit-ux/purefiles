# PureFiles — Production Release Checklist (`RELEASE_CHECKLIST.md`)

Follow these steps to sign, verify, and publish **PureFiles v1.0.0 (`versionCode = 1`)** by **QuietBit Studio** on Google Play Store.

---

## 1. Generate Production Upload Keystore

Run `keytool` (included with JDK 17) **outside** the git repository (or ensure `.jks` remains git-ignored) using the `purefiles-release` alias:

```powershell
keytool -genkeypair -v `
  -keystore C:\secure-keys\purefiles-release.jks `
  -alias purefiles-release `
  -keyalg RSA `
  -keysize 4096 `
  -validity 10000
```

> **CRITICAL BACKUP WARNING:** Back up `purefiles-release.jks` and its keystore/key passwords in an encrypted password manager (e.g., KeePassXC / Bitwarden / offline USB vault). Enable **Play App Signing** in Google Play Console so Google manages the final distribution key and allows upload key resets if ever lost.

---

## 2. Configure Signing Environment Variables

`app/build.gradle.kts` reads signing credentials securely from environment variables (or Gradle properties) without hardcoding secrets in source control:

```powershell
$env:PUREFILES_KEYSTORE_PATH = "C:\secure-keys\purefiles-release.jks"
$env:PUREFILES_KEYSTORE_PASSWORD = "<YOUR_KEYSTORE_PASSWORD>"
$env:PUREFILES_KEY_ALIAS = "purefiles-release"
$env:PUREFILES_KEY_PASSWORD = "<YOUR_KEY_PASSWORD>"
```

---

## 3. Build & Verify Signed Release App Bundle (`.aab`)

From `C:\Users\TCALERGELEN\Documents\KOD\purefiles`:

```powershell
.\gradlew.bat clean test lint bundleRelease assembleRelease
```

Verify the generated artifacts:
- **Google Play App Bundle (AAB):** `app/build/outputs/bundle/release/app-release.aab`
- **R8 Mapping File (upload to Play Console for deobfuscated stack traces):** `app/build/outputs/mapping/release/mapping.txt`
- **Release APK (for local device smoke test):** `app/build/outputs/apk/release/app-release.apk`

Verify signature on the release APK/AAB:
```powershell
jarsigner -verify -verbose -certs app\build\outputs\bundle\release\app-release.aab
```

---

## 4. Configure Google Play In-App Products (Monetization)

In **Google Play Console → Monetize with Play → Products → In-app products**, create these two one-time products matching `BillingRepositoryImpl.kt`:

| Product ID | Type | Suggested Price | Description |
| :--- | :--- | :--- | :--- |
| `pro_lifetime_unlock` | Non-consumable (One-time) | $4.99 USD (or local equivalent) | PureFiles Pro Lifetime Unlock (SMB/WebDAV, AES-256 ZIP, Batch Rename, True OLED Black & Midnight Icon) |
| `tip_coffee` | Consumable (Repeatable) | $2.99 USD (or local equivalent) | Buy QuietBit Studio a Coffee (Voluntary Developer Support) |

Activate both products before publishing the release track.

---

## 5. Visual Assets & Screenshots Checklist

Prepare the following graphic assets (zero fake device alerts, clean real UI):
- [ ] **High-res App Icon:** 512 × 512 px, 32-bit PNG (teal folder-zip emblem on `#0F766E`).
- [ ] **Feature Graphic:** 1024 × 500 px PNG/JPEG ("PureFiles — Offline File Manager, ZIP/RAR/7z & Wi-Fi Drop").
- [ ] **Phone Screenshots (minimum 4–6 in `tr-TR` and `en-US`, 1080 × 1920 or 1080 × 2400):**
  1. `FilesScreen` (Storage summary card, category chips, clean file/folder list).
  2. `ArchiveViewerScreen` (Browsing inside a ZIP/7z archive & AES-256 creation dialog).
  3. `ToolsNetworkScreen` (Active Wi-Fi HTTP Drop server with QR code & PIN badge).
  4. `StorageAnalyzerScreen` (Storage breakdown bar, largest files & empty folder cleaner).
  5. `SettingsScreen` (True OLED Black mode & QuietBit Privacy Pledge card).
- [ ] **7-inch & 10-inch Tablet Screenshots** (optional but recommended for Play Store "Great on Tablets" visibility).

---

## 6. Play Console Compliance Submission Steps

1. Enable **GitHub Pages** (`Settings → Pages → Branch: main / (root)`) on `alpertungaquietbit-ux/purefiles-privacy` and paste the live HTTPS URL `https://alpertungaquietbit-ux.github.io/purefiles-privacy/` into **Play Console → App content → Privacy policy**.
2. Complete **Data safety** & **Advertising ID** using `playstore/DATA_SAFETY_GUIDE.md`.
3. Complete **All files access (`MANAGE_EXTERNAL_STORAGE`)** using `playstore/ALL_FILES_ACCESS_DECLARATION.md` + attach the 30s walkthrough video.
4. Paste Turkish (`tr-TR`) and English (`en-US`) store listings from `STORE_LISTING_TR.md` and `STORE_LISTING_EN.md`.
5. Upload `app-release.aab` + `mapping.txt` to **Closed Testing / Production** and submit for review.
