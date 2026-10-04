# Measure RN cold-start timings on one authorized Android target.
# This script never reads or prints credentials, tokens, logcat or API bodies.
[CmdletBinding()]
param(
    [string]$Serial,
    [ValidateRange(1, 10)]
    [int]$Runs = 3,
    [string]$OutputDir
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if ([string]::IsNullOrWhiteSpace($OutputDir)) {
    $OutputDir = Join-Path $root 'RN_RUNTIME_EVIDENCE'
}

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
if (-not $adb) { throw 'adb.exe was not found. Set ANDROID_HOME or install Android SDK platform-tools.' }

$deviceLines = @(& $adb devices | Select-Object -Skip 1 |
    Where-Object { $_ -match '\S+\s+(device|unauthorized|offline)\s*$' })
$devices = @($deviceLines | ForEach-Object {
    $parts = $_ -split '\s+'
    [pscustomobject]@{ Serial = $parts[0]; State = $parts[1] }
})
if ($Serial) {
    $selected = $devices | Where-Object Serial -eq $Serial | Select-Object -First 1
    if (-not $selected) { throw "Requested device '$Serial' is not listed by adb." }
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

try {
    $metroResponse = Invoke-WebRequest -UseBasicParsing -TimeoutSec 4 'http://127.0.0.1:8081/status'
    $metroStatus = [Text.Encoding]::UTF8.GetString([byte[]]$metroResponse.Content)
} catch {
    throw 'Metro is not reachable on 127.0.0.1:8081; start the RN bundler before measuring a debug APK.'
}
if ($metroStatus -notmatch 'packager-status:running') {
    throw 'Metro did not report packager-status:running.'
}
& $adb -s $selected.Serial reverse tcp:8080 tcp:8080 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not prepare the local API reverse tunnel.' }
& $adb -s $selected.Serial reverse tcp:8081 tcp:8081 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not prepare the Metro reverse tunnel.' }

$measurements = [Collections.Generic.List[object]]::new()
for ($run = 1; $run -le $Runs; $run++) {
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $output = @(& $adb -s $selected.Serial shell am start -S -W -n 'com.example.medicare.rn/.MainActivity' 2>&1)
    if ($LASTEXITCODE -ne 0) { throw "Cold-start measurement failed on run $run." }
    $totalLine = $output | Where-Object { $_ -match '^TotalTime:\s*\d+' } | Select-Object -First 1
    $waitLine = $output | Where-Object { $_ -match '^WaitTime:\s*\d+' } | Select-Object -First 1
    if (-not $totalLine -or -not $waitLine) { throw "Android did not return timing data on run $run." }
    $totalMs = [int](($totalLine -replace '^TotalTime:\s*', '').Trim())
    $waitMs = [int](($waitLine -replace '^WaitTime:\s*', '').Trim())

    $readyState = $null
    $windowPath = '/sdcard/rn-cold-start-window.xml'
    $deadline = (Get-Date).AddSeconds(30)
    while ((Get-Date) -lt $deadline) {
        & $adb -s $selected.Serial shell uiautomator dump $windowPath 2>$null | Out-Null
        $windowXml = (@(& $adb -s $selected.Serial shell cat $windowPath 2>$null) -join '')
        if ($windowXml -match 'Unable to load script|FATAL EXCEPTION|RedBox') {
            throw "RN cold-start run $run rendered an error screen instead of the application."
        }
        if ($windowXml -match 'package="com\.example\.medicare\.rn"' -and
            $windowXml -match '\btext="[^"]+') {
            if ($windowXml -match 'text="[^"]*(Trang chủ|Tin nhắn|Đăng nhập|Bỏ qua|Khu vực quản trị)') {
                $readyState = 'application-screen'
                break
            }
        }
        Start-Sleep -Milliseconds 350
    }
    if (-not $readyState) {
        throw "RN cold-start run $run did not expose an accessible app screen within 30 seconds."
    }
    $watch.Stop()
    $measurements.Add([pscustomobject]@{
        run = $run
        totalTimeMs = $totalMs
        waitTimeMs = $waitMs
        appReadyTimeMs = $watch.ElapsedMilliseconds
        readyState = $readyState
    })
}

$sorted = @($measurements | Sort-Object totalTimeMs)
$median = $sorted[[math]::Floor(($sorted.Count - 1) / 2)].totalTimeMs
$readySorted = @($measurements | Sort-Object appReadyTimeMs)
$readyMedian = $readySorted[[math]::Floor(($readySorted.Count - 1) / 2)].appReadyTimeMs
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$jsonPath = Join-Path $OutputDir ("$stamp-cold-start.json")
New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
[ordered]@{
    capturedAtUtc = (Get-Date).ToUniversalTime().ToString('o')
    serial = $selected.Serial
    package = 'com.example.medicare.rn'
    runs = @($measurements)
    summary = [ordered]@{
        minTotalTimeMs = ($sorted | Select-Object -First 1).totalTimeMs
        medianTotalTimeMs = $median
        maxTotalTimeMs = ($sorted | Select-Object -Last 1).totalTimeMs
        minAppReadyTimeMs = ($measurements | Measure-Object appReadyTimeMs -Minimum).Minimum
        medianAppReadyTimeMs = $readyMedian
        maxAppReadyTimeMs = ($measurements | Measure-Object appReadyTimeMs -Maximum).Maximum
    }
} | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $jsonPath -Encoding utf8

Write-Output ("PASS RN cold-start runs={0}; Activity median={1}ms, RN-ready median={2}ms; metadata={3}" -f `
    $Runs, $median, $readyMedian, (Split-Path -Leaf $jsonPath))
