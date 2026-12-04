"""Presensi Perangkat Desa — server lokal untuk demo kelas.

Data yang disimpan: profil petugas, status kehadiran, riwayat, konfigurasi balai desa.
Koordinat GPS dan BSSID Wi-Fi hanya dipakai di HP (atau di memori saat fallback)
dan TIDAK pernah ditulis ke database.
"""

import json
import math
import os
import re
import secrets
import socket
import sqlite3
from datetime import datetime, timedelta

from flask import Flask, abort, g, jsonify, redirect, render_template, request, send_file, session, url_for
from werkzeug.security import check_password_hash, generate_password_hash

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DB_PATH = os.environ.get("PRESENSI_DB", os.path.join(BASE_DIR, "presensi.db"))
APK_PATH = os.path.abspath(os.path.join(BASE_DIR, "..", "presensi-android", "build", "PresensiDesa.apk"))

STATUS_HADIR = "hadir"
STATUS_TIDAK = "tidak"
STATUS_DINAS = "dinas_luar"
STATUS_IZIN = "izin"
STATUS_SAKIT = "sakit"
STATUS_VALID = (STATUS_HADIR, STATUS_TIDAK, STATUS_DINAS, STATUS_IZIN, STATUS_SAKIT)

STATUS_META = {
    STATUS_HADIR: ("Ada di balai desa", "lencana-hadir"),
    STATUS_TIDAK: ("Tidak ada", "lencana-tidak"),
    STATUS_DINAS: ("Dinas luar", "lencana-dinas"),
    STATUS_IZIN: ("Izin", "lencana-izin"),
    STATUS_SAKIT: ("Sakit", "lencana-sakit"),
}

# Lokasi default: kampus UM Malang. Ganti lewat halaman admin.
DEFAULT_OFFICE = {
    "office_lat": "-7.9666",
    "office_lon": "112.6324",
    "office_radius_m": "100",
    "office_ssid": "",
    "office_bssid": "",
    "office_ble_uuid": "",
    "jam_buka": "07:30",
    "jam_tutup": "16:00",
    "toleransi_menit": "30",
    "abaikan_jam_kerja": "1",
}

STAFF_AWAL = [
    ("Abdul Aziz, S.Pd.", "Sekretaris Desa"),
    ("Siti Aminah, S.AP.", "Kaur Keuangan"),
    ("Budi Santoso", "Kaur Umum"),
    ("Nur Hasanah, S.Pd.I.", "Kasi Sosial"),
    ("Rahmat Hidayat", "Staf Operasional"),
]

SCHEMA = """
CREATE TABLE IF NOT EXISTS staff (
    nama TEXT PRIMARY KEY,
    jabatan TEXT NOT NULL DEFAULT '',
    aktif INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS status (
    nama TEXT PRIMARY KEY REFERENCES staff(nama),
    status TEXT NOT NULL,
    sumber TEXT NOT NULL,
    waktu TEXT NOT NULL,
    waktu_kejadian TEXT NOT NULL DEFAULT '',
    berlaku_sampai TEXT NOT NULL DEFAULT ''
);
CREATE TABLE IF NOT EXISTS riwayat (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nama TEXT NOT NULL,
    status TEXT NOT NULL,
    sumber TEXT NOT NULL,
    waktu TEXT NOT NULL,
    waktu_kejadian TEXT NOT NULL DEFAULT '',
    berlaku_sampai TEXT NOT NULL DEFAULT ''
);
CREATE TABLE IF NOT EXISTS config (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS staff_auth (
    username TEXT PRIMARY KEY,
    password_hash TEXT NOT NULL,
    staff_nama TEXT NOT NULL REFERENCES staff(nama),
    aktif INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS staff_tokens (
    token TEXT PRIMARY KEY,
    staff_nama TEXT NOT NULL,
    expires_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS appointments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    citizen_nama TEXT NOT NULL,
    citizen_contact TEXT NOT NULL,
    staff_nama TEXT NOT NULL REFERENCES staff(nama),
    tanggal TEXT NOT NULL,
    waktu TEXT NOT NULL,
    keperluan TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'pending',
    catatan TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL
);
"""

STAFF_PASSWORD_DEFAULT = "desa1234"
TOKEN_HOURS = 8
JANJI_STATUS = ("pending", "accepted", "rejected")
# ponytail: in-memory per process; upgrade to sqlite if the server is multi-worker
_AUTH_FAILS = {}

app = Flask(__name__)


# --- database -------------------------------------------------------------

def db():
    if "db" not in g:
        g.db = sqlite3.connect(DB_PATH)
        g.db.row_factory = sqlite3.Row
        g.db.execute("PRAGMA foreign_keys = ON")
    return g.db


@app.teardown_appcontext
def close_db(exc):
    conn = g.pop("db", None)
    if conn is not None:
        conn.close()


def _ensure_column(conn, table, col, ddl):
    cols = {r[1] for r in conn.execute(f"PRAGMA table_info({table})").fetchall()}
    if col not in cols:
        conn.execute(f"ALTER TABLE {table} ADD COLUMN {col} {ddl}")


