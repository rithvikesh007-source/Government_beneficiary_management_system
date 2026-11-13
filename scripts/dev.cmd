@echo off
rem ===========================================================================
rem  Runs Maven against the project with the portable JDK 17.
rem
rem  Examples:
rem    scripts\dev.cmd spring-boot:run
rem    scripts\dev.cmd test
rem    scripts\dev.cmd clean package
rem ===========================================================================
setlocal
if "%GSBMS_TOOLS%"=="" set "GSBMS_TOOLS=%LOCALAPPDATA%\gsbms-tools"

if not exist "%GSBMS_TOOLS%\jdk17\bin\javac.exe" (
    echo [ERROR] JDK 17 not found. Run: powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1
    exit /b 1
)

set "JAVA_HOME=%GSBMS_TOOLS%\jdk17"
set "PATH=%JAVA_HOME%\bin;%GSBMS_TOOLS%\maven\bin;%PATH%"

pushd "%~dp0.."
call mvnw.cmd %*
set "EXITCODE=%ERRORLEVEL%"
popd
exit /b %EXITCODE%