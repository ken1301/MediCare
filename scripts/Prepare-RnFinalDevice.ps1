# Prepare one connected Android device for the final RN closure session.
# This installs only the local debug APK, configures adb reverse, and pushes a
# non-sensitive baseline screenshot as a deterministic document-picker fixture.
# It never reads or prints credentials, tokens, logcat or API response bodies.
[CmdletBinding()]
param(
  [string]$Serial,
  [ValidateRange(0, 120)]
  [int]$WaitSeconds = 30
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$apk = Join-Path $root 'apps\mobile-rn\android\app\build\outputs\apk\debug\app-debug.apk'
$fixture = Join-Path $root 'RN_V2_BASELINE\15-consultation-room.png'
$deviceFixture = '/sdcard/Download/MediCare-RN-eKYC-fixture.png'

$adbCandidates = [Collections.Generic.List[string]]::new()
$adbOnPath = Get-Command adb.exe -ErrorAction SilentlyContinue
if ($adbOnPath) { $adbCandidates.Add($adbOnPath.Source) }
foreach ($sdkRoot in @($env:ANDROID_HOME, (Join-Path $env:LOCALAPPDATA 'Android\Sdk'), $env:ANDROID_SDK_ROOT)) {
  if (-not [string]::IsNullOrWhiteSpace($sdkRoot)) {
    $adbCandidates.Add((Join-Path $sdkRoot 'platform-tools\adb.exe'))
  }
}
$adb = $adbCandidates | Select-Object -Unique |
  Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $adb) { throw 'adb.exe was not found. Set ANDROID_HOME or install platform-tools.' }
if (-not (Test-Path -LiteralPath $apk)) { throw "RN debug APK not found at $apk." }
if (-not (Test-Path -LiteralPath $fixture)) { throw "Synthetic picker fixture not found at $fixture." }

function Get-AdbDevices {
  $deviceLines = @(& $adb devices | Select-Object -Skip 1 |
    Where-Object { $_ -match '\S+\s+(device|unauthorized|offline)\s*$' })
  @($deviceLines | ForEach-Object {
    $parts = $_ -split '\s+'
    [pscustomobject]@{ Serial = $parts[0]; State = $parts[1] }
  })
}

& $adb start-server | Out-Null
$deadline = (Get-Date).AddSeconds($WaitSeconds)
$devices = @(Get-AdbDevices)
while ($devices.Count -eq 0 -and (Get-Date) -lt $deadline) {
  Start-Sleep -Seconds 2
  $devices = @(Get-AdbDevices)
}
if ($Serial) {
  $selected = $devices | Where-Object Serial -eq $Serial | Select-Object -First 1
  if (-not $selected) {
    throw "Requested device '$Serial' is not listed by adb after waiting $WaitSeconds seconds. Connect/unlock it and authorize USB debugging."
  }
} elseif ($devices.Count -eq 1) {
  $selected = $devices[0]
} elseif ($devices.Count -eq 0) {
  throw "No Android device is ready after waiting $WaitSeconds seconds. Connect/unlock it and authorize USB debugging, then rerun '$PSCommandPath'."
} else {
  $available = ($devices | ForEach-Object { "$($_.Serial) [$($_.State)]" }) -join ', '
  throw "Multiple Android devices are connected: $available. Rerun with -Serial <serial>."
}
if ($selected.State -ne 'device') {
  throw "Android device '$($selected.Serial)' is $($selected.State); unlock and authorize USB debugging first."
}

& $adb -s $selected.Serial install -r $apk | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'APK installation failed.' }
& $adb -s $selected.Serial reverse tcp:8080 tcp:8080 | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Could not configure adb reverse for port 8080.' }
& $adb -s $selected.Serial reverse tcp:8081 tcp:8081 | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Could not configure adb reverse for port 8081.' }
& $adb -s $selected.Serial push $fixture $deviceFixture | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Could not push the synthetic picker fixture.' }
& $adb -s $selected.Serial shell am broadcast `
  -a android.intent.action.MEDIA_SCANNER_SCAN_FILE `
  -d "file://$deviceFixture" | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Could not index the synthetic picker fixture.' }
& $adb -s $selected.Serial shell monkey -p com.example.medicare.rn 1 | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'APK prepared but launch failed.' }

Write-Output "PASS RN final-device preparation complete on $($selected.Serial)."
Write-Output 'Synthetic picker fixture is available in device Downloads as MediCare-RN-eKYC-fixture.png.'
Write-Output 'Run the ordered closure rows in RN_DEVICE_UAT_CHECKLIST.md; do not repeat the baseline matrix.'
