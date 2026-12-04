# ==============================================================================
# t.ps1 - Laptop Autonomous Test Runner for AI Answerer Platform
# Runs the complete automated test suite against the freshly compiled Java backend.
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
Write-Host "  Running Automated Test Suite (Laptop Mode)                     " -ForegroundColor Cyan
Write-Host "==================================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Terminate any stale process on port 8000
$staleConns = Get-NetTCPConnection -LocalPort 8000 -ErrorAction SilentlyContinue
if ($staleConns) {
    Write-Host "[0/3] Terminating existing instance on port 8000..." -ForegroundColor Yellow
    foreach ($conn in $staleConns) {
        if ($conn.OwningProcess -gt 0) {
            Stop-Process -Id $conn.OwningProcess -Force -ErrorAction SilentlyContinue
        }
    }
    Start-Sleep -Milliseconds 600
}

# 2. Compile Backend & Run Unit Tests
Write-Host "[1/3] Compiling Java backend (Virtual Threads & Question Bank)..." -ForegroundColor Yellow
$srcDir = Join-Path $ScriptRoot "backend\src"
$binDir = Join-Path $ScriptRoot "backend\bin"
if (-not (Test-Path $binDir)) { New-Item -ItemType Directory -Path $binDir -Force | Out-Null }
$javaFiles = Get-ChildItem -Path $srcDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
javac -encoding UTF-8 -d $binDir $javaFiles
if ($LASTEXITCODE -ne 0) {
    Write-Host "[ERROR] Java compilation failed." -ForegroundColor Red
    exit $LASTEXITCODE
}
Write-Host "      Backend binaries up to date." -ForegroundColor Green

# 2b. Run Java Unit Tests (fast, no server needed)
Write-Host "[1.5/3] Running Java unit tests..." -ForegroundColor Yellow
javac -encoding UTF-8 -cp $binDir -d $binDir (Join-Path $ScriptRoot "backend\test\com\rag\TestRunner.java")
if ($LASTEXITCODE -ne 0) {
    Write-Host "[ERROR] Unit test compilation failed." -ForegroundColor Red
    exit $LASTEXITCODE
}
java -cp $binDir com.rag.TestRunner
if ($LASTEXITCODE -ne 0) {
    Write-Host "[ERROR] Unit tests failed." -ForegroundColor Red
    exit $LASTEXITCODE
}
Write-Host ""

# 3. Start Fresh Test Server
$backendUrl = "http://localhost:8000"
Write-Host "[2/3] Starting test server on port 8000..." -ForegroundColor Yellow
$testProcess = Start-Process java -ArgumentList "-cp backend/bin com.rag.Main" -WorkingDirectory $ScriptRoot -PassThru -NoNewWindow

$maxWait = 10
$waited = 0
$serverRunning = $false
while ($waited -lt $maxWait) {
    Start-Sleep -Milliseconds 300
    $waited += 0.3
    try {
        $check = Invoke-WebRequest -Uri "$backendUrl/health" -UseBasicParsing -TimeoutSec 1 -ErrorAction SilentlyContinue
        if ($check.StatusCode -in @(200, 503)) {
            $serverRunning = $true
            break
        }
    } catch {}
}

if (-not $serverRunning) {
    Write-Host "[ERROR] Test server failed to start within 10 seconds." -ForegroundColor Red
    if ($testProcess -and -not $testProcess.HasExited) {
        Stop-Process -Id $testProcess.Id -Force -ErrorAction SilentlyContinue
    }
    exit 1
}

# 4. Run Pytest Suite
Write-Host "[3/3] Executing Pytest Test Suite..." -ForegroundColor Yellow
Write-Host ""

try {
    python -m pytest tests/test_api.py -v
    $testExit = $LASTEXITCODE
} finally {
    if ($testProcess -and -not $testProcess.HasExited) {
        Write-Host ""
        Write-Host "[INFO] Stopping temporary test server (PID: $($testProcess.Id))..." -ForegroundColor Yellow
        Stop-Process -Id $testProcess.Id -Force -ErrorAction SilentlyContinue
        Write-Host "[INFO] Test cleanup complete." -ForegroundColor Green
    }
}

Write-Host ""
if ($testExit -eq 0) {
    Write-Host "==================================================================" -ForegroundColor Green
    Write-Host "  All Automated Tests Passed Successfully! Platform is 100% Ready." -ForegroundColor Green
    Write-Host "==================================================================" -ForegroundColor Green
} else {
    Write-Host "==================================================================" -ForegroundColor Red
    Write-Host "  Some tests failed. Exit code: $testExit" -ForegroundColor Red
    Write-Host "==================================================================" -ForegroundColor Red
}
Write-Host ""

exit $testExit
