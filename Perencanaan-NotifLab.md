# 🧾 NotifLab — Rencana Pengembangan

> **Tagline:** *Dengar notifikasinya, buktikan nominalnya.*
>
> **Sub-tagline (README):** *Tester Android native pembaca notifikasi lokal tanpa izin internet, untuk memverifikasi package, format teks, dan parser nominal BRImerchant sebelum auto-rekonsiliasi Billas dibangun.*
>
> **Naming resmi:**
> - Repo: `notiflab`
> - Artifact: `app-debug.apk` versi `0.1.0`, versionCode `1`
> - Proses: 1 proses Android, `MainActivity` + `NotifListener`
> - Path data: `/data/data/id.rnet.notiflab/files/notiflab.jsonl`
> - Path preferensi: `/data/data/id.rnet.notiflab/shared_prefs/notiflab.xml`
> - Volume: tidak ada, penyimpanan internal aplikasi
> - Network: tidak ada, manifest tanpa izin `INTERNET`
> - Tagline: *Dengar notifikasinya, buktikan nominalnya.*

Dokumen ini adalah hasil sintesis dari 2 domain, yaitu **notification capture generik** dan **validasi nominal pembayaran**, menjadi 1 perencanaan terpadu bernama **NotifLab**. NotifLab adalah aplikasi tester berdiri sendiri. Ia bukan Billas Android, tidak terhubung ke Billas, tidak melunasi invoice, dan tidak mengirim data ke mana pun. Satu pertanyaan yang wajib dijawab dokumen ini dengan bukti lapangan: notifikasi BRImerchant bisa dibaca atau tidak, nominalnya tampil atau tidak, dan nominal itu bisa diparse menjadi angka yang benar atau tidak.

> **Asumsi:** PROJECT_TYPE adalah mobile Android native. Target uji adalah 1 HP admin Android 8.0 API 26 ke atas, idealnya Android 13 API 33 ke atas supaya jalur restricted settings ikut teruji. Distribusi APK debug sideload, bukan Play Store. BRImerchant sudah terpasang dan login di HP yang sama. Pembayaran uji memakai nominal kecil nyata dengan nominal unik yang mudah dikenali. Package name BRImerchant belum diasumsikan, justru wajib ditemukan pada fase penemuan. Timeline build dan uji awal 3 hari, observasi ketahanan 7 hari. Nominal unik bisa berupa 6 digit polos tanpa pemisah, sehingga parser dan skema dirancang agar teks mentah selalu bisa diparse ulang tanpa mengulang pembayaran.


> **Status pengerjaan kode — 25 Desember 2026 (NotifLab 0.1.0):** Seluruh kode 0.1.0 sesuai dokumen ini selesai dan terpush ke repo `Randy122-reso/Notiflab` branch `main`: 5 kelas Java (`MainActivity`, `NotifListener`, `NotifStore`, `AmountParser`, `OtpMasker`), manifest tanpa izin `INTERNET` dengan `allowBackup=false`, Gradle 8.7 + AGP 8.5.2, dan workflow CI `build-apk.yml`. Verifikasi: self-test `AmountParser` 18 kasus + `OtpMasker` 12 kasus lulus 100% (exit 0), dan seluruh 5 kelas lolos kompilasi penuh terhadap framework AOSP API 34. Verifikasi CI GitHub Actions (build APK + artifact `NotifLab-debug-apk`) berjalan otomatis begitu file workflow terpush ke repo. Keputusan implementasi yang terdokumentasi: masking memakai `****` (4 asterisk) sesuai §4 dan §11.4 (contoh §17 dengan 5 asterisk dinormalisasi ke bentuk normatif ini); `requestRebind` memakai varian `requestRebind(ComponentName)` (API 24+) supaya aman untuk minSdk 26, bukan `requestRebind()` tanpa argumen yang baru ada di API 34; ekstraksi `EXTRA_MESSAGES` membaca elemen Bundle dengan kunci `text`/`sender`/`sender_person` sesuai format penyimpanan AOSP sejak API 26. Centang [x] di §17 dan §19 menandai item yang terverifikasi di level kode/CI; item uji lapangan (install HP admin, pembayaran QRIS nyata, observasi 7 hari) sengaja tidak dicentang karena butuh perangkat dan dana uji — urutannya mengikuti §18.

## 1. Analisis Sintesis Domain

Domain A adalah notification capture generik: membaca notifikasi aplikasi apa saja yang diposting ke sistem Android. Domain B adalah validasi nominal pembayaran: membuktikan teks notifikasi pembayaran memuat nominal yang bisa diparse dan dicocokkan ke nominal unik pelanggan, contoh 150015.

### 1.1 Kesamaan (common ground)

| Aspek | Domain A: Capture Generik | Domain B: Validasi Nominal | Keputusan NotifLab |
|---|---|---|---|
| Sumber data | `NotificationListenerService` | `NotificationListenerService` | 1 listener yang sama, tanpa accessibility service |
| Identitas pengirim | Package name aplikasi | Package name BRImerchant | Package dicatat apa adanya, tidak ditebak |
| Isi utama | Title, text, big text | Title, text, big text berisi nominal | Semua field teks dicatat, bukan hanya 1 field |
| Waktu | Waktu notifikasi diposting | Waktu pembayaran masuk | `time_millis` dan `post_time_millis` dicatat, konsisten epoch |
| Penyimpanan | Log lokal untuk inspeksi | Bukti format untuk keputusan | 1 file JSONL lokal, tanpa server |
| Privasi | Berpotensi membaca OTP | Berpotensi membaca data transaksi | Tanpa internet, masking OTP berbasis jendela, default aktif |
| Kriteria berhasil | Notifikasi aplikasi A dan B tercatat | Nominal terbaca sebagai angka benar | 2 kriteria diuji berurutan, generik dulu, BRImerchant sesudahnya |

### 1.2 Perbedaan yang perlu dijembatani

| Aspek | Domain A: Capture Generik | Domain B: Validasi Nominal | Keputusan NotifLab |
|---|---|---|---|
| Cakupan aplikasi | Semua aplikasi | Hanya BRImerchant | 2 mode: SEMUA untuk penemuan, HANYA DIPILIH untuk uji bersih |
| Kebutuhan parser | Tidak ada | Wajib, Rp150.015 menjadi 150015 | `AmountParser` terpisah, murni Java, bisa diuji tanpa Android |
| Toleransi data pribadi | Tinggi saat penemuan singkat | Rendah, fokus transaksi | Mode SEMUA hanya masa uji singkat, lalu wajib pindah mode |
| Arti duplikat | Informasi perilaku aplikasi | Risiko tempo maju 2 kali di masa depan | Duplikat dicatat apa adanya di tester, dihitung, tidak dibuang diam-diam |
| Arti notifikasi hilang | Aplikasi mungkin tidak memposting | Auto-rekonsiliasi tidak bisa dipercaya | Kehilangan dicatat sebagai hasil uji, bukan ditutup-tutupi |
| Sumber alternatif | Tidak relevan | SMS notifikasi QRIS ke nomor merchant juga memuat nominal | Mode SEMUA menangkap aplikasi SMS sebagai sumber cadangan alami |
| Output akhir | Daftar log | Keputusan hidup atau mati untuk auto-rekonsiliasi | Detail JSON per record + kriteria keputusan di §13.5 |

### 1.3 Strategi unifikasi

1. Satu listener generik dipakai untuk semua aplikasi. Tidak ada kode khusus BRImerchant di versi 0.1.0, supaya hasil uji membuktikan mekanisme Android-nya, bukan tebakan package.
2. Parser nominal dipisah sebagai kelas murni `AmountParser` tanpa dependensi Android, supaya pola Rp bisa diuji dan diperbaiki dari contoh teks asli, termasuk self-test otomatis di CI.
3. Mode SEMUA dipakai hanya untuk menemukan package dan format. Begitu package BRImerchant ketemu, mode HANYA DIPILIH menjadi mode baku uji berikutnya.
4. Semua record disimpan lokal dalam JSONL 1 baris 1 record, supaya mudah dibaca manusia, disalin, dibagikan manual, dan dianalisis ulang tanpa database. Teks gabungan selalu bisa direkonstruksi dari field tersimpan, jadi parser bisa dijalankan ulang atas log lama tanpa mengulang pembayaran.
5. Masking OTP bekerja berbasis jendela di sekitar penanda OTP, bukan atas seluruh teks, dan setiap record mencatat apakah masking terjadi, supaya nominal sah tidak mati secara diam-diam oleh masking.
6. Keputusan lanjut ke shadow mode Billas hanya diambil dari record nyata pembayaran, bukan dari notifikasi tes dan bukan dari asumsi format BRImerchant.