def init_db():
    conn = sqlite3.connect(DB_PATH)
    conn.executescript(SCHEMA)
    _ensure_column(conn, "status", "waktu_kejadian", "TEXT NOT NULL DEFAULT ''")
    _ensure_column(conn, "status", "berlaku_sampai", "TEXT NOT NULL DEFAULT ''")
    _ensure_column(conn, "riwayat", "waktu_kejadian", "TEXT NOT NULL DEFAULT ''")
    _ensure_column(conn, "riwayat", "berlaku_sampai", "TEXT NOT NULL DEFAULT ''")
    for nama, jabatan in STAFF_AWAL:
        conn.execute("INSERT OR IGNORE INTO staff(nama, jabatan) VALUES (?, ?)", (nama, jabatan))
    for key, value in DEFAULT_OFFICE.items():
        conn.execute("INSERT OR IGNORE INTO config(key, value) VALUES (?, ?)", (key, value))
    conn.execute("INSERT OR IGNORE INTO config(key, value) VALUES ('admin_pin', '1234')")
    conn.execute("INSERT OR IGNORE INTO config(key, value) VALUES ('secret_key', ?)", (secrets.token_hex(16),))
    for nama, _jabatan in STAFF_AWAL:
        username = staff_username(nama)
        conn.execute(
            "INSERT OR IGNORE INTO staff_auth(username, password_hash, staff_nama) VALUES (?, ?, ?)",
            (username, generate_password_hash(STAFF_PASSWORD_DEFAULT), nama),
        )
    # Buang akun lama yang username-nya tidak lagi sesuai aturan (mis. "budisantoso").
    valid_usernames = {staff_username(n) for n, _ in STAFF_AWAL}
    conn.execute(
        "DELETE FROM staff_auth WHERE username NOT IN ({})".format(
            ",".join("?" * len(valid_usernames))
        ),
        tuple(valid_usernames),
    )
    conn.commit()
    row = conn.execute("SELECT value FROM config WHERE key = 'secret_key'").fetchone()
    app.secret_key = row[0]
    conn.close()


def config_get(key, default=""):
    row = db().execute("SELECT value FROM config WHERE key = ?", (key,)).fetchone()
    return row["value"] if row else default


def config_set(key, value):
    db().execute(
        "INSERT INTO config(key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        (key, value),
    )
    db().commit()


def staff_list():
    return db().execute("SELECT nama, jabatan FROM staff WHERE aktif = 1 ORDER BY nama").fetchall()


def staff_username(nama):
    """Nama pengguna dari nama petugas: kata pertama saja, huruf kecil."""
    first = (nama or "").split(",")[0].split(".")[0].strip().lower()
    return "".join(ch for ch in first.split()[0] if ch.isalnum()) if first.split() else ""


def ensure_staff_auth(nama):
    """Buat akun login untuk petugas bila belum ada. Return (username, baru_dibuat).

    Username tabrakan diberi akhiran angka, misalnya budi lalu budi2.
    """
    base = staff_username(nama) or "petugas"
    username = base
    suffix = 2
    while True:
        taken = db().execute(
            "SELECT staff_nama FROM staff_auth WHERE username = ?", (username,)
        ).fetchone()
        if taken is None:
            break
        if taken["staff_nama"] == nama:
            return username, False
        username = "%s%d" % (base, suffix)
        suffix += 1
    db().execute(
        "INSERT INTO staff_auth(username, password_hash, staff_nama, aktif) VALUES (?, ?, ?, 1)",
        (username, generate_password_hash(STAFF_PASSWORD_DEFAULT), nama),
    )
    return username, True


# --- helpers ---------------------------------------------------------------

def haversine_m(lat1, lon1, lat2, lon2):
    """Jarak meter antara dua titik (rumus haversine)."""
    r = 6371000.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = p2 - p1
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(min(1.0, max(0.0, a))))


def parse_float(raw):
    try:
        value = float(raw)
    except (TypeError, ValueError):
        return None
    if math.isnan(value) or math.isinf(value):
        return None
    return value


def parse_hhmm(raw, fallback=(7, 30)):
    m = re.fullmatch(r"(\d{1,2}):(\d{2})", (raw or "").strip())
    if not m:
        return fallback
    hh, mm = int(m.group(1)), int(m.group(2))
    if not (0 <= hh <= 23 and 0 <= mm <= 59):
        return fallback
    return hh, mm


def now_dt():
    return datetime.now().astimezone()


def now_iso():
    return now_dt().isoformat(timespec="seconds")


def parse_waktu(iso):
    try:
        dt = datetime.fromisoformat(iso)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=now_dt().tzinfo)
        return dt
    except (TypeError, ValueError):
        return None


def waktu_teks(iso):
    dt = parse_waktu(iso)
    return dt.strftime("%d %b %Y, %H:%M") if dt else "-"


def jam_teks(iso):
    dt = parse_waktu(iso)
    return dt.strftime("%H:%M") if dt else "-"


def sejak_teks(iso):
    dt = parse_waktu(iso)
    if not dt:
        return "-"
    detik = int((now_dt() - dt).total_seconds())
    if detik < 0:
        return "baru saja"
    if detik < 90:
        return "baru saja"
    if detik < 5400:
        return f"{detik // 60} menit lalu"
    return f"{detik // 3600} jam lalu"


def work_window_for(ref_dt):
    bh, bm = parse_hhmm(config_get("jam_buka", "07:30"), (7, 30))
    th, tm = parse_hhmm(config_get("jam_tutup", "16:00"), (16, 0))
    tol = int(parse_float(config_get("toleransi_menit", "30")) or 30)
    tol = max(0, min(180, tol))
    start = ref_dt.replace(hour=bh, minute=bm, second=0, microsecond=0) - timedelta(minutes=tol)
    end = ref_dt.replace(hour=th, minute=tm, second=0, microsecond=0) + timedelta(minutes=tol)
    return start, end


def check_work_hours(ref_dt):
    if config_get("abaikan_jam_kerja", "1") == "1":
        return True, "Mode demo 24 jam aktif"
    start, end = work_window_for(ref_dt)
    if start <= ref_dt <= end:
        return True, "Dalam jam kerja"
    buka = config_get("jam_buka", "07:30")
    tutup = config_get("jam_tutup", "16:00")
    tol = config_get("toleransi_menit", "30")
    return False, f"Di luar jam kerja balai desa ({buka}–{tutup}, toleransi {tol} menit)."


def compute_berlaku_sampai(ref_dt):
    _, end = work_window_for(ref_dt)
    if config_get("abaikan_jam_kerja", "1") == "1" and ref_dt >= end:
        end = ref_dt + timedelta(hours=8)
    return end.isoformat(timespec="seconds")


