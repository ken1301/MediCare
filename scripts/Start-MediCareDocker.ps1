# Local recovery for Docker Desktop AF_UNIX startup failures on Windows.
# Preserves socket directories as quarantine; never touches settings or VHDX.
[CmdletBinding()]
param([switch]$Recover, [ValidateRange(10,300)][int]$TimeoutSeconds = 90)

$ErrorActionPreference = 'Stop'
function Test-DockerEngine {
    $probe = [System.Diagnostics.Process]::new()
    $probe.StartInfo.FileName = (Get-Command docker.exe -ErrorAction Stop).Source
    $probe.StartInfo.Arguments = 'info --format {{.ServerVersion}}'
    $probe.StartInfo.UseShellExecute = $false
    $probe.StartInfo.CreateNoWindow = $true
    $probe.StartInfo.RedirectStandardOutput = $true
    $probe.StartInfo.RedirectStandardError = $true
    try {
        [void]$probe.Start()
        $stdout = $probe.StandardOutput.ReadToEndAsync()
        $stderr = $probe.StandardError.ReadToEndAsync()
        if (-not $probe.WaitForExit(5000)) {
            $probe.Kill()
            $probe.WaitForExit()
            return $false
        }
        return ($probe.ExitCode -eq 0 -and -not [string]::IsNullOrWhiteSpace($stdout.GetAwaiter().GetResult()))
    } finally { $probe.Dispose() }
}

$recoveryLock = [Threading.Mutex]::new($false, 'Local\MediCareDockerRuntimeRepair')
$lockAcquired = $false
try {
try { $lockAcquired = $recoveryLock.WaitOne(0) }
catch [Threading.AbandonedMutexException] { $lockAcquired = $true }
if (-not $lockAcquired) { throw 'Another Docker recovery is running; no changes made.' }
if (Test-DockerEngine) {
    Write-Output 'Docker Engine is already ready; no changes made.'
    exit 0
}
$installRoot = Join-Path $env:ProgramFiles 'Docker\Docker'
$desktopExe = Join-Path $installRoot 'Docker Desktop.exe'
if (-not (Test-Path -LiteralPath $desktopExe -PathType Leaf)) { throw 'Docker Desktop executable not found.' }
$dockerProcesses = @(Get-Process -Name 'Docker Desktop','com.docker.backend','com.docker.build' -ErrorAction SilentlyContinue)
if ($Recover) {
    foreach ($process in $dockerProcesses) {
        if (-not $process.Path -or -not $process.Path.StartsWith($installRoot + '\', [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Refusing to stop an unverified Docker process.'
        }
    }
    $dockerProcesses | Stop-Process -Force
    foreach ($process in $dockerProcesses) { $process.WaitForExit(10000) | Out-Null }
    if (Get-Process -Name 'Docker Desktop','com.docker.backend','com.docker.build' -ErrorAction SilentlyContinue) {
        throw 'Docker processes remain; IPC recovery aborted.'
    }
    $localRoot = [Environment]::GetFolderPath('LocalApplicationData')
    $targets = @(
        @{ Path = (Join-Path $localRoot 'Docker\run'); Names = @('dockerEthernetVfkit','dockerInference','sailor-ingest.sock','userAnalyticsOtlpHttp.sock') },
        @{ Path = (Join-Path $localRoot 'docker-secrets-engine'); Names = @('engine.sock') }
    )
    # Validate all targets before the first mutation. Only known IPC entries qualify.
    foreach ($target in $targets) {
        if (-not (Test-Path -LiteralPath $target.Path)) { continue }
        $parent = Get-Item -LiteralPath $target.Path -Force
        if (-not $parent.PSIsContainer -or ($parent.Attributes -band [IO.FileAttributes]::ReparsePoint)) { throw 'Unexpected IPC parent type.' }
        foreach ($entry in Get-ChildItem -LiteralPath $target.Path -Force) {
            $baseName = $entry.Name -replace '\.stale$', ''
            if ($entry.PSIsContainer -or $baseName -notin $target.Names) { throw ('Unexpected IPC entry: ' + $entry.Name) }
        }
    }
    $suffix = '.quarantine-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [Guid]::NewGuid().ToString('N').Substring(0, 6)
    foreach ($target in $targets) {
        if (Test-Path -LiteralPath $target.Path) {
            $destination = $target.Path + $suffix
            Rename-Item -LiteralPath $target.Path -NewName ([IO.Path]::GetFileName($destination))
            Write-Output ('Preserved IPC files at ' + $destination)
        }
        if (Test-Path -LiteralPath $target.Path) {
            # Docker may recreate an empty/allowlisted parent between Rename-Item
            # and this check. Validate that race instead of treating it as a
            # failed quarantine; never delete or overwrite the recreated path.
            $recreated = Get-Item -LiteralPath $target.Path -Force
            if (-not $recreated.PSIsContainer -or ($recreated.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                throw 'IPC directory was recreated with an unsafe type; aborting.'
            }
            foreach ($entry in Get-ChildItem -LiteralPath $target.Path -Force) {
                $baseName = $entry.Name -replace '\.stale$', ''
                if ($entry.PSIsContainer -or $baseName -notin $target.Names) {
                    throw ('Unexpected entry in recreated IPC directory: ' + $entry.Name)
                }
            }
            Write-Output ('IPC directory was safely recreated by Docker: ' + $target.Path)
        } else {
            New-Item -ItemType Directory -Path $target.Path | Out-Null
        }
    }
} elseif ($dockerProcesses.Count -gt 0) {
    throw 'Docker is running but Engine is unavailable. Inspect its error; use -Recover only for the confirmed IPC failure.'
}
Start-Process -FilePath $desktopExe -WindowStyle Hidden
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
    if (Test-DockerEngine) { Write-Output 'Docker Engine ready.'; exit 0 }
    Start-Sleep -Seconds 2
}
throw 'Docker Engine did not become ready within the deadline; inspect the current Docker log.'
} finally {
    if ($lockAcquired) { $recoveryLock.ReleaseMutex() }
    $recoveryLock.Dispose()
}