## 2. Identitas & Naming (resmi)

| Item | Nilai |
|---|---|
| Nama proyek | NotifLab |
| Repo | `notiflab` |
| Package Android | `id.rnet.notiflab` |
| Application ID | `id.rnet.notiflab` |
| Versi | `0.1.0`, versionCode `1` |
| Artifact | `app-debug.apk` |
| Path artifact build | `app/build/outputs/apk/debug/app-debug.apk` |
| Nama proses | `id.rnet.notiflab` |
| Activity utama | `id.rnet.notiflab.MainActivity` |
| Service listener | `id.rnet.notiflab.NotifListener` |
| Label aplikasi | NotifLab |
| Label listener di Settings | NotifLab Listener |
| Path data utama | `/data/data/id.rnet.notiflab/files/notiflab.jsonl` |
| Path backup rotasi | `/data/data/id.rnet.notiflab/files/notiflab.jsonl.1` |
| Path preferensi | `/data/data/id.rnet.notiflab/shared_prefs/notiflab.xml` |
| Nama volume | N/A, alasan: aplikasi mobile memakai penyimpanan internal |
| Nama network | N/A, alasan: tidak ada izin `INTERNET` |
| Healthcheck | Status akses notifikasi AKTIF atau BELUM aktif di layar utama |
| Endpoint publik | Tidak ada |
| Channel notifikasi tes | `test`, nama NotifLab Tes, importance HIGH |
| Request code izin notifikasi | `100` |
| minSdk | 26, Android 8.0 |
| targetSdk | 34, Android 14 |
| compileSdk | 34 |

## 3. Ruang Lingkup

### In scope

- Membaca notifikasi aplikasi apa saja setelah pengguna memberi Notification Access
- Mode SEMUA aplikasi untuk penemuan package name dan format teks
- Mode HANYA DIPILIH dengan daftar package yang dipilih manual dari daftar log
- Ekstraksi package, nama aplikasi, title, text, big text, sub text, summary text, info text, ticker, messages, text lines, channel ID, kategori, actions, waktu, dan dump extras
- Parser nominal Indonesia, contoh Rp150.015 menjadi 150015, dengan aturan koma desimal eksplisit
- Masking OTP berbasis jendela di sekitar penanda OTP, default aktif, tercatat per record
- Notifikasi tes Rp150.015 dari aplikasi sendiri
- Rebind otomatis listener lewat `requestRebind()` saat sistem memutus
- Daftar log dengan filter teks, detail JSON, salin JSON, bagikan log, hapus log
- Rotasi log 5 MiB dengan maksimal 1 backup, diimplementasikan sejak 0.1.0
- Flush per append agar log tahan crash dan mati listrik
- Project Android siap build lewat Android Studio atau GitHub Actions, termasuk self-test parser di CI
- Kriteria keputusan apakah auto-rekonsiliasi notifikasi layak lanjut ke shadow mode

### Out of scope / prasyarat eksternal

- Billas Android, dashboard admin, daftar pelanggan, invoice, dan isolir PPPoE
- Koneksi ke Billas, API, webhook, HMAC, pairing device, dan shadow mode
- Auto-lunas dan perpanjangan tempo pelanggan
- Login, scraping, accessibility service, membaca layar, dan menekan tombol aplikasi lain
- Membaca isi aplikasi BRImerchant, riwayat transaksi, mutasi, dan saldo
- Mengirim log otomatis ke server, email, Telegram, atau chat mana pun
- Rilis Play Store, release signing untuk publik, dan distribusi ke pelanggan
- Menjamin format notifikasi BRImerchant, karena format itu milik aplikasi pengirim
- Membaca Voice Notif BRImerchant, karena itu audio, bukan notifikasi teks
- Membuat NPWP, mendaftar gateway, dan mengurus merchant QRIS
- Tutorial instalasi pihak ketiga di luar kebutuhan build project ini

### Infra wajib menyediakan

- HP Android API 26 ke atas dengan ruang kosong minimal 50 MB
- Izin Notification Access untuk NotifLab Listener, diberikan manual oleh admin
- Izin restricted settings diizinkan manual untuk APK sideload di Android 13 ke atas
- Izin POST_NOTIFICATIONS di Android 13 ke atas untuk tombol notifikasi tes
- Aplikasi pengirim notifikasi yang izin notifikasinya aktif, contoh BRImerchant
- Koneksi internet di HP untuk aplikasi pengirim, bukan untuk NotifLab
- Jam HP akurat, selisih terhadap waktu jaringan maksimal 60 detik
- NotifLab dan BRImerchant dikecualikan dari pembatasan baterai, autostart dinyalakan pada HP Xiaomi/Oppo
- Mesin build dengan JDK 17 dan Android SDK 34, atau GitHub Actions
- Dana nominal kecil untuk pembayaran QRIS uji nyata, disarankan Rp1.000 sampai Rp10.000 per uji

## 4. Prinsip Desain

| Prinsip | Implementasi |
|---|---|
| Buktikan dulu, otomasi kemudian | Versi 0.1.0 berhenti di pencatatan dan parser. Tidak ada kode koneksi Billas di repo ini. |
| Tanpa internet secara struktural | Manifest tidak memuat izin `INTERNET`. Kebocoran log lewat jaringan mustahil dari aplikasi ini. |
| Generik sebelum spesifik | Tidak ada package BRImerchant yang di-hardcode. Package ditemukan dari mode SEMUA. |
| Data mentah secukupnya | Field teks utama dan dump extras dicatat, tetapi gambar, ikon, dan PendingIntent hanya dicatat nama tipenya. |
| OTP tidak disimpan polos | Masking berbasis jendela: hanya angka 4-8 digit dalam 24 karakter setelah penanda OTP yang diganti `****`, dan record mencatat `masked`. |
| Parser bisa diuji sendiri | `AmountParser` tidak mengimpor Android. Self-test `AmountParser.main("--selftest")` wajib hijau di CI sebelum APK dibuild. |
| Koma adalah desimal | Angka di belakang koma yang bukan `,00` ditandai format tak dikenal, tidak dibuang diam-diam, tidak dihitung sebagai nominal. |
| Duplikat adalah data | Record dobel tidak dibuang di tester. Jumlah dobel adalah bahan keputusan anti duplikat fase berikutnya. |
| Gagal terlihat, bukan ditebak | Nominal tidak tampil berarti `amounts` kosong. Aplikasi tidak mengarang nominal dari field lain. |
| Tahan crash dan kill | Flush per append, baris rusak dilewati saat baca, rotasi 5 MiB dengan 1 backup. |
| 0 dependensi tambahan | UI Android Views bawaan, JSON bawaan `org.json`, penyimpanan file bawaan. Gradle sync hanya mengambil Android Gradle Plugin. |
| Bisa dibaca ulang manusia | JSONL UTF-8, 1 baris 1 record, detail JSON ditampilkan dengan indentasi 2 spasi. |
| Batas eksplisit | Tampil maksimal 500 record, bagikan maksimal 100.000 karakter terakhir, extras dipotong 500 karakter per nilai. |
| Fallback manual tetap ada | Hasil tester tidak menghapus workflow manual BRImerchant. Tester hanya menilai kelayakan otomasi. |

## 5. Arsitektur Terpadu

```text
+------------------+     posting notifikasi     +----------------------+
| Aplikasi A       | --------------------------> |                      |
| Aplikasi B       | --------------------------> |  Sistem Android      |
| BRImerchant      | --------------------------> |  NotificationManager |
| Aplikasi SMS     | --------------------------> |  (sumber cadangan)   |
+------------------+                             +----------+-----------+
                                                            |
                                               bind listener|izin pengguna
                                                            v
+------------------+     append JSONL           +----------------------+
| notiflab.jsonl   | <------------------------- |  NotifListener       |
| (+ .jsonl.1)     |     flush per record       |  saring, mask, parse |
+--------+---------+                            +----------+-----------+
         | baca di background thread                       ^    |
         v                                                 |    | requestRebind()
+------------------+     tampil, filter, detail   +-------+----+---------+
| MainActivity     | <--------------------------- |  SharedPreferences   |
| UI tester        |     event perubahan store    |  mode, pilihan, OTP  |
+------------------+                              +----------------------+
```