def status_map():
    rows = db().execute(
        "SELECT nama, status, sumber, waktu, waktu_kejadian, berlaku_sampai FROM status"
    ).fetchall()
    cur = now_dt()
    out = {}
    for r in rows:
        item = dict(r)
        exp_dt = parse_waktu(item.get("berlaku_sampai", ""))
        expired = bool(exp_dt and cur > exp_dt)
        raw_status = item["status"] if item["status"] in STATUS_META else STATUS_TIDAK
        efektif = STATUS_TIDAK if expired else raw_status
        label, css_class = STATUS_META[efektif]
        if expired:
            label = "Tidak ada (kedaluwarsa)"
            css_class = "lencana-kosong"
        item["expired"] = expired
        item["status_efektif"] = efektif
        item["label"] = label
        item["css_class"] = css_class
        out[r["nama"]] = item
    return out


def ringkasan_status(petugas_rows, smap):
    counts = {k: 0 for k in STATUS_VALID}
    belum = 0
    for p in petugas_rows:
        s = smap.get(p["nama"])
        if not s:
            belum += 1
        else:
            counts[s["status_efektif"]] = counts.get(s["status_efektif"], 0) + 1
    return {
        "total": len(petugas_rows),
        "hadir": counts[STATUS_HADIR],
        "tidak": counts[STATUS_TIDAK],
        "dinas_luar": counts[STATUS_DINAS],
        "izin": counts[STATUS_IZIN],
        "sakit": counts[STATUS_SAKIT],
        "belum": belum,
    }


def lan_ip():
    """IP LAN laptop, supaya HP petugas tahu alamat server yang diketik."""
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            ip = s.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
    except OSError:
        pass
    try:
        ip = socket.gethostbyname(socket.gethostname())
        return ip if not ip.startswith("127.") else "localhost"
    except OSError:
        return "localhost"


def resolve_staff(nama):
    """Nama petugas yang valid + jabatannya; None kalau tidak dikenal."""
    if not nama:
        return None
    row = db().execute(
        "SELECT nama, jabatan FROM staff WHERE lower(nama) = lower(?) AND aktif = 1",
        (nama,),
    ).fetchone()
    return dict(row) if row else None


def catat_status(nama, status, sumber, waktu_kejadian="", berlaku_sampai=""):
    ref = now_dt()
    waktu = ref.isoformat(timespec="seconds")
    kejadian_dt = parse_waktu(waktu_kejadian)
    kejadian_iso = kejadian_dt.isoformat(timespec="seconds") if kejadian_dt else waktu
    berlaku_dt = parse_waktu(berlaku_sampai)
    berlaku_iso = berlaku_dt.isoformat(timespec="seconds") if berlaku_dt else compute_berlaku_sampai(ref)

    db().execute(
        "INSERT INTO status(nama, status, sumber, waktu, waktu_kejadian, berlaku_sampai) VALUES (?, ?, ?, ?, ?, ?)"
        " ON CONFLICT(nama) DO UPDATE SET"
        " status = excluded.status, sumber = excluded.sumber, waktu = excluded.waktu,"
        " waktu_kejadian = excluded.waktu_kejadian, berlaku_sampai = excluded.berlaku_sampai",
        (nama, status, sumber, waktu, kejadian_iso, berlaku_iso),
    )
    db().execute(
        "INSERT INTO riwayat(nama, status, sumber, waktu, waktu_kejadian, berlaku_sampai) VALUES (?, ?, ?, ?, ?, ?)",
        (nama, status, sumber, waktu, kejadian_iso, berlaku_iso),
    )
    db().commit()
    return waktu, kejadian_iso, berlaku_iso


def save_last_payload(preview_dict):
    config_set("last_api_payload", json.dumps(preview_dict, ensure_ascii=False, indent=2))


def get_last_payload():
    return config_get("last_api_payload", "")


def hitung_status(payload):
    """Tentukan status dari koordinat atau BSSID (mode fallback server).

    Return (status, sumber, pesan). Koordinat tidak pernah disimpan.
    """
    lat = parse_float(payload.get("lat"))
    lon = parse_float(payload.get("lon"))
    akurasi = parse_float(payload.get("akurasi"))
    bssid = (payload.get("bssid") or "").strip().lower()
    office_bssids = {
        item.strip().lower()
        for item in config_get("office_bssid", "").split(",")
        if item.strip()
    }

    if bssid and office_bssids and bssid in office_bssids:
        return STATUS_HADIR, "wifi", "Terhubung ke Wi-Fi balai desa."

    if lat is not None and lon is not None:
        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            return None, None, "Koordinat di luar rentang bumi."
        if akurasi is not None and (akurasi < 0 or akurasi > 75):
            return None, None, f"Akurasi GPS terlalu rendah ({akurasi:.0f} m > batas 75 m)."
        office_lat = parse_float(config_get("office_lat"))
        office_lon = parse_float(config_get("office_lon"))
        radius = parse_float(config_get("office_radius_m"))
        if office_lat is None or office_lon is None or radius is None or radius <= 0:
            return None, None, "Koordinat atau radius balai desa belum diatur dengan benar."
        jarak = haversine_m(lat, lon, office_lat, office_lon)
        if jarak <= radius:
            return STATUS_HADIR, "gps", f"Dalam radius {jarak:.0f} m dari balai desa."
        return STATUS_TIDAK, "gps", f"Di luar radius balai desa ({jarak:.0f} m)."

    if bssid:
        return STATUS_TIDAK, "wifi", "Wi-Fi yang terhubung bukan Wi-Fi balai desa."

    return None, None, "Tidak ada data lokasi yang bisa dibaca."


# --- auth admin / petugas --------------------------------------------------

def admin_required():
    if session.get("admin"):
        return None
    return redirect(url_for("admin_login", next=request.path))


