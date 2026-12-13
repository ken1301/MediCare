# Apply pending migrations only to the isolated RN-local synthetic database.
[CmdletBinding()]
param([ValidateRange(60,600)][int]$TimeoutSeconds = 240)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$envPath = Join-Path $root '.env.rn-local'
if (-not (Test-Path -LiteralPath $envPath -PathType Leaf)) { throw 'Initialize RN-local first.' }
$docker = (Get-Command docker.exe -ErrorAction Stop).Source
$migrationDirectory = Join-Path $root 'apps\backend\src\main\resources\db\migration'
$latestMigrationVersion = Get-ChildItem -LiteralPath $migrationDirectory -Filter 'V*__*.sql' -File |
    ForEach-Object {
        if ($_.Name -match '^V([0-9]+)__') { [int]$Matches[1] }
    } |
    Measure-Object -Maximum |
    Select-Object -ExpandProperty Maximum
if (-not $latestMigrationVersion) { throw 'No versioned database migrations were found.' }

function Get-EnvValues {
    param([string]$Path)
    $result = @{}
    foreach ($line in [IO.File]::ReadAllLines($Path)) {
        if ($line -match '^([A-Z0-9_]+)=(.*)$') { $result[$Matches[1]] = $Matches[2] }
    }
    return $result
}

function Set-EnvValues {
    param([string]$Path, [hashtable]$Values = @{}, [string[]]$Remove = @())
    $keys = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
    foreach ($key in $Values.Keys) { [void]$keys.Add($key) }
    foreach ($key in $Remove) { [void]$keys.Add($key) }
    $lines = [Collections.Generic.List[string]]::new()
    foreach ($line in [IO.File]::ReadAllLines($Path)) {
        if ($line -match '^([A-Z0-9_]+)=') {
            if ($keys.Contains($Matches[1])) { continue }
        }
        $lines.Add($line)
    }
    foreach ($key in ($Values.Keys | Sort-Object)) { $lines.Add($key + '=' + $Values[$key]) }
    [IO.File]::WriteAllLines($Path, $lines, [Text.UTF8Encoding]::new($false))
}

function Invoke-DockerQuiet {
    # Windows PowerShell 5.1 turns native stderr into terminating errors under Stop; docker writes progress there.
    param([string[]]$Arguments)
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $script:docker @Arguments *> $null } finally { $ErrorActionPreference = $previous }
}

function Invoke-LocalSql {
    param([string]$Sql)
    $start = [Diagnostics.ProcessStartInfo]::new()
    $start.FileName = $script:docker
    $start.Arguments = 'exec -i medicare-db psql -X -v ON_ERROR_STOP=1 -U medicare_user -d medicare_db'
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardInput = $true
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    $process = [Diagnostics.Process]::new()
    $process.StartInfo = $start
    try {
        [void]$process.Start()
        $outTask = $process.StandardOutput.ReadToEndAsync()
        $errTask = $process.StandardError.ReadToEndAsync()
        $process.StandardInput.WriteLine($Sql)
        $process.StandardInput.Close()
        $process.WaitForExit()
        $null = $outTask.GetAwaiter().GetResult()
        $null = $errTask.GetAwaiter().GetResult()
        if ($process.ExitCode -ne 0) { throw 'Local PostgreSQL operation failed; output suppressed.' }
    } finally { $process.Dispose() }
}

