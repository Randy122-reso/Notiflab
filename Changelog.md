# Changelog — NotifLab

Format mengikuti [Keep a Changelog](https://keepachangelog.com); nomor versi mengikuti SemVer.

## [0.1.0] - 2026-12-25

Rilis perdana tester NotifLab sesuai `Perencanaan-NotifLab.md` (fase F0): pencatatan dan parser, tanpa otomasi.

### Added

- `NotifListener` — `NotificationListenerService`: capture event `posted` dan `removed` (removed hanya bila opsi `log_removed` aktif), saring package menurut mode (package pilihan + NotifLab sendiri selalu diterima), ekstraksi field lengkap + dump extras terpotong 500 karakter per nilai, masking OTP, parse nominal, append JSONL; rebind otomatis `requestRebind(ComponentName)` maksimal 3 percobaan per disconnect; record sistem `listener_connected` / `listener_disconnected`; exception pada 1 notifikasi tidak mematikan listener.
- `NotifStore` — JSONL internal `notiflab.jsonl`: append synchronized + flush per record, stamp `seq` monotonik + `time_millis` + `time_text` konsisten, rotasi 5 MiB dengan maksimal 1 backup, pembacaan maksimal 20.000 baris terakhir di `HandlerThread` (backup lalu utama), baris rusak dilewati dan dihitung, preferensi `notiflab` (`mode_all`, `selected_packages` newline-separated, `mask_otp`, `log_removed`), notifikasi perubahan event-driven ke UI (0 polling).
- `AmountParser` — murni Java tanpa Android: pola Rp (`Rp150.015`, `Rp 150.015`, `Rp.150.015`, `Rp150.015,00`), pola pemisah ribuan (`150.015`), koma desimal (`1.500,15` → flag `decimal_comma`, tidak masuk `amounts`), angka 6 digit polos → flag `unseparated_6digit`, batas 15 digit → flag `over_15_digits`, flag `empty`, nominal unik urut kemunculan via `LinkedHashSet`, self-test `main("--selftest")` 18 kasus wajib exit 0 di CI.
- `OtpMasker` — murni Java: penanda OTP `kode otp`, `kode verifikasi`, `otp`, `verification code`, `one-time`; jendela 24 karakter setelah penanda; deret angka utuh 4-8 digit → `****`; status `masked` + jumlah `masked_count`; deret di luar jendela, deret 3/9+ digit, dan nominal berpemisah ribuan tidak tersentuh; self-test 12 kasus.
- `MainActivity` — UI programatik tanpa layout XML: judul, subjudul lokal, status akses AKTIF/BELUM berwarna, tombol izin akses, notifikasi tes `Rp150.015` (debounce 2 detik, izin `POST_NOTIFICATIONS` request code 100 di API 33+), mode SEMUA/HANYA DIPILIH dengan label eksplisit saat daftar kosong, tekan lama untuk pilih package, filter lokal (package/label/title/text/big_text), daftar maksimal 500 record terbaru, detail JSON indentasi 2 spasi monospace, salin JSON, bagikan maksimal 100.000 karakter terakhir, hapus log dengan dialog konfirmasi, indikator baris rusak.
- `AndroidManifest.xml` — activity launcher `MainActivity`, service `NotifListener` dengan `BIND_NOTIFICATION_LISTENER_SERVICE`, izin `POST_NOTIFICATIONS`, `allowBackup=false`, tema `Theme.Material.Light.NoActionBar`, tanpa izin `INTERNET`.
- Workflow CI `.github/workflows/build-apk.yml` (plus salinan `github-workflows/`) — self-test parser (`javac` + `java`, wajib exit 0) → `gradle assembleDebug --stacktrace` → artifact `NotifLab-debug-apk`; trigger push `main`/`master` dan `workflow_dispatch`.

### Security

- Manifest **tanpa izin `INTERNET`** — pengiriman data keluar HP mustahil secara struktural.
- `allowBackup=false` — log tidak ikut backup Android.
- Tanpa accessibility service, tanpa root, tanpa dependensi pihak ketiga (0 dependensi runtime).
- Masking OTP default aktif; nominal sah jauh dari penanda tidak tersentuh; `masked=true` + `amounts` kosong tidak sah sebagai dasar keputusan.
- Tidak ada secret, token, password, atau payload QRIS di repo.
