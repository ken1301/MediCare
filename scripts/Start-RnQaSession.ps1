# Bring the RN-local QA stack back up after a reboot, without touching data.
# Starts Docker Desktop if needed, the existing RN-local containers (no build,
# no migration, no volume change), the Android emulator, adb reverse, Metro in
# its own window, then opens the installed debug app.
# It never prints credentials, tokens or API response bodies.
[CmdletBinding()]
param(
  [string]$Avd = 'medicare_audit_361',
  [switch]$EnableOcr,
  [switch]$EnableCareAgent,
  [switch]$EnableAiChat,
  [ValidateRange(60, 600)]
  [int]$TimeoutSeconds = 240
)

$ErrorActionPreference = 'Stop'
# Windows PowerShell 5.1 pipes ASCII by default; keep Vietnamese text intact.
$OutputEncoding = [Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$root = Split-Path $PSScriptRoot -Parent
$rnDir = Join-Path $root 'apps\mobile-rn'
$package = 'com.example.medicare.rn'
Set-Location $root

function Step($text) { Write-Host "`n== $text" -ForegroundColor Cyan }

Step 'Kiểm tra checkout'
$branch = (& git rev-parse --abbrev-ref HEAD).Trim()
$head = (& git rev-parse --short HEAD).Trim()
Write-Host "Thư mục: $root"
Write-Host "Nhánh:   $branch @ $head (giữ nguyên, không reset/clean)"

Step 'Docker'
& cmd /c "docker info >nul 2>&1"
if ($LASTEXITCODE -ne 0) {
  $dockerDesktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
  if (-not (Test-Path -LiteralPath $dockerDesktop)) { throw "Không tìm thấy Docker Desktop tại $dockerDesktop." }
  Start-Process -FilePath $dockerDesktop | Out-Null
  $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
  do {
    Start-Sleep -Seconds 5
    & cmd /c "docker info >nul 2>&1"
  } while ($LASTEXITCODE -ne 0 -and (Get-Date) -lt $deadline)
  if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop chưa sẵn sàng sau thời gian chờ.' }
}
Write-Host 'Docker Engine đã chạy.'

$rnCompose = @('--env-file', '.env.rn-local',
  '-f', 'infra/compose/docker-compose.yml',
  '-f', 'infra/compose/docker-compose.local.yml',
  '-f', 'infra/compose/docker-compose.rn-local.yml')
& docker compose @rnCompose up -d --no-build medicare-db medicare-redis medicare-mailpit medicare-backend
if ($LASTEXITCODE -ne 0) { throw 'Không khởi động được các container RN-local (đã dùng --no-build).' }

$readiness = 'http://127.0.0.1:8080/api/v1/actuator/health/readiness'
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$ready = $false
while (-not $ready -and (Get-Date) -lt $deadline) {
  try {
    $status = (Invoke-RestMethod -Uri $readiness -TimeoutSec 5).status
    $ready = $status -eq 'UP'
  } catch { }
  if (-not $ready) { Start-Sleep -Seconds 5 }
}
if (-not $ready) { throw "API chưa UP tại $readiness. Xem: docker compose logs medicare-backend" }
Write-Host 'API readiness: UP'

Step 'Android emulator'
# This machine keeps the SDK and AVDs on D:; the emulator only finds them via ANDROID_AVD_HOME.
if (-not $env:ANDROID_AVD_HOME -and (Test-Path -LiteralPath 'D:\Android\.android\avd')) {
  $env:ANDROID_AVD_HOME = 'D:\Android\.android\avd'
}
$sdkRoots = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, 'D:\Android\Sdk', (Join-Path $env:LOCALAPPDATA 'Android\Sdk')) |
  Where-Object { -not [string]::IsNullOrWhiteSpace($_) -and (Test-Path -LiteralPath $_) }
$sdk = $sdkRoots | Select-Object -First 1
if (-not $sdk) { throw 'Không tìm thấy Android SDK. Đặt ANDROID_HOME.' }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emulator = Join-Path $sdk 'emulator\emulator.exe'
& $adb start-server | Out-Null

function Get-ReadyDevices {
  @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '^\S+\s+device\s*$' } |
    ForEach-Object { ($_ -split '\s+')[0] })
}

$devices = @(Get-ReadyDevices)
if ($devices.Count -eq 0) {
  Start-Process -FilePath $emulator -ArgumentList @('-avd', $Avd) | Out-Null
  Write-Host "Đang mở AVD $Avd..."
  & $adb wait-for-device
  $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
  do {
    Start-Sleep -Seconds 3
    $booted = (& cmd /c "`"$adb`" shell getprop sys.boot_completed 2>nul" | Out-String).Trim()
  } while ($booted -ne '1' -and (Get-Date) -lt $deadline)
  if ($booted -ne '1') { throw 'Emulator chưa khởi động xong.' }
  $devices = @(Get-ReadyDevices)
}
if ($devices.Count -gt 1) { throw "Có nhiều thiết bị: $($devices -join ', '). Tắt bớt rồi chạy lại." }
$serial = $devices[0]
Write-Host "Thiết bị: $serial"
& $adb -s $serial reverse tcp:8080 tcp:8080 | Out-Null
& $adb -s $serial reverse tcp:8081 tcp:8081 | Out-Null
Write-Host 'adb reverse 8080, 8081: xong'

Step 'Metro'
$metroUp = @(Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue).Count -gt 0
if ($metroUp) {
  Write-Host 'Metro đã chạy ở cổng 8081, giữ nguyên.'
} else {
  $ocr = if ($EnableOcr) { 'true' } else { 'false' }
  $ai = if ($EnableAiChat) { 'true' } else { 'false' }
  $agent = if ($EnableCareAgent) { 'true' } else { 'false' }
  $metroCommand = @"
Set-Location '$rnDir'
`$env:RN_API_BASE_URL = 'http://127.0.0.1:8080/api/v1'
`$env:RN_WS_URL = 'ws://127.0.0.1:8080/api/v1/ws'
`$env:RN_FEATURE_OCR_ENABLED = '$ocr'
`$env:RN_FEATURE_AI_CHAT_ENABLED = '$ai'
`$env:RN_FEATURE_AI_AGENT_ENABLED = '$agent'
npm start
"@
  Start-Process -FilePath 'powershell.exe' -ArgumentList @('-NoExit', '-Command', $metroCommand) | Out-Null
  $deadline = (Get-Date).AddSeconds(90)
  do {
    Start-Sleep -Seconds 3
    $metroUp = @(Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue).Count -gt 0
  } while (-not $metroUp -and (Get-Date) -lt $deadline)
  if (-not $metroUp) { throw 'Metro chưa mở cổng 8081. Xem cửa sổ Metro vừa mở.' }
  Write-Host "Metro đã chạy (OCR=$ocr, AI=$ai, Agent=$agent)."
}

Step 'Mở app'
$installed = (& $adb -s $serial shell pm list packages $package | Out-String) -match [regex]::Escape($package)
if (-not $installed) {
  Write-Warning "Chưa cài $package trên $serial. Chạy: cd apps\mobile-rn; npm run android"
} else {
  & cmd /c "`"$adb`" -s $serial shell monkey -p $package 1 >nul 2>&1"
  Write-Host 'Đã mở MediCare trên emulator.'
}

Write-Host "`nPASS Môi trường QA đã sẵn sàng. Không có dữ liệu nào bị thay đổi." -ForegroundColor Green
