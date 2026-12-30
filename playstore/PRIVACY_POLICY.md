# Privacy Policy / Gizlilik Politikası — PureFiles

**Effective Date / Yürürlük Tarihi:** 2026-12-25  
**Application / Uygulama:** PureFiles (`com.quietbit.purefiles`)  
**Developer / Geliştirici:** QuietBit Studio  

---

## English Version

### 1. Overview
PureFiles is an offline-first file manager, archive manager, and local network (LAN) file transfer application developed by **QuietBit Studio**. We designed PureFiles under a strict zero-data-collection architecture.

### 2. Data Collection & Sharing
**PureFiles does NOT collect, transmit, store on external servers, sell, or share any personal data, device identifiers, usage analytics, or user files.**
- **No Analytics or Telemetry:** The application contains no Firebase Analytics, Crashlytics, Facebook SDK, or third-party tracking libraries.
- **No Advertising:** The application contains zero ad networks or advertising identifiers (`AD_ID` is not used).

### 3. Permissions & How They Are Used Locally
- **All Files Access (`MANAGE_EXTERNAL_STORAGE`) / Storage Permissions (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`):** Used solely on your device so you can browse, organize, compress, extract (ZIP/RAR/7z/TAR), and analyze files and folders stored on your device.
- **Network Permissions (`INTERNET`, `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE`):** Used strictly for:
  1. Running the user-initiated **Local Wi-Fi HTTP Drop Server** inside your local network so devices on the same Wi-Fi can upload/download files directly to/from your device.
  2. Connecting to **SMB or WebDAV** network shares explicitly configured by you.
  No file metadata or content is ever sent to QuietBit Studio or any external cloud service.
- **Foreground Service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`) & Notifications (`POST_NOTIFICATIONS`):** Used only to keep long-running file copy/archive tasks and the user-started local Wi-Fi server alive while displaying status notifications.

### 4. In-App Purchases
Optional one-time purchases (`pro_lifetime_unlock` and `tip_coffee`) are processed directly by **Google Play Billing**. QuietBit Studio never receives or stores your credit card or billing details.

### 5. Local Storage & Deletion
Favorites, recent file history, and saved SMB/WebDAV connection profiles are stored exclusively inside the app's private SQLite (Room) database and Preferences DataStore on your device. Uninstalling the app or clearing app storage permanently deletes all locally stored preferences and saved profiles.

### 6. Contact
If you have questions regarding this Privacy Policy, please contact **QuietBit Studio** at **alpertunga.quietbit@gmail.com** or via https://github.com/alpertungaquietbit-ux.

---

## Türkçe Sürüm

### 1. Genel Bakış
PureFiles, **QuietBit Studio** tarafından geliştirilen çevrimdışı öncelikli bir dosya yöneticisi, arşivleyici ve yerel ağ (LAN) dosya paylaşım uygulamasıdır. Uygulama sıfır veri toplama prensibiyle tasarlanmıştır.

### 2. Veri Toplama ve Paylaşım
**PureFiles hiçbir kişisel veriyi, cihaz kimliğini, kullanım istatistiğini veya kullanıcı dosyasını toplamaz, dış sunuculara göndermez, satmaz veya üçüncü taraflarla paylaşmaz.**
- **Analitik ve İzleyici Yoktur:** Uygulamada Firebase Analytics, Crashlytics veya herhangi bir üçüncü taraf takip SDK'sı bulunmaz.
- **Reklam Yoktur:** Uygulamada hiçbir reklam ağı veya reklam kimliği kullanılmaz.

### 3. İzinler ve Yerel Kullanım Amaçları
- **Tüm Dosyalara Erişim (`MANAGE_EXTERNAL_STORAGE`) ve Depolama İzinleri:** Yalnızca cihazınızdaki klasörleri gezmeniz, kopyalamanız, taşımanız, ZIP/RAR/7z/TAR arşivlerini açıp oluşturmanız ve depolama analizi yapmanız için cihaz içinde kullanılır.
- **Ağ İzinleri (`INTERNET`, `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE`):** Yalnızca sizin başlattığınız **Yerel Wi-Fi HTTP Paylaşım Sunucusu** ve sizin eklediğiniz yerel **SMB / WebDAV** ağ bağlantıları için kullanılır. Hiçbir veri QuietBit Studio sunucularına gönderilmez.
- **Ön Plan Servisi (`FOREGROUND_SERVICE_DATA_SYNC`) ve Bildirimler:** Uzun süren arşivleme/kopyalama işlemlerinin ve aktif Wi-Fi sunucusunun kesilmemesi için durum bildirimi göstermek amacıyla kullanılır.

### 4. Uygulama İçi Satın Alımlar
İsteğe bağlı tek seferlik satın alımlar (`pro_lifetime_unlock` ve `tip_coffee`) doğrudan **Google Play Faturalandırma** altyapısı tarafından işlenir. QuietBit Studio ödeme bilgilerinize erişmez.

### 5. Yerel Verilerin Silinmesi
Favoriler, son erişilen dosya geçmişi ve kayıtlı SMB/WebDAV profilleri yalnızca cihazınızdaki uygulama içi yerel veritabanında tutulur. Uygulama verilerini temizlediğinizde veya uygulamayı kaldırdığınızda tüm bu kayıtlar kalıcı olarak silinir.

### 6. İletişim
Gizlilik politikasıyla ilgili sorularınız için **QuietBit Studio** ile **alpertunga.quietbit@gmail.com** e-posta adresi veya https://github.com/alpertungaquietbit-ux üzerinden iletişime geçebilirsiniz.
