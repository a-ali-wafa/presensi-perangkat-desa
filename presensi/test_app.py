"""Self-check for presensi Flask demo."""

import json
import os
import tempfile

tmp_db = os.path.join(tempfile.gettempdir(), "presensi_test.db")
if os.path.exists(tmp_db):
    os.remove(tmp_db)
os.environ["PRESENSI_DB"] = tmp_db

import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import app as presensi

presensi.init_db()
client = presensi.app.test_client()

assert client.get("/").status_code == 200
assert client.get("/warga").status_code == 200
assert client.get("/petugas").status_code == 302
assert client.get("/admin").status_code == 302
assert client.get("/admin/login").status_code == 200
assert client.get("/petugas/masuk").status_code == 200
assert client.get("/warga/janji").status_code == 200


def csrf(client):
    """Token CSRF dari sesi yang sedang berjalan."""
    client.get("/")
    with client.session_transaction() as sess:
        return sess.get("csrf_token")


def bearer(username, password="desa1234"):
    """Header Authorization untuk petugas tertentu."""
    r = client.post("/api/auth/staff", json={"username": username, "password": password})
    assert r.status_code == 200, f"Login API {username} gagal: {r.get_data(as_text=True)[:200]}"
    return {"Authorization": "Bearer " + r.get_json()["token"]}


r = client.post("/petugas/masuk", data={"username": "budi", "password": "desa1234", "_csrf": csrf(client)})
assert r.status_code == 302, f"Staff login failed: {r.get_data(as_text=True)[:300]}"
assert client.get("/petugas").status_code == 200
assert client.get("/petugas/janji").status_code == 200

r = client.post("/petugas", data={"nama": "Budi Santoso", "aksi": "hadir", "_csrf": csrf(client)})
assert r.status_code == 200
assert "Ada di balai desa" in r.get_data(as_text=True)

# 5 statuses via /petugas
r = client.post("/petugas", data={"nama": "Budi Santoso", "aksi": "dinas_luar", "_csrf": csrf(client)})
assert r.status_code == 200 and "Dinas luar" in r.get_data(as_text=True)

r = client.post("/admin/login", data={"pin": "1234", "_csrf": csrf(client)})
assert r.status_code == 302
assert client.get("/admin").status_code == 200

# Admin config persists across requests
r = client.post(
    "/admin/konfigurasi",
    data={
        "office_lat": "-7.9600",
        "office_lon": "112.6300",
        "office_radius_m": "50",
        "office_ssid": "BALAI-WIFI",
        "office_bssid": "aa:bb:cc:dd:ee:ff, 11:22:33:44:55:00",
        "jam_buka": "07:30",
        "jam_tutup": "16:00",
        "toleransi_menit": "30",
        "abaikan_jam_kerja": "1",
        "_csrf": csrf(client),
    },
    follow_redirects=True,
)
assert r.status_code == 200
cfg = client.get("/api/config").get_json()
assert cfg["office_radius_m"] == 50.0
assert cfg["office_bssid"] == "aa:bb:cc:dd:ee:ff, 11:22:33:44:55:00"
assert cfg["abaikan_jam_kerja"] is True
assert set(cfg["status_valid"]) == {"hadir", "tidak", "dinas_luar", "izin", "sakit"}

# POST /api/status wajib token petugas: tanpa Authorization ditolak 401
r = client.post("/api/status", json={"nama": "Rahmat Hidayat", "status": "hadir", "sumber": "manual_hp"})
assert r.status_code == 401, f"Status tanpa token harus 401, dapat {r.status_code}"

rahmat = bearer("rahmat")
siti = bearer("siti")
abdul = bearer("abdul")

# Nama di body tidak boleh berbeda dari identitas token
r = client.post(
    "/api/status",
    json={"nama": "Siti Aminah, S.AP.", "status": "hadir", "sumber": "manual_hp"},
    headers=rahmat,
)
assert r.status_code == 403, "Klaim nama lain harus 403"

# GPS fallback check + accuracy <= 75m guard
r = client.post(
    "/api/status",
    json={"lat": -7.9600, "lon": 112.6300, "akurasi": 15},
    headers=rahmat,
)
assert r.status_code == 200 and r.get_json()["status"] == "hadir"

r = client.post(
    "/api/status",
    json={"lat": -7.9600, "lon": 112.6300, "akurasi": 120},
    headers=rahmat,
)
assert r.status_code == 400 and "75" in r.get_json()["error"]

r = client.post(
    "/api/status",
    json={"lat": -7.9000, "lon": 112.6300, "akurasi": 20},
    headers=rahmat,
)
assert r.status_code == 200 and r.get_json()["status"] == "tidak"

# BSSID check (supports comma-separated list)
r = client.post("/api/status", json={"bssid": "AA:BB:CC:DD:EE:FF"}, headers=siti)
assert r.status_code == 200 and r.get_json()["status"] == "hadir"