Alur request/data utama:

1. Aplikasi pengirim memposting notifikasi ke sistem Android.
2. Sistem Android meneruskan notifikasi ke `NotifListener.onNotificationPosted` jika Notification Access aktif.
3. `NotifListener` menyaring package menurut mode, mengekstrak field, masking OTP berbasis jendela bila perlu, lalu menjalankan `AmountParser.extract`.
4. `NotifStore.append` menulis 1 baris JSON ke `notiflab.jsonl` secara synchronized dengan flush per record, lalu memberi tahu UI di main thread.
5. `MainActivity` membaca ulang log di background thread, menerapkan filter pencarian, dan menampilkan maksimal 500 record terbaru.

Yang TIDAK diurus aplikasi: login BRImerchant, isi riwayat transaksi, keputusan lunas, koneksi Billas, Voice Notif, dan pengiriman log keluar HP.

## 6. Kontrak Infra

Nama bagian ini dipertahankan sesuai kerangka, isinya adalah kontrak platform Android dan HP uji.

| Kebutuhan | Kontrak untuk infra |
|---|---|
| Runtime Android | API 26 ke atas. Uji utama disarankan API 33 ke atas. |
| Arsitektur CPU | arm64-v8a untuk HP fisik. APK debug universal, tanpa native library. |
| RAM | Minimal 2 GB. Aplikasi tester target pemakaian di bawah 80 MB saat daftar 500 record tampil. |
| Storage | Minimal 50 MB kosong. Log dibatasi rotasi 5 MiB di §10, total maksimal 10 MiB dengan backup. |
| Bind address | N/A, alasan: tidak ada server dan tidak ada socket. |
| Network outbound | Dilarang untuk NotifLab. Aplikasi pengirim boleh memakai network-nya sendiri. |
| DNS | N/A, alasan: NotifLab tidak menyelesaikan nama host apa pun. |
| NTP dan jam | Jam HP selisih maksimal 60 detik dari waktu jaringan. |
| Notification Access | Admin mengaktifkan NotifLab Listener secara manual di Settings. |
| Restricted settings | Di Android 13 ke atas, admin mengizinkan restricted settings untuk APK sideload bila diminta sistem. |
| Izin notifikasi tes | `POST_NOTIFICATIONS` diberikan saat tombol tes pertama kali ditekan di API 33 ke atas. |
| Baterai | NotifLab dan BRImerchant dikecualikan dari pembatasan baterai agresif; autostart dinyalakan pada HP Xiaomi/Oppo/Huawei. |
| Backup | `allowBackup=false`. Log tidak ikut backup Android. |
| Layar dan input | Layar sentuh minimal lebar 320 dp. Semua tombol utama bisa ditekan tanpa keyboard fisik. |
| Build machine | JDK 17, Gradle 8.7, Android Gradle Plugin 8.5.2, Android SDK platform 34. |
| CI runner | Ubuntu latest GitHub Actions dengan Java 17 Temurin bila jalur CI dipilih. |

## 7. Stack & Dependensi

| Komponen | Pilihan |
|---|---|
| Bahasa | Java 17 |
| Platform | Android native |
| minSdk | 26 |
| targetSdk | 34 |
| compileSdk | 34 |
| Build tool | Gradle 8.7 |
| Android Gradle Plugin | 8.5.2 |
| JDK build | OpenJDK atau Temurin 17 |
| UI toolkit | Android Views bawaan, tanpa Compose |
| Layout | Programatik di `MainActivity`, tanpa file layout XML |
| Threading baca file | `HandlerThread` tunggal untuk baca JSONL, UI hanya di main thread |
| JSON | `org.json` bawaan Android |
| Penyimpanan log | File JSONL internal, UTF-8, flush per append |
| Penyimpanan konfigurasi | `SharedPreferences` bernama `notiflab` |
| Notification API | `NotificationListenerService` |
| Rebind | `requestRebind()` di `onListenerDisconnected`, maksimal 3 percobaan per sesi disconnect |
| Ikon | Vector drawable `ic_launcher.xml` |
| Tema | `@android:style/Theme.Material.Light.NoActionBar` |
| Dependensi runtime tambahan | 0 |
| Dependensi test tambahan | 0; self-test parser berupa `main()` murni Java yang dijalankan CI dengan `javac` + `java` |
| Repository Gradle | google, mavenCentral, gradlePluginPortal |
| CI | GitHub Actions, `actions/checkout@v4`, `actions/setup-java@v4`, `gradle/actions/setup-gradle@v4` |
| Signing | Debug key untuk sideload admin |
| Format artifact | APK, bukan AAB |

Catatan khusus build: tidak ada native dependency, tidak ada Kotlin plugin, tidak ada AndroidX, dan tidak ada proses code generation. Jika Gradle sync gagal karena jaringan, masalahnya ada di pengunduhan Android Gradle Plugin, bukan di source aplikasi. Source Java wajib bebas dari import di luar `android.*`, `org.json.*`, dan `java.*`. `AmountParser.java` wajib lolos kompilasi `javac` polos tanpa classpath Android, dan itu diverifikasi CI.

## 8. Struktur Repo Final

```text
NotifLab/
├── README.md                                      # cara build, install, izin, urutan uji, hardening OEM
├── Perencanaan-NotifLab.md                        # dokumen ini, di luar zip project boleh
├── settings.gradle                                # plugin management, include :app
├── build.gradle                                   # Android Gradle Plugin 8.5.2 apply false
├── gradle.properties                              # JVM args 2048 MB, nonTransitiveRClass
├── .github/
│   └── workflows/
│       └── build-apk.yml                          # CI: self-test parser, build APK, upload artifact
├── github-workflows/
│   └── build-apk.yml                              # salinan workflow yang terlihat di zip
└── app/
    ├── build.gradle                               # namespace, SDK 26/34/34, Java 17
    └── src/
        └── main/
            ├── AndroidManifest.xml                # activity, listener service, tanpa INTERNET
            ├── java/
            │   └── id/rnet/notiflab/
            │       ├── MainActivity.java          # UI, status izin, daftar, detail, share
            │       ├── NotifListener.java         # capture, ekstraksi, masking, append
            │       ├── NotifStore.java            # JSONL, flush, rotasi, preferensi, threading
            │       ├── AmountParser.java          # parser nominal murni + self-test main()
            │       └── OtpMasker.java             # masking OTP berbasis jendela, murni Java
            └── res/
                └── drawable/
                    └── ic_launcher.xml            # ikon vektor lonceng
```

Estimasi: ± 14 file project, ± 900 LOC Java, ± 1.150 baris total termasuk Gradle, manifest, README, dan workflow.

## 9. Environment Variables / Konfigurasi

Proyek ini non-server, jadi tidak ada environment variable runtime. Konfigurasi disimpan di `SharedPreferences` dan konstanta build berikut wajib eksplisit.

```properties
# ── Build ──
applicationId=id.rnet.notiflab
versionCode=1
versionName=0.1.0
minSdk=26
targetSdk=34
compileSdk=34
javaVersion=17
gradleVersion=8.7
androidGradlePlugin=8.5.2

# ── Preferensi runtime, SharedPreferences "notiflab" ──
mode_all=true
selected_packages=
mask_otp=true
log_removed=false

# ── Batas tampilan dan log ──
max_visible_records=500
max_share_chars=100000
max_extras_value_chars=500
max_amount_digits=15
max_log_read_lines=20000
log_rotation_bytes=5242880
log_backup_files=1
log_fsync=false
rebind_max_attempts=3

# ── Masking OTP berbasis jendela ──
otp_marker_window_chars=24
otp_min_digits=4
otp_max_digits=8
otp_markers=kode otp,kode verifikasi,otp,verification code,one-time

# ── Notifikasi tes ──
test_channel_id=test
test_amount=150015
test_title=Transaksi QRIS berhasil
permission_request_code=100
```

Aturan:

- `mode_all=true` adalah default hanya untuk penemuan awal. Setelah package tujuan ketemu, admin wajib mengubah ke mode HANYA DIPILIH.
- `selected_packages` disimpan sebagai teks package dipisah newline, 1 package per baris, tanpa spasi.
- `mask_otp=true` adalah default. Mematikannya hanya boleh di HP khusus admin dan hanya bila format OTP memang sedang diteliti.
- `log_removed=false` adalah default. Menyalakannya menambah record event `removed` dan memperbesar log.
- `log_fsync=false` berarti flush per append tanpa fsync; fsync penuh hanya dinyalakan untuk observasi 7 hari di HP yang rawan mati listrik.
- Tidak ada secret di repo, tidak ada token, tidak ada password, tidak ada payload QRIS.
- Perubahan preferensi berlaku untuk notifikasi berikutnya. Record lama tidak ditulis ulang.
- Semua nilai batas di atas adalah konstanta kode versi 0.1.0 dan wajib terimplementasi, bukan target.

