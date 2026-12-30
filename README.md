# PureFiles — Offline File Manager, Archiver & LAN Share

Developed by **QuietBit Studio** (`com.quietbit.purefiles`).

PureFiles is a 100% ad-free, tracker-free, subscription-free Android File Manager, Multi-Format Archiver (ZIP with AES-256, 7z, RAR, TAR/TAR.GZ), and Local Wi-Fi File Transfer application built with Kotlin, Jetpack Compose (Material 3 + True OLED Black), Clean Architecture + MVVM, Hilt, Room, and DataStore.

## Key Capabilities
- **File Explorer:** Copy, move, delete, rename, create folders, multi-select, list/grid views, instant search, favorites, recent files, and category shortcuts.
- **Archiver (Zip Slip Protected):** Browse and extract single or all files from `ZIP`, `RAR`, `7z`, `TAR`, and `TAR.GZ` archives; create `ZIP` (including AES-256 encryption), `7z` (LZMA2/Deflate), and `TAR.GZ` archives.
- **Local Wi-Fi HTTP Drop Server:** Embedded NanoHTTPD web server with optional PIN authentication and ZXing QR code generation for browser-based downloads and uploads on the local Wi-Fi network.
- **LAN / NAS Shares (Pro):** SMB2/SMB3 (`jcifs-ng`) and WebDAV (`OkHttp PROPFIND/GET/PUT/DELETE`) repository and browser.
- **Storage Analyzer & Batch Rename:** Category breakdown, top largest files, one-tap empty folder cleanup, and batch rename templates.

## Build & Verify
```powershell
.\gradlew.bat test
.\gradlew.bat lint
.\gradlew.bat assembleDebug
```

See `/playstore/` for store listings (`tr-TR` & `en-US`), Privacy Policy, Data Safety answers, `MANAGE_EXTERNAL_STORAGE` justification, and release signing instructions.
