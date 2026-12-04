$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$logDirectory = Join-Path $root ".carelink-logs"
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null

function Test-Port {
    param([int]$Port)

    return $null -ne (Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue | Select-Object -First 1)
}

function Resolve-Tool {
    param(
        [string]$CommandName,
        [string[]]$FallbackPaths
    )

    $command = Get-Command $CommandName -ErrorAction SilentlyContinue
    if ($command) {
        return $command.Source
    }

    foreach ($candidate in $FallbackPaths) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) {
            return $candidate
        }
    }

    return $null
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

function Get-DotEnvValue {
    param(
        [string]$Path,
        [string]$Name
    )

    if (-not (Test-Path -LiteralPath $Path)) {
        return $null
    }

    foreach ($line in Get-Content -LiteralPath $Path) {
        if ($line -match "^\s*$([regex]::Escape($Name))\s*=\s*(.*)$") {
            return $matches[1].Trim().Trim('"').Trim("'")
        }
    }

    return $null
}

# Gives the backend a public https address, so the check-in QR link opens on a
# phone on any network (for example a supervisor testing over a video call).
# The address is new each time the tunnel starts. Returns $null when there is
# no tunnel; the QR then uses the address in backend\backend\.env.local.
function Start-PublicTunnel {
    $cloudflared = Resolve-Tool "cloudflared.exe" @("C:\Program Files (x86)\cloudflared\cloudflared.exe")
    $tunnelLog = Join-Path $logDirectory "tunnel.err.log"
    $tunnelRunning = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -eq "cloudflared.exe" -and $_.CommandLine -match "localhost:8080" }
    if (-not $cloudflared) {
        Write-Host "[MISSING] cloudflared (winget install Cloudflare.cloudflared); the check-in QR link will only open on this Wi-Fi." -ForegroundColor Red
        return $null
    }
    if ($tunnelRunning) {
        Write-Host "[RUNNING] Public tunnel for the check-in QR link" -ForegroundColor Yellow
    } else {
        Remove-Item -LiteralPath $tunnelLog -ErrorAction SilentlyContinue
        try {
            Start-LoggedProcess "Public tunnel for the check-in QR link" $cloudflared @(
                "tunnel", "--no-autoupdate", "--url", "http://localhost:8080"
            ) $root "tunnel"
        } catch {
            Write-Host "[BLOCKED] cloudflared could not start ($($_.Exception.Message)); the check-in QR link will only open on this Wi-Fi." -ForegroundColor Red
            return $null
        }
    }
    foreach ($attempt in 1..30) {
        $address = Select-String -LiteralPath $tunnelLog -Pattern "https://[a-z0-9-]+\.trycloudflare\.com" -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($address) {
            return $address.Matches[0].Value
        }
        Start-Sleep -Seconds 1
    }
    Write-Host "[WARNING] The public tunnel gave no address; the check-in QR link will only open on this Wi-Fi." -ForegroundColor DarkYellow
    return $null
}

Write-Host "Starting CareLink from: $root" -ForegroundColor Cyan

# Tool locations installed on this PC. The PATH fallbacks make the launcher
# work immediately after a reboot and from a double-clicked .cmd file.
$javaHome = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"
$androidSdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
$flutter = Resolve-Tool "flutter.bat" @(
    (Join-Path $env:USERPROFILE "development\flutter\bin\flutter.bat")
)
$npm = Resolve-Tool "npm.cmd" @("C:\Program Files\nodejs\npm.cmd")
$adb = Join-Path $androidSdk "platform-tools\adb.exe"
$emulator = Join-Path $androidSdk "emulator\emulator.exe"

if (Test-Path -LiteralPath $javaHome) {
    $env:JAVA_HOME = $javaHome
    $env:Path = "$javaHome\bin;$env:Path"
}
$env:ANDROID_HOME = $androidSdk
$env:ANDROID_SDK_ROOT = $androidSdk

# OCR service
$ocrDirectory = Join-Path $root "ocr-service"
$ocrPython = Join-Path $ocrDirectory ".venv\Scripts\python.exe"
# The GPU environment (ocr-service\README.md) reads a report several times faster.
$ocrGpuPython = Join-Path $ocrDirectory ".venv-gpu\Scripts\python.exe"
if (Test-Path -LiteralPath $ocrGpuPython) {
    $ocrPython = $ocrGpuPython
}
if (Test-Port 8001) {
    Write-Host "[RUNNING] OCR service on http://127.0.0.1:8001" -ForegroundColor Yellow
} elseif (-not (Test-Path -LiteralPath $ocrPython)) {
    Write-Host "[MISSING] OCR virtual environment: $ocrPython" -ForegroundColor Red
} else {
    Start-LoggedProcess "OCR service" $ocrPython @("-m", "uvicorn", "app:app", "--host", "127.0.0.1", "--port", "8001") $ocrDirectory "ocr"
}

