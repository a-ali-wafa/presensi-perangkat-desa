@echo off
setlocal
cd /d "%~dp0"
set "GB="
for %%P in ("C:\Program Files\Git\bin\bash.exe" "C:\Program Files\Git\usr\bin\bash.exe" "%LOCALAPPDATA%\Programs\Git\bin\bash.exe") do if not defined GB if exist %%P set "GB=%%~P"
if not defined GB (
  echo Git Bash tidak ditemukan di lokasi umum.
  echo Buka aplikasi "Git Bash" lalu jalankan:  bash demo_api.sh rahmat
  exit /b 1
)
echo memakai: %GB%
echo.
"%GB%" demo_api.sh %*
