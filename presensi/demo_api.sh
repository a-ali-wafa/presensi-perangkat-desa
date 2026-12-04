#!/usr/bin/env bash
# Adegan "bukti sensor" untuk rekaman demo: semua lewat API tanpa HP.
# Jalankan dari Git Bash:  bash demo_api.sh [username_petugas]
# Server harus sudah jalan: start_demo.cmd (atau: python app.py)
set -u
printf '\033]0;GITBASH  demo_api.sh\007'
B=${BASE_URL:-http://127.0.0.1:5000}
U=${1:-rahmat}

if ! curl -s -o /dev/null "$B/api/health"; then
  echo "Server tidak menjawab di $B. Jalankan start_demo.cmd dulu."
  exit 1
fi

echo "=== 0) konfigurasi balai yang dipakai server ==="
read -r LAT LON RAD ACC BSSID < <(curl -s "$B/api/config" | python -c "
import json,sys
d=json.load(sys.stdin)
b=(d.get('office_bssid') or '').split(',')[0].strip().replace('-',':').upper()
print(d['office_lat'], d['office_lon'], int(d['office_radius_m']), d.get('office_accuracy_m', 75), b or 'BELUM-DISET')
")
LAT=${LAT%$'\r'}; LON=${LON%$'\r'}; RAD=${RAD%$'\r'}; ACC=${ACC%$'\r'}; BSSID=${BSSID%$'\r'}
echo "    kantor   : $LAT $LON"
echo "    radius   : $RAD m     ambang akurasi: $ACC m"
echo "    BSSID    : ${BSSID}"
# titik di dalam radius = koordinat kantor; di luar = geser 0.1 lintang (~11 km)
IN_LAT=$LAT; IN_LON=$LON
OUT_LAT=$(python -c "print(round($LAT + 0.1, 4))")
OUT_LON=$LON
echo

LOGIN=$(curl -s -X POST "$B/api/auth/staff" -H 'Content-Type: application/json' \
  -d "{\"username\":\"$U\",\"password\":\"desa1234\"}")
T=$(printf '%s' "$LOGIN" | python -c "import json,sys; print(json.load(sys.stdin).get('token',''))")
NAMA=$(printf '%s' "$LOGIN" | python -c "import json,sys; print(json.load(sys.stdin).get('nama',''))")
if [ -z "$T" ]; then echo "GAGAL: token kosong. Username salah atau server belum siap."; exit 1; fi
# nama petugas lain, dipakai untuk menguji klaim identitas palsu
LAIN=$(curl -s "$B/api/config" | NAMA="$NAMA" python -c "
import json,os,sys
d=json.load(sys.stdin)
mine=os.environ['NAMA'].lower()
print(next(p['nama'] for p in d['petugas_detail'] if p['nama'].lower()!=mine))
")
echo "=== 1) login petugas $U -> bearer token ==="
echo "    token ${T:0:16}...   (berlaku 8 jam)   identitas token: $NAMA"
echo

kirim() {
  echo "--- $1"
  echo "    body: $2"
  curl -s -X POST "$B/api/status" -H "Authorization: Bearer $T" \
    -H 'Content-Type: application/json' -d "$2" \
    | tr ',' '\n' | grep -E '"(status|status_label|sumber|nama|error|jam_kejadian)"' | sed 's/^/    /'
  echo
  sleep 2
}

echo "=== 2) keputusan dihitung dari sinyal, bukan dari tombol ==="
kirim "GPS di dalam radius, akurasi 15 m" "{\"lat\":$IN_LAT,\"lon\":$IN_LON,\"akurasi\":15}"
kirim "GPS digeser ~11 km dari balai" "{\"lat\":$OUT_LAT,\"lon\":$OUT_LON,\"akurasi\":20}"
kirim "akurasi 120 m -> ditolak (batas $ACC m)" "{\"lat\":$IN_LAT,\"lon\":$IN_LON,\"akurasi\":120}"
if [ "$BSSID" = "BELUM-DISET" ]; then
  echo "--- BSSID: daftar di konfigurasi masih kosong"
  echo "    Isi dulu office_bssid di /admin (mis. aa:bb:cc:dd:ee:ff) lalu jalankan ulang bagian ini."
  echo '    contoh: curl -X POST '$B'/api/status -H "Authorization: Bearer <token>" -H "Content-Type: application/json" -d "{\"bssid\":\"AA:BB:CC:DD:EE:FF\"}"'
else
  kirim "BSSID cocok (dikirim huruf besar)" "{\"bssid\":\"$BSSID\"}"
  kirim "BSSID access point lain -> tidak hadir" '{"bssid":"99:88:77:66:55:44"}'
fi
kirim "status manual + waktu kejadian" '{"status":"izin","sumber":"manual_hp","waktu_kejadian":"2026-12-04T08:15:00+07:00"}'
echo

echo "=== 3) privasi: payload terakhir yang benar-benar tersimpan ==="
curl -s "$B/api/status/daftar" | python -c "import json,sys; print('   ', json.loads(sys.stdin.read())['last_payload'])"
echo "    field lokasi/radio yang bocor:"
BOCOR=$(curl -s "$B/api/status/daftar" | tr ',' '\n' | grep -E '"(lat|lon|bssid|ssid|uuid|akurasi)"')
if [ -z "$BOCOR" ]; then
  echo "    (kosong = tidak ada koordinat, BSSID, SSID, atau UUID yang dikirim)"
else
  echo "$BOCOR" | sed 's/^/    /'
fi
echo

echo "=== 4) penjagaan penulisan ==="
printf '    token %s mengaku "%s" -> HTTP ' "${NAMA:0:14}..." "$LAIN"
curl -s -o /dev/null -w '%{http_code}\n' -X POST "$B/api/status" \
  -H "Authorization: Bearer $T" -H 'Content-Type: application/json' \
  -d "{\"nama\":\"${LAIN:-Siti Aminah, S.AP.}\",\"status\":\"hadir\"}"
printf '    tanpa token             -> HTTP '; curl -s -o /dev/null -w '%{http_code}\n' -X POST "$B/api/status" \
  -H 'Content-Type: application/json' -d '{"nama":"Rahmat Hidayat","status":"hadir"}'
echo

echo "=== 5) janji temu: lacak publik tanpa PII ==="
IDA=$(curl -s -X POST "$B/api/appointments" -H 'Content-Type: application/json' \
  -d "{\"citizen_nama\":\"Warga Uji\",\"citizen_contact\":\"0812000000000\",\"staff_nama\":\"Budi Santoso\",\"tanggal\":\"2026-12-10\",\"waktu\":\"09:00\",\"keperluan\":\"Surat keterangan\"}" \
  | python -c "import json,sys; print(json.load(sys.stdin).get('id',''))")
echo "    janji baru id=$IDA"
curl -s "$B/api/appointments/track?ids=$IDA" | sed 's/^/    /'
echo
printf '    tanggal masa lalu -> HTTP '; curl -s -o /dev/null -w '%{http_code}\n' -X POST "$B/api/appointments" \
  -H 'Content-Type: application/json' -d '{"citizen_nama":"Warga Uji","citizen_contact":"0812","staff_nama":"Budi Santoso","tanggal":"2020-01-01","waktu":"09:00","keperluan":"x"}'
printf '    petugas tak dikenal -> HTTP '; curl -s -o /dev/null -w '%{http_code}\n' -X POST "$B/api/appointments" \
  -H 'Content-Type: application/json' -d '{"citizen_nama":"Warga Uji","citizen_contact":"0812","staff_nama":"Orang Asing","tanggal":"2026-12-10","waktu":"09:00","keperluan":"x"}'
echo

echo "=== 6) latency 5x POST /api/status ==="
for i in 1 2 3 4 5; do
  curl -s -o /dev/null -w "    request $i  %{time_total}s\n" -X POST "$B/api/status" \
    -H "Authorization: Bearer $T" -H 'Content-Type: application/json' -d "{\"lat\":$IN_LAT,\"lon\":$IN_LON,\"akurasi\":15}"
  sleep 1
done
