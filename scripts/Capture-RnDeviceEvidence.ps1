# Capture one current RN device screen and non-sensitive device metadata.
# Use once per manually prepared UI state during a single connected session.
[CmdletBinding()]
param(
    [string]$Serial,
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$')]
    [string]$Name,
    [string]$OutputDir
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if ([string]::IsNullOrWhiteSpace($OutputDir)) {
    $OutputDir = Join-Path $root 'RN_RUNTIME_EVIDENCE'
}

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
$adb = $adbCandidates | Select-Object -Unique |
    Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $adb) {
    throw 'adb.exe was not found. Set ANDROID_HOME or install Android SDK platform-tools.'
}

$deviceLines = @(& $adb devices | Select-Object -Skip 1 |
    Where-Object { $_ -match '\S+\s+(device|unauthorized|offline)\s*$' })
$devices = @($deviceLines | ForEach-Object {
    $parts = $_ -split '\s+'
    [pscustomobject]@{ Serial = $parts[0]; State = $parts[1] }
})
if ($Serial) {
    $selected = $devices | Where-Object Serial -eq $Serial | Select-Object -First 1
    if (-not $selected) {
        throw "Requested device '$Serial' is not listed by adb."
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

$activityLines = @(& $adb -s $selected.Serial shell dumpsys activity activities |
    Select-String 'topResumedActivity|mResumedActivity')
if ((($activityLines | ForEach-Object { $_.ToString() }) -join ' ') -notmatch 'com\.example\.medicare\.rn/') {
    throw 'MediCare RN is not the foreground app; screenshot was not taken.'
}

New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$stem = "$stamp-$Name"
$pngPath = Join-Path $OutputDir ($stem + '.png')
$jsonPath = Join-Path $OutputDir ($stem + '.json')

$capture = Start-Process `
    -FilePath $adb `
    -ArgumentList @('-s', $selected.Serial, 'exec-out', 'screencap', '-p') `
    -RedirectStandardOutput $pngPath `
    -NoNewWindow `
    -Wait `
    -PassThru
if ($capture.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $pngPath) -or
    (Get-Item -LiteralPath $pngPath).Length -lt 8) {
    throw 'Could not capture the current device screen.'
}
$signature = [byte[]]::new(8)
$stream = [System.IO.File]::OpenRead($pngPath)
try {
    [void]$stream.Read($signature, 0, 8)
} finally {
    $stream.Dispose()
}
if ([System.BitConverter]::ToString($signature).Replace('-', '') -ne '89504E470D0A1A0A') {
    throw 'Device capture is not a valid PNG.'
}

$sdk = (& $adb -s $selected.Serial shell getprop ro.build.version.sdk).Trim()
$wmSize = (& $adb -s $selected.Serial shell wm size).Trim()
$metadata = [ordered]@{
    capturedAtUtc = (Get-Date).ToUniversalTime().ToString('o')
    serial = $selected.Serial
    package = 'com.example.medicare.rn'
    sdk = $sdk
    windowSize = $wmSize
    screenshot = (Split-Path -Leaf $pngPath)
}
$metadata | ConvertTo-Json | Set-Content -LiteralPath $jsonPath -Encoding utf8

Write-Output "PASS captured $($metadata.screenshot) for $($selected.Serial); metadata saved without logcat or API bodies."
