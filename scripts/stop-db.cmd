@echo off
rem ===========================================================================
rem  Stops the portable MySQL 8 server used by GSBMS.
rem ===========================================================================
setlocal
if "%GSBMS_TOOLS%"=="" set "GSBMS_TOOLS=%LOCALAPPDATA%\gsbms-tools"
if "%MYSQL_ROOT_PASSWORD%"=="" set "MYSQL_ROOT_PASSWORD=Root!Dev2026#Gsbms"

"%GSBMS_TOOLS%\mysql\bin\mysqladmin.exe" --defaults-file="%GSBMS_TOOLS%\my.ini" -u root -p%MYSQL_ROOT_PASSWORD% shutdown
if %ERRORLEVEL% NEQ 0 (
    echo [WARN] Shutdown request failed. The server may already be stopped.
    exit /b 0
)
echo MySQL stopped.
exit /b 0