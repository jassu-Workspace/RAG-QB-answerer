# ==============================================================================
# i.ps1 - Laptop-Native Autonomous Installer for AI Answerer Platform
# Zero-Docker local installation: installs dependencies, sets up configuration,
# and compiles the backend with zero prompts.
# ==============================================================================

$ErrorActionPreference = "Continue"
if (Test-Path variable:PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}

$ScriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Definition
if (-not $ScriptRoot) { $ScriptRoot = Get-Location }
Set-Location $ScriptRoot

Write-Host ""
Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host "  Laptop-Native Setup: AI Answerer Platform (Zero Docker)" -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Verify Local Java 21+
Write-Host "[1/5] Checking Local Java Environment..." -ForegroundColor Yellow
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
$javacCmd = Get-Command javac -ErrorAction SilentlyContinue

if (-not $javaCmd -or -not $javacCmd) {
    Write-Host "[ERROR] Java / Javac not found in PATH. Please ensure JDK 21 LTS is installed on your laptop." -ForegroundColor Red
    exit 1
}

$javaVer = (java -version 2>&1 | Out-String).Trim().Split([Environment]::NewLine)[0]
Write-Host "      Detected: $javaVer" -ForegroundColor Green

# 2. Verify Local Python 3
Write-Host "[2/5] Checking Local Python Environment..." -ForegroundColor Yellow
$pyCmd = Get-Command python -ErrorAction SilentlyContinue
if (-not $pyCmd) {
    Write-Host "[ERROR] Python not found in PATH. Please ensure Python 3.10+ is installed on your laptop." -ForegroundColor Red
    exit 1
}
$pyVer = (python --version 2>&1 | Out-String).Trim()
Write-Host "      Detected: $pyVer" -ForegroundColor Green

# 3. Install Python Dependencies for Test Runner (Quiet & Non-Interactive)
Write-Host "[3/5] Installing Test Runner Dependencies via pip..." -ForegroundColor Yellow
python -m pip install --quiet --disable-pip-version-check -r frontend/requirements.txt
if ($LASTEXITCODE -ne 0) {
    Write-Host "[ERROR] Failed to install Python dependencies." -ForegroundColor Red
    exit $LASTEXITCODE
}
Write-Host "      Test dependencies verified successfully." -ForegroundColor Green

# 4. Compile Java Backend via native javac
Write-Host "[4/5] Compiling Java 21 Backend (Virtual Threads)..." -ForegroundColor Yellow
$binDir = Join-Path $ScriptRoot "backend\bin"
if (-not (Test-Path $binDir)) {
    New-Item -ItemType Directory -Path $binDir -Force | Out-Null
}

$srcDir = Join-Path $ScriptRoot "backend\src"
$javaFiles = Get-ChildItem -Path $srcDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }

javac -encoding UTF-8 -d $binDir $javaFiles
if ($LASTEXITCODE -ne 0) {
    Write-Host "[ERROR] Java compilation failed." -ForegroundColor Red
    exit $LASTEXITCODE
}
Write-Host "      Backend compiled into backend/bin/ (starts in ~40ms)." -ForegroundColor Green

# 5. Environment & Directory Setup
Write-Host "[5/5] Initializing Local Configuration & Storage..." -ForegroundColor Yellow
$dataDir = Join-Path $ScriptRoot "data"
if (-not (Test-Path $dataDir)) {
    New-Item -ItemType Directory -Path $dataDir -Force | Out-Null
}

$envFile = Join-Path $ScriptRoot "backend\.env"
$envExample = Join-Path $ScriptRoot "backend\.env.example"
if (-not (Test-Path $envFile) -and (Test-Path $envExample)) {
    Copy-Item -Path $envExample -Destination $envFile -Force
    Write-Host "      Created backend/.env from .env.example." -ForegroundColor Green
} else {
    Write-Host "      backend/.env ready." -ForegroundColor Green
}

Write-Host ""
Write-Host "==================================================================" -ForegroundColor Green
Write-Host "  Laptop Installation Complete! (No Docker Required)" -ForegroundColor Green
Write-Host "  Run .\s.ps1 to start the platform and open your browser." -ForegroundColor Green
Write-Host "==================================================================" -ForegroundColor Green
Write-Host ""
exit 0