## 10. Skema Data / State Model

Tidak ada database SQL. State terdiri dari file JSONL append-only dan `SharedPreferences`. Skema record normatif:

```json
{
  "event": "posted",
  "seq": 42,
  "time_millis": 1766593805000,
  "time_text": "2025-12-24 23:30:05",
  "package": "com.contoh.pengirim",
  "app_label": "Contoh Pengirim",
  "notification_id": 123,
  "tag": "",
  "key_hash": "1a2b3c4d",
  "post_time_millis": 1766593804000,
  "title": "Transaksi QRIS berhasil",
  "text": "Pembayaran Rp150.015 masuk",
  "big_text": "",
  "sub_text": "",
  "summary_text": "",
  "info_text": "",
  "ticker": "",
  "messages": "",
  "text_lines": "",
  "category": "",
  "channel_id": "transaksi",
  "ongoing": false,
  "clearable": true,
  "masked": false,
  "amounts": [150015],
  "amount_flags": [],
  "actions": [],
  "extras": {
    "android.title": "Transaksi QRIS berhasil",
    "android.text": "Pembayaran Rp150.015 masuk"
  }
}
```

Contoh waktu di atas konsisten: epoch `1766593805000` adalah 2025-12-24 23:30:05 zona +07:00. Semua contoh waktu di dokumen ini wajib memenuhi konsistensi itu.

Package `com.contoh.pengirim` pada contoh hanya ilustrasi bentuk. Package asli BRImerchant wajib berasal dari record lapangan.

| Field | Tipe | Wajib | Catatan |
|---|---|---|---|
| `event` | string | Ya | `posted`, `removed`, `listener_connected`, atau `listener_disconnected` |
| `seq` | number | Ya | Counter monotonik NotifStore, mulai 1 tiap sesi append, untuk urutan dan analisis duplikat |
| `time_millis` | number | Ya | Waktu record dibuat NotifLab, epoch millis |
| `time_text` | string | Ya | Format `yyyy-MM-dd HH:mm:ss` zona waktu HP, wajib konsisten dengan `time_millis` |
| `package` | string | Ya | Package pengirim persis dari sistem |
| `app_label` | string | Ya | Nama aplikasi, fallback package bila label gagal dibaca |
| `notification_id` | number | Record notifikasi | ID dari `StatusBarNotification` |
| `tag` | string | Record notifikasi | String kosong bila tag null |
| `key_hash` | string | Record notifikasi | Hash pendek key sistem, bukan key penuh |
| `post_time_millis` | number | Record notifikasi | Waktu posting menurut sistem |
| `title` | string | Ya | String kosong bila tidak ada |
| `text` | string | Ya | String kosong bila tidak ada |
| `big_text` | string | Ya | Kandidat utama nominal bila text terpotong |
| `messages` | string | Ya | Gabungan MessagingStyle, format pengirim titik dua isi |
| `text_lines` | string | Ya | Gabungan InboxStyle text lines |
| `channel_id` | string | Ya | String kosong bila channel tidak ada |
| `masked` | boolean | Ya | true bila masking OTP mengubah teks sebelum parse, untuk audit hasil kosong |
| `amounts` | array number | Ya | Hasil parser, boleh kosong, tanpa duplikat dalam 1 record |
| `amount_flags` | array string | Ya | Penanda format: `decimal_comma`, `unseparated_6digit`, `over_15_digits`, `empty` |
| `actions` | array string | Ya | Judul tombol action notifikasi |
| `extras` | object | Record notifikasi | Nilai primitif apa adanya, tipe kompleks hanya nama kelas, potong 500 karakter |

Skema preferensi:

```text
SharedPreferences "notiflab"
├── mode_all: Boolean, default true
├── selected_packages: String newline-separated, default ""
├── mask_otp: Boolean, default true
└── log_removed: Boolean, default false
```

Aturan file log:

- Encoding UTF-8, pemisah record newline, 1 record tepat 1 baris JSON.
- Append dilakukan synchronized dari `NotifStore.append` dengan flush per record; fsync opsional lewat `log_fsync`.
- Baris rusak atau JSON tidak valid dilewati saat dibaca, tidak menggagalkan seluruh daftar, dan jumlah baris rusak dilaporkan di UI.
- Baca file dilakukan di `HandlerThread`, maksimal 20.000 baris terakhir per pembacaan, hasil di-post ke main thread.
- Rotasi wajib terimplementasi di 0.1.0: file mencapai 5.242.880 byte, pindahkan menjadi `notiflab.jsonl.1`, mulai file baru, simpan maksimal 1 backup.
- Hapus log menghapus file utama dan backup rotasi dari UI setelah konfirmasi.
- Baca ulang parser (re-parse) atas log lama selalu bisa dilakukan karena teks gabungan dapat direkonstruksi dari `title` + `text` + `big_text` + `messages` + `text_lines`.

Kunci integritas:

| Kunci | Aturan | Tujuan |
|---|---|---|
| 1 baris 1 JSON | Record tidak boleh mengandung newline mentah di luar escape JSON | Parser baris sederhana dan tahan baris rusak |
| `package` + `key_hash` + `post_time_millis` | Dicatat sebagai kandidat identitas event, belum dipakai membuang duplikat | Bahan ukur duplikat dan desain anti duplikat fase berikut |
| `amounts` unik per record | `LinkedHashSet` menjaga urutan dan membuang nominal sama dalam 1 teks | Rp150.015 yang muncul di title dan text tidak dihitung 2 kali |
| `seq` monotonik | Naik 1 per append, tidak pernah diulang dalam 1 file | Urutan record deterministik meski waktu sama |
| `time_text` konsisten `time_millis` | Format dari epoch yang sama, zona HP | Pencocokan pembayaran tidak ambigu |
| `selected_packages` tanpa duplikat | Toggle package menambah atau menghapus tepat 1 entri | Mode pilihan deterministik |
| Append synchronized + flush | Listener dan UI tidak menulis file bersamaan tanpa kunci, flush per baris | Mencegah baris JSON tercampur dan kehilangan data saat crash |
| Masking sebelum append | OTP dimasking di listener sebelum `NotifStore.append`, status dicatat di `masked` | OTP polos tidak pernah masuk file bila opsi aktif |
| Tanpa izin internet | Manifest tanpa `INTERNET` | Integritas privasi ditegakkan sistem, bukan janji kode |

## 11. Kontrak Service Layer

### 11.1 Interface utama

Kontrak internal normatif berikut memetakan kelas yang ada. Versi 0.1.0 mengimplementasikannya sebagai kelas konkret dan method statis, refactor menjadi interface Java murni adalah pekerjaan F1 bila parser atau sink bertambah.

```java
interface AmountExtractor {
    // Hasil amounts + penanda format, bukan cuma angka.
    AmountResult extract(String combinedText);
}

interface OtpMasker {
    // Masking angka 4-8 digit dalam jendela 24 karakter setelah penanda OTP.
    MaskResult mask(String combinedText);
}

interface RecordSink {
    void append(JSONObject record);   // synchronized + flush
    List<JSONObject> readAll();       // background thread, maks 20.000 baris terakhir
    void clear();                     // hapus file utama + backup rotasi
}

interface PackageFilter {
    boolean accepts(String packageName, boolean modeAll, Set<String> selected);
}
```

Pemetaan saat ini: `AmountParser.extract` memenuhi `AmountExtractor`, `OtpMasker.mask` memenuhi `OtpMasker`, `NotifStore` memenuhi `RecordSink`, dan logika filter ada di `NotifListener.capture` bersama `NotifStore.isSelected`.

### 11.2 Tabel provider/implementasi