# Spring Boot backend
$backendDirectory = Join-Path $root "backend\backend"
$backendEnv = Join-Path $backendDirectory ".env"
if (-not (Test-Path -LiteralPath $backendEnv)) {
    $backendEnv = Join-Path $backendDirectory ".env.local"
}
$mavenWrapper = Join-Path $backendDirectory "mvnw.cmd"
$firebaseCredential = Get-DotEnvValue $backendEnv "FIREBASE_SERVICE_ACCOUNT_PATH"
$googleApiKey = Get-DotEnvValue $backendEnv "GOOGLE_API_KEY"

if (-not $googleApiKey) {
    Write-Host "[WARNING] GOOGLE_API_KEY is missing; Gemini chat will not work." -ForegroundColor DarkYellow
}

$backendReady = $true
if (-not (Test-Path -LiteralPath $backendEnv)) {
    Write-Host "[MISSING] Backend environment file: $backendEnv" -ForegroundColor Red
    $backendReady = $false
} elseif (-not $firebaseCredential -or -not (Test-Path -LiteralPath $firebaseCredential)) {
    Write-Host "[MISSING] Firebase Admin credential: $firebaseCredential" -ForegroundColor Red
    $backendReady = $false
} elseif (-not (Test-Path -LiteralPath $mavenWrapper)) {
    Write-Host "[MISSING] Maven wrapper: $mavenWrapper" -ForegroundColor Red
    $backendReady = $false
}

if (Test-Port 8080) {
    Write-Host "[RUNNING] Spring Boot backend on http://127.0.0.1:8080" -ForegroundColor Yellow
} elseif ($backendReady) {
    $env:SPRING_PROFILES_ACTIVE = ""
    Remove-Item Env:SPRING_APPLICATION_JSON -ErrorAction SilentlyContinue
    Remove-Item Env:FIREBASE_SERVICE_ACCOUNT_PATH -ErrorAction SilentlyContinue
    $publicUrl = Start-PublicTunnel
    if ($publicUrl) {
        $env:CARELINK_PUBLIC_BASE_URL = $publicUrl
    }
    Start-LoggedProcess "Spring Boot backend" $mavenWrapper @("spring-boot:run") $backendDirectory "backend"
}

# Stripe webhook forwarding (sandbox payments). Without it, online payments
# stay at "Confirming payment..." because the backend never hears from Stripe.
$stripe = Resolve-Tool "stripe.exe" @(
    (Get-ChildItem -Path (Join-Path $env:LOCALAPPDATA "Microsoft\WinGet\Packages") -Filter "stripe.exe" -Recurse -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName)
)
$stripeListening = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -eq "stripe.exe" -and $_.CommandLine -match "\blisten\b" }
if (-not (Get-DotEnvValue $backendEnv "STRIPE_SECRET_KEY") -or -not (Get-DotEnvValue $backendEnv "STRIPE_WEBHOOK_SECRET")) {
    Write-Host "[WARNING] STRIPE_SECRET_KEY or STRIPE_WEBHOOK_SECRET is missing; online payments will not work." -ForegroundColor DarkYellow
} elseif ($stripeListening) {
    Write-Host "[RUNNING] Stripe webhook forwarding" -ForegroundColor Yellow
} elseif (-not $stripe) {
    Write-Host "[MISSING] Stripe CLI (winget install Stripe.StripeCli); online payments will not be confirmed." -ForegroundColor Red
} else {
    # Windows Smart App Control can block the unsigned Stripe CLI. Warn and
    # keep starting the portal and app instead of stopping here.
    try {
        Start-LoggedProcess "Stripe webhook forwarding" $stripe @(
            "listen",
            "--events", "checkout.session.completed,checkout.session.async_payment_succeeded",
            "--forward-to", "localhost:8080/api/v1/payments/stripe/webhook"
        ) $root "stripe"
    } catch {
        Write-Host "[BLOCKED] Stripe CLI could not start ($($_.Exception.Message)); online payments will not be confirmed." -ForegroundColor Red
    }
}

