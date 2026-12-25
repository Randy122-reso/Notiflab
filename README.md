# NotifLab

> **Dengar notifikasinya, buktikan nominalnya.**

Tester Android native pembaca notifikasi lokal **tanpa izin internet**, untuk memverifikasi package, format teks, dan parser nominal BRImerchant sebelum auto-rekonsiliasi Billas dibangun.

NotifLab 0.1.0 adalah aplikasi tester berdiri sendiri. Ia bukan Billas Android, tidak terhubung ke Billas, tidak melunasi invoice, dan tidak mengirim data ke mana pun. Yang dibuktikan lewat uji lapangan: notifikasi BRImerchant bisa dibaca atau tidak, nominalnya tampil atau tidak, dan nominal itu bisa diparse menjadi angka yang benar atau tidak.

## Fitur

- Capture notifikasi aplikasi apa saja lewat `NotificationListenerService`, tanpa accessibility service
- Mode **SEMUA** untuk penemuan package name dan format teks; mode **HANYA DIPILIH** untuk uji bersih (tekan lama item log untuk memilih package; NotifLab sendiri selalu diterima)
- Ekstraksi lengkap: package, nama aplikasi, title, text, big text, sub text, summary, info, ticker, messages, text lines, channel, kategori, actions, waktu, dan dump extras
- Parser nominal Indonesia murni Java: `Rp150.015` → `150015`; aturan koma desimal eksplisit; flag `decimal_comma`, `unseparated_6digit`, `over_15_digits`, `empty`
- Masking OTP berbasis jendela (24 karakter setelah penanda, deret angka 4-8 digit → `****`), default aktif, status `masked` + `masked_count` tercatat per record
- Notifikasi tes `Rp150.015` dari aplikasi sendiri untuk membuktikan jalur listener
- Log JSONL lokal: 1 baris 1 record, flush per append, rotasi 5 MiB dengan maksimal 1 backup
- Daftar log dengan filter lokal, detail JSON (indentasi 2 spasi), salin JSON, bagikan log (maksimal 100.000 karakter terakhir), hapus log dengan konfirmasi
- Rebind otomatis `requestRebind(ComponentName)` maksimal 3 percobaan per disconnect, plus record `listener_connected` / `listener_disconnected`

## Privasi dan keamanan

| Prinsip | Implementasi |
|---|---|
| Tanpa internet secara struktural | Manifest tidak memuat izin `INTERNET`; kebocoran log lewat jaringan mustahil dari aplikasi ini |
| OTP tidak disimpan polos | Masking berbasis jendela, default aktif, status `masked` tercatat per record |
| Tanpa backup | `allowBackup=false`, log tidak ikut backup Android |
| Tanpa dependensi tambahan | Android Views bawaan, `org.json` bawaan, 0 library eksternal |
| Data pribadi | Mode SEMUA hanya masa uji singkat; pindah ke mode HANYA DIPILIH sesudah package ketemu |

## Struktur repo

```text
NotifLab/
├── README.md
├── Changelog.md
├── Perencanaan-NotifLab.md
├── settings.gradle
├── build.gradle
├── gradle.properties
├── .github/workflows/build-apk.yml    # CI: self-test parser → build APK → artifact
├── github-workflows/build-apk.yml     # salinan workflow yang terlihat di zip
└── app/
    ├── build.gradle
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/id/rnet/notiflab/
        │   ├── MainActivity.java      # UI programatik, status izin, daftar, detail, share
        │   ├── NotifListener.java     # capture, ekstraksi, masking, append
        │   ├── NotifStore.java        # JSONL, flush, rotasi, preferensi, threading
        │   ├── AmountParser.java      # parser nominal murni + self-test main()
        │   └── OtpMasker.java         # masking OTP berbasis jendela, murni Java
        └── res/drawable/ic_launcher.xml
```

## Cara build

Prasyarat: JDK 17, Android SDK platform 34, Gradle 8.7 (AGP 8.5.2).

```bash
# Tahap 1: self-test parser (javac polos, tanpa classpath Android) — wajib exit 0
cd app/src/main/java/id/rnet/notiflab
javac AmountParser.java OtpMasker.java
java  AmountParser --selftest

# Tahap 2: build APK debug
cd -
gradle assembleDebug --stacktrace

# Artifact wajib ada di path ini
ls -lh app/build/outputs/apk/debug/app-debug.apk
```