| Kontrak | Implementasi 0.1.0 | Pengganti masa depan |
|---|---|---|
| Sumber notifikasi | `NotificationListenerService` Android | Tetap sama, tidak ada sumber lain yang sah untuk kebutuhan ini |
| Parser nominal Rp | Regex `rp` opsional titik, spasi opsional, angka berpemisah titik | Pola tambahan dari contoh format BRImerchant asli |
| Parser nominal polos | Angka berpemisah ribuan titik, contoh 150.015 | Nominal polos tanpa pemisah hanya bila bukti lapangan menuntut, ditandai `unseparated_6digit` |
| Penanganan koma | Koma = desimal; `,00` dibuang; desimal lain masuk `amount_flags`, bukan `amounts` | Pola nominal sen dari bukti lapangan bila pernah ada |
| Masker OTP | `OtpMasker` berbasis jendela penanda, murni Java | Penanda dan jendela disesuaikan dari contoh OTP asli |
| Sink record | JSONL lokal, flush per append | SQLite hanya bila volume record membuktikan JSONL tidak cukup |
| Filter package | Mode semua atau daftar pilihan manual | Preset package hanya setelah package asli terbukti stabil |
| Pengiriman keluar | Tidak ada | HMAC ke Billas pada fase shadow mode, di luar repo tester ini |

### 11.3 Tabel domain service

| File | Tanggung jawab |
|---|---|
| `MainActivity.java` | UI, status izin, tombol akses, notifikasi tes, mode, filter, daftar, detail, salin, bagikan, hapus |
| `NotifListener.java` | Callback listener, rebind, filter package, ekstraksi field, panggil masker dan parser, susun record, append |
| `NotifStore.java` | File JSONL, flush, rotasi 5 MiB, preferensi, daftar package pilihan, HandlerThread baca, notifikasi perubahan ke UI |
| `AmountParser.java` | Ekstraksi nominal Rp dan nominal berpemisah ribuan, aturan koma desimal, normalisasi ke `long`, self-test `main()` |
| `OtpMasker.java` | Deteksi penanda OTP dan masking angka dalam jendela, murni Java, bisa diuji mandiri |
| `AndroidManifest.xml` | Deklarasi activity, service listener, izin POST_NOTIFICATIONS, larangan backup |
| `app/build.gradle` | Namespace, application ID, SDK, versi, Java 17 |
| `.github/workflows/build-apk.yml` | CI self-test parser, build APK debug, upload artifact |
| `README.md` | Cara build, install, izin, urutan uji singkat, hardening baterai OEM |

### 11.4 Pipeline / event-handler inti

```text
onNotificationPosted(sbn)
  -> sbn atau notification null ? berhenti
  -> mode HANYA DIPILIH dan package bukan pilihan dan bukan NotifLab ? buang, tidak disimpan
  -> ekstrak title, text, big_text, sub_text, summary, info, ticker, messages, text_lines
  -> gabungan teks mengandung penanda OTP dan mask_otp aktif ?
       -> OtpMasker.mask: angka 4-8 digit dalam jendela 24 karakter setelah penanda -> ****
       -> catat masked=true, simpan juga jumlah angka yang termasking
  -> AmountParser.extract(gabungan teks pasca-masking)
       -> pola Rp: Rp150.015, Rp 150.015, Rp.150.015, Rp150.015,00
       -> pola pemisah ribuan: 150.015
       -> koma desimal selain ,00 -> amount_flags, bukan amounts
  -> susun JSONObject record + extras dump terpotong 500 karakter + seq + masked
  -> NotifStore.append(record) synchronized, flush per record, rotasi bila >= 5.242.880 byte
  -> beri tahu MainActivity di main thread, UI baca ulang di HandlerThread
  -> error di tahap mana pun ? record itu dilewati, listener tetap hidup

onListenerDisconnected()
  -> append record listener_disconnected
  -> requestRebind(), maksimal 3 percobaan per sesi disconnect
```

Kondisi error wajib: extras null diperlakukan sebagai bundle kosong, label aplikasi gagal dibaca memakai package, JSON baris rusak dilewati saat baca dan dihitung, dan exception pada 1 notifikasi tidak boleh mematikan listener untuk notifikasi berikutnya.

### 11.5 Retry & scheduler

| Task | Jadwal/Interval | Aksi |
|---|---|---|
| Refresh daftar UI | Event-driven, 0 polling | `NotifStore` memberi tahu listener UI setiap append atau clear |
| Baca file log | Event-driven di HandlerThread | Maksimal 20.000 baris terakhir per pembacaan, hasil ke main thread |
| Cek status izin | Setiap `onResume` | Baca `enabled_notification_listeners`, perbarui status AKTIF atau BELUM |
| Rebind listener | Maksimal 3 percobaan per disconnect | `requestRebind()`, gap antar percobaan dikelola sistem; kegagalan dicatat sebagai record |
| Notifikasi tes | Manual per tekan tombol | Posting 1 notifikasi Rp150.015, ID dari waktu millis modulo 100.000 |
| Rotasi log | Cek setiap append, ambang 5.242.880 byte | Pindah ke 1 backup, mulai file baru |
| Observasi lapangan | Manual 1 kali per hari selama 7 hari | Catat hilang, dobel, terlambat, perubahan format |
| Retry jaringan | N/A, alasan: tidak ada jaringan | Tidak ada antrean kirim di versi tester |

## 12. Routes & API / Entry Points

Tidak ada route HTTP. Entry point adalah activity, service callback, tombol UI, intent sistem, dan perintah build.

| Route/Entry | Fungsi |
|---|---|
| Launcher icon NotifLab | Membuka `MainActivity` |
| `MainActivity.onCreate` | Membangun UI programatik dan mendaftarkan listener perubahan store |
| `MainActivity.onResume` | Refresh status izin dan daftar log |
| `MainActivity.onDestroy` | Melepas listener perubahan store |
| Tombol Izinkan Akses | Membuka `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` |
| Tombol Notif Tes Rp150.015 | Meminta izin bila perlu, lalu posting notifikasi tes |
| Tombol Ganti Mode | Toggle `mode_all` antara SEMUA dan HANYA DIPILIH |
| Tombol Bagikan Log | Share teks JSONL maksimal 100.000 karakter terakhir |
| Tombol Hapus Log | Dialog konfirmasi, lalu hapus file log utama dan backup rotasi |
| Checkbox Sembunyikan OTP | Toggle `mask_otp` untuk notifikasi berikutnya |
| Checkbox Catat Dihapus | Toggle `log_removed` untuk event removed berikutnya |
| Kolom filter | Filter package, label, title, text, dan big text secara lokal |
| Klik item log | Membuka dialog detail JSON indentasi 2 spasi |
| Tekan lama item log | Toggle package item itu di daftar pilihan |
| Tombol Salin JSON | Menyalin detail record ke clipboard |
| `NotifListener.onListenerConnected` | Append record sistem listener terhubung |
| `NotifListener.onListenerDisconnected` | Append record sistem listener terputus + `requestRebind()` |
| `NotifListener.onNotificationPosted` | Capture notifikasi baru |
| `NotifListener.onNotificationRemoved` | Capture penghapusan hanya bila `log_removed` aktif |
| Request izin code 100 | Meminta `POST_NOTIFICATIONS` di API 33 ke atas |
| Channel `test` | Channel notifikasi tes importance HIGH |
| `gradle assembleDebug` | Build APK debug lokal atau CI |
| Self-test parser CI | `javac AmountParser.java OtpMasker.java` lalu `java ... AmountParser --selftest` |
| Workflow dispatch GitHub | Build manual dari tab Actions |
| Push branch main atau master | Trigger CI build APK |
| Artifact `NotifLab-debug-apk` | Hasil unduhan berisi `app-debug.apk` |

Rate limit dan batas lokal:

- Tidak ada endpoint jaringan, jadi tidak ada rate limit HTTP.
- Tombol tes manual, 1 tekanan menghasilkan maksimal 1 notifikasi tes, debounce 2 detik antar tekanan.
- Filter pencarian berjalan lokal atas maksimal 20.000 baris terakhir yang dibaca, tanpa debounce wajib pada skala 500 record tampil.
- Share dibatasi 100.000 karakter terakhir supaya intent share tidak membawa log raksasa.
- Append log synchronized, 1 record 1 baris, flush per record, tanpa antrean tak terbatas di memori.
- Rebind dibatasi 3 percobaan per sesi disconnect supaya tidak berputar tanpa henti.
- Duplikat notifikasi tidak dibatasi di tester, karena jumlah duplikat adalah data uji.

## 13. Alur Inti (Core Flows)

### 13.1 Aktivasi izin dan uji jalur listener