def staff_required():
    if session.get("staff_nama"):
        return None
    return redirect(url_for("petugas_masuk", next=request.path))


def _client_ip():
    return (request.headers.get("X-Forwarded-For") or request.remote_addr or "local").split(",")[0].strip()


def auth_rate_ok(ip):
    now = datetime.now().timestamp()
    hits = [t for t in _AUTH_FAILS.get(ip, []) if now - t < 60]
    _AUTH_FAILS[ip] = hits
    return len(hits) <= 10


def auth_rate_fail(ip):
    _AUTH_FAILS.setdefault(ip, []).append(datetime.now().timestamp())


def auth_rate_reset(ip):
    _AUTH_FAILS.pop(ip, None)


def issue_staff_token(staff_nama):
    token = secrets.token_hex(32)
    expires = (now_dt() + timedelta(hours=TOKEN_HOURS)).isoformat(timespec="seconds")
    db().execute(
        "INSERT INTO staff_tokens(token, staff_nama, expires_at) VALUES (?, ?, ?)",
        (token, staff_nama, expires),
    )
    db().commit()
    return token, expires


def staff_from_bearer():
    header = request.headers.get("Authorization") or ""
    token = header[7:].strip() if header.lower().startswith("bearer ") else ""
    if not token:
        return None
    row = db().execute(
        "SELECT staff_nama, expires_at FROM staff_tokens WHERE token = ?", (token,)
    ).fetchone()
    if not row:
        return None
    exp = parse_waktu(row["expires_at"])
    if not exp or now_dt() > exp:
        db().execute("DELETE FROM staff_tokens WHERE token = ?", (token,))
        db().commit()
        return None
    return row["staff_nama"]


def require_bearer():
    nama = staff_from_bearer()
    if not nama:
        return None, (jsonify({"ok": False, "error": "Token petugas tidak valid."}), 401)
    return nama, None


def ensure_csrf():
    if "csrf_token" not in session:
        session["csrf_token"] = secrets.token_hex(16)
    g.csrf_token = session["csrf_token"]


def csrf_ok():
    sent = request.form.get("_csrf") or ""
    return bool(sent) and secrets.compare_digest(sent, session.get("csrf_token") or "")


@app.before_request
def _csrf_guard():
    ensure_csrf()
    if request.method not in ("POST", "PUT", "PATCH", "DELETE"):
        return None
    if request.path.startswith("/api/"):
        return None
    if not csrf_ok():
        if request.path.startswith("/admin") or request.path.startswith("/petugas") or request.path.startswith("/warga"):
            return "Token CSRF tidak valid.", 400
        return "Token CSRF tidak valid.", 400


@app.context_processor
def _inject_csrf():
    return {"csrf_token": session.get("csrf_token", "")}


# --- halaman ---------------------------------------------------------------

@app.route("/")
def index():
    petugas = staff_list()
    smap = status_map()
    return render_template(
        "index.html",
        petugas=petugas,
        status=smap,
        ringkasan=ringkasan_status(petugas, smap),
        last_payload=get_last_payload(),
        apk_available=os.path.exists(APK_PATH),
    )


@app.route("/petugas", methods=["GET", "POST"])
def petugas():
    gate = staff_required()
    if gate:
        return gate
    nama = session.get("staff_nama")
    if request.method == "POST":
        aksi = (request.form.get("aksi") or "").strip()
        if aksi in STATUS_VALID and nama:
            waktu, kejadian, berlaku = catat_status(nama, aksi, "manual")
            staff_row = resolve_staff(nama) or {"jabatan": ""}
            save_last_payload(
                {
                    "nama": nama,
                    "jabatan": staff_row["jabatan"],
                    "status": aksi,
                    "sumber": "manual",
                    "waktuKejadian": kejadian,
                    "berlakuSampai": berlaku,
                }
            )
    staff_row = resolve_staff(nama) or {"nama": nama, "jabatan": ""}
    return render_template(
        "petugas.html",
        nama=nama,
        jabatan=staff_row.get("jabatan", ""),
        status=status_map(),
        daftar=staff_list(),
        ip=lan_ip(),
        last_payload=get_last_payload(),
        apk_available=os.path.exists(APK_PATH),
    )


@app.route("/petugas/masuk", methods=["GET", "POST"])
def petugas_masuk():
    if session.get("staff_nama") and request.method == "GET":
        return redirect(url_for("petugas"))
    error = None
    if request.method == "POST":
        username = (request.form.get("username") or "").strip().lower()
        password = request.form.get("password") or ""
        ip = _client_ip()
        if not auth_rate_ok(ip):
            error = "Terlalu banyak percobaan. Tunggu sebentar."
        else:
            row = db().execute(
                "SELECT username, password_hash, staff_nama, aktif FROM staff_auth WHERE username = ?",
                (username,),
            ).fetchone()
            staff = resolve_staff(row["staff_nama"]) if row and row["aktif"] else None
            if not row or not staff or not check_password_hash(row["password_hash"], password):
                auth_rate_fail(ip)
                error = "Username atau password salah."
            else:
                auth_rate_reset(ip)
                token, _expires = issue_staff_token(staff["nama"])
                session["staff_nama"] = staff["nama"]
                session["staff_token"] = token
                session.pop("petugas", None)
                next_url = request.args.get("next", "")
                if next_url.startswith("/") and not next_url.startswith("//"):
                    return redirect(next_url)
                return redirect(url_for("petugas"))
        if error and request.method == "POST":
            return render_template("petugas_masuk.html", error=error), 401
    return render_template("petugas_masuk.html", error=error)


@app.route("/petugas/keluar", methods=["POST"])
def petugas_keluar():
    token = session.pop("staff_token", None)
    session.pop("staff_nama", None)
    session.pop("petugas", None)
    if token:
        db().execute("DELETE FROM staff_tokens WHERE token = ?", (token,))
        db().commit()
    return redirect(url_for("index"))


