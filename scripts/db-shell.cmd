@echo off
rem ===========================================================================
rem  Opens an interactive MySQL shell for the GSBMS application user.
rem ===========================================================================
setlocal
if "%GSBMS_TOOLS%"=="" set "GSBMS_TOOLS=%LOCALAPPDATA%\gsbms-tools"
if "%DB_PASSWORD%"=="" set "DB_PASSWORD=App!Dev2026#Gsbms"

"%GSBMS_TOOLS%\mysql\bin\mysql.exe" --defaults-file="%GSBMS_TOOLS%\my.ini" -u gsbms_app -p%DB_PASSWORD% gsbms