1. Admin install `app-debug.apk` dan membuka NotifLab.
2. `MainActivity` menampilkan status BELUM aktif bila package belum ada di `enabled_notification_listeners`.
3. Admin menekan Izinkan Akses, sistem membuka pengaturan Notification Access.
4. Bila Android memblokir restricted settings, admin mengizinkannya dari info aplikasi lalu mengulang langkah 3.
5. Admin mengaktifkan NotifLab Listener, sistem bind ke `NotifListener`.
6. `onListenerConnected` menulis record sistem dan status berubah AKTIF saat kembali ke aplikasi.
7. Admin menekan Notif Tes Rp150.015. Di API 33 ke atas, izin `POST_NOTIFICATIONS` diminta dulu dengan request code 100.
8. Notifikasi tes masuk kembali lewat listener, `AmountParser` menghasilkan `amounts` berisi 150015.
9. Jalur error: status tetap BELUM berarti izin belum aktif. Notifikasi tes tampil di shade tetapi tidak masuk daftar berarti listener belum bind atau mode pilihan menyaringnya, padahal package sendiri wajib selalu diterima. Record `listener_disconnected` lebih dari 3 kali dalam 1 jam berarti OEM agresif, lakukan pengecualian baterai.

### 13.2 Capture generik aplikasi A dan B

1. Admin memastikan mode SEMUA aktif dan masking OTP aktif.
2. Admin memicu notifikasi aplikasi A, contoh WhatsApp, dan aplikasi B, contoh email.
3. Setiap notifikasi melewati pipeline §11.4 dan menjadi 1 record JSONL.
4. Admin memfilter daftar dengan nama aplikasi atau potongan package.
5. Admin membuka detail JSON dan memeriksa title, text, big_text, messages, channel_id, dan extras.
6. Admin memeriksa record OTP: angkanya `****`, `masked=true`, dan nominal di teks lain tidak ikut termasking.
7. Jalur error: aplikasi tidak muncul berarti aplikasi itu tidak memposting notifikasi, channel-nya mati, atau izin notifikasi aplikasi itu ditolak. Itu hasil uji, bukan bug listener, bila notifikasi tes tetap masuk.

### 13.3 Parser nominal

1. `NotifListener` menggabungkan title, text, big_text, messages, dan text_lines.
2. Bila masking OTP berlaku, penggabungan ulang memakai teks yang sudah dimasking dan `masked` dicatat.
3. `AmountParser` mencari pola Rp lebih dulu, contoh Rp150.015, Rp 150.015, Rp.150.015, dan Rp150.015,00.
4. `AmountParser` mencari nominal polos berpemisah ribuan, contoh 150.015.
5. Normalisasi membuang pemisah ribuan dan akhiran `,00`, lalu parse ke `long` maksimal 15 digit.
6. Koma desimal selain `,00`, contoh `1.500,15`, masuk `amount_flags` sebagai `decimal_comma` dan tidak dihitung nominal, supaya tidak ada angka yang dibuang diam-diam.
7. Angka polos tanpa Rp dan tanpa pemisah, contoh 150015, sengaja tidak diambil supaya OTP, tanggal, dan nomor referensi tidak dikira nominal; bila BRImerchant ternyata menulis begitu, pola baru ditambah di F1 dari teks asli yang sudah tersimpan lengkap.
8. Hasil unik berurutan disimpan di `amounts`.
9. Jalur error: `amounts` kosong tetapi `masked=true` berarti kandidat nominal kemungkinan termasking, ulangi uji dengan mask dimatikan sementara di HP admin. `amount_flags` berisi `unseparated_6digit` berarti format terdeteksi tetapi belum jadi pola resmi, catat untuk F1.

### 13.4 Mode hanya dipilih

1. Admin menemukan record BRImerchant pada mode SEMUA.
2. Admin menekan lama record itu, package masuk `selected_packages`.
3. Admin menekan Ganti Mode sampai tampil HANYA DIPILIH beserta daftar package.
4. Notifikasi aplikasi lain dibuang di `NotifListener.capture` dan tidak disimpan.
5. Notifikasi package pilihan dan NotifLab sendiri tetap dicatat.
6. Admin memicu notifikasi aplikasi lain untuk membuktikan penyaringan, lalu pembayaran kecil untuk membuktikan package pilihan tetap masuk.
7. Jalur error: daftar pilihan kosong pada mode HANYA DIPILIH berarti hanya NotifLab sendiri yang tercatat. UI wajib menampilkan keadaan kosong itu secara eksplisit.

### 13.5 Uji BRImerchant dan keputusan

1. Admin membersihkan log, memastikan mode SEMUA, masking OTP aktif, dan jam HP akurat.
2. Admin membayar QRIS nominal kecil nyata dengan nominal unik yang mudah dikenali, contoh 150015.
3. Admin tidak membuka BRImerchant dulu. Notifikasi harus datang sendiri.
4. Admin mencari record BRImerchant di NotifLab dan membuka detail JSON.
5. Admin mencatat package, title, text, big_text, channel_id, amounts, amount_flags, masked, dan selisih waktu terhadap pembayaran.
6. Admin mencocokkan record dengan riwayat transaksi BRImerchant sesudahnya.
7. Admin memilih package itu, pindah ke mode HANYA DIPILIH, dan mengulang 1 pembayaran kecil.
8. Keputusan diambil dari tabel berikut.

| Hasil uji | Arti | Langkah berikut |
|---|---|---|
| Nominal tampil dan `amounts` benar, konsisten 2 kali | Auto-rekonsiliasi realistis | Rancang shadow mode Billas |
| Nominal hanya di big_text, messages, atau extras | Realistis dengan penyesuaian field | Perbaiki prioritas field dan parser dari contoh asli |
| Nominal tampil polos tanpa pemisah, contoh 150015 | Format terdeteksi, pola parser belum siap | Tambah pola `unseparated` di F1 dari teks tersimpan, parse ulang log, tidak perlu bayar ulang |
| `amounts` kosong dan `masked=true` | Nominal kemungkinan termasking | Persempit jendela masking atau matikan sementara di HP admin, ulangi |
| Notifikasi ada, nominal tidak tampil di field mana pun | Auto-rekonsiliasi notifikasi mati | Tetap manual, import laporan, atau gateway resmi |
| Notifikasi tidak datang, record SMS memuat nominal | Push BRImerchant tidak andal, SMS bisa jadi sumber cadangan | Uji keandalan SMS 7 hari sebelum keputusan |
| Notifikasi tidak datang sama sekali | Belum bisa disimpulkan | Periksa izin notifikasi dan channel BRImerchant, ulangi |
| Record dobel atau format berubah | Perlu anti duplikat dan review | Shadow mode lebih lama, jangan auto-lunas |
| Nominal tampil tetapi salah parse | Parser belum layak | Tambah pola dan test dari teks asli, ulangi uji |

## 14. UI / Views / Presentasi

| View/Scene/Asset | Sumber | Catatan |
|---|---|---|
| Judul NotifLab | `MainActivity` programatik | 24 sp, bold |
| Subjudul penjelasan lokal | `MainActivity` programatik | Menegaskan tanpa internet dan data hanya di HP |
| Status akses | `Settings.Secure` | Hijau AKTIF, merah BELUM aktif |
| Tombol Izinkan Akses | Intent Settings | Membuka Notification Access |
| Tombol Notif Tes Rp150.015 | `NotificationManager` channel `test` | Bukti jalur listener |
| Label mode | `SharedPreferences` | SEMUA atau HANYA DIPILIH plus daftar package |
| Tombol Ganti Mode | Toggle preferensi | Berlaku untuk notifikasi berikutnya |
| Tombol Bagikan Log | Intent share teks | Maksimal 100.000 karakter terakhir |
| Tombol Hapus Log | Dialog konfirmasi | Menghapus file utama dan backup rotasi |
| Checkbox masking OTP | Preferensi `mask_otp` | Default aktif |
| Checkbox catat dihapus | Preferensi `log_removed` | Default nonaktif |
| Indikator baris rusak | Hasil pembacaan JSONL | Teks kecil: jumlah baris rusak dilewati |
| Petunjuk tekan lama | Teks statis UI | Menjelaskan cara memilih package |
| Kolom filter | EditText lokal | Filter package dan teks |
| Daftar log | ListView dari JSONL | Maksimal 500 record cocok filter, terbaru di atas |
| Item log | Record JSON | Waktu, label, package, title, text, nominal terbaca, badge `masked` bila aktif |
| Dialog detail | JSONObject indentasi 2 | Monospace 12 sp, bisa scroll, tombol salin |
| Ikon aplikasi | Vector drawable | Lonceng putih di latar biru |
| README | File repo | Build, install, izin, urutan uji, hardening OEM |

