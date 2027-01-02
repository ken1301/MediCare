# RN local runtime and Docker recovery

This is the local đồ án environment, not a cloud deployment. Legacy Android
remains the UI reference; RN-0 screenshots passed and `apps/mobile-rn` is now
the active migration workspace. Keep the legacy app available for parity and
rollback comparisons.

## Start or recover Docker

Run the repository command from the project root:

```powershell
.\scripts\Start-MediCareDocker.ps1 -Recover
```

The script probes Engine first, serializes concurrent recovery attempts, and
does nothing if healthy. When unavailable, it stops only verified Docker
Desktop processes and quarantines the two known IPC directories. It accepts
both `.sock` and `.sock.stale`: failure can occur before `.stale` exists.
Unexpected entries abort recovery. If Docker races the quarantine and recreates
an empty/allowlisted parent, the script validates and preserves that directory.
VHDX, volumes, settings and source are not deleted. This is a guarded workaround for recurring Desktop IPC failure, not
proof that the upstream AF_UNIX bug is fixed. Never run it during an unrelated
Docker outage without checking the error first.

On this host, the existing `MediCare Docker Runtime Repair` logon task calls
`D:\DoAn1\medicare-docker-startup-repair.ps1`, which delegates here. Its log is
`%LOCALAPPDATA%\Docker\medicare-startup-repair.log`. Keep this repository path
available. The task does not replace opening Docker manually later in a session;
use the command above if a manual reopen fails.

Do not delete quarantine directories blindly: Windows error 1920 can also
prevent deleting individual socket entries. Do not reset, prune or remove data
disks just to reclaim these small IPC artifacts.

## Isolated synthetic backend

Generate once. The RN-local override may resynchronize passwords only for its
synthetic `@rn-local.example.test` accounts; it never targets real-domain
accounts or the primary MediCare volumes:

```powershell
.\scripts\Initialize-RnLocal.ps1
docker compose --env-file .env.rn-local -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml -f infra/compose/docker-compose.rn-local.yml build medicare-backend
docker compose --env-file .env.rn-local -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml -f infra/compose/docker-compose.rn-local.yml up -d medicare-db medicare-redis
.\scripts\Run-RnLocalMigrations.ps1
.\scripts\Test-RnLocal.ps1
.\scripts\Test-RnLocalFeatures.ps1
```

The generated `.env.rn-local` and `.secrets/rn-local-metrics` are ignored by Git.
All passwords/tokens are random local-only values; never paste them into logs,
handoff, prompts or commits. The synthetic seed users have addresses under
`rn-local.example.test`. Local profiles are `qa,prod` (QA seed plus hardened
runtime), AI/OCR provider calls are disabled until you opt in, and SMTP credentials are blank.

Backend binds to `127.0.0.1:8080`, PostgreSQL to `127.0.0.1:5434`, Redis to
`127.0.0.1:6380`. The demo PostgreSQL volume is
`medicare_rn_local_postgres_demo`; Redis/media use the `medicare_rn_local_*`
prefix. Compose container names still match MediCare's standard stack: do not
run this concurrently with another MediCare Compose environment. Existing
non-demo volumes are not used. The earlier canonical RN-local PostgreSQL volume
is retained but excluded from this demo; initialize and migrate only the
dedicated demo volume. The local AI container is not required for this flow; see
"Turning on OCR, AI chat and the care assistant" below when you need it.

The seed accounts are synthetic demo personas: `patient@rn-local.example.test`
and `family@rn-local.example.test` (USER), `doctor@rn-local.example.test` and
`pediatric@rn-local.example.test` (DOCTOR), plus
`admin@rn-local.example.test` (ADMIN). They share the generated password stored
in the ignored `.env.rn-local` as `APP_SEED_QA_DEMO_DEFAULT_PASSWORD`. Synthetic
doctor approval audit records are explicitly labeled as demo-only and do not
represent a real credential review.