def _parse_janji_fields(payload):
    citizen_nama = (payload.get("citizen_nama") or "").strip()
    citizen_contact = (payload.get("citizen_contact") or "").strip()
    staff_nama = (payload.get("staff_nama") or "").strip()
    tanggal = (payload.get("tanggal") or "").strip()
    waktu = (payload.get("waktu") or "").strip()
    keperluan = (payload.get("keperluan") or "").strip()
    if not citizen_nama or len(citizen_nama) > 100:
        return None, "Nama warga wajib, maksimal 100 karakter."
    if not citizen_contact or len(citizen_contact) > 50:
        return None, "Kontak wajib, maksimal 50 karakter."
    staff = resolve_staff(staff_nama)
    if not staff:
        return None, "Petugas tidak dikenal atau tidak aktif."
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", tanggal):
        return None, "Tanggal harus YYYY-MM-DD."
    try:
        hari = datetime.strptime(tanggal, "%Y-%m-%d").date()
    except ValueError:
        return None, "Tanggal tidak valid."
    if hari < now_dt().date():
        return None, "Tanggal tidak boleh di masa lalu."
    if not re.fullmatch(r"\d{2}:\d{2}", waktu):
        return None, "Waktu harus HH:MM."
    hh, mm = int(waktu[:2]), int(waktu[3:])
    if not (0 <= hh <= 23 and 0 <= mm <= 59):
        return None, "Waktu tidak valid."
    if not keperluan or len(keperluan) > 300:
        return None, "Keperluan wajib, maksimal 300 karakter."
    return {
        "citizen_nama": citizen_nama,
        "citizen_contact": citizen_contact,
        "staff_nama": staff["nama"],
        "tanggal": tanggal,
        "waktu": waktu,
        "keperluan": keperluan,
    }, None


def _buat_janji(fields):
    count = db().execute(
        "SELECT COUNT(*) AS n FROM appointments WHERE citizen_contact = ? AND tanggal = ? AND status = 'pending'",
        (fields["citizen_contact"], fields["tanggal"]),
    ).fetchone()["n"]
    if count >= 3:
        return None, "Maksimal 3 janji tertunda untuk kontak yang sama pada hari yang sama."
    cur = db().execute(
        "INSERT INTO appointments(citizen_nama, citizen_contact, staff_nama, tanggal, waktu, keperluan, created_at)"
        " VALUES (?, ?, ?, ?, ?, ?, ?)",
        (
            fields["citizen_nama"],
            fields["citizen_contact"],
            fields["staff_nama"],
            fields["tanggal"],
            fields["waktu"],
            fields["keperluan"],
            now_iso(),
        ),
    )
    db().commit()
    return cur.lastrowid, None


@app.route("/warga/janji", methods=["GET", "POST"])
def warga_janji():
    errors = []
    form = {
        "citizen_nama": "",
        "citizen_contact": "",
        "staff_nama": "",
        "tanggal": now_dt().date().isoformat(),
        "waktu": "09:00",
        "keperluan": "",
    }
    if request.method == "POST":
        form.update({k: (request.form.get(k) or "") for k in form})
        fields, err = _parse_janji_fields(form)
        if err:
            errors.append(err)
        else:
            _id, err = _buat_janji(fields)
            if err:
                errors.append(err)
            else:
                return redirect(url_for("warga_janji", ok=1, ref=_id))
    return render_template(
        "warga_janji.html",
        daftar=staff_list(),
        form=form,
        errors=errors,
        ok=request.args.get("ok") == "1" and request.method == "GET",
        ref=(request.args.get("ref") or "").strip(),
    )


@app.route("/petugas/janji")
def petugas_janji():
    gate = staff_required()
    if gate:
        return gate
    nama = session["staff_nama"]
    today = now_dt().date().isoformat()
    rows = db().execute(
        "SELECT id, citizen_nama, tanggal, waktu, keperluan, status, catatan"
        " FROM appointments WHERE staff_nama = ? AND tanggal >= ? ORDER BY tanggal, waktu",
        (nama, today),
    ).fetchall()
    return render_template("petugas_janji.html", nama=nama, janji=rows, pesan=request.args.get("pesan"))


@app.route("/petugas/janji/<int:janji_id>/aksi", methods=["POST"])
def petugas_janji_aksi(janji_id):
    gate = staff_required()
    if gate:
        return gate
    status = (request.form.get("status") or "").strip()
    catatan = (request.form.get("catatan") or "").strip()[:300]
    if status not in ("accepted", "rejected"):
        abort(400)
    row = db().execute("SELECT id, staff_nama FROM appointments WHERE id = ?", (janji_id,)).fetchone()
    if not row or row["staff_nama"] != session.get("staff_nama"):
        abort(403)
    db().execute(
        "UPDATE appointments SET status = ?, catatan = ? WHERE id = ?",
        (status, catatan, janji_id),
    )
    db().commit()
    return redirect(url_for("petugas_janji", pesan="Janji diperbarui."))


@app.route("/warga")
def warga():
    petugas = staff_list()
    smap = status_map()
    return render_template(
        "warga.html",
        petugas=petugas,
        status=smap,
        ringkasan=ringkasan_status(petugas, smap),
        last_payload=get_last_payload(),
        waktu_server=now_iso(),
    )


@app.route("/admin/login", methods=["GET", "POST"])
def admin_login():
    if request.method == "POST":
        ip = _client_ip()
        if not auth_rate_ok(ip):
            return render_template("login.html", error="Terlalu banyak percobaan. Tunggu sebentar."), 401
        if request.form.get("pin", "") == config_get("admin_pin", "1234"):
            auth_rate_reset(ip)
            session["admin"] = True
            next_url = request.args.get("next", "")
            if next_url.startswith("/") and not next_url.startswith("//"):
                return redirect(next_url)
            return redirect(url_for("admin"))
        auth_rate_fail(ip)
        return render_template("login.html", error="PIN salah."), 401
    return render_template("login.html", error=None)