## 15. Security & Reliability

| Area | Tindakan |
|---|---|
| Ingress jaringan | Tidak ada izin `INTERNET`, tidak ada socket, tidak ada server lokal |
| Secret handling | Tidak ada secret, token, password, atau payload QRIS di repo dan aplikasi |
| OTP | Masking berbasis jendela 24 karakter setelah penanda, angka 4-8 digit, status `masked` tercatat per record |
| False negative masking | Nominal dalam teks jauh dari penanda OTP tidak tersentuh masking; `masked=true` + `amounts` kosong ditafsirkan sebagai uji tidak sah, bukan hasil final |
| Data pribadi mode SEMUA | Mode penemuan hanya masa singkat, lalu pindah HANYA DIPILIH, log dibersihkan sebelum dibagikan |
| Replay | Tester mencatat event apa adanya. Anti replay HMAC adalah syarat fase shadow mode, bukan tester |
| Mismatch nominal | `amounts` kosong atau beda dari nominal unik berarti tidak layak auto-lunas, masuk keputusan §13.5 |
| Unknown package | Package tak dikenal tetap dicatat pada mode SEMUA, dibuang pada mode pilihan |
| Input validation | JSON baris rusak dilewati dan dihitung, extras dipotong 500 karakter, nominal dibatasi 15 digit |
| SQL injection | N/A, alasan: tidak ada SQL dan tidak ada query database |
| CSRF dan autentikasi web | N/A, alasan: tidak ada web dan tidak ada sesi |
| Brute force | N/A, alasan: tidak ada login dan tidak ada endpoint |
| Korupsi log | Append synchronized, 1 baris 1 JSON, flush per record, baris rusak tidak menggagalkan pembacaan |
| Log rotation | Ambang 5.242.880 byte, maksimal 1 backup, terimplementasi sejak 0.1.0, total log maksimal 10 MiB |
| Backup | `allowBackup=false` supaya log tidak ikut backup |
| Privilege aplikasi | Hanya `POST_NOTIFICATIONS` dan binding listener oleh sistem, tanpa accessibility, tanpa root |
| Restricted settings | Diizinkan manual oleh admin untuk APK sideload, dicatat sebagai langkah install |
| Time drift | Jam HP selisih maksimal 60 detik, record menyimpan waktu NotifLab dan waktu posting sistem, contoh waktu wajib konsisten |
| Audit | Record listener connected dan disconnected plus seq monotonik menjadi audit ketersediaan listener |
| OEM background kill | Rebind otomatis maksimal 3 percobaan, pengecualian baterai dan autostart didokumentasikan di README |
| Share log | Manual oleh admin, batas 100.000 karakter, wajib periksa data sensitif sebelum kirim |
| Clipboard | Hanya detail record yang dipilih admin, bukan seluruh log otomatis |

## 16. Build, Deploy, CI/CD

### 16.1 Build script setara Dockerfile

Dockerfile N/A, alasan: artifact adalah APK Android, bukan container. Perintah build normatif:

```bash
# Prasyarat: JDK 17, Android SDK platform 34, Gradle 8.7
# Tahap 1: self-test parser (javac polos, tanpa classpath Android)
cd app/src/main/java/id/rnet/notiflab
javac AmountParser.java OtpMasker.java
java  AmountParser --selftest   # wajib exit 0

# Tahap 2: build APK
cd -
gradle assembleDebug --stacktrace

# Artifact wajib ada di path ini
ls -lh app/build/outputs/apk/debug/app-debug.apk
```

Build lewat Android Studio menghasilkan artifact yang sama dari menu Build APK. Source tidak boleh membutuhkan langkah manual di luar Gradle sync dan `assembleDebug`.

### 16.2 Manifest deploy setara compose

Docker Compose N/A, alasan: deploy adalah install APK ke 1 HP admin. Manifest CI normatif:

```yaml
name: Build NotifLab APK

on:
  workflow_dispatch:
  push:
    branches: [main, master]

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.7"
      - name: Parser self-test
        run: |
          cd app/src/main/java/id/rnet/notiflab
          javac AmountParser.java OtpMasker.java
          java AmountParser --selftest
      - name: Build debug APK
        run: gradle assembleDebug --stacktrace
      - name: Upload APK
        uses: actions/upload-artifact@v4
        with:
          name: NotifLab-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
```

```text
Build pipeline
  push atau workflow_dispatch
    -> checkout
    -> setup Java 17
    -> setup Gradle 8.7
    -> parser self-test (javac + java, wajib exit 0)
    -> gradle assembleDebug
    -> upload artifact NotifLab-debug-apk
    -> admin download dan install app-debug.apk
```

### 16.3 CI/CD pipeline

- Trigger: push ke branch `main` atau `master`, dan `workflow_dispatch` manual.
- Aksi: checkout, Java 17 Temurin, Gradle 8.7, self-test parser, `assembleDebug --stacktrace`.
- Verifikasi: self-test exit 0, langkah build hijau, dan artifact `NotifLab-debug-apk` terunggah.
- Kegagalan compile atau self-test wajib menyimpan log error lengkap untuk diperbaiki, bukan mengganti source dengan tebakan.
- Tidak ada deploy otomatis ke HP. Install selalu manual oleh admin.
- Release signing, Play Store, dan auto-update di luar scope versi 0.1.0.

## 17. Testing Checklist

### Unit/Service

- [x] `AmountParser` mengubah `Pembayaran Rp150.015 masuk` menjadi 150015
- [x] `AmountParser` mengubah `Rp 150.015,00 berhasil` menjadi 150015
- [x] `AmountParser` mengubah nominal polos berpemisah `150.015` menjadi 150015
- [x] `AmountParser` tidak mengambil OTP polos 6 digit sebagai nominal
- [x] `AmountParser` mengubah `Rp1.000` menjadi 1000 dan mengabaikan tanggal di teks yang sama
- [x] `AmountParser` menandai `1.500,15` sebagai `decimal_comma` dan tidak memasukkannya ke `amounts`
- [x] `AmountParser` menandai nominal 6 digit polos `150015` sebagai `unseparated_6digit` tanpa memasukkannya ke `amounts`
- [x] Nominal sama yang muncul 2 kali dalam 1 teks hanya masuk `amounts` 1 kali
- [x] `OtpMasker` menandai `kode OTP 123456` menjadi `kode OTP *****` dan membiarkan `Rp150.015` di teks lain utuh
- [x] `OtpMasker` tidak menyentuh nominal 4 digit `Rp1.000` yang berjarak lebih dari 24 karakter dari penanda OTP
- [ ] Baris JSON rusak di tengah file dilewati, dihitung, dan record lain tetap tampil

### Integration

- [ ] Install APK, status awal BELUM aktif sebelum izin diberikan
- [ ] Izinkan Akses membuka pengaturan Notification Access yang benar
- [ ] Setelah listener aktif, record `listener_connected` muncul
- [ ] Tombol Notif Tes menghasilkan record NotifLab dengan `amounts` 150015
- [ ] Notifikasi aplikasi A tercatat pada mode SEMUA dengan package benar
- [ ] Notifikasi aplikasi B tercatat pada mode SEMUA dengan title dan text benar
- [ ] Record OTP dari aplikasi pihak ketiga tersimpan dengan angka termasking dan `masked=true`
- [ ] Tekan lama item memasukkan package ke daftar pilihan dan label mode berubah
- [ ] Mode HANYA DIPILIH membuang aplikasi lain dan tetap mencatat package pilihan
- [ ] Filter teks menemukan record berdasarkan potongan package
- [ ] Detail JSON bisa disalin dan hasil salinan adalah JSON valid
- [ ] Rotasi terjadi saat log melewati 5.242.880 byte dan backup `notiflab.jsonl.1` ikut terhapus saat Hapus Log
- [ ] Mematikan listener lewat Settings menghasilkan `listener_disconnected` dan rebind maksimal 3 percobaan tercatat

### Smoke/Staging

