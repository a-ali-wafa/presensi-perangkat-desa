# Presensi Web Notes

## 2026-11-27 (pagi) — Roles, login, janji temu, BLE, deploy
- **Changed:**
  - `app.py`: tabel `staff_auth`, `staff_tokens`, `appointments`. Login petugas (username + password, hash werkzeug), token Bearer 8 jam, rate limit login. API janji temu dengan validasi (tanggal tidak boleh lampau, maks 3 janji per kontak per hari, kontak tidak bocor ke daftar petugas). CSRF untuk semua form web. `office_ble_uuid` untuk beacon balai. `staff_username()` memakai kata pertama nama, akun lama yang tidak sesuai dihapus saat `init_db`.
  - Templates baru: `petugas_masuk.html`, `warga_janji.html`, `petugas_janji.html`. `base.html` ditulis ulang: nav Beranda / Warga / Janji Temu / Petugas / Jadwal Janji / Keluar / Admin. Semua em dash (`—`) dibuang dari teks antarmuka.
  - `style.css`: `.tombol-janji` (kuning untuk aksi warga), fokus keyboard `:focus-visible`, `textarea`, `input[type=date|time]`, `.tabel-janji`.
  - `admin.html`: panel "Janji temu" berisi 20 janji terakhir beserta kontak warga (hanya admin boleh lihat).
  - `presensi-android/MainActivity.java`: layar pilih peran (Petugas / Warga), layar login petugas (username + password), tab "Jadwal Janji" untuk petugas, formulir "Buat Janji Temu" di tab warga, preset server "Online (PA)", pemindaian BLE Service UUID 5 detik.
  - `AndroidManifest.xml`: izin `BLUETOOTH_SCAN` dengan `neverForLocation`, `BLUETOOTH_CONNECT`, `BLUETOOTH`/`BLUETOOTH_ADMIN` untuk API 30 ke bawah, `uses-feature` BLE tidak wajib.
  - `test_app.py`: token login, penolakan password salah, 401 tanpa token, siklus janji temu, kepemilikan janji antar petugas, CSRF, sapuan em dash.
  - `deploy_pa.py`: unggah file ke PythonAnywhere lewat API (stdlib saja).
- **Privacy:** koordinat GPS, BSSID Wi-Fi, dan UUID BLE hanya menghasilkan nilai boolean di HP. Yang dikirim ke server hanya `nama`, `status`, `sumber`, `waktu_kejadian`. Kontak warga tidak pernah masuk ke respons daftar petugas.
- **Deployed:** `https://Salim653.pythonanywhere.com` (Flask via WSGI, Python 3.12, SQLite di `/home/Salim653/presensi/presensi.db`). Webapp lama `kana-chat-flask` sudah dihapus. Preset "Online (PA)" di aplikasi memakai alamat HTTPS ini.
- **Credentials demo:** username petugas = kata pertama nama lowercase (`abdul`, `siti`, `budi`, `nur`, `rahmat`), password `desa1234`. PIN admin `1234`. Ganti PIN dan password sebelum demo di jaringan bersama.
- **BLE:** isi UUID beacon di Panel Admin. Beacon harus menyiarkan service UUID tersebut. Sinyal jadi OR bersama GPS dan Wi-Fi, tidak menggantikan keduanya.

## 2026-11-27 (malam) — perbaikan awal
- `app.py`: perbaikan `app.secret_key` di dalam `init_db()`, `lan_ip()` memakai probe route outbound, `POST /admin/logout` dan `close_db`.
- Template: penanda nav aktif, admin disembunyikan dari nav publik, tabel jadi kartu di layar kecil, tombol 44px, klarifikasi koreksi manual di halaman petugas.
- Mock GPS ditolak untuk status hadir otomatis. Retry offline dapat jitter 1 detik.

## Catatan operasional
- Server lokal: `uv run --with flask --with waitress waitress-serve --host=0.0.0.0 --port=5000 app:app` dari folder `presensi/`. Kill proses lama di :5000 sebelum start, dua proses akan saling menghalangi.
- Build APK: `uv run --python 3.10 python presensi-android/build.py`. Verifikasi: `apksigner verify`.
- Emulator: `D:\toolchains\android-emu\start-emulator.bat`. AVD `Presensi_Test_API36`.
- IME emulator sering menampilkan tutorial stylus Gboard yang menelan ketikan. Perbaiki: `adb shell settings put secure stylus_handwriting_enabled 0`.
