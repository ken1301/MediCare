# MediCare React Native V2

React Native CLI + TypeScript client for the MediCare local-first migration.
The legacy Android client in `../android-legacy` remains the parity baseline and
rollback path during this phase.

## Local prerequisites

- Windows with Android SDK/platform tools available.
- Node `22.22.1` portable runtime used by the project scripts.
- JDK `17` (the local validated JDK is documented in `RN_LOCAL_RUNBOOK.md`).
- Docker Desktop running the MediCare backend, PostgreSQL and Redis fixture.

Do not commit `.env`, keystores, tokens, passwords or provider secrets. Start
from `.env.example`; the default local API endpoint is suitable for the
Docker/reverse-port workflow described in the runbook.

## Source-only verification

From the repository root:

```powershell
Set-Location D:\DoAn1\MediCare
.\scripts\Test-RnSource.ps1 -SkipAndroid
```

This checks formatting, TypeScript, ESLint, accessibility labels, Jest and a
Metro Android bundle without requiring an emulator or physical device.

The host-authorized build gate additionally runs Android lint and assembles the
debug APK:

```powershell
.\scripts\Test-RnSource.ps1
```

## Local backend smoke

Start the Docker fixture with the repository runbook, then run the read-only
checks:

```powershell
.\scripts\Test-RnLocal.ps1
.\scripts\Test-RnLocalFeatures.ps1
```

These scripts use synthetic `@rn-local.example.test` personas and do not reset
Docker volumes or print response bodies, credentials or tokens.

## Device run

When an authorized Android target is available, use the one-session helper
from the repository root:

```powershell
.\scripts\Test-RnDevice.ps1
```

It installs the local debug APK, configures reverse ports `8080` and `8081`,
and launches `com.example.medicare.rn`. Follow
`RN_DEVICE_UAT_CHECKLIST.md` for auth, role routing, P0 visual parity,
WebSocket, Google Sign-In and hardware Back evidence. OCR remains source-only
and disabled during the separate AI/OCR development phase. Use
`Capture-RnDeviceEvidence.ps1` only after manually preparing a named UI state;
the captured directory is ignored and contains no logcat or API bodies.

## Google Sign-In

RN intentionally uses package `com.example.medicare.rn`, separate from the
legacy `com.example.medicare` package. Register the RN debug SHA-1 from the
local keystore in the active Google/Firebase project; never place a client
secret in this app. Provider connectivity and device smoke are separate gates
from the local backend tests.

## Project references

- Repository-level local procedure: `../../RN_LOCAL_RUNBOOK.md`
- Device acceptance matrix: `../../RN_DEVICE_UAT_CHECKLIST.md`
- Baseline and parity contract: `../../RN_V2_PARITY_BASELINE.md`
- Current execution status: `../../PROJECT_EXECUTION_CHECKLIST.md`