Build the backend image and start only PostgreSQL/Redis, then run
`Run-RnLocalMigrations.ps1`; it applies Flyway before starting the backend. The
guarded runner accepts only the dedicated
`medicare_rn_local_postgres_demo` volume with QA seed enabled and AI/OCR disabled.
It takes a temporary dump, applies pending Flyway migrations using a throwaway
local migration identity, removes that identity, and waits for backend health.
The dump is deleted after successful health; if recovery fails it is preserved
in the Windows temporary directory and its path is printed. The runner never
targets the primary MediCare PostgreSQL volume or a cloud database.

The auth smoke tests health, anonymous denial, USER/DOCTOR/ADMIN login/identity,
refresh rotation, replay rejection and logout refresh revocation. It prints
assertions only. It does not establish Google Sign-In, UI, or production parity.
The feature smoke is read-only: it checks the patient dashboard, family,
notifications, profile-owned medication/vaccination/growth/appointment paths,
community and patient booking paths, plus doctor booking and admin moderation
list access. It prints only pass markers and does not create or mutate records.

## Device and RN-0 gate

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8080 tcp:8080
```

After building the debug APK, the repeatable install/tunnel step is:

```powershell
.\scripts\Test-RnDevice.ps1 -Launch
```

For multiple connected devices, pass `-Serial <adb-serial>`. The script only
installs the local RN debug APK and configures reverse ports `8080`/`8081`; it
does not read or print credentials, tokens or response bodies. It resolves
`adb.exe` from `PATH` first, then the standard `ANDROID_HOME`/
`ANDROID_SDK_ROOT` locations.

For the one final closure session, start Metro in a separate terminal and run
the preparation helper after the device is authorized:

```powershell
Set-Location .\apps\mobile-rn
& '<Node 22.22.1 folder>\npm.cmd' start

