# ==============================================================================
# s.ps1 - Laptop-Native Launcher for AI Answerer Platform
# Zero-Docker launcher: starts native Java backend & Streamlit, opens browser,
# and cleans up child processes on exit.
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
Write-Host "  Launching AI Answerer Platform (Laptop-Native / Zero-Docker)    " -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Ensure backend is compiled
$mainClass = Join-Path $ScriptRoot "backend\bin\com\rag\Main.class"
if (-not (Test-Path $mainClass)) {
    Write-Host "[INFO] Backend binaries missing. Compiling now..." -ForegroundColor Yellow
    $srcDir = Join-Path $ScriptRoot "backend\src"
    $binDir = Join-Path $ScriptRoot "backend\bin"
    if (-not (Test-Path $binDir)) { New-Item -ItemType Directory -Path $binDir -Force | Out-Null }
    $javaFiles = Get-ChildItem -Path $srcDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
    javac -encoding UTF-8 -d $binDir $javaFiles
}

# 2. Check or Start Java Backend on port 8000
$backendUrl = "http://localhost:8000"
$backendRunning = $false
try {
    $res = Invoke-WebRequest -Uri "$backendUrl/health" -UseBasicParsing -TimeoutSec 1 -ErrorAction SilentlyContinue
    if ($res.StatusCode -in @(200, 503)) {
        $backendRunning = $true
    }
} catch {}

$backendProcess = $null
if (-not $backendRunning) {
    Write-Host "[1/3] Starting Java 21 Backend on port 8000..." -ForegroundColor Yellow
    $backendProcess = Start-Process java -ArgumentList "-cp backend/bin com.rag.Main" -WorkingDirectory $ScriptRoot -PassThru -NoNewWindow
    
    # Wait for backend health check
    $maxWait = 15
    $waited = 0
    while ($waited -lt $maxWait) {
        Start-Sleep -Milliseconds 300
        $waited += 0.3
        try {
            $check = Invoke-WebRequest -Uri "$backendUrl/health" -UseBasicParsing -TimeoutSec 1 -ErrorAction SilentlyContinue
            if ($check.StatusCode -in @(200, 503)) {
                $backendRunning = $true
                break
            }
        } catch {}
    }

    if ($backendRunning) {
        Write-Host "      Java Backend is online (Virtual Threads active)." -ForegroundColor Green
    } else {
        Write-Host "[WARNING] Java backend startup timed out; attempting to continue..." -ForegroundColor Red
    }
} else {
    Write-Host "[1/3] Java Backend is already active on port 8000." -ForegroundColor Green
}

# 3. Open Browser to Stitch Web Console
$appUrl = "http://localhost:8000"
Write-Host "[2/2] Opening your default browser at $appUrl..." -ForegroundColor Yellow
Start-Process $appUrl

# 4. Display Quick-Access URLs
Write-Host ""
Write-Host "------------------------------------------------------------------" -ForegroundColor DarkGray
Write-Host "  Stitch Web Console: http://localhost:8000" -ForegroundColor Cyan
Write-Host "  Health Probe:       http://localhost:8000/health" -ForegroundColor Cyan
Write-Host "  Prometheus Metrics: http://localhost:8000/metrics" -ForegroundColor Cyan
Write-Host "------------------------------------------------------------------" -ForegroundColor DarkGray
Write-Host ""
Write-Host "[SUCCESS] Platform is running! Press Ctrl+C anytime to stop." -ForegroundColor Green
Write-Host ""

if ($backendProcess) {
    try {
        Wait-Process -Id $backendProcess.Id
    } finally {
        if (-not $backendProcess.HasExited) {
            Write-Host ""
            Write-Host "[INFO] Stopping Java backend (PID: $($backendProcess.Id))..." -ForegroundColor Yellow
            Stop-Process -Id $backendProcess.Id -Force -ErrorAction SilentlyContinue
            Write-Host "[INFO] Shutdown complete. Port 8000 released." -ForegroundColor Green
        }
    }
}
