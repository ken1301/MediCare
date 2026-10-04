# Install the local RN debug APK and configure a connected Android device.
# This script never reads or prints credentials, tokens or API response bodies.
[CmdletBinding()]
param(
    [string]$Serial,
    [switch]$Launch
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$apk = Join-Path $root 'apps\mobile-rn\android\app\build\outputs\apk\debug\app-debug.apk'

$adbCandidates = [Collections.Generic.List[string]]::new()
$adbOnPath = Get-Command adb.exe -ErrorAction SilentlyContinue
if ($adbOnPath) {
    $adbCandidates.Add($adbOnPath.Source)
}
foreach ($sdkRoot in @($env:ANDROID_HOME, (Join-Path $env:LOCALAPPDATA 'Android\Sdk'), $env:ANDROID_SDK_ROOT)) {
    if (-not [string]::IsNullOrWhiteSpace($sdkRoot)) {
        $adbCandidates.Add((Join-Path $sdkRoot 'platform-tools\adb.exe'))
    }
}
$adbCandidates = $adbCandidates | Select-Object -Unique
$adb = $adbCandidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $adb) {
    throw 'adb.exe was not found. Set ANDROID_HOME or install Android SDK platform-tools.'
}
if (-not (Test-Path -LiteralPath $apk)) {
    throw "RN debug APK not found at $apk. Build it with apps/mobile-rn/android/gradlew.bat assembleDebug first."
}

$deviceLines = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\S+\s+(device|unauthorized|offline)\s*$' })
$devices = @($deviceLines | ForEach-Object {
    $parts = $_ -split '\s+'
    [pscustomobject]@{ Serial = $parts[0]; State = $parts[1] }
})
if ($Serial) {
    $selected = $devices | Where-Object Serial -eq $Serial | Select-Object -First 1
    if (-not $selected) {
        throw "Requested device '$Serial' is not listed by adb. Run '$adb devices -l' and authorize it."
    }
} elseif ($devices.Count -eq 1) {
    $selected = $devices[0]
} elseif ($devices.Count -eq 0) {
    throw "No Android device is ready. Connect/authorize one, then rerun '$PSCommandPath'."
} else {
    $available = ($devices | ForEach-Object { "$($_.Serial) [$($_.State)]" }) -join ', '
    throw "Multiple Android devices are connected: $available. Rerun with -Serial <serial>."
}
if ($selected.State -ne 'device') {
    throw "Android device '$($selected.Serial)' is $($selected.State); unlock and authorize USB debugging first."
}

& $adb -s $selected.Serial install -r $apk | Out-Host
if ($LASTEXITCODE -ne 0) { throw "APK installation failed for $($selected.Serial)." }

& $adb -s $selected.Serial reverse tcp:8080 tcp:8080 | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Could not configure adb reverse for the backend.' }
& $adb -s $selected.Serial reverse tcp:8081 tcp:8081 | Out-Host
if ($LASTEXITCODE -ne 0) { throw 'Could not configure adb reverse for Metro.' }

if ($Launch) {
    & $adb -s $selected.Serial shell monkey -p com.example.medicare.rn 1 | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'APK installed but launch failed.' }
}

Write-Output "PASS RN debug APK installed on $($selected.Serial); adb reverse 8080/8081 configured."
if (-not $Launch) {
    Write-Output 'Start Metro separately with npm start, then open com.example.medicare.rn on the device.'
}
