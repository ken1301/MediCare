# Generate isolated, ignored local QA configuration without printing credentials.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$envFile = Join-Path $root '.env.rn-local'
$secretFile = Join-Path $root '.secrets\rn-local-metrics'
if (Test-Path -LiteralPath $envFile) { throw '.env.rn-local already exists; inspect before reinitializing.' }
if (Test-Path -LiteralPath $secretFile) { throw 'RN metrics token already exists; inspect before reinitializing.' }
function New-LocalSecret {
    $bytes = New-Object byte[] 48
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes); return [Convert]::ToBase64String($bytes) }
    finally { $rng.Dispose() }
}
$values = @{
    SPRING_PROFILES_ACTIVE='qa,prod'; BACKEND_PORT='127.0.0.1:8080'
    POSTGRES_PASSWORD=(New-LocalSecret); REDIS_PASSWORD=(New-LocalSecret)
    JWT_SECRET=(New-LocalSecret); AI_SERVICE_TOKEN=(New-LocalSecret)
    POSTGRES_VOLUME_NAME='medicare_rn_local_postgres_demo'; REDIS_VOLUME_NAME='medicare_rn_local_redis'
    MEDIA_VOLUME_NAME='medicare_rn_local_media'
    SPRING_DATASOURCE_URL=''; SPRING_DATASOURCE_USERNAME=''; SPRING_DATASOURCE_PASSWORD=''
    AI_ENABLED='false'; OCR_ENABLED='false'; AI_API_KEY=''
    APP_FEATURE_AI_CHAT_ENABLED='false'; APP_FEATURE_OCR_ENABLED='false'
    MAIL_USERNAME=''; MAIL_PASSWORD=''; APP_SEED_QA_DEMO_ENABLED='true'
    APP_SEED_QA_DEMO_RESET_SYNTHETIC_PASSWORDS='true'
    APP_SEED_QA_DEMO_DEFAULT_PASSWORD=(New-LocalSecret)
    METRICS_SCRAPE_TOKEN_FILE='../../.secrets/rn-local-metrics'
    POSTGRES_HOST_PORT='127.0.0.1:5434'; REDIS_HOST_PORT='127.0.0.1:6380'
}
$lines = [Collections.Generic.List[string]]::new()
foreach ($line in Get-Content (Join-Path $root '.env.example')) {
    if ($line -match '^([A-Z0-9_]+)=') {
        $key=$Matches[1]
        if ($values.ContainsKey($key)) { $lines.Add($key+'='+$values[$key]); $values.Remove($key); continue }
    }
    $lines.Add($line)
}
foreach ($key in ($values.Keys | Sort-Object)) { $lines.Add($key+'='+$values[$key]) }
New-Item -ItemType Directory -Force -Path (Split-Path $secretFile -Parent) | Out-Null
[IO.File]::WriteAllText($secretFile,(New-LocalSecret),[Text.UTF8Encoding]::new($false))
[IO.File]::WriteAllLines($envFile,$lines,[Text.UTF8Encoding]::new($false))
Write-Output 'Generated .env.rn-local and .secrets/rn-local-metrics; credentials not printed.'
