@echo off
rem ===========================================================================
rem  Starts the portable MySQL 8 server used by GSBMS (no Windows service).
rem ===========================================================================
setlocal
if "%GSBMS_TOOLS%"=="" set "GSBMS_TOOLS=%LOCALAPPDATA%\gsbms-tools"

if not exist "%GSBMS_TOOLS%\mysql\bin\mysqld.exe" (
    echo [ERROR] MySQL not found at "%GSBMS_TOOLS%\mysql".
    echo         Run: powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1
    exit /b 1
)

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0db-status.ps1"
if %ERRORLEVEL% EQU 0 (
    echo MySQL is already accepting connections on 127.0.0.1:3306.
    exit /b 0
)

echo Starting MySQL...
start "GSBMS MySQL" /MIN "%GSBMS_TOOLS%\mysql\bin\mysqld.exe" --defaults-file="%GSBMS_TOOLS%\my.ini"

for /L %%i in (1,1,45) do (
    timeout /t 1 /nobreak >nul
    powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0db-status.ps1"
    if not errorlevel 1 goto ready
)

echo [ERROR] MySQL did not become ready. See "%GSBMS_TOOLS%\mysql-logs\mysqld.err".
exit /b 1

:ready
echo MySQL is ready on 127.0.0.1:3306.
exit /b 0