- [ ] Pembayaran QRIS nominal kecil nyata menghasilkan record BRImerchant tanpa membuka aplikasinya dulu
- [ ] Package BRImerchant asli tercatat persis dari record, bukan dari tebakan
- [ ] Nominal pembayaran tampil di title, text, big_text, messages, atau extras
- [ ] `amounts` sama persis dengan nominal unik yang dibayar
- [ ] Record cocok dengan riwayat transaksi BRImerchant pada nominal dan waktu
- [ ] Uji kedua pada mode HANYA DIPILIH menghasilkan hasil yang sama
- [ ] Log SMS operator memuat nominal QRIS tercatat sebagai sumber cadangan pada mode SEMUA
- [ ] Observasi 7 hari mencatat jumlah hilang, dobel, dan terlambat secara eksplisit

### Security

- [x] Manifest tidak mengandung izin `INTERNET`
- [x] Manifest tidak mengandung accessibility service
- [x] `allowBackup=false` terpasang di manifest
- [ ] Notifikasi berkode OTP tersimpan dengan angka termasking saat opsi aktif
- [ ] Nominal sah tidak pernah termasking karena masking berbasis jendela, dibuktikan 1 kasus teks campuran
- [ ] Bagikan log dibatasi 100.000 karakter terakhir
- [ ] Hapus log meminta konfirmasi dan daftar menjadi kosong sesudahnya
- [x] Tidak ada secret, token, password, dan payload QRIS di repo

## 18. Timeline

| Hari/Milestone | Aktivitas |
|---|---|
| Hari 0 | Dokumen ini disepakati, variabel dan asumsi dikunci |
| Hari 1 | Self-test parser hijau lokal, build APK lewat Android Studio atau GitHub Actions, perbaiki error compile bila ada |
| Hari 1 | Install ke HP admin, aktifkan Notification Access, lewati restricted settings bila muncul |
| Hari 1 | Uji 0 notifikasi tes Rp150.015 dan Uji 1 aplikasi A dan B |
| Hari 2 | Uji masking OTP atas notifikasi pihak ketiga yang memuat OTP |
| Hari 2 | Uji 2 pembayaran QRIS nominal kecil nyata pada mode SEMUA |
| Hari 2 | Catat package BRImerchant, field nominal, hasil parser, dan amount_flags |
| Hari 3 | Uji 3 mode HANYA DIPILIH dengan pembayaran kecil kedua |
| Hari 3 | Keputusan awal dari tabel §13.5 |
| Hari 4 sampai 10 | Observasi ketahanan 7 hari, catat hilang, dobel, terlambat, format berubah, jumlah reconnect |
| Hari 10 | Keputusan akhir lanjut shadow mode, perbaiki parser, atau hentikan jalur notifikasi |

## 19. Definition of Done (NotifLab)

- [x] Dokumen 20 bagian ini menjadi acuan tunggal NotifLab 0.1.0
- [ ] Project terbuild menjadi `app-debug.apk` tanpa langkah manual di luar Gradle
- [ ] Self-test parser exit 0 di CI sebelum setiap build APK
- [ ] APK terinstall di HP admin Android API 26 ke atas
- [ ] Notification Access aktif dan status UI menunjukkan AKTIF
- [ ] Record `listener_connected` terbukti muncul
- [ ] Notifikasi tes Rp150.015 tercatat dengan `amounts` 150015
- [ ] Minimal 2 aplikasi umum berbeda terbukti tercatat pada mode SEMUA
- [ ] Package BRImerchant asli ditemukan dari record lapangan
- [ ] Format title, text, big_text, messages, channel_id, dan extras BRImerchant terdokumentasi dari record asli
- [ ] Pembayaran nominal kecil nyata terbukti masuk atau terbukti tidak masuk sebagai notifikasi
- [ ] Hasil parser terhadap nominal nyata dinyatakan benar atau salah secara eksplisit, termasuk `amount_flags`
- [ ] Record dengan `masked=true` dan `amounts` kosong tidak pernah dipakai sebagai dasar keputusan
- [ ] Mode HANYA DIPILIH terbukti menyaring aplikasi lain
- [ ] Mode HANYA DIPILIH terbukti tetap mencatat BRImerchant
- [ ] Masking OTP terbukti aktif secara default dan nominal sah tidak pernah termasking
- [ ] Manifest terbukti tanpa izin `INTERNET`
- [ ] Filter, detail JSON, salin JSON, bagikan log, dan hapus log terbukti bekerja
- [ ] Batas tampil 500 record, baca 20.000 baris, dan bagikan 100.000 karakter dipatuhi
- [ ] Rotasi log 5 MiB terbukti bekerja dengan 1 backup
- [ ] Flush per append terbukti: tidak ada record hilang setelah 1 kali force stop aplikasi
- [ ] Rebind otomatis maksimal 3 percobaan terbukti tercatat saat listener diputus
- [ ] Observasi 7 hari selesai dengan catatan hilang, dobel, dan terlambat
- [ ] Keputusan lanjut shadow mode, perbaiki parser, atau hentikan jalur notifikasi tertulis
- [ ] README repo sesuai perilaku aplikasi yang terinstall dan memuat hardening baterai OEM
- [x] Tidak ada kode Billas, koneksi server, dan auto-lunas yang menyusup ke repo tester
- [ ] Log yang dibagikan untuk analisis sudah diperiksa data sensitifnya
- [x] Versi, package, dan artifact yang diuji tercatat sebagai 0.1.0, `id.rnet.notiflab`, `app-debug.apk`

## 20. Roadmap Lanjutan + Ringkasan

| Fase | Deliverable |
|---|---|
| F0 | Dokumen ini dan NotifLab 0.1.0 tester lokal tanpa internet |
| F1 | Perbaikan parser dan field prioritas dari contoh notifikasi BRImerchant asli, termasuk pola nominal polos bila terbukti, uji unit parser formal, polish rotasi |
| F2 | Shadow mode terpisah dari tester: pairing device, HMAC, kirim event ke Billas, admin tetap konfirmasi |
| F3 | Auto-confirm terbatas hanya untuk nominal cocok persis ke 1 invoice unpaid, sisanya review |
| F4 | Billas Android Companion admin: antrean review, pelanggan, invoice, konfirmasi manual |
| F5 | Evaluasi gateway resmi atau import laporan bila jalur notifikasi terbukti tidak andal |

### Cara menambah provider/modul baru (plug-and-play):

1. Tentukan jenis modul baru: pola parser, penanda atau jendela masking, field ekstraksi, sink record, atau preset package.
2. Tulis contoh teks atau record asli yang memicu kebutuhan modul itu. Tanpa contoh asli, modul tidak ditambah.
3. Tambahkan pola di `AmountParser`, penanda di `OtpMasker`, atau field di `NotifListener` tanpa mengubah skema record lama. Field baru bersifat aditif.
4. Tambahkan self-test contoh positif dan negatif, termasuk contoh yang tidak boleh terbaca sebagai nominal dan tidak boleh termasking.
5. Naikkan versionCode, build APK, ulangi Uji 0, Uji 1, dan 1 pembayaran kecil nyata.
6. Catat perubahan format yang ditemukan di dokumen ini sebelum modul dianggap baku.

| Modul baru | File yang diubah | Bukti wajib |
|---|---|---|
| Pola nominal baru | `AmountParser.java` | Teks asli dan hasil parse benar |
| Penanda atau jendela OTP baru | `OtpMasker.java` | Teks asli OTP dan bukti nominal tak tersentuh |
| Field notifikasi baru | `NotifListener.java`, §10 | Detail JSON sebelum dan sesudah |
| Sink record baru | `NotifStore.java`, §10, §11 | Record lama tetap terbaca |
| Preset package | `NotifStore.java`, §9, §13.4 | Package asli stabil pada 2 uji nyata |

### Ringkasan satu paragraf

NotifLab 0.1.0 adalah tester Android Java native tanpa izin internet yang membaca notifikasi aplikasi apa saja lewat NotificationListenerService, mencatat package, field teks, extras, dan hasil parser nominal ke JSONL lokal dengan flush per record dan rotasi 5 MiB. Mode SEMUA untuk penemuan, mode HANYA DIPILIH untuk uji bersih, masking OTP berbasis jendela dengan status tercatat, dan rebind otomatis maksimal 3 percobaan. Keberhasilannya ditentukan pembayaran QRIS kecil nyata: package BRImerchant ketemu, nominal tampil, parser menghasilkan angka persis, dan perilaku itu konsisten selama observasi 7 hari. Bila bukti itu ada, jalur lanjut adalah shadow mode Billas. Bila nominal tidak tampil, auto-rekonsiliasi notifikasi dihentikan dan workflow manual dipertahankan.