@app.route("/admin")
def admin():
    gate = admin_required()
    if gate:
        return gate
    riwayat = db().execute(
        "SELECT nama, status, sumber, waktu, waktu_kejadian FROM riwayat ORDER BY id DESC LIMIT 30"
    ).fetchall()
    petugas = staff_list()
    smap = status_map()
    janji = db().execute(
        "SELECT id, citizen_nama, citizen_contact, staff_nama, tanggal, waktu, keperluan, status, catatan, created_at"
        " FROM appointments ORDER BY id DESC LIMIT 20"
    ).fetchall()
    pending_janji = db().execute(
        "SELECT COUNT(*) AS n FROM appointments WHERE status = 'pending'"
    ).fetchone()["n"]
    return render_template(
        "admin.html",
        petugas=petugas,
        status=smap,
        ringkasan=ringkasan_status(petugas, smap),
        riwayat=riwayat,
        janji=janji,
        pending_janji=pending_janji,
        status_meta=STATUS_META,
        config={k: config_get(k) for k in DEFAULT_OFFICE},
        ip=lan_ip(),
        apk_available=os.path.exists(APK_PATH),
        pesan=request.args.get("pesan"),
        galat=request.args.get("galat"),
    )


@app.route("/admin/petugas", methods=["POST"])
def admin_tambah_petugas():
    gate = admin_required()
    if gate:
        return gate
    nama = (request.form.get("nama") or "").strip()
    jabatan = (request.form.get("jabatan") or "").strip()
    if not nama:
        return redirect(url_for("admin"))
    db().execute(
        "INSERT INTO staff(nama, jabatan, aktif) VALUES (?, ?, 1)"
        " ON CONFLICT(nama) DO UPDATE SET jabatan = excluded.jabatan, aktif = 1",
        (nama, jabatan),
    )
    db().commit()
    username, baru = ensure_staff_auth(nama)
    db().commit()
    if baru:
        pesan = "Petugas %s disimpan. Akun login: %s / %s" % (
            nama, username, STAFF_PASSWORD_DEFAULT)
    else:
        pesan = "Petugas %s disimpan. Akun login tetap: %s" % (nama, username)
    return redirect(url_for("admin", pesan=pesan))


@app.route("/admin/petugas/<nama>/hapus", methods=["POST"])
def admin_hapus_petugas(nama):
    gate = admin_required()
    if gate:
        return gate
    db().execute("UPDATE staff SET aktif = 0 WHERE nama = ?", (nama,))
    db().commit()
    return redirect(url_for("admin", pesan=f"Petugas {nama} dinonaktifkan."))


@app.route("/admin/konfigurasi", methods=["POST"])
def admin_konfigurasi():
    gate = admin_required()
    if gate:
        return gate
    lat = parse_float(request.form.get("office_lat"))
    lon = parse_float(request.form.get("office_lon"))
    radius = parse_float(request.form.get("office_radius_m"))
    if lat is None or not (-90 <= lat <= 90):
        return redirect(url_for("admin", galat="Latitude balai harus di antara -90 dan 90."))
    if lon is None or not (-180 <= lon <= 180):
        return redirect(url_for("admin", galat="Longitude balai harus di antara -180 dan 180."))
    if radius is None or radius < 10:
        return redirect(url_for("admin", galat="Radius geofence minimal 10 meter."))

    jam_buka = (request.form.get("jam_buka") or config_get("jam_buka", "07:30")).strip()
    jam_tutup = (request.form.get("jam_tutup") or config_get("jam_tutup", "16:00")).strip()
    if not re.fullmatch(r"\d{1,2}:\d{2}", jam_buka) or not re.fullmatch(r"\d{1,2}:\d{2}", jam_tutup):
        return redirect(url_for("admin", galat="Format jam buka/tutup harus HH:MM."))
    tol = parse_float(request.form.get("toleransi_menit") if "toleransi_menit" in request.form else config_get("toleransi_menit", "30"))
    if tol is None or not (0 <= tol <= 180):
        return redirect(url_for("admin", galat="Toleransi menit harus 0–180."))

    for key in ("office_lat", "office_lon", "office_radius_m", "office_ssid", "office_bssid", "office_ble_uuid"):
        config_set(key, (request.form.get(key) or "").strip())
    config_set("jam_buka", jam_buka)
    config_set("jam_tutup", jam_tutup)
    config_set("toleransi_menit", str(int(tol)))
    if "jam_buka" in request.form:
        config_set("abaikan_jam_kerja", "1" if request.form.get("abaikan_jam_kerja") == "1" else "0")

    return redirect(url_for("admin", pesan="Konfigurasi lokasi dan jam kerja disimpan."))


@app.route("/admin/demo", methods=["POST"])
def admin_demo():
    gate = admin_required()
    if gate:
        return gate
    aksi = (request.form.get("aksi") or "").strip()
    if aksi == "reset":
        db().execute("DELETE FROM status")
        db().execute("DELETE FROM config WHERE key = 'last_api_payload'")
        db().commit()
        return redirect(url_for("admin", pesan="Semua status kehadiran direset untuk demo."))
    if aksi == "seed":
        daftar = staff_list()
        contoh = [
            (STATUS_HADIR, "gps"),
            (STATUS_HADIR, "wifi"),
            (STATUS_DINAS, "manual"),
            (STATUS_IZIN, "manual"),
            (STATUS_TIDAK, "gps"),
        ]
        for idx, p in enumerate(daftar):
            st, src = contoh[idx % len(contoh)]
            waktu, kejadian, berlaku = catat_status(p["nama"], st, src)
            if idx == 0:
                save_last_payload(
                    {
                        "nama": p["nama"],
                        "jabatan": p["jabatan"],
                        "status": st,
                        "sumber": src,
                        "waktuKejadian": kejadian,
                        "berlakuSampai": berlaku,
                    }
                )
        return redirect(url_for("admin", pesan="Data contoh demo diisi."))
    if aksi == "expire":
        past = (now_dt() - timedelta(minutes=5)).isoformat(timespec="seconds")
        db().execute("UPDATE status SET berlaku_sampai = ?", (past,))
        db().commit()
        return redirect(url_for("admin", pesan="Semua status diset kedaluwarsa (simulasi lewat jam kerja)."))
    return redirect(url_for("admin"))