# In another terminal, from the project root:
.\scripts\Prepare-RnFinalDevice.ps1 -Serial <adb-serial> -WaitSeconds 60
```

The helper waits briefly for ADB to enumerate the device, installs the already-gated debug APK, configures both reverse
ports, and places the non-sensitive `MediCare-RN-eKYC-fixture.png` in the
device Downloads folder. It does not enter any account password or select a
Google account.

To collect screenshots during the same connection, manually navigate to each
state and capture the current screen without logcat or API bodies:

```powershell
.\scripts\Capture-RnDeviceEvidence.ps1 -Serial <adb-serial> -Name 01-login
.\scripts\Capture-RnDeviceEvidence.ps1 -Serial <adb-serial> -Name 02-home
```

The script writes PNG plus non-sensitive device metadata under the ignored
`RN_RUNTIME_EVIDENCE/` directory. Use one capture per named baseline state
(auth, P0, P1/P2, Google, realtime and OCR). This is designed for one connected
device session rather than repeated reconnects.

Unlock and authorize the physical device. With this reverse tunnel the existing
debug `HOST_IP=127.0.0.1` is correct; no legacy source change is needed. The
complete patient/community reference archive is now under `RN_V2_BASELINE/`.
Compare RN renders with that archive. The latest device test record is
`docs/RN_FULL_REGRESSION_2026-12-07.md`.

For the remaining cold-start measurement, run this after the APK is installed;
it force-stops/reopens only the RN package and records timing metadata without
capturing logcat or application data:

```powershell
.\scripts\Measure-RnDeviceColdStart.ps1 -Runs 3
```

Before declaring Docker recovery accepted: test the existing task, two
stop/recovery cycles, Compose health and auth after recovery, then a real Windows
reboot/logon when the user is ready. Do not reboot an active user session
silently. RN-0 visual evidence passed on 2026-09-23; proceed to the RN-1
toolchain preflight below. Keep the archive immutable.

## RN-1 toolchain preflight (after RN-0)

RN-1 is pinned to React Native `0.87.1`, CLI `20.2.0`, Node `22.22.1` LTS and
JDK 17. On this host use the portable Node runtime at
`<Node 22.22.1 folder>` and set `JAVA_HOME` to
`C:\Users\Hi\.jdks\jbr-17.0.14`; do not use system Node `25.6.1` or PATH Java
8 for builds. RN-0 has passed. RN-1 now contains the token layer and typed
local API client; run `npm exec -- tsc --noEmit`, `npm run lint` and
`npm test -- --runInBand` from `apps/mobile-rn` before a device smoke.
The checked-in `apps/mobile-rn/.env.example` documents the build-time RN
endpoint. PowerShell can override it without creating a tracked file:

```powershell
$env:RN_API_BASE_URL='http://127.0.0.1:8080/api/v1'
$env:RN_API_TIMEOUT_MS='8000'
```

On this host Gradle must use a writable workspace cache because Java reports
an inaccessible default home:

```powershell
$env:JAVA_HOME='C:\Users\Hi\.jdks\jbr-17.0.14'
$env:Path="$env:JAVA_HOME\bin;<Node 22.22.1 folder>;$env:Path"
$env:GRADLE_USER_HOME='D:\DoAn1\tooling\medicare-gradle-home'
$repoRoot=(git rev-parse --show-toplevel).Trim()
$env:JAVA_TOOL_OPTIONS="-Duser.home=$repoRoot"
Set-Location .\apps\mobile-rn\android
.\gradlew.bat assembleDebug
```

Device-to-backend verification still requires a connected device and the
`adb reverse tcp:8080 tcp:8080` tunnel. The RN-local override can resynchronize
only its synthetic account passwords on startup, so the auth smoke is
reproducible without deleting volumes. Never use that opt-in against real
domains or the primary MediCare volumes.

### Source-only RN gate (does not require a device)

Run this gate after a source batch while the phone is unavailable:

```powershell
# Run from the project root.
.\scripts\Test-RnSource.ps1
```

To skip the host Android lint/build while iterating on JavaScript only, use
`.\scripts\Test-RnSource.ps1 -SkipAndroid`.

The 2026-09-27 source gate script passed with the accessibility static audit
(122 Pressable and 23 TextInput controls across RN screens/components/ui), Jest
`81/81` across 22 suites, a successful Metro bundle, `lintDebug` and
`assembleDebug`. This proves source/build integrity
only; it does not substitute for visual, Google, camera, picker, WebSocket or
physical back-button evidence.
The App root regression tests also cover onboarding, login, profile setup,
admin isolation and the authenticated main shell.

Metro may report a stale cache deserialization warning and fall back to a full
crawl; this is non-fatal when the gate still writes the bundle and ends with
`[RN] Source gate passed.`

## RN-2 Google Sign-In configuration

RN uses application ID `com.example.medicare.rn`, intentionally separate from
the legacy `com.example.medicare` package. The current local debug keystore
fingerprint is:

```text
SHA-1  5E:8F:16:06:2E:A3:CD:2C:4A:0D:54:78:76:BA:A6:F3:8C:AB:F6:25
SHA-256 FA:C6:17:45:DC:09:03:78:6F:B9:ED:E6:2A:96:2B:39:9F:73:48:F0:BB:6F:89:9B:83:32:66:75:91:03:3B:9C
```

That package/SHA-1 pair was registered as an Android OAuth client in the same
Google project as the backend web client on 2026-09-26. Provider cancellation
and online sign-in then passed on the physical debug device; provider-offline
handling remains an open UAT row. The previously supplied SHA-1 for
`com.example.medicare` is for the legacy package and does not authorize the RN
package. `RN_GOOGLE_WEB_CLIENT_ID` is a public client ID only; do not place a
Google client secret, refresh credential or service-account key in the app.
The debug keystore is intentionally ignored and never committed. After a clone
on another machine, read that machine's fingerprint instead of copying a
private key:

```powershell
keytool -list -v -keystore android/app/debug.keystore -alias androiddebugkey `
  -storepass android -keypass android
```

Register the resulting SHA-1 for that machine's debug OAuth client.
Google provider connectivity and Google Play Services are required for the
real sign-in smoke. The local backend remains reachable through the same
reverse tunnel after Google returns the ID token.