r = client.post("/api/status", json={"bssid": "99:88:77:66:55:44"}, headers=siti)
assert r.status_code == 200 and r.get_json()["status"] == "tidak"

# Client-computed status matches design privacy (no coords sent, Privacy Inspector stores sanitized JSON)
r = client.post(
    "/api/status",
    json={
        "status": "izin",
        "sumber": "manual_hp",
        "waktu_kejadian": "2026-11-27T08:15:00+07:00",
    },
    headers=abdul,
)
assert r.status_code == 200
res_json = r.get_json()
assert res_json["status"] == "izin"
assert res_json["status_label"] == "Izin"
assert res_json["nama"] == "Abdul Aziz, S.Pd."

daftar = client.get("/api/status/daftar").get_json()
assert daftar["ringkasan"]["total"] == 5
assert daftar["ringkasan"]["izin"] == 1
assert "lat" not in daftar["last_payload"]
assert "lon" not in daftar["last_payload"]
assert "bssid" not in daftar["last_payload"]
last_obj = json.loads(daftar["last_payload"])
assert last_obj["nama"] == "Abdul Aziz, S.Pd."
assert last_obj["status"] == "izin"

# Admin demo controls: seed, expire, reset
r = client.post("/admin/demo", data={"aksi": "seed", "_csrf": csrf(client)}, follow_redirects=True)
assert r.status_code == 200
daftar = client.get("/api/status/daftar").get_json()
assert daftar["ringkasan"]["hadir"] >= 1

r = client.post("/admin/demo", data={"aksi": "expire", "_csrf": csrf(client)}, follow_redirects=True)
assert r.status_code == 200
daftar = client.get("/api/status/daftar").get_json()
assert daftar["ringkasan"]["hadir"] == 0
assert any(item["expired"] for item in daftar["status"].values())

r = client.post("/admin/demo", data={"aksi": "reset", "_csrf": csrf(client)}, follow_redirects=True)
assert r.status_code == 200
daftar = client.get("/api/status/daftar").get_json()
assert daftar["ringkasan"]["belum"] == 5

# Open redirect guard
r = client.post("/admin/login?next=https://evil.example", data={"pin": "1234", "_csrf": csrf(client)})
assert r.headers["Location"].endswith("/admin")

# Admin logout hides nav link and clears session
r = client.post("/admin/logout", data={"_csrf": csrf(client)}, follow_redirects=True)
assert r.status_code == 200
assert 'aria-current="page"' in r.get_data(as_text=True)
assert client.get("/admin").status_code == 302

# --- Staff auth via API ---
r = client.post("/api/auth/staff", json={"username": "budi", "password": "desa1234"})
assert r.status_code == 200, f"Staff login failed: {r.get_data(as_text=True)[:300]}"
token_data = r.get_json()
assert token_data["nama"] == "Budi Santoso"
assert token_data["token"]
budi_token = token_data["token"]

r = client.post("/api/auth/staff", json={"username": "budi", "password": "salah"})
assert r.status_code in (400, 401), "Password salah harus ditolak"

r = client.get("/api/appointments/mine")
assert r.status_code == 401, "Tanpa token harus 401"

# --- Janji temu ---
import datetime

tomorrow = (datetime.date.today() + datetime.timedelta(days=1)).isoformat()

r = client.post(
    "/api/appointments",
    json={
        "citizen_nama": "Pak Warga",
        "citizen_contact": "0812345001",
        "staff_nama": "Budi Santoso",
        "tanggal": tomorrow,
        "waktu": "09:00",
        "keperluan": "Urusan surat",
    },
)
assert r.status_code == 200, f"Buat janji gagal: {r.get_data(as_text=True)[:300]}"
janji_id = r.get_json()["id"]

# Tanggal masa lalu ditolak
r = client.post(
    "/api/appointments",
    json={
        "citizen_nama": "Pak Warga",
        "citizen_contact": "0812345001",
        "staff_nama": "Budi Santoso",
        "tanggal": "2020-01-01",
        "waktu": "09:00",
        "keperluan": "Urusan surat",
    },
)
assert r.status_code == 400, "Tanggal lampau harus ditolak"

# Staff tidak dikenal ditolak
r = client.post(
    "/api/appointments",
    json={
        "citizen_nama": "Pak Warga",
        "citizen_contact": "0812345001",
        "staff_nama": "Orang Asing",
        "tanggal": tomorrow,
        "waktu": "09:00",
        "keperluan": "Urusan surat",
    },
)
assert r.status_code == 400, "Petugas tak dikenal harus ditolak"

# Kontak warga tidak boleh bocor ke daftar milik petugas
r = client.get("/api/appointments/mine", headers={"Authorization": f"Bearer {budi_token}"})
assert r.status_code == 200
assert "citizen_contact" not in r.get_data(as_text=True), "citizen_contact bocor ke /api/appointments/mine"