# Clinic/admin web portal
$webDirectory = Join-Path $root "clinic-web"
if (Test-Port 5173) {
    Write-Host "[RUNNING] Clinic/admin portal on http://localhost:5173" -ForegroundColor Yellow
} elseif (-not $npm) {
    Write-Host "[MISSING] npm.cmd was not found." -ForegroundColor Red
} elseif (-not (Test-Path -LiteralPath (Join-Path $webDirectory "node_modules"))) {
    Write-Host "[MISSING] Web dependencies. Run npm.cmd ci inside clinic-web." -ForegroundColor Red
} else {
    $env:Path = "C:\Program Files\nodejs;$env:Path"
    Start-LoggedProcess "Clinic/admin portal" $npm @("run", "dev", "--", "--host", "127.0.0.1") $webDirectory "clinic-web"
}

# Android emulator and Flutter patient app
$appDirectory = Join-Path $root "app"
if (-not $flutter) {
    Write-Host "[MISSING] Flutter SDK was not found." -ForegroundColor Red
} elseif (-not (Test-Path -LiteralPath $adb) -or -not (Test-Path -LiteralPath $emulator)) {
    Write-Host "[MISSING] Android SDK emulator/platform tools were not found." -ForegroundColor Red
} else {
    $availableAvds = @(& $emulator -list-avds) | Where-Object { $_ -and $_.Trim() }
    $avdName = $availableAvds | Where-Object { $_ -eq "Pixel_7" } | Select-Object -First 1
    if (-not $avdName) {
        $avdName = $availableAvds | Where-Object { $_ -match "^Pixel" } | Select-Object -First 1
    }

    $deviceConnected = (& $adb devices) -match "emulator-5554\s+device"
    if (-not $deviceConnected -and -not $avdName) {
        Write-Host "[MISSING] No Android Virtual Device is installed." -ForegroundColor Red
    } elseif (-not $deviceConnected) {
        Write-Host "[STARTING] Android emulator $avdName..." -ForegroundColor Cyan
        Start-Process -FilePath $emulator -ArgumentList @("-avd", $avdName, "-netdelay", "none", "-netspeed", "full") -WorkingDirectory (Split-Path -Parent $emulator) | Out-Null

        for ($attempt = 0; $attempt -lt 60; $attempt++) {
            Start-Sleep -Seconds 2
            $deviceConnected = (& $adb devices) -match "emulator-5554\s+device"
            if ($deviceConnected) {
                $bootComplete = (& $adb -s emulator-5554 shell getprop sys.boot_completed 2>$null).Trim()
                if ($bootComplete -eq "1") {
                    break
                }
            }
        }
    }

    $bootComplete = ""
    if ($deviceConnected) {
        $bootComplete = (& $adb -s emulator-5554 shell getprop sys.boot_completed 2>$null).Trim()
    }

    if (-not $deviceConnected -or $bootComplete -ne "1") {
        Write-Host "[FAILED] Android emulator did not become ready within two minutes." -ForegroundColor Red
    } else {
        $flutterRunner = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
            Where-Object {
                $_.CommandLine -match "flutter_tools\.snapshot" -and
                $_.CommandLine -match "\brun\b" -and
                $_.CommandLine -match "emulator-5554"
            } |
            Select-Object -First 1

        if ($flutterRunner) {
            & $adb -s emulator-5554 shell am start `
                -n "com.example.patient_app/.MainActivity" | Out-Null
            Write-Host "[OPENED] Current Flutter patient app on emulator-5554" -ForegroundColor Green
        } else {
            Start-LoggedProcess `
                "Latest Flutter patient app" `
                $flutter `
                @("run", "--android-skip-build-dependency-validation", "-d", "emulator-5554") `
                $appDirectory `
                "flutter"
        }
    }
}

Write-Host ""
Write-Host "CareLink startup commands have been issued." -ForegroundColor Cyan
Write-Host "OCR health:     http://127.0.0.1:8001/health"
Write-Host "Backend:       http://127.0.0.1:8080"
if ($publicUrl) {
    Write-Host "QR link:       $publicUrl (works on any network while this tunnel runs)"
}
Write-Host "Clinic portal: http://localhost:5173"
Write-Host "Logs:          $logDirectory"
Write-Host ""
Read-Host "Press Enter to close this launcher (services will keep running)"