@app.route("/admin/pin", methods=["POST"])
def admin_ganti_pin():
    gate = admin_required()
    if gate:
        return gate
    baru = (request.form.get("pin_baru") or "").strip()
    if len(baru) < 4:
        return redirect(url_for("admin", galat="PIN baru minimal 4 karakter."))
    config_set("admin_pin", baru)
    return redirect(url_for("admin", pesan="PIN admin diperbarui."))


@app.route("/admin/logout", methods=["POST"])
def admin_logout():
    session.pop("admin", None)
    return redirect(url_for("index"))


@app.route("/download/PresensiDesa.apk")
def download_apk():
    if not os.path.exists(APK_PATH):
        return jsonify({"ok": False, "error": "APK belum dibangun."}), 404
    return send_file(APK_PATH, as_attachment=True, download_name="PresensiDesa.apk")


# --- API untuk aplikasi HP -------------------------------------------------

@app.route("/api/config")
def api_config():
    """Konfigurasi balai desa yang diunduh aplikasi HP saat dibuka."""
    daftar = staff_list()
    return jsonify(
        {
            "office_lat": parse_float(config_get("office_lat")),
            "office_lon": parse_float(config_get("office_lon")),
            "office_radius_m": parse_float(config_get("office_radius_m")),
            "office_ssid": config_get("office_ssid"),
            "office_bssid": config_get("office_bssid"),
            "office_ble_uuid": config_get("office_ble_uuid"),
            "lan_ip": lan_ip(),
            "jam_buka": config_get("jam_buka", "07:30"),
            "jam_tutup": config_get("jam_tutup", "16:00"),
            "toleransi_menit": int(parse_float(config_get("toleransi_menit", "30")) or 30),
            "abaikan_jam_kerja": config_get("abaikan_jam_kerja", "1") == "1",
            "status_valid": list(STATUS_VALID),
            "petugas": [r["nama"] for r in daftar],
            "petugas_detail": [dict(r) for r in daftar],
            "waktu_server": now_iso(),
        }
    )


@app.route("/api/status", methods=["POST"])
def api_status():
    """Terima laporan status dari aplikasi HP.

    Wajib menyertakan header Authorization: Bearer <token petugas>.
    Body JSON ideal (privasi terjaga): nama, status, sumber, waktu_kejadian (tanpa lat/lon/bssid).
    Fallback server-side: lat, lon, akurasi, bssid (dihitung di memori, tidak disimpan).
    """
    payload = request.get_json(silent=True) or request.form.to_dict() or {}

    bearer_nama, denied = require_bearer()
    if denied:
        return denied
    claimed = (payload.get("nama") or "").strip()
    if claimed and claimed.lower() != bearer_nama.lower():
        return jsonify({"ok": False, "error": "Nama tidak sesuai token petugas."}), 403
    staff = resolve_staff(bearer_nama)
    if not staff:
        return jsonify({"ok": False, "error": "Nama petugas tidak dikenal."}), 400
    nama = staff["nama"]

    ok_hours, hours_msg = check_work_hours(now_dt())
    if not ok_hours:
        return jsonify({"ok": False, "error": hours_msg}), 400

    status = (payload.get("status") or "").strip().lower()
    sumber = (payload.get("sumber") or "").strip().lower() or "perangkat"
    waktu_kejadian = (payload.get("waktu_kejadian") or payload.get("waktuKejadian") or "").strip()

    if status in STATUS_VALID:
        waktu, kejadian_iso, berlaku_iso = catat_status(nama, status, sumber, waktu_kejadian)
        preview = {
            "nama": nama,
            "jabatan": staff["jabatan"],
            "status": status,
            "sumber": sumber,
            "waktuKejadian": kejadian_iso,
            "berlakuSampai": berlaku_iso,
        }
        save_last_payload(preview)
        label, _ = STATUS_META[status]
        return jsonify(
            {
                "ok": True,
                "nama": nama,
                "jabatan": staff["jabatan"],
                "status": status,
                "status_label": label,
                "sumber": sumber,
                "waktu": waktu,
                "waktu_kejadian": kejadian_iso,
                "berlaku_sampai": berlaku_iso,
            }
        )

    if status:
        return jsonify({"ok": False, "error": "Status kehadiran tidak valid."}), 400

    status, sumber, pesan = hitung_status(payload)
    if status is None:
        return jsonify({"ok": False, "error": pesan}), 400

    waktu, kejadian_iso, berlaku_iso = catat_status(nama, status, sumber, waktu_kejadian)
    save_last_payload(
        {
            "nama": nama,
            "jabatan": staff["jabatan"],
            "status": status,
            "sumber": sumber,
            "waktuKejadian": kejadian_iso,
            "berlakuSampai": berlaku_iso,
            "catatan_privasi": "Mode fallback server: koordinat/BSSID dibuang setelah dihitung",
        }
    )
    label, _ = STATUS_META[status]
    return jsonify(
        {
            "ok": True,
            "nama": nama,
            "jabatan": staff["jabatan"],
            "status": status,
            "status_label": label,
            "sumber": sumber,
            "waktu": waktu,
            "waktu_kejadian": kejadian_iso,
            "berlaku_sampai": berlaku_iso,
            "catatan": pesan,
        }
    )


