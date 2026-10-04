# Validate that App.tsx owns the complete RN route/screen inventory.
# This is a structural source check; it does not claim device or visual parity.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
$rnRoot = Join-Path $repoRoot 'apps\mobile-rn'
$appPath = Join-Path $rnRoot 'App.tsx'
$screenRoot = Join-Path $rnRoot 'src\screens'

$requiredScreens = @(
  'OnboardingScreen', 'LoginScreen', 'RegisterScreen', 'ForgotPasswordScreen',
  'ProfileSetupScreen', 'AdminLandingScreen', 'HomeScreen', 'FamilyScreen',
  'ProfileScreen', 'NotificationScreen', 'MedicationScreen', 'OcrScreen',
  'MedicalProfileScreen', 'VaccinationScreen', 'GrowthScreen',
  'AppointmentScreen', 'BookingScreen', 'ConsultationScreen',
  'CommunityScreen', 'GroupChatScreen', 'FamilyChatScreen',
  'DoctorVerificationScreen', 'AdminModerationScreen'
)

if (-not (Test-Path -LiteralPath $appPath)) {
  throw "RN app entrypoint not found: $appPath"
}
if (-not (Test-Path -LiteralPath $screenRoot)) {
  throw "RN screen directory not found: $screenRoot"
}

$appSource = Get-Content -LiteralPath $appPath -Raw
$missingFiles = @()
$missingImports = @()
foreach ($screen in $requiredScreens) {
  $screenPath = Join-Path $screenRoot ($screen + '.tsx')
  if (-not (Test-Path -LiteralPath $screenPath)) {
    $missingFiles += $screen
  }
  $escaped = [regex]::Escape($screen)
  $importPattern = "import\s+\{\s*$escaped\s*\}\s+from\s+'\.\/src\/screens\/$escaped'"
  if ($appSource -notmatch $importPattern) {
    $missingImports += $screen
  }
}

$placeholderFiles = @(Get-ChildItem -LiteralPath $screenRoot -File -ErrorAction SilentlyContinue |
  Where-Object { $_.Name -match '^PlaceholderScreen\.' })
$placeholderReferences = Select-String -LiteralPath $appPath -Pattern 'PlaceholderScreen' -SimpleMatch

if ($missingFiles.Count -or $missingImports.Count -or $placeholderFiles.Count -or $placeholderReferences) {
  if ($missingFiles.Count) { Write-Output ('Missing screen files: ' + ($missingFiles -join ', ')) }
  if ($missingImports.Count) { Write-Output ('Missing App.tsx imports: ' + ($missingImports -join ', ')) }
  if ($placeholderFiles.Count) { Write-Output 'Placeholder screen files are not allowed in the active RN screen inventory.' }
  if ($placeholderReferences) { Write-Output 'App.tsx must not route to PlaceholderScreen.' }
  exit 1
}

Write-Output "PASS RN route inventory: $($requiredScreens.Count) screen modules imported by App.tsx"
