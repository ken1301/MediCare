[CmdletBinding()]
param(
  [switch]$SkipAndroid
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$rnRoot = Join-Path $repoRoot 'apps\mobile-rn'
$rnNodeBin = 'D:\DoAn1\tooling\node-v22.22.1-win-x64'
$rnJavaHome = 'C:\Users\Hi\.jdks\jbr-17.0.14'
$rnAndroidHome = 'C:\Users\Hi\AppData\Local\Android\Sdk'
$rnNdkHome = Join-Path $rnAndroidHome 'ndk\27.1.12297006'
$oldPath = $env:Path
$oldLocation = Get-Location
$jestCachePath = $null

function Invoke-RnStep {
  param(
    [Parameter(Mandatory = $true)] [string]$Name,
    [Parameter(Mandatory = $true)] [string]$Command,
    [Parameter(Mandatory = $false)] [string[]]$Arguments = @()
  )

  Write-Host "[RN] $Name"
  & $Command @Arguments
  if ($LASTEXITCODE -ne 0) {
    throw "RN source gate failed at '$Name' with exit code $LASTEXITCODE."
  }
}

try {
  if (-not (Test-Path -LiteralPath $rnRoot)) {
    throw "RN workspace not found: $rnRoot"
  }
  if (-not (Test-Path -LiteralPath (Join-Path $rnRoot 'node_modules'))) {
    throw 'RN dependencies are not installed. Run npm install in apps/mobile-rn first.'
  }

  $env:Path = "$rnNodeBin;$env:Path"
  Push-Location $rnRoot

  Invoke-RnStep 'Prettier' (Join-Path $rnRoot 'node_modules\.bin\prettier.cmd') @('--check', 'src', '__tests__', 'App.tsx')
  Invoke-RnStep 'TypeScript' (Join-Path $rnRoot 'node_modules\.bin\tsc.cmd') @('--noEmit')
  Invoke-RnStep 'ESLint' (Join-Path $rnRoot 'node_modules\.bin\eslint.cmd') @('.')
  Invoke-RnStep 'Accessibility static audit' 'powershell.exe' @(
    '-NoProfile',
    '-ExecutionPolicy', 'Bypass',
    '-File', (Join-Path $repoRoot 'scripts\Test-RnAccessibility.ps1')
  )
  Invoke-RnStep 'Route inventory' 'powershell.exe' @(
    '-NoProfile',
    '-ExecutionPolicy', 'Bypass',
    '-File', (Join-Path $repoRoot 'scripts\Test-RnRouteInventory.ps1')
  )
  $jestCachePath = Join-Path $rnRoot ("build\rn-source-gate\jest-cache-" + [guid]::NewGuid().ToString('N'))
  New-Item -ItemType Directory -Force -Path $jestCachePath | Out-Null
  Invoke-RnStep 'Jest' (Join-Path $rnRoot 'node_modules\.bin\jest.cmd') @(
    '--runInBand',
    '--cacheDirectory', $jestCachePath
  )
  Invoke-RnStep 'Metro' (Join-Path $rnRoot 'node_modules\.bin\react-native.cmd') @(
    'bundle',
    '--platform', 'android',
    '--dev', 'false',
    '--entry-file', 'index.js',
    '--bundle-output', 'build\rn-source-gate\index.android.bundle',
    '--assets-dest', 'build\rn-source-gate'
  )

  if (-not $SkipAndroid) {
    $env:JAVA_HOME = $rnJavaHome
    $env:ANDROID_HOME = $rnAndroidHome
    $env:ANDROID_SDK_ROOT = $rnAndroidHome
    $env:ANDROID_NDK_HOME = $rnNdkHome
    $env:ANDROID_NDK_ROOT = $rnNdkHome
    $env:GRADLE_USER_HOME = 'D:\DoAn1\tooling\medicare-gradle-home'
    $env:JAVA_TOOL_OPTIONS = '-Duser.home=D:\DoAn1\MediCare'

    Push-Location (Join-Path $rnRoot 'android')
    Invoke-RnStep 'Android lint and debug build' '.\gradlew.bat' @('lintDebug', 'assembleDebug')
    Pop-Location
  }

  Write-Host '[RN] Source gate passed.'
}
finally {
  if ($jestCachePath -and (Test-Path -LiteralPath $jestCachePath)) {
    $cacheRoot = [System.IO.Path]::GetFullPath((Join-Path $rnRoot 'build\rn-source-gate'))
    $cacheTarget = [System.IO.Path]::GetFullPath($jestCachePath)
    $cachePrefix = $cacheRoot.TrimEnd([System.IO.Path]::DirectorySeparatorChar) + [System.IO.Path]::DirectorySeparatorChar
    if (-not $cacheTarget.StartsWith($cachePrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
      throw "Refusing to remove Jest cache outside the RN source-gate build directory: $cacheTarget"
    }
    Remove-Item -LiteralPath $cacheTarget -Recurse -Force
  }
  while ((Get-Location).Path -ne $oldLocation.Path) {
    Pop-Location
  }
  $env:Path = $oldPath
}