@app.route("/api/status/daftar")
def api_status_daftar():
    petugas = staff_list()
    smap = status_map()
    enriched = {}
    for nama, item in smap.items():
        copy = dict(item)
        copy["waktu_teks"] = waktu_teks(item["waktu"])
        copy["sejak_teks"] = sejak_teks(item["waktu"])
        copy["jam_kejadian"] = jam_teks(item.get("waktu_kejadian") or item["waktu"])
        copy["jam_berlaku"] = jam_teks(item.get("berlaku_sampai", ""))
        enriched[nama] = copy
    return jsonify(
        {
            "petugas": [dict(r) for r in petugas],
            "status": enriched,
            "ringkasan": ringkasan_status(petugas, smap),
            "last_payload": get_last_payload(),
            "waktu_server": now_iso(),
            "jam_server": jam_teks(now_iso()),
        }
    )


@app.route("/api/health")
def api_health():
    return jsonify({"ok": True, "waktu_server": now_iso()})


@app.route("/api/auth/staff", methods=["POST"])
def api_auth_staff():
    payload = request.get_json(silent=True) or {}
    username = (payload.get("username") or "").strip().lower()
    password = payload.get("password") or ""
    ip = _client_ip()
    if not auth_rate_ok(ip):
        return jsonify({"ok": False, "error": "Terlalu banyak percobaan. Tunggu sebentar."}), 429
    row = db().execute(
        "SELECT password_hash, staff_nama, aktif FROM staff_auth WHERE username = ?",
        (username,),
    ).fetchone()
    staff = resolve_staff(row["staff_nama"]) if row and row["aktif"] else None
    if not row or not staff or not check_password_hash(row["password_hash"], password):
        auth_rate_fail(ip)
        return jsonify({"ok": False, "error": "Username atau password salah."}), 401
    auth_rate_reset(ip)
    token, expires = issue_staff_token(staff["nama"])
    return jsonify({"ok": True, "token": token, "nama": staff["nama"], "jabatan": staff["jabatan"], "expires_at": expires})


@app.route("/api/appointments", methods=["POST"])
def api_appointments():
    payload = request.get_json(silent=True) or {}
    fields, err = _parse_janji_fields(payload)
    if err:
        return jsonify({"ok": False, "error": err}), 400
    janji_id, err = _buat_janji(fields)
    if err:
        return jsonify({"ok": False, "error": err}), 400
    return jsonify({"ok": True, "id": janji_id})


@app.route("/api/appointments/track")
def api_appointments_track():
    """Lacak status janji milik warga sendiri.

    Publik tanpa token, tetapi hanya mengembalikan field non-sensitif: tidak ada
    citizen_contact maupun citizen_nama sehingga kontak warga lain tidak bisa
    di-enumerate lewat endpoint ini.
    """
    ids = []
    for part in (request.args.get("ids") or "").split(","):
        part = part.strip()
        if part.isdigit() and int(part) not in ids:
            ids.append(int(part))
    if not ids:
        return jsonify({"ok": True, "janji": []})
    ids = ids[:20]
    placeholders = ",".join("?" for _ in ids)
    rows = db().execute(
        "SELECT id, staff_nama, tanggal, waktu, keperluan, status, catatan"
        " FROM appointments WHERE id IN (" + placeholders + ") ORDER BY id",
        ids,
    ).fetchall()
    return jsonify({"ok": True, "janji": [dict(r) for r in rows]})


@app.route("/api/appointments/mine")
def api_appointments_mine():
    nama, err = require_bearer()
    if err:
        return err
    today = now_dt().date().isoformat()
    rows = db().execute(
        "SELECT id, citizen_nama, staff_nama, tanggal, waktu, keperluan, status, catatan"
        " FROM appointments WHERE staff_nama = ? AND tanggal >= ? ORDER BY tanggal, waktu",
        (nama, today),
    ).fetchall()
    return jsonify({"ok": True, "janji": [dict(r) for r in rows]})


@app.route("/api/appointments/<int:janji_id>", methods=["PATCH"])
def api_appointments_patch(janji_id):
    nama, err = require_bearer()
    if err:
        return err
    payload = request.get_json(silent=True) or {}
    status = (payload.get("status") or "").strip()
    catatan = (payload.get("catatan") or "").strip()[:300]
    if status not in ("accepted", "rejected"):
        return jsonify({"ok": False, "error": "Status harus accepted atau rejected."}), 400
    row = db().execute("SELECT staff_nama FROM appointments WHERE id = ?", (janji_id,)).fetchone()
    if not row:
        return jsonify({"ok": False, "error": "Janji tidak ditemukan."}), 404
    if row["staff_nama"] != nama:
        return jsonify({"ok": False, "error": "Hanya petugas tujuan yang boleh mengubah janji ini."}), 403
    db().execute(
        "UPDATE appointments SET status = ?, catatan = ? WHERE id = ?",
        (status, catatan, janji_id),
    )
    db().commit()
    return jsonify({"ok": True, "id": janji_id, "status": status})


@app.route("/api/appointments/list")
def api_appointments_list():
    if not session.get("admin"):
        return jsonify({"ok": False, "error": "Hanya admin."}), 401
    rows = db().execute(
        "SELECT id, citizen_nama, citizen_contact, staff_nama, tanggal, waktu, keperluan, status, catatan, created_at"
        " FROM appointments ORDER BY id DESC"
    ).fetchall()
    return jsonify({"ok": True, "janji": [dict(r) for r in rows]})


@app.template_filter("waktu")
def filter_waktu(iso):
    return waktu_teks(iso)


@app.template_filter("jam")
def filter_jam(iso):
    return jam_teks(iso)


@app.template_filter("sejak")
def filter_sejak(iso):
    return sejak_teks(iso)


init_db()

if __name__ == "__main__":
    init_db()
    # shortcut: debug=False for LAN exposure; use FLASK_DEBUG=1 if local reloader needed
    app.run(host="0.0.0.0", port=5000, debug=os.environ.get("FLASK_DEBUG") == "1")
