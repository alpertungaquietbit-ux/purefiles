# Google Play Console — All Files Access (`MANAGE_EXTERNAL_STORAGE`) Declaration

Google Play requires a Core Functionality declaration for apps targeting API 30+ that request `android.permission.MANAGE_EXTERNAL_STORAGE`. PureFiles qualifies directly under Google Play's **File Management** permitted use case.

---

## 1. Permitted Use Case Checkbox to Select
In **Play Console → App content → All files access permission**:
- Permitted Use Case: **[x] File management** (Browse, organize, copy, move, delete, archive/extract files across shared device storage).

---

## 2. Ready-to-Paste Declaration Text (English — Recommended for Play Review Team)

```text
PureFiles (com.quietbit.purefiles) is a dedicated, full-featured local File Manager and Archive Manager (ZIP, RAR, 7z, TAR.GZ). Its primary and core purpose is enabling users to browse, search, organize (copy, move, rename, batch rename, delete, create folders), compress/extract multi-format archives across arbitrary folders on shared external storage, analyze device storage usage/empty directories, and transfer files across shared storage folders over their local Wi-Fi network.

Why MediaStore / Storage Access Framework (SAF) alone are insufficient:
1. Full Directory Tree File Management: Users expect a file manager to navigate seamlessly across any folder hierarchy on internal/shared storage, including non-media document types, custom project directories, and nested subfolders without repeatedly prompting SAF folder pickers per directory.
2. Multi-Format Archive Creation & Extraction (ZIP, RAR, 7z, TAR.GZ): Extracting archives containing mixed file extensions and nested subdirectories directly into user-chosen folders—and compressing arbitrary combinations of files and folders—requires direct POSIX File / RandomAccessFile access (used by Zip4j, Apache Commons Compress 7z SeekableByteChannel, and Junrar).
3. Storage Analysis & Empty Folder Cleanup: Computing accurate directory sizes and identifying empty folders across shared storage cannot be performed via MediaStore.

Privacy commitment: PureFiles operates 100% offline without ads, analytics, or external servers. Prior to opening the system "All files access" settings screen, PureFiles displays a clear in-app rationale screen explaining why storage access is required, and also allows users to test the app inside its sandboxed app folder if declined.
```

---

## 3. Türkçe Açıklama Metni (Play Console Türkçe Arayüz / Referans İçin)

```text
PureFiles (com.quietbit.purefiles), temel ve birincil amacı cihazdaki tüm dosya ve klasörlerin yönetimi ile çoklu format arşivleme (ZIP, RAR, 7z, TAR.GZ) olan tam kapsamlı bir Dosya Yöneticisi uygulamasıdır. Kullanıcıların paylaşılan depolama alanındaki tüm klasör ağacında gezinmesi, dosya kopyalama/taşıma/silme/yeniden adlandırma işlemleri yapması, farklı uzantılara sahip karma arşivleri (7z, RAR, ZIP, TAR.GZ) doğrudan dosya sistemi üzerinde rastgele erişim (RandomAccessFile / SeekableByteChannel) ile açıp sıkıştırması ve boş klasör/depolama analizi yapabilmesi için MANAGE_EXTERNAL_STORAGE izni zorunludur. MediaStore yalnızca medya dosyalarıyla sınırlıdır; SAF ise tam kapsamlı bir dosya yöneticisi ve rastgele erişimli 7z/RAR arşiv motoru iş akışı için yeterli değildir. Uygulama %100 çevrimdışı çalışır; reklam veya izleyici içermez ve kullanıcıyı sistem ayarlarına yönlendirmeden önce şeffaf bir bilgilendirme ekranı sunar.
```

---

## 4. Video Walkthrough Instructions (Required by Play Console Form)
Record a short 30–45 second screen recording on an Android 11+ device/emulator showing:
1. Launching **PureFiles** → viewing the in-app **Local File Access Required** rationale card.
2. Tapping **Grant Storage Access** → toggling **Allow access to manage all files** ON in Android Settings → returning to PureFiles.
3. Navigating folders in internal storage, selecting multiple files, compressing them into a `.zip` / `.7z` archive, and opening/extracting an archive in `ArchiveViewerScreen`.
4. Opening **Network & Tools → Storage Analyzer** to show storage breakdown and empty folder cleanup.
Upload this MP4 / unlisted YouTube URL in the Play Console declaration form.
