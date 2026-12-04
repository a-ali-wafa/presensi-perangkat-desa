# Naskah Rekaman Demo (Full Web, Tanpa HP)

Durasi target **7 menit**. Semua jalan di laptop: Flask lokal + browser + satu jendela terminal.
Rekam layar pakai **Xbox Game Bar** bawaan Windows (`Win + G` → Capture → Record), tanpa install tambahan.

## A0. Persiapan (di luar rekaman)

1. Klik dua kali `presensi/start_demo.cmd`. Biarkan jendelanya terbuka; judulnya sudah `SERVER  http://127.0.0.1:5000` dan di dalam jendela itu log tiap request kelihatan (berguna sebagai bukti "ada server sungguhan").
2. Browser jendela A: `http://127.0.0.1:5000/petugas/masuk` (login `budi` / `desa1234`).
   Browser jendela B: `http://127.0.0.1:5000/warga` → `F12` → `Ctrl+Shift+M` → ukuran custom **412 x 915**. Ini jendela "HP".
3. Terminal untuk adegan 6: dari PowerShell cukup `.\demo_api.cmd siti` (pencari Git Bash sudah otomatis), atau dari Git Bash `bash demo_api.sh siti`.
4. Zoom browser 110 %, taskbar disembunyikan, notifikasi dimatikan (`Win + A` → Fokus).

Kredensial di layar: petugas `budi` / `siti` / `rahmat` / `abdul` / `nur`, password `desa1234`, admin PIN `1234`.

## Adegan

| # | Waktu | Layar | Aksi | Yang diucapkan |
|---|---|---|---|---|
| 1 | 00:00-00:40 | jendela B `/warga` | diem 5 detik biar jam di footer hero berdetak | "Ini halaman warga. Status perangkat desa muncul otomatis setiap 4 detik, tanpa reload, tanpa akun." Tunjuk angka besar `1/5 petugas hadir`, baris inisial lima petugas, dan chip hitungan status. |
| 2 | 00:40-01:40 | jendela B | `/warga/janji`: isi nama & nomor HP, pilih perangkat, pilih tanggal (DatePicker minimum hari ini), klik chip keperluan cepat, kirim. **Banner hijau menampilkan nomor referensi**, dan kolom lacak di bawahnya sudah terisi otomatis | "Warga membuat janji dan langsung dapat nomor referensi. Nomor itu satu-satunya pegangan dia, tidak ada akun." |
| 3 | 01:40-02:40 | jendela A `/petugas` | tekan kartu **Ada di balai**, **Dinas luar**, **Izin**, **Sakit**, **Tidak ada (keluar area)**; tiap tekan geser ke jendela B sebentar | "Lima kartu ini koreksi manual dari web. Yang dihitung di perangkat itu hasil sensor; yang di sini hak koreksi petugas." Angka hero Beranda ikut berubah dan chip "Hadir" bertambah. |
| 4 | 02:40-03:20 | jendela A `/petugas/janji` | satu janji **Terima** + isi catatan, satu lagi **Tolak** | "Permintaan masuk ke antrean petugas, bisa diterima atau ditolak lengkap dengan catatan yang dikirim balik ke warga." |
| 5 | 03:20-03:50 | jendela B `/warga/janji` | tekan **Lacak** pada kartu "Sudah punya nomor referensi?" (nomornya sudah terisi dari adegan 2) | "Halaman lacak hanya butuh nomor referensi. Nama dan nomor HP warga tidak pernah dikirim kembali ke klien mana pun." Tunjuk JSON yang memang tidak punya field `citizen_*`. |
| 6 | 03:50-05:10 | terminal | `.\demo_api.cmd siti`, jalankan bertahap sambil dijelaskan: blok 2 (GPS dalam radius → `hadir`, digeser ~11 km → `tidak`, akurasi 120 m → ditolak, BSSID cocok → `hadir`, BSSID AP lain → `tidak`), blok 4 (`403` mengaku petugas lain + `401` tanpa token), blok 6 (latency) | "Ini payload yang dikirim aplikasi Android ke server, kita jalankan apa adanya supaya datanya telanjang. Yang dihitung: jarak Haversine lawan radius, ambang akurasi 75 meter, daftar BSSID, dan identitas token." |
| 7 | 05:10-05:50 | jendela A `/petugas` | buka **Inspektur Privasi: JSON terakhir yang tercatat** + tunjuk baris `field lokasi/radio yang bocor: (kosong)` | "Payload terakhir yang sampai ke server: nama, jabatan, status, sumber, waktu kejadian, masa berlaku. Tidak ada koordinat, tidak ada BSSID, tidak ada SSID, tidak ada UUID perangkat." |
| 8 | 05:50-06:50 | jendela A `/admin` | **Simulasi kedaluwarsa** (semua jadi Tidak ada), **Isi contoh 5 status**, **Reset**, lalu buka **Konfigurasi** (radius/jam/toleransi/BSSID/BLE); tambah petugas baru → tunjuk username otomatis; terakhir tabel riwayat dengan kolom sumber | "Kepala desa mengatur radius, BSSID, jam kerja, dan daftar perangkat. Petugas baru langsung dapat akun. Riwayat menyimpan sumber deteksi untuk diaudit." |
| 9 | 06:50-07:10 | terminal blok 6 + `/` | tunjuk lima angka latency, lalu Beranda dengan rekap | "Satu kali tulis-status terukur sekitar 0,03 detik di mesin ini, target proposal di bawah 5 detik masih jauh di atasnya. Angka lintas jaringan dan konsumsi baterai menyusul di perangkat asli." |