GitHub Actions creates a new, disposable debug keystore for its Android debug
build; that key is only for CI and is never committed or used for OAuth or
release signing. Release variants use a project-owned keystore only when all of
these environment variables are set: `MEDICARE_ANDROID_RELEASE_STORE_FILE`,
`MEDICARE_ANDROID_RELEASE_STORE_PASSWORD`, `MEDICARE_ANDROID_RELEASE_KEY_ALIAS`,
and `MEDICARE_ANDROID_RELEASE_KEY_PASSWORD`. The file variable must point to an
existing keystore file. With no release signing values, Gradle leaves release
variants unsigned; partial configuration or a missing file fails the build.
Never use the public Android debug key for a user release. Secure custody and
rotation of the actual release key remain release-owner responsibilities.

The Google success capture contains a real test identity and remains under the
ignored `RN_RUNTIME_EVIDENCE/` directory. Do not commit or publish that evidence.

RN eKYC follows the legacy role flow: a USER opens `Xác thực bác sĩ` from
Profile, chooses an image certificate, submits the metadata, and becomes a
pending applicant; an ADMIN then approves or rejects the request. A DOCTOR
already has the approved role and does not see the applicant action. The
implementation uses the native document picker and
`/media/upload?category=doctor-verifications`; physical picker/upload and
admin approval still require one connected-device closure run.

For the final local device run, combine the RN-local compose override with the
optional closure fixtures. It adds one newest ACTIVE `ONLINE_CHAT` booking for
the patient fixture and 120 synthetic notifications for the Notifications
`FlatList`; the fixture is disabled by default outside
`docker-compose.rn-local.yml` and contains no production data.

## Turning on OCR, AI chat and the care assistant

All three are off after `Initialize-RnLocal.ps1`. Use simulated data only, and
run `Run-RnLocalMigrations.ps1` before turning them on: the runner expects AI
and OCR to be off.

1. Set these in the ignored `.env.rn-local`. Never commit or print the key.

   | Variable | Value | Needed for |
   | --- | --- | --- |
   | `APP_FEATURE_OCR_ENABLED`, `OCR_ENABLED` | `true` | AI splitting of prescription text (optional; the phone reads and splits without it) |
   | `AI_ENABLED`, `APP_FEATURE_AI_CHAT_ENABLED`, `AI_CHAT_V2_COMPATIBLE`, `AI_CHAT_DISCLOSURES_APPROVED` | `true` | AI chat |
   | `APP_FEATURE_CARE_AGENT_ENABLED` | `true` | Care assistant, on top of the AI chat row |
   | `AI_API_KEY` | your own key | Every AI call; calls are paid |
   | `AI_MODEL_CHAT`, `AI_MODEL_OCR` | `gpt-6-luna` | The model that was measured |
   | `AI_CHAT_PROVIDER`, `AI_CHAT_REGION`, `AI_CHAT_RETENTION`, `AI_CHAT_PRIVACY_POLICY_URL` | what the consent screen must say | AI chat and care assistant |
   | `AI_REQUIRE_ZERO_RETENTION` | `false`, simulated data only | An OpenAI project without verified Zero Data Retention |

2. Build and start the two services (`$rnCompose` is the array from the README):

   ```powershell
   docker compose @rnCompose build medicare-backend medicare-ai
   docker compose @rnCompose up -d medicare-backend medicare-ai
   ```

3. Fetch the OCR models with `git lfs pull`, then build the app once with
   `npm run android`. They are packed into the APK, so reloading Metro is not
   enough.

4. Start the session with the matching app flags:

   ```powershell
   .\scripts\Start-RnQaSession.ps1 -EnableOcr -EnableAiChat -EnableCareAgent
   ```

   The script does not start `medicare-ai`; check it with
   `docker ps --filter name=medicare-ai`. If Metro was already running with
   other flags, stop it first and start it once with `npm start -- --reset-cache`,
   because Babel caches the flag values.

In a debug build, a blue "Fast Refresh disconnected" bar can cover the screen
header, including Back. Press Dismiss first; it is not part of the app.
