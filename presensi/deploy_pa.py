"""Upload the presensi Flask app to PythonAnywhere.

Free-tier limits mean the web app config (source dir, virtualenv, WSGI file)
must still be set by hand in the PythonAnywhere Web tab. This script only does
the parts the API allows: uploading files and creating directories.

Usage:
    set PA_TOKEN=<token>
    python presensi/deploy_pa.py            # upload
    python presensi/deploy_pa.py --dry-run  # show what would be uploaded
"""

import os
import sys
import json
import urllib.request
import uuid
from pathlib import Path

PA_TOKEN = os.environ.get("PA_TOKEN", "")
PA_USER = os.environ.get("PA_USER", "Salim653")
PA_HOST = "https://www.pythonanywhere.com"
REMOTE_ROOT = f"/home/{PA_USER}/presensi"

ROOT = Path(__file__).resolve().parent


def api_url(path):
    return f"{PA_HOST}/api/v0/user/{PA_USER}{path}"


def api_get(path):
    req = urllib.request.Request(api_url(path), headers={"Authorization": f"Token {PA_TOKEN}"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        return resp.status, resp.read().decode("utf-8", "replace")


def upload(remote_path, content_bytes, dry=False):
    """Upload raw bytes to a remote path. Multipart POST per the PA API."""
    if dry:
        print(f"  [dry] upload {remote_path} ({len(content_bytes)} bytes)")
        return True
    boundary = uuid.uuid4().hex
    body = (
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="content"; filename="upload"\r\n'
        f"Content-Type: application/octet-stream\r\n\r\n"
    ).encode("utf-8") + content_bytes + f"\r\n--{boundary}--\r\n".encode("utf-8")

    req = urllib.request.Request(
        api_url(f"/files/path{remote_path}"),
        data=body,
        headers={
            "Authorization": f"Token {PA_TOKEN}",
            "Content-Type": f"multipart/form-data; boundary={boundary}",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            print(f"  OK  {remote_path}")
            return True
    except urllib.error.HTTPError as exc:
        print(f"  ERR {remote_path}: HTTP {exc.code} {exc.read().decode('utf-8', 'replace')[:200]}")
        return False
    except Exception as exc:
        print(f"  ERR {remote_path}: {exc}")
        return False


def upload_text(remote_path, text, dry=False):
    return upload(remote_path, text.encode("utf-8"), dry=dry)


def upload_file(local_path, remote_path, dry=False):
    data = Path(local_path).read_bytes()
    return upload(remote_path, data, dry=dry)


def mkdir(remote_path, dry=False):
    return upload_text(f"{remote_path}/.gitkeep", "", dry=dry)


def main():
    dry = "--dry-run" in sys.argv
    if not PA_TOKEN:
        print("PA_TOKEN belum diisi.")
        print("Ambil token dari https://www.pythonanywhere.com/user/account/api/ lalu jalankan:")
        print("  set PA_TOKEN=<token>")
        print("  python presensi/deploy_pa.py")
        return 2
    print(f"PythonAnywhere deploy -> {PA_USER} @ {REMOTE_ROOT}")
    if dry:
        print("(dry run, nothing uploaded)")

    mkdir(REMOTE_ROOT, dry)
    mkdir(f"{REMOTE_ROOT}/templates", dry)
    mkdir(f"{REMOTE_ROOT}/static", dry)

    failures = []
    for name in ["app.py"]:
        if not upload_file(ROOT / name, f"{REMOTE_ROOT}/{name}", dry):
            failures.append(name)

    for name in sorted(p.name for p in (ROOT / "templates").glob("*.html")):
        if not upload_file(ROOT / "templates" / name, f"{REMOTE_ROOT}/templates/{name}", dry):
            failures.append(name)

    if (ROOT / "static" / "style.css").exists():
        if not upload_file(ROOT / "static" / "style.css", f"{REMOTE_ROOT}/static/style.css", dry):
            failures.append("style.css")

    wsgi = (
        "import sys\n"
        "import os\n"
        f"path = '{REMOTE_ROOT}'\n"
        "if path not in sys.path:\n"
        "    sys.path.insert(0, path)\n"
        f"os.environ['PRESENSI_DB'] = '{REMOTE_ROOT}/presensi.db'\n"
        "from app import app as application\n"
    )
    if not upload_text(f"/home/{PA_USER}/presensi_wsgi.py", wsgi, dry):
        failures.append("presensi_wsgi.py")

    requirements = "flask>=3.0\nwerkzeug>=3.0\n"
    if not upload_text(f"{REMOTE_ROOT}/requirements.txt", requirements, dry):
        failures.append("requirements.txt")

    print()
    if failures:
        print(f"Upload problems: {failures}")
    else:
        print("All files uploaded.")

    print()
    print("=== Manual steps in the PythonAnywhere Web tab ===")
    print(f"1. Open https://www.pythonanywhere.com/user/{PA_USER}/webapps/")
    print("2. Delete the old web app if present, then create a new Flask app:")
    print(f"   - Domain:      {PA_USER}.pythonanywhere.com")
    print(f"   - Source code: {REMOTE_ROOT}")
    print(f"   - Working dir: {REMOTE_ROOT}")
    print("   - Python:      3.10")
    print(f"   - Virtualenv:  /home/{PA_USER}/.virtualenvs/presensi-env")
    print("3. Replace the WSGI config file content with:")
    print("   import sys, os")
    print(f"   path = '{REMOTE_ROOT}'")
    print("   if path not in sys.path:")
    print("       sys.path.insert(0, path)")
    print(f"   os.environ['PRESENSI_DB'] = '{REMOTE_ROOT}/presensi.db'")
    print("   from app import app as application")
    print("4. Open a Bash console and run:")
    print("   mkvirtualenv presensi-env --python=/usr/bin/python3.10")
    print("   pip install flask werkzeug")
    print("5. Click Reload on the web app.")
    print(f"6. Test: https://{PA_USER}.pythonanywhere.com/api/health")
    print()
    print("=== After the first boot ===")
    print(f"curl https://{PA_USER}.pythonanywhere.com/api/health")
    print(f"curl -X POST -H 'Content-Type: application/json' \\")
    print(f"  -d '{{\"username\":\"budi\",\"password\":\"desa1234\"}}' \\")
    print(f"  https://{PA_USER}.pythonanywhere.com/api/auth/staff")

    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
