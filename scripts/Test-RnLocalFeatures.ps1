# Synthetic read-only RN feature smoke. Never prints passwords, tokens or API bodies.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$configPath = Join-Path $root '.env.rn-local'
if (-not (Test-Path -LiteralPath $configPath)) {
    throw 'Initialize the isolated RN local fixture first.'
}

$passwordLine = Get-Content -LiteralPath $configPath |
    Where-Object { $_ -match '^APP_SEED_QA_DEMO_DEFAULT_PASSWORD=' }
if (@($passwordLine).Count -ne 1) {
    throw 'Expected one synthetic QA password setting.'
}
$password = $passwordLine.Substring($passwordLine.IndexOf('=') + 1)
if ([string]::IsNullOrWhiteSpace($password)) {
    throw 'Synthetic QA password is empty.'
}

$base = 'http://127.0.0.1:8080/api/v1'

function Invoke-LocalGet(
    [string]$path,
    [string]$token,
    [string[]]$acceptedStatuses = @('200')
) {
    try {
        $response = Invoke-WebRequest `
            -Uri ($base + $path) `
            -Headers @{ Authorization = 'Bearer ' + $token } `
            -Method Get `
            -UseBasicParsing `
            -TimeoutSec 20
        $status = ([int]$response.StatusCode).ToString()
        if ($acceptedStatuses -notcontains $status) {
            throw 'Unexpected status.'
        }
        return ($response.Content | ConvertFrom-Json).data
    } catch {
        $status = 'transport'
        if ($_.Exception.Response) {
            $status = ([int]$_.Exception.Response.StatusCode).ToString()
            if ($acceptedStatuses -contains $status) {
                return $null
            }
        }
        throw ('GET ' + $path + ' failed with HTTP ' + $status + '; response intentionally omitted.')
    }
}

function Get-LocalLogin([string]$email) {
    try {
        return (
            Invoke-RestMethod `
                -Uri ($base + '/auth/login') `
                -Method Post `
                -ContentType 'application/json' `
                -Body (@{ email = $email; password = $password } |
                    ConvertTo-Json -Compress)
        ).data
    } catch {
        throw ('Login failed for ' + $email)
    }
}

try {
    $patient = Get-LocalLogin 'patient@rn-local.example.test'
    $null = Invoke-LocalGet '/auth/me' $patient.accessToken
    $profile = Invoke-LocalGet '/health-profiles/me' $patient.accessToken @('200', '404')
    $null = Invoke-LocalGet '/dashboard/today' $patient.accessToken
    $null = Invoke-LocalGet '/families/my-list' $patient.accessToken
    $null = Invoke-LocalGet '/notifications?page=0&size=20' $patient.accessToken
    $null = Invoke-LocalGet '/notifications/unread-count' $patient.accessToken
    $null = Invoke-LocalGet '/communities/v2/my?page=0&size=30' $patient.accessToken
    $null = Invoke-LocalGet '/communities/v2/discover?page=0&size=30' $patient.accessToken
    $null = Invoke-LocalGet '/bookings/patient/v2?page=0&size=30' $patient.accessToken

    if ($profile -and $profile.id) {
        $profileId = [int]$profile.id
        $null = Invoke-LocalGet "/health-profiles/$profileId/medications?page=0&size=30" $patient.accessToken
        $null = Invoke-LocalGet "/health-profiles/$profileId/vaccinations/v2?page=0&size=50" $patient.accessToken
        $null = Invoke-LocalGet "/health-profiles/$profileId/growth-records?page=0&size=50" $patient.accessToken
        $null = Invoke-LocalGet "/health-profiles/$profileId/growth-chart/v2?page=0&size=100" $patient.accessToken
        $null = Invoke-LocalGet "/health-profiles/$profileId/appointments/v2?page=0&size=50" $patient.accessToken
        Write-Output ('PASS patient read-only feature smoke profileId=' + $profileId)
    } else {
        Write-Output 'PASS patient read-only feature smoke without health profile'
    }

    $doctor = Get-LocalLogin 'doctor@rn-local.example.test'
    $null = Invoke-LocalGet '/bookings/doctor/v2?page=0&size=30' $doctor.accessToken
    $null = Invoke-LocalGet '/bookings/doctors/v2?page=0&size=30' $doctor.accessToken
    Write-Output 'PASS doctor read-only booking smoke'

    $admin = Get-LocalLogin 'admin@rn-local.example.test'
    $null = Invoke-LocalGet '/admin/reports/v2?status=PENDING&page=0&size=30' $admin.accessToken
    Write-Output 'PASS admin read-only moderation smoke'
} finally {
    $password = $null
    $passwordLine = $null
    $patient = $null
    $doctor = $null
    $admin = $null
}
