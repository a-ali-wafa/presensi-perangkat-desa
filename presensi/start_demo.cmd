@echo off
title SERVER  http://127.0.0.1:5000
cd /d "%~dp0"
echo.
echo  Beranda    http://127.0.0.1:5000/
echo  Warga      http://127.0.0.1:5000/warga
echo  Petugas    http://127.0.0.1:5000/petugas/masuk   (budi / desa1234)
echo  Admin      http://127.0.0.1:5000/admin/login     (PIN 1234)
echo.
echo  Tutup jendela ini untuk menghentikan server.
echo.
python app.py
pause