Android Studio: buka folder project → Gradle sync → **Build APK**. Tidak ada langkah manual di luar Gradle sync dan `assembleDebug`.

Alternatif tanpa mesin build: workflow GitHub Actions `build-apk.yml` berjalan pada setiap push ke `main`/`master` dan bisa dipicu manual dari tab **Actions** — artifact `NotifLab-debug-apk` berisi `app-debug.apk` siap unduh.

## Cara install dan izin

1. Sideload `app-debug.apk` ke HP admin (Android 8.0 / API 26 ke atas; idealnya Android 13 / API 33 ke atas supaya jalur restricted settings ikut teruji).
2. Di Android 13 ke atas, bila sistem menolak karena restricted settings: buka **info aplikasi** → menu titik tiga → **Allow restricted settings**, lalu ulangi langkah berikutnya.
3. Buka NotifLab → **Izinkan Akses Notifikasi** → aktifkan **NotifLab Listener** di pengaturan Notification Access.
4. Tekan **Notif Tes Rp150.015** — di Android 13 ke atas izin `POST_NOTIFICATIONS` diminta dulu (request code 100).
5. BRImerchant dan aplikasi pengirim lain tetap di HP yang sama; koneksi internet hanya mereka yang memakai, bukan NotifLab.

## Urutan uji singkat

1. **Uji 0** — notifikasi tes `Rp150.015` masuk kembali ke daftar dengan `amounts` `[150015]` (bukti jalur listener + parser).
2. **Uji 1** — notifikasi 2 aplikasi umum (contoh WhatsApp dan email) tercatat pada mode SEMUA dengan package benar.
3. **Uji masking** — record OTP pihak ketiga tersimpan dengan angka `****` dan `masked=true`; nominal di teks lain tidak termasking.
4. **Uji 2** — pembayaran QRIS kecil nyata dengan nominal unik (contoh 150015) tanpa membuka BRImerchant dulu; catat package, field nominal, `amounts`, dan `amount_flags`.
5. **Uji 3** — pilih package BRImerchant (tekan lama), pindah ke mode HANYA DIPILIH, ulangi 1 pembayaran kecil untuk membuktikan penyaringan.
6. **Keputusan** — ikuti tabel keputusan §13.5 di `Perencanaan-NotifLab.md` untuk menilai kelayakan auto-rekonsiliasi.

## Hardening baterai dan OEM

- Kecualikan NotifLab **dan** BRImerchant dari pembatasan baterai (Settings → Battery → Unrestricted).
- Xiaomi (MIUI): nyalakan **Autostart** untuk kedua aplikasi.
- Oppo/Realme/OnePlus (ColorOS): izinkan autostart dan kunci kedua aplikasi di recents bila perlu.
- Huawei (EMUI): matikan manajemen launch otomatis untuk kedua aplikasi.
- Record `listener_disconnected` lebih dari 3 kali dalam 1 jam berarti OEM agresif; rebind otomatis maksimal 3 percobaan per disconnect sudah berjalan, dan pengecualian baterai adalah solusinya.

## Batas dan penyimpanan

- Path log: `/data/data/id.rnet.notiflab/files/notiflab.jsonl` (+ backup rotasi `notiflab.jsonl.1`)
- Rotasi: ambang 5.242.880 byte, maksimal 1 backup, total log maksimal 10 MiB
- Tampil: maksimal 500 record terbaru; baca: maksimal 20.000 baris terakhir; bagikan: maksimal 100.000 karakter terakhir; extras dipotong 500 karakter per nilai
- Nominal: maksimal 15 digit; `amounts` unik per record, urut kemunculan
- Baris JSON rusak dilewati dan dihitung, tidak menggagalkan daftar
- Preferensi: `SharedPreferences` bernama `notiflab` (`mode_all`, `selected_packages`, `mask_otp`, `log_removed`)

## Dokumen terkait

- `Perencanaan-NotifLab.md` — rencana pengembangan lengkap 20 bagian (arsitektur, skema data §10, pipeline §11.4, alur uji §13, keputusan §13.5, timeline §18, Definition of Done §19)
- `Changelog.md` — riwayat versi

Versi saat ini: **0.1.0** (versionCode 1), applicationId `id.rnet.notiflab`, artifact `app-debug.apk`.