## Yang tidak muncul di video

- **APK tidak dibuka.** Berkasnya ada di `presensi-android/build/PresensiDesa.apk` dan bisa diunduh dari tombol di /admin, tapi tidak ada layar Android yang terekam.
- **Tidak ada radio sungguhan.** GPS, BSSID, dan beacon BLE disimulasikan lewat payload API, bukan dari sensor perangkat.
- **DWELL minimal 2 menit** belum diimplementasikan (dipotong dari lingkup demo).
- **Antrean offline + exponential backoff** hidup di sisi klien (aplikasi Android), jadi tidak terlihat di web.
- Belum terukur: **latency lintas jaringan**, **konsumsi baterai**, **akurasi pada 50 kejadian**.

## Hasil yang benar-benar terukur (4 Des, server lokal, `python app.py`)

`presensi/test_app.py` lulus semua, termasuk pemeriksaan bahwa tiap form POST di halaman mana pun membawa token CSRF.

| Yang diuji | Hasil nyata |
|---|---|
| GPS di koordinat balai, akurasi 15 m | `hadir` / sumber `gps` / label "Ada di balai desa" |
| GPS digeser ke -7.8666 (±11 km) | `tidak` / "Tidak ada" |
| Akurasi 120 m | HTTP 400, `Akurasi GPS terlalu rendah (120 m > batas 75 m).` |
| BSSID `AA:BB:CC:DD:EE:FF` (daftar koma, huruf besar) | `hadir` / sumber `wifi` |
| BSSID access point lain | `tidak` |
| Token seorang petugas mengaku nama lain | HTTP 403 |
| POST `/api/status` tanpa token | HTTP 401 |
| Payload terakhir yang tersimpan | 6 field: `nama, jabatan, status, sumber, waktuKejadian, berlakuSampai` |
| `grep lat\|lon\|bssid\|ssid\|uuid\|akurasi` di payload | kosong |
| Janji dibuat warga | banner menampilkan nomor referensi, kolom lacak terisi otomatis |
| `/api/appointments/track?ids=N` | hanya `id, staff_nama, tanggal, waktu, keperluan, status, catatan` |
| Tanggal lampau / petugas tak dikenal | HTTP 400 / HTTP 400 |
| Latency 5x POST `/api/status` | 0,027 / 0,027 / 0,027 / 0,031 / 0,034 detik |
| Tombol admin dari browser | `POST /admin/demo` → 302 → flash "Semua status kehadiran direset untuk demo." |

## Kalau muncul "Token CSRF tidak valid"

1. **Server yang menjawab adalah proses lama.** `Get-NetTCPConnection -LocalPort 5000 -State Listen` harus cuma satu PID; template ter-cache di memori proses, jadi restart server tiap kali mengubah template.
2. **Form itu kehilangan token.** Semua form POST sudah diberi `<input type="hidden" name="_csrf">` dan `test_app.py` menolak halaman yang form-nya tidak bawa token. Panel admin versi zip asli punya enam form tanpa token, jadi tombol admin di browser selalu 400 sebelum perbaikan ini.

## Mengembalikan keadaan demo kalau data terlanjur kotor

`/admin` → **Isi contoh 5 status** memberi Abdul & Budi hadir, Nur dinas luar, Rahmat izin, Siti tidak ada. Kalau mau kelima warna muncul sekaligus seperti adegan 1, kirim satu status manual lagi lewat `.\demo_api.cmd nur` lalu ubah salah satu jadi sakit dari halaman petugas.
