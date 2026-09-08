$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$logDirectory = Join-Path $root ".carelink-logs"
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null

function Test-Port {
    param([int]$Port)

    return $null -ne (Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue | Select-Object -First 1)
}

function Start-LoggedProcess {
    param(
        [string]$Name,
        [string]$FilePath,
        [string[]]$ArgumentList,
        [string]$WorkingDirectory,
        [string]$LogName
    )

    $stdout = Join-Path $logDirectory "$LogName.out.log"
    $stderr = Join-Path $logDirectory "$LogName.err.log"
    Start-Process `
        -FilePath $FilePath `
        -ArgumentList $ArgumentList `
        -WorkingDirectory $WorkingDirectory `
        -WindowStyle Hidden `
        -RedirectStandardOutput $stdout `
        -RedirectStandardError $stderr | Out-Null
    Write-Host "[STARTED] $Name" -ForegroundColor Green
}

Write-Host "Starting CareLink..." -ForegroundColor Cyan

$ocrDirectory = Join-Path $root "ocr-service"
$ocrPython = Join-Path $ocrDirectory ".venv\Scripts\python.exe"
if (Test-Port 8001) {
    Write-Host "[RUNNING] OCR service on http://127.0.0.1:8001" -ForegroundColor Yellow
} elseif (-not (Test-Path $ocrPython)) {
    Write-Host "[MISSING] OCR virtual environment. Run the setup command in ocr-service first." -ForegroundColor Red
} else {
    Start-LoggedProcess "OCR service" $ocrPython @("-m", "uvicorn", "app:app", "--host", "127.0.0.1", "--port", "8001") $ocrDirectory "ocr"
}

$backendDirectory = Join-Path $root "backend\backend"
$mavenWrapper = Join-Path $backendDirectory "mvnw.cmd"
if (Test-Port 8080) {
    Write-Host "[RUNNING] Spring Boot backend on http://127.0.0.1:8080" -ForegroundColor Yellow
} elseif (-not (Test-Path $mavenWrapper)) {
    Write-Host "[MISSING] Maven wrapper: $mavenWrapper" -ForegroundColor Red
} else {
    $env:SPRING_PROFILES_ACTIVE = ""
    Start-LoggedProcess "Spring Boot backend" $mavenWrapper @("spring-boot:run") $backendDirectory "backend"
}

$webDirectory = Join-Path $root "clinic-web"
$npm = (Get-Command npm.cmd -ErrorAction SilentlyContinue).Source
if (Test-Port 5173) {
    Write-Host "[RUNNING] Clinic/admin portal on http://127.0.0.1:5173" -ForegroundColor Yellow
} elseif (-not $npm) {
    Write-Host "[MISSING] npm.cmd was not found." -ForegroundColor Red
} else {
    Start-LoggedProcess "Clinic/admin portal" $npm @("run", "dev", "--", "--host", "127.0.0.1") $webDirectory "clinic-web"
}

$appDirectory = Join-Path $root "app"
$flutter = (Get-Command flutter.bat -ErrorAction SilentlyContinue).Source
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not $flutter) {
    Write-Host "[MISSING] flutter.bat was not found." -ForegroundColor Red
} elseif (-not (Test-Path $adb)) {
    Write-Host "[MISSING] Android Debug Bridge was not found." -ForegroundColor Red
} else {
    $deviceConnected = (& $adb devices) -match "emulator-5554\s+device"
    if (-not $deviceConnected) {
        Write-Host "[STARTING] Pixel 7 emulator..." -ForegroundColor Cyan
        & $flutter emulators --launch Pixel_7_API_34
        for ($attempt = 0; $attempt -lt 30; $attempt++) {
            Start-Sleep -Seconds 2
            if ((& $adb devices) -match "emulator-5554\s+device") {
                $deviceConnected = $true
                break
            }
        }
    }

    if (-not $deviceConnected) {
        Write-Host "[FAILED] Android emulator did not become ready." -ForegroundColor Red
    } else {
        $appProcess = & $adb -s emulator-5554 shell pidof com.example.patient_app 2>$null
        $appProcess = if ($null -eq $appProcess) { "" } else { "$appProcess".Trim() }
        if ($appProcess) {
            Write-Host "[RUNNING] Patient app on emulator-5554" -ForegroundColor Yellow
        } else {
            Start-LoggedProcess "Flutter patient app" $flutter @("run", "-d", "emulator-5554") $appDirectory "flutter"
        }
    }
}

Write-Host ""
Write-Host "CareLink startup complete. Logs: $logDirectory" -ForegroundColor Cyan
Write-Host "OCR health:     http://127.0.0.1:8001/health"
Write-Host "Clinic portal:  http://127.0.0.1:5173"
Write-Host ""
Read-Host "Press Enter to close this launcher"
