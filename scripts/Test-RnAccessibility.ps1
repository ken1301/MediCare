# Static accessibility contract for RN screens.
[CmdletBinding()]
param(
    [string]$SourceRoot
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($SourceRoot)) {
    $SourceRoot = Join-Path (Split-Path $PSScriptRoot -Parent) 'apps\mobile-rn\src'
}
if (-not (Test-Path -LiteralPath $SourceRoot)) {
    throw "RN source directory not found: $SourceRoot"
}

function Get-JsxOpeningTag {
    param(
        [string[]]$Lines,
        [int]$Start
    )

    $parts = [Collections.Generic.List[string]]::new()
    $parts.Add($Lines[$Start])
    for ($index = $Start + 1; $index -lt [Math]::Min($Start + 48, $Lines.Count); $index++) {
        $parts.Add($Lines[$index])
        if ($Lines[$index] -match '^\s*(?:>|/>)\s*$') {
            return ($parts -join "`n")
        }
    }
    return ($parts -join "`n")
}

$problems = [Collections.Generic.List[string]]::new()
$pressableCount = 0
$inputCount = 0
$nativeRoleFile = Join-Path (Split-Path $SourceRoot -Parent) 'node_modules\react-native\ReactAndroid\src\main\java\com\facebook\react\uimanager\ReactAccessibilityDelegate.kt'
if (-not (Test-Path -LiteralPath $nativeRoleFile)) {
    throw "React Native Android accessibility role source not found: $nativeRoleFile"
}
$nativeRoleSource = Get-Content -LiteralPath $nativeRoleFile -Raw
$roleEnum = [regex]::Match($nativeRoleSource, '(?s)public enum class AccessibilityRole\s*\{(?<roles>.*?)\s*;\s*public companion object')
if (-not $roleEnum.Success) {
    throw 'Could not read supported Android accessibility roles from the installed React Native version.'
}
$supportedRoles = @($roleEnum.Groups['roles'].Value -split ',' | ForEach-Object { $_.Trim().ToLowerInvariant() })
$scanRoots = @('screens', 'components', 'ui') |
    ForEach-Object { Join-Path $SourceRoot $_ } |
    Where-Object { Test-Path -LiteralPath $_ }
foreach ($file in Get-ChildItem -LiteralPath $scanRoots -Filter '*.tsx' -File -Recurse) {
    $lines = Get-Content -LiteralPath $file.FullName
    for ($lineNumber = 0; $lineNumber -lt $lines.Count; $lineNumber++) {
        if ($lines[$lineNumber] -match 'accessibilityRole\s*=\s*"([^"]+)"') {
            $role = $Matches[1].ToLowerInvariant()
            if ($role -notin $supportedRoles) {
                $problems.Add("$($file.Name):$($lineNumber + 1) Android does not support accessibilityRole '$role'")
            }
        }
        if ($lines[$lineNumber] -match '<Pressable\b') {
            $pressableCount++
            $tag = Get-JsxOpeningTag -Lines $lines -Start $lineNumber
            if ($tag -notmatch 'accessibilityLabel\s*=') {
                $problems.Add("$($file.Name):$($lineNumber + 1) Pressable is missing accessibilityLabel")
            }
            if ($tag -notmatch 'accessibilityRole\s*=') {
                $problems.Add("$($file.Name):$($lineNumber + 1) Pressable is missing accessibilityRole")
            }
        }
        if ($lines[$lineNumber] -match '<TextInput\b') {
            $inputCount++
            $tag = Get-JsxOpeningTag -Lines $lines -Start $lineNumber
            if ($tag -notmatch 'accessibilityLabel\s*=') {
                $problems.Add("$($file.Name):$($lineNumber + 1) TextInput is missing accessibilityLabel")
            }
        }
    }
}

if ($problems.Count -gt 0) {
    $problems | ForEach-Object { Write-Error $_ }
    throw "RN accessibility static audit failed with $($problems.Count) issue(s)."
}

Write-Output "PASS RN accessibility static audit: $pressableCount Pressable and $inputCount TextInput controls checked."
