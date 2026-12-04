# Presensi Perangkat Desa & Janji Temu

Proyek Kelompok 1 untuk mata kuliah **Mobile and Wireless Computing**.
Sistem presensi perangkat balai desa yang menghitung posisi **di perangkat**, bukan di server, plus modul janji temu warga dengan perangkat desa.

## Isinya

| Folder | Isi |
|---|---|
| `presensi/` | Backend Flask + SQLite, halaman web (warga, petugas, admin), API untuk aplikasi HP, `test_app.py` |
| `presensi-android/` | Aplikasi Android Java murni (tanpa Gradle/AndroidX/Material), dibangun dengan `build.py` |
| `docs/mockup-ui-presensi-mobile.html` | Mockup revisi UI sembilan layar, acuan tampilan web dan aplikasi |
| `DEMO-REKAM.md` | Naskah rekaman demo 7 menit: urutan layar, apa yang diklik, apa yang diucapkan |

## Cara menjalankan

```bash
cd presensi
pip install flask waitress
python app.py            # atau klik dua kali presensi/start_demo.cmd
```

Buka `http://127.0.0.1:5000`. Kredensial demo: petugas `budi` / `siti` / `rahmat` / `abdul` / `nur` dengan sandi `desa1234`, admin PIN `1234`.

Untuk membuktikan aturan deteksi tanpa HP, jalankan skrip payload dari folder `presensi`:

```bash
./demo_api.cmd siti      # PowerShell, otomatis mencari Git Bash
bash demo_api.sh siti    # Git Bash
```

## Membangun APK

Perlu JDK 17 dan Android SDK (`build-tools`, `platforms;android-36`, `platform-tools`).

```bash
cd presensi-android
set ANDROID_SDK_ROOT=%LOCALAPPDATA%\Android\Sdk
python build.py
```

Hasilnya `build/PresensiDesa.apk`. APK yang ikut di repo ini dibangun 3 Desember 21:22, beberapa detik setelah sunting sumber terakhir, dan sudah lolos `apksigner verify`.

## Cara kerja deteksi

Semua keputusan diambil di perangkat, server hanya menerima ringkasannya:

- **GPS**: jarak Haversine ke koordinat balai lawan radius (bawaan 100 m), dengan ambang akurasi 75 m; lokasi palsu ditolak.
- **Wi-Fi**: BSSID yang terbaca dibandingkan dengan daftar di konfigurasi (cocok/tidak cocok, bukan MAC-nya yang dikirim).
- **BLE**: keanggotaan UUID service beacon balai.
- Prioritas OR: Wi-Fi, lalu BLE, lalu GPS. Status manual punya hak paling tinggi.
- Payload yang sampai ke server hanya `nama, jabatan, status, sumber, waktuKejadian, berlakuSampai`. Tidak ada koordinat, BSSID, SSID, atau UUID.
- Tulis status wajib membawa token Bearer petugas; klaim nama lain ditolak 403, tanpa token 401.
- Jaringan putus: antrean FIFO di perangkat dengan exponential backoff + jitter, last-write-wins.

## Batas versi demo

Versi ini difokuskan untuk demonstrasi. Yang belum ada: syarat tinggal (DWELL) dua menit, push realtime (pembaruan web memakai polling 4 detik), dan pengukuran latensi lintas jaringan serta konsumsi baterai pada perangkat asli.
