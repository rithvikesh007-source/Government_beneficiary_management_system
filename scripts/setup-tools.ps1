# =============================================================================
#  GSBMS — portable toolchain setup (Windows, no administrator rights needed)
#
#  Installs into %LOCALAPPDATA%\gsbms-tools by default:
#    jdk17\    Eclipse Temurin JDK 17 (LTS)
#    maven\    Apache Maven 3.9.16
#    mysql\    MySQL 8.0 Community Server (portable ZIP)
#    mysql-data\  initialised data directory
#    mysql-logs\  server logs
#    my.ini    generated server configuration
#
#  Usage:
#    powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1
#    powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1 -Force
#
#  This script does not install a Windows service and does not require admin.
#  Start/stop the database with scripts\start-db.cmd / scripts\stop-db.cmd.
# =============================================================================

[CmdletBinding()]
param(
    [string]$ToolsRoot = "$env:LOCALAPPDATA\gsbms-tools",
    [string]$DownloadDir = "$env:TEMP\gsbms-setup",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

$jdkUrl   = "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk"
$mavenUrl = "https://dlcdn.apache.org/maven/maven-3/3.9.16/binaries/apache-maven-3.9.16-bin.zip"
$mysqlUrl = "https://cdn.mysql.com/Downloads/MySQL-8.0/mysql-8.0.44-winx64.zip"

$archives = @(
    @{ Name = "jdk17.zip"; Url = $jdkUrl;   Target = "jdk17" },
    @{ Name = "maven.zip"; Url = $mavenUrl; Target = "maven" },
    @{ Name = "mysql.zip"; Url = $mysqlUrl; Target = "mysql" }
)

Write-Host "GSBMS toolchain setup" -ForegroundColor Cyan
Write-Host "  tools root : $ToolsRoot"
Write-Host "  downloads  : $DownloadDir"

New-Item -ItemType Directory -Force -Path $ToolsRoot   | Out-Null
New-Item -ItemType Directory -Force -Path $DownloadDir | Out-Null

foreach ($archive in $archives) {
    $target = Join-Path $ToolsRoot $archive.Target
    if ((Test-Path $target) -and -not $Force) {
        Write-Host "  [skip] $($archive.Target) already present"
        continue
    }

    $zipPath = Join-Path $DownloadDir $archive.Name
    if (-not (Test-Path $zipPath)) {
        Write-Host "  [get ] $($archive.Name)"
        Invoke-WebRequest -Uri $archive.Url -OutFile $zipPath -UseBasicParsing -TimeoutSec 3600
    } else {
        Write-Host "  [use ] cached $($archive.Name)"
    }

    if (Test-Path $target) {
        Remove-Item -Recurse -Force $target
    }
    $stage = Join-Path $DownloadDir ("stage_" + $archive.Target)
    if (Test-Path $stage) {
        Remove-Item -Recurse -Force $stage
    }
    New-Item -ItemType Directory -Force -Path $stage | Out-Null
    Write-Host "  [unzip] $($archive.Name)"
    tar -xf $zipPath -C $stage
    $inner = Get-ChildItem -Path $stage -Directory | Select-Object -First 1
    Move-Item -Path $inner.FullName -Destination $target
    Remove-Item -Recurse -Force $stage
    Write-Host "  [ok  ] $target" -ForegroundColor Green
}

# --- MySQL configuration --------------------------------------------------
$dataDir = Join-Path $ToolsRoot "mysql-data"
$logDir  = Join-Path $ToolsRoot "mysql-logs"
$iniPath = Join-Path $ToolsRoot "my.ini"
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

$fwd = { param($p) $p -replace '\\', '/' }
$ini = @"
[mysqld]
basedir=$(& $fwd (Join-Path $ToolsRoot 'mysql'))
datadir=$(& $fwd $dataDir)
port=3306
bind-address=127.0.0.1
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
default-time-zone=+00:00
max_connections=50
log-error=$(& $fwd (Join-Path $logDir 'mysqld.err'))
pid-file=$(& $fwd (Join-Path $logDir 'mysqld.pid'))

[client]
port=3306
host=127.0.0.1

[mysql]
default-character-set=utf8mb4
"@
Set-Content -Path $iniPath -Value $ini -Encoding ascii
Write-Host "  [ok  ] $iniPath" -ForegroundColor Green

if (-not (Test-Path (Join-Path $dataDir "mysql"))) {
    Write-Host "  [init] MySQL data directory"
    & (Join-Path $ToolsRoot "mysql\bin\mysqld.exe") --defaults-file="$iniPath" --initialize-insecure
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL initialisation failed with exit code $LASTEXITCODE"
    }
    Write-Host "  [ok  ] data directory initialised" -ForegroundColor Green
} else {
    Write-Host "  [skip] MySQL data directory already initialised"
}

# --- Verification ---------------------------------------------------------
Write-Host ""
Write-Host "Versions:" -ForegroundColor Cyan
& (Join-Path $ToolsRoot "jdk17\bin\java.exe") -version
$env:JAVA_HOME = Join-Path $ToolsRoot "jdk17"
& (Join-Path $ToolsRoot "maven\bin\mvn.cmd") -v | Select-Object -First 1
& (Join-Path $ToolsRoot "mysql\bin\mysqld.exe") --version

Write-Host ""
Write-Host "Next steps:" -ForegroundColor Cyan
Write-Host "  1. scripts\start-db.cmd"
Write-Host "  2. Run database\00-create-database.sql as root (see README)"
Write-Host "  3. scripts\dev.cmd spring-boot:run"