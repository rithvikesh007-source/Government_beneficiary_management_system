@echo off
rem ===========================================================================
rem  Applies database\schema.sql to the local development database.
rem
rem  WARNING: schema.sql drops and recreates every GSBMS table. This is meant
rem  for development and coursework demonstrations, never for a database that
rem  holds data you want to keep.
rem
rem    scripts\apply-schema.cmd          prompts for confirmation
rem    scripts\apply-schema.cmd --yes    no prompt (scripted setups)
rem ===========================================================================
setlocal
if "%GSBMS_TOOLS%"=="" set "GSBMS_TOOLS=%LOCALAPPDATA%\gsbms-tools"
set "MYSQL=%GSBMS_TOOLS%\mysql\bin\mysql.exe"
set "DB_PASSWORD=Migrate!Dev2026#Gsbms"

if not exist "%MYSQL%" (
    echo [ERROR] MySQL client not found. Run:
    echo         powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1
    exit /b 1
)

if /i "%~1"=="--yes" goto apply

echo ===========================================================================
echo  This will DROP and recreate all GSBMS tables in the "gsbms" database.
echo  All existing data will be lost.
echo ===========================================================================
set /p CONFIRM=Type RESET to continue: 
if /i not "%CONFIRM%"=="RESET" (
    echo Cancelled.
    exit /b 1
)

:apply
pushd "%~dp0.."
"%MYSQL%" --defaults-file="%GSBMS_TOOLS%\my.ini" -u gsbms_migrator -p%DB_PASSWORD% gsbms -e "source database/schema.sql"
set "EXITCODE=%ERRORLEVEL%"
popd

if not "%EXITCODE%"=="0" (
    echo [ERROR] Schema application failed.
    exit /b %EXITCODE%
)

echo Schema applied successfully. Hibernate will validate entities against it on startup.
exit /b 0