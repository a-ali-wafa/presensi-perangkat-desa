"""Build presensi-android/build/PresensiDesa.apk directly using Android SDK build-tools."""

import os
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
OUT_DIR = ROOT / "build"
WORK = Path(tempfile.gettempdir()) / "presensi-android-build"
GEN = WORK / "gen"
OBJ = WORK / "obj"
RES_ZIP = WORK / "res.zip"
DEX_DIR = WORK / "dex"
UNALIGNED = WORK / "app-unaligned.apk"
ALIGNED = WORK / "app-aligned.apk"
FINAL_APK = OUT_DIR / "PresensiDesa.apk"
KEYSTORE = OUT_DIR / "debug.keystore"

SDK = Path(os.environ.get("ANDROID_SDK_ROOT") or Path.home() / "AppData/Local/Android/Sdk")
BUILD_TOOLS = SDK / "build-tools" / "36.1.0"
PLATFORM_JAR = SDK / "platforms" / "android-36" / "android.jar"


def find_jdk_bin():
    """Cari folder bin yang berisi javac.exe.

    Urutan: JAVA_HOME, PATH, lalu lokasi umum JDK di Windows.
    """
    candidates = []

    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidates.append(Path(java_home) / "bin")

    for entry in os.environ.get("PATH", "").split(os.pathsep):
        if entry:
            candidates.append(Path(entry))

    # Lokasi umum: root yang berisi subfolder jdk-17.x.x, plus folder bin langsung
    for root in [Path(r"C:\Program Files\Eclipse Adoptium"),
                 Path(r"C:\Program Files\Java"),
                 Path(r"C:\Program Files\Microsoft"),
                 Path(r"C:\Program Files\Android\Android Studio\jbr")]:
        if not root.exists():
            continue
        if (root / "bin" / "javac.exe").exists():
            candidates.append(root / "bin")
        for sub in sorted(root.glob("jdk-*")) + sorted(root.glob("jdk-1*")):
            candidates.append(sub / "bin")

    seen = set()
    for cand in candidates:
        key = str(cand).lower()
        if key in seen:
            continue
        seen.add(key)
        if (cand / "javac.exe").exists():
            return cand
    return None


JDK_BIN = find_jdk_bin()
if JDK_BIN is None:
    raise RuntimeError(
        "javac.exe tidak ditemukan. Pasang JDK 17+ (mis. Eclipse Temurin) "
        "atau set JAVA_HOME ke folder JDK Anda."
    )

BUILD_ENV = os.environ.copy()
BUILD_ENV["JAVA_HOME"] = str(JDK_BIN.parent)
BUILD_ENV["PATH"] = f"{JDK_BIN};{BUILD_ENV.get('PATH', '')}"


def run(cmd):
    print("+", " ".join(str(c) for c in cmd))
    subprocess.run([str(c) for c in cmd], check=True, env=BUILD_ENV)


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    if WORK.exists():
        shutil.rmtree(WORK, ignore_errors=True)
    for d in (WORK, GEN, OBJ, DEX_DIR):
        d.mkdir(parents=True, exist_ok=True)

    aapt2 = BUILD_TOOLS / "aapt2.exe"
    d8 = BUILD_TOOLS / "d8.bat"
    zipalign = BUILD_TOOLS / "zipalign.exe"
    apksigner = BUILD_TOOLS / "apksigner.bat"
    javac = JDK_BIN / "javac.exe"
    keytool = JDK_BIN / "keytool.exe"

    run([aapt2, "compile", "--dir", ROOT / "res", "-o", RES_ZIP])
    run([
        aapt2, "link",
        "-I", PLATFORM_JAR,
        "--manifest", ROOT / "AndroidManifest.xml",
        "--java", GEN,
        "-o", UNALIGNED,
        RES_ZIP,
    ])

    java_files = list(GEN.rglob("*.java")) + list((ROOT / "src").rglob("*.java"))
    run([
        javac,
        "-encoding", "UTF-8",
        "--release", "11",
        "-cp", PLATFORM_JAR,
        "-d", OBJ,
        *java_files,
    ])

    class_files = list(OBJ.rglob("*.class"))
    run([d8, "--min-api", "26", "--lib", PLATFORM_JAR, "--output", DEX_DIR, *class_files])

    with zipfile.ZipFile(UNALIGNED, "a") as zf:
        zf.write(DEX_DIR / "classes.dex", "classes.dex")

    if ALIGNED.exists():
        ALIGNED.unlink()
    run([zipalign, "-f", "4", UNALIGNED, ALIGNED])

    if not KEYSTORE.exists():
        run([
            keytool, "-genkeypair", "-v",
            "-keystore", KEYSTORE,
            "-storepass", "android",
            "-alias", "androiddebugkey",
            "-keypass", "android",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "10000",
            "-dname", "CN=Android Debug,O=Android,C=US",
        ])

    print("+", apksigner, "sign ...")
    subprocess.run(
        [
            str(apksigner), "sign",
            "--ks", str(KEYSTORE),
            "--ks-pass", "pass:android",
            "--key-pass", "pass:android",
            "--out", str(FINAL_APK),
            str(ALIGNED),
        ],
        check=True,
        env=BUILD_ENV,
    )
    print(f"OK: built {FINAL_APK} ({FINAL_APK.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