# Petugas boleh memperbarui janji miliknya
r = client.patch(
    f"/api/appointments/{janji_id}",
    json={"status": "accepted", "catatan": "Silakan datang"},
    headers={"Authorization": f"Bearer {budi_token}"},
)
assert r.status_code == 200, f"PATCH janji gagal: {r.get_data(as_text=True)[:300]}"

# Petugas lain tidak boleh memperbarui janji yang bukan miliknya
r = client.post("/api/auth/staff", json={"username": "siti", "password": "desa1234"})
siti_token = r.get_json()["token"]
r = client.patch(
    f"/api/appointments/{janji_id}",
    json={"status": "rejected"},
    headers={"Authorization": f"Bearer {siti_token}"},
)
assert r.status_code == 403, "Petugas lain tidak boleh mengubah janji ini"

# --- Endpoint lacak janji: tanpa token, tetapi tidak boleh membocorkan kontak ---
r = client.get("/api/appointments/track?ids=%d" % janji_id)
assert r.status_code == 200, f"Track gagal: {r.get_data(as_text=True)[:200]}"
tracked = r.get_json()["janji"]
assert len(tracked) == 1
assert tracked[0]["status"] == "accepted"
assert tracked[0]["catatan"] == "Silakan datang"
raw = r.get_data(as_text=True)
assert "citizen_contact" not in raw, "Kontak warga tidak boleh keluar dari /track"
assert "citizen_nama" not in raw, "Nama warga tidak boleh keluar dari /track"
assert "Pak Warga" not in raw and "0812345001" not in raw

r = client.get("/api/appointments/track?ids=1,2,bukan-angka")
assert r.status_code == 200, "Input ids kotor tidak boleh meledak"

r = client.get("/api/appointments/track")
assert r.status_code == 200 and r.get_json()["janji"] == []

# --- Admin menambah petugas langsung mendapat akun login ---
r = client.post("/admin/login", data={"pin": "1234", "_csrf": csrf(client)})
assert r.status_code == 302, "Admin harus masuk ulang sebelum menambah petugas"
r = client.post(
    "/admin/petugas",
    data={"nama": "Uji Cobalah", "jabatan": "Staf Uji", "_csrf": csrf(client)},
    follow_redirects=True,
)
assert r.status_code == 200
assert "uji" in r.get_data(as_text=True).lower(), "Pesan admin harus menyebut username baru"
r = client.post("/api/auth/staff", json={"username": "uji", "password": "desa1234"})
assert r.status_code == 200, "Akun login petugas baru harus langsung bisa dipakai"
assert r.get_json()["nama"] == "Uji Cobalah"

# Nama dengan kata pertama sama memperoleh akhiran angka
r = client.post(
    "/admin/petugas",
    data={"nama": "Uji Kedua", "jabatan": "Staf Uji", "_csrf": csrf(client)},
    follow_redirects=True,
)
assert "uji2" in r.get_data(as_text=True), "Tabrakan username harus diberi akhiran angka"
r = client.post("/api/auth/staff", json={"username": "uji2", "password": "desa1234"})
assert r.status_code == 200, "Username berakhiran angka harus bisa masuk"

# --- Login admin dibatasi setelah terlalu banyak PIN salah ---
for _ in range(12):
    client.post("/admin/login", data={"pin": "0000", "_csrf": csrf(client)})
r = client.post("/admin/login", data={"pin": "1234", "_csrf": csrf(client)})
assert r.status_code == 401, "PIN benar setelah banjir percobaan tetap harus ditahan"

# --- CSRF ---
r = client.post(
    "/petugas/janji/%d/aksi" % janji_id,
    data={"status": "accepted"},
)
assert r.status_code == 400, "POST tanpa token CSRF harus 400"

# --- Halaman tanpa em dash ---
for endpoint in ["/", "/warga", "/warga/janji", "/petugas/masuk"]:
    page = client.get(endpoint).get_data(as_text=True)
    assert "\u2014" not in page, f"Em dash ditemukan di {endpoint}"

# --- Setiap form POST di halaman web harus bawa token CSRF ---
import re

for endpoint in ["/", "/warga", "/warga/janji", "/petugas/masuk", "/admin/login", "/petugas", "/petugas/janji", "/admin"]:
    page = client.get(endpoint).get_data(as_text=True)
    for form in re.finditer(r'<form[^>]*method="post"[^>]*>(.*?)</form>', page, re.S | re.I):
        if "_csrf" not in form.group(1):
            raise AssertionError(f"Form POST tanpa token CSRF di {endpoint}: {form.group(0)[:120]}")

if os.path.exists(tmp_db):
    os.remove(tmp_db)
print("OK: all checks passed")
