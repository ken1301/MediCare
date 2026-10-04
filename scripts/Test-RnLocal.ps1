# Synthetic local-only auth smoke. Never prints passwords, tokens or API bodies.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$configPath = Join-Path $root '.env.rn-local'
if (-not (Test-Path -LiteralPath $configPath)) { throw 'Initialize the isolated RN local fixture first.' }
$passwordLine = Get-Content -LiteralPath $configPath | Where-Object { $_ -match '^APP_SEED_QA_DEMO_DEFAULT_PASSWORD=' }
if (@($passwordLine).Count -ne 1) { throw 'Expected one synthetic QA password setting.' }
$password = $passwordLine.Substring($passwordLine.IndexOf('=') + 1)
if ([string]::IsNullOrWhiteSpace($password)) { throw 'Synthetic QA password is empty.' }
$base = 'http://127.0.0.1:8080/api/v1'
function Invoke-LocalApi($Method, $Path, $Body = $null, $Token = $null, [int[]]$ExpectedErrors = @()) {
    $arguments = @{ Uri=$base+$Path; Method=$Method; TimeoutSec=20; ErrorAction='Stop' }
    if ($null -ne $Body) { $arguments.Body = ($Body | ConvertTo-Json -Compress); $arguments.ContentType='application/json' }
    if ($Token) { $arguments.Headers=@{Authorization='Bearer '+$Token} }
    try { $response = Invoke-RestMethod @arguments }
    catch {
        $status = 0
        if ($_.Exception.Response) { $status = [int]$_.Exception.Response.StatusCode }
        if ($ExpectedErrors -contains $status) { return }
        throw ('Local smoke failed: {0} {1}, HTTP {2}; response intentionally omitted.' -f $Method,$Path,$status)
    }
    if ($ExpectedErrors.Count -gt 0) { throw ('Expected rejection for ' + $Path) }
    return $response
}
try {
    $health = Invoke-LocalApi GET '/actuator/health'
    if ($health.status -ne 'UP') { throw 'Backend health is not UP.' }
    Write-Output 'PASS backend health'
    Invoke-LocalApi GET '/auth/me' -ExpectedErrors @(401,403)
    Write-Output 'PASS anonymous /auth/me rejected'
    foreach ($persona in @(
        @{Email='patient@rn-local.example.test'; Role='USER'},
        @{Email='doctor@rn-local.example.test'; Role='DOCTOR'},
        @{Email='admin@rn-local.example.test'; Role='ADMIN'}
    )) {
        $login = (Invoke-LocalApi POST '/auth/login' @{email=$persona.Email; password=$password}).data
        if (-not $login.accessToken -or -not $login.refreshToken -or $login.user.role -ne $persona.Role) { throw 'Login contract/role mismatch.' }
        $me = (Invoke-LocalApi GET '/auth/me' -Token $login.accessToken).data
        if ($me.email -ne $persona.Email -or $me.role -ne $persona.Role) { throw 'Identity contract mismatch.' }
        $renewed = (Invoke-LocalApi POST '/auth/refresh' @{refreshToken=$login.refreshToken}).data
        if (-not $renewed.accessToken -or -not $renewed.refreshToken -or $renewed.refreshToken -eq $login.refreshToken) { throw 'Refresh rotation failed.' }
        # Existing backend contract: replay returns 400 and revokes all refresh sessions.
        Invoke-LocalApi POST '/auth/refresh' @{refreshToken=$login.refreshToken} -ExpectedErrors @(400)
        Invoke-LocalApi POST '/auth/refresh' @{refreshToken=$renewed.refreshToken} -ExpectedErrors @(400)
        $fresh = (Invoke-LocalApi POST '/auth/login' @{email=$persona.Email; password=$password}).data
        if (-not $fresh.refreshToken) { throw 'Fresh login after replay failed.' }
        $null = Invoke-LocalApi POST '/auth/logout' @{refreshToken=$fresh.refreshToken}
        Invoke-LocalApi POST '/auth/refresh' @{refreshToken=$fresh.refreshToken} -ExpectedErrors @(400)
        Write-Output ('PASS ' + $persona.Role + ' login / me / rotation / replay-wide revocation / fresh login / logout revocation')
    }
} finally {
    $password = $null; $passwordLine = $null; $login = $null; $renewed = $null; $fresh = $null
}