$compose = @(
    'compose', '--env-file', $envPath,
    '-f', (Join-Path $root 'infra/compose/docker-compose.yml'),
    '-f', (Join-Path $root 'infra/compose/docker-compose.local.yml'),
    '-f', (Join-Path $root 'infra/compose/docker-compose.rn-local.yml')
)
$envValues = Get-EnvValues $envPath
if ($envValues.POSTGRES_DB -ne 'medicare_db' -or $envValues.POSTGRES_USER -ne 'medicare_user' -or
    $envValues.POSTGRES_VOLUME_NAME -ne 'medicare_rn_local_postgres_demo' -or
    $envValues.REDIS_VOLUME_NAME -ne 'medicare_rn_local_redis' -or
    $envValues.MEDIA_VOLUME_NAME -ne 'medicare_rn_local_media' -or
    $envValues.APP_SEED_QA_DEMO_ENABLED -ne 'true') {
    throw 'RN-local database/fixture guards do not match; no migration attempted.'
}
# No double quotes in the Go template: Windows PowerShell 5.1 strips them from native arguments.
$mounts = & $docker inspect medicare-db --format '{{range .Mounts}}{{.Destination}}={{.Name}}{{println}}{{end}}' 2>$null
$inspectExit = $LASTEXITCODE
$actualVolume = ($mounts | Where-Object { $_ -like '/var/lib/postgresql/data=*' } | Select-Object -First 1)
if ($actualVolume) { $actualVolume = $actualVolume.Substring('/var/lib/postgresql/data='.Length).Trim() }
if ($inspectExit -ne 0 -or $actualVolume -ne 'medicare_rn_local_postgres_demo') {
    throw 'Database container is not using the dedicated RN-local PostgreSQL volume.'
}
$network = (& $docker inspect medicare-db --format '{{range $name,$n := .NetworkSettings.Networks}}{{$name}}{{end}}' 2>$null).Trim()
if ($LASTEXITCODE -ne 0 -or -not $network.StartsWith('medicare_')) { throw 'RN-local Compose network could not be verified.' }
$dbDeadline = (Get-Date).AddSeconds($TimeoutSeconds)
do {
    $dbHealth = (& $docker inspect medicare-db --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' 2>$null).Trim()
    if ($LASTEXITCODE -ne 0 -or $dbHealth -in @('unhealthy','exited','dead')) { throw 'RN-local PostgreSQL is not healthy.' }
    if ($dbHealth -eq 'healthy') { break }
    Start-Sleep -Seconds 3
} while ((Get-Date) -lt $dbDeadline)
if ($dbHealth -ne 'healthy') { throw 'Timed out waiting for RN-local PostgreSQL health.' }
$roleCount = (& $docker exec medicare-db psql -U medicare_user -d medicare_db -Atc "SELECT count(*) FROM pg_roles WHERE rolname = 'medicare_migration'" 2>$null).Trim()
if ($LASTEXITCODE -ne 0 -or $roleCount -ne '0') { throw 'Migration role exists or database is unavailable; inspect before retrying.' }

$id = [Guid]::NewGuid().ToString('N')
$containerDump = '/tmp/rn-local-' + $id + '.dump'
$backup = Join-Path ([IO.Path]::GetTempPath()) ('medicare-rn-local-' + $id + '.dump')
$migrationEnv = $null
$roleCreated = $false
$backendStopped = $false
$healthy = $false
try {
    Invoke-DockerQuiet @('exec','medicare-db','pg_dump','-U','medicare_user','-d','medicare_db','-Fc','-f',$containerDump)
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the pre-migration synthetic dump.' }
    Invoke-DockerQuiet @('cp',('medicare-db:' + $containerDump),$backup)
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $backup)) { throw 'Could not preserve a pre-migration synthetic dump.' }
    $backupBytes = [IO.File]::ReadAllBytes($backup)
    if ($backupBytes.Length -lt 5 -or [Text.Encoding]::ASCII.GetString($backupBytes, 0, 5) -ne 'PGDMP') { throw 'Pre-migration dump is not a valid PostgreSQL custom archive.' }
    Invoke-DockerQuiet @('exec','medicare-db','rm','-f',$containerDump)
    if ($LASTEXITCODE -ne 0) { throw 'Could not remove the temporary in-container dump copy.' }

    $bytes = New-Object byte[] 48
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes); $password = [Convert]::ToBase64String($bytes) }
    finally { $rng.Dispose(); [Array]::Clear($bytes, 0, $bytes.Length) }
    Invoke-LocalSql ("CREATE ROLE medicare_migration WITH LOGIN SUPERUSER PASSWORD '$password';")
    $roleCreated = $true
    # The migration container must never inherit application secrets or feature providers.
    $migrationEnv = Join-Path ([IO.Path]::GetTempPath()) ('medicare-migrate-' + $id + '.env')
    [IO.File]::WriteAllText($migrationEnv, '')
    Set-EnvValues $migrationEnv -Values @{
        AI_ENABLED = 'false'
        OCR_ENABLED = 'false'
        APP_FEATURE_AI_CHAT_ENABLED = 'false'
        APP_FEATURE_OCR_ENABLED = 'false'
        SPRING_DATASOURCE_USERNAME = 'medicare_user'
        MIGRATION_DATASOURCE_URL = 'jdbc:postgresql://medicare-db:5432/medicare_db'
        MIGRATION_DATASOURCE_USERNAME = 'medicare_migration'
        MIGRATION_DATASOURCE_PASSWORD = $password
    }
    Invoke-DockerQuiet @($compose + @('stop','medicare-backend'))
    if ($LASTEXITCODE -ne 0) { throw 'Could not stop the local backend before migration.' }
    $backendStopped = $true

    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $migrationOutput = (& $docker run --rm --network $network --env-file $migrationEnv --entrypoint java medicare-medicare-backend -jar /app/app.jar --spring.profiles.active=prod --run-database-migrations --confirm-migration-run 2>&1 | Out-String)
    $migrationExitCode = $LASTEXITCODE
    $ErrorActionPreference = $previousPreference
    if ($migrationExitCode -ne 0) {
        $secretValues = @($envValues.GetEnumerator() | Where-Object { $_.Key -match 'PASSWORD|SECRET|TOKEN|KEY' -and $_.Value } | ForEach-Object { [string]$_.Value })
        if ($password) { $secretValues += $password }
        $safeLines = @($migrationOutput -split "`r?`n" | Where-Object { $_ -match '(?i)error|exception|caused by|flyway|migration' } | Select-Object -Last 12)
        if ($safeLines.Count -gt 0) {
            foreach ($secret in $secretValues) {
                for ($index = 0; $index -lt $safeLines.Count; $index++) {
                    $safeLines[$index] = $safeLines[$index].Replace($secret, '[redacted]')
                }
            }
        }
        if ($safeLines.Count -gt 0) { Write-Output ($safeLines -join [Environment]::NewLine) }
        throw 'Migration-only run failed; the synthetic pre-migration dump will be preserved.'
    }
    $latest = (& $docker exec medicare-db psql -U medicare_user -d medicare_db -Atc "SELECT version || ':' || success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1" 2>$null).Trim()
    $expectedLatest = '{0}:true' -f $latestMigrationVersion
    if ($LASTEXITCODE -ne 0 -or $latest -ne $expectedLatest) {
        throw "The isolated database did not validate at the expected V$latestMigrationVersion migration."
    }

    Invoke-LocalSql 'REASSIGN OWNED BY medicare_migration TO medicare_user; DROP OWNED BY medicare_migration; DROP ROLE medicare_migration;'
    $roleCreated = $false
    Remove-Item -LiteralPath $migrationEnv -Force
    Invoke-DockerQuiet @($compose + @('up','-d','--no-deps','medicare-backend'))
    if ($LASTEXITCODE -ne 0) { throw 'Migrations passed, but the backend container could not be restarted.' }
    $backendStopped = $false

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $state = (& $docker inspect medicare-backend --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' 2>$null).Trim()
        if ($LASTEXITCODE -eq 0 -and $state -eq 'healthy') { $healthy = $true; break }
        if ($LASTEXITCODE -eq 0 -and $state -eq 'exited') { break }
        Start-Sleep -Seconds 3
    }
    if (-not $healthy) { throw 'Migrations passed, but backend health did not recover; the dump is preserved.' }
    Remove-Item -LiteralPath $backup -Force
    Write-Output "PASS RN-local synthetic database is at V$latestMigrationVersion; backend is healthy."
} finally {
    if ($containerDump) { Invoke-DockerQuiet @('exec','medicare-db','rm','-f',$containerDump) }
    if ($roleCreated) {
        try { Invoke-LocalSql 'REASSIGN OWNED BY medicare_migration TO medicare_user; DROP OWNED BY medicare_migration; DROP ROLE medicare_migration;' }
        catch { Write-Warning 'Temporary migration role cleanup failed; inspect the RN-local database.' }
    }
    try { if ($migrationEnv -and (Test-Path -LiteralPath $migrationEnv)) { Remove-Item -LiteralPath $migrationEnv -Force } }
    catch { Write-Warning 'Could not remove temporary migration settings from the temporary environment file.' }
    if ($backendStopped) {
        Invoke-DockerQuiet @($compose + @('up','-d','--no-deps','medicare-backend'))
        if ($LASTEXITCODE -ne 0) { Write-Warning 'Could not restart the backend container.' }
    }
    if ($healthy -and (Test-Path -LiteralPath $backup)) { Remove-Item -LiteralPath $backup -Force }
    elseif (Test-Path -LiteralPath $backup) { Write-Output ('Pre-migration synthetic dump preserved at: ' + $backup) }
}
