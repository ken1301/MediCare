# Start the throw-away agent eval stack: a copy of the demo database plus its own
# backend, AI service and call recorder. The demo database is only read.
# Scripted mode never calls OpenAI. Live mode costs money.
[CmdletBinding()]
param(
  [ValidateSet('Scripted', 'Live')]
  [string]$Mode = 'Scripted',
  # Empty: the model the app itself uses. A new model needs its price in evals/agent/recorder.py.
  [string]$Model = '',
  [switch]$IHavePermission
)

$ErrorActionPreference = 'Stop'
if ($Mode -eq 'Live' -and -not $IHavePermission) {
  throw 'Live mode calls OpenAI and costs money. Ask the project owner, then add -IHavePermission.'
}
Set-Location (Split-Path $PSScriptRoot -Parent)

function Invoke-Checked([string]$What, [scriptblock]$Command) {
  # Docker writes progress to stderr; only the exit code says whether it failed.
  $ErrorActionPreference = 'Continue'
  & $Command | Out-Host
  if ($LASTEXITCODE -ne 0) { throw "$What failed." }
}

& "$PSScriptRoot\Stop-AgentEval.ps1"

Invoke-Checked 'Copying the database' {
  docker exec medicare-db sh -c 'set -e; createdb -U $POSTGRES_USER medicare_eval; pg_dump -U $POSTGRES_USER -f /tmp/medicare_eval.sql $POSTGRES_DB; psql -U $POSTGRES_USER -d medicare_eval -q -o /dev/null -v ON_ERROR_STOP=1 -f /tmp/medicare_eval.sql; rm /tmp/medicare_eval.sql'
}
Invoke-Checked 'Copying the fixture' { docker cp -q evals/agent/fixture.sql medicare-db:/tmp/agent_fixture.sql }
Invoke-Checked 'Loading the fixture' {
  docker exec medicare-db sh -c 'psql -U $POSTGRES_USER -d medicare_eval -q -f /tmp/agent_fixture.sql && rm /tmp/agent_fixture.sql'
}

New-Item -ItemType Directory -Force evals/reports/raw/agent-live | Out-Null
# Every start has its own log and so its own spending cap; earlier logs are kept.
if (Test-Path evals/reports/raw/agent-live/calls.jsonl) {
  Move-Item evals/reports/raw/agent-live/calls.jsonl "evals/reports/raw/agent-live/calls-$(Get-Date -Format yyyyMMdd-HHmmss).jsonl"
}
$env:AGENT_EVAL_MODE = $Mode.ToLowerInvariant()
$env:AGENT_EVAL_MODEL = $Model
$savedKey = $env:AI_API_KEY
# A scripted run must not even hold the real key.
if ($Mode -eq 'Scripted') { $env:AI_API_KEY = 'fake' }
try {
  Invoke-Checked 'Starting the eval stack' {
    docker compose -p medicare --env-file .env.rn-local `
      -f infra/compose/docker-compose.yml -f infra/compose/docker-compose.local.yml `
      -f infra/compose/docker-compose.rn-local.yml -f infra/compose/docker-compose.agent-eval.yml `
      up -d --no-build --no-deps --force-recreate medicare-eval-redis medicare-eval-recorder medicare-ai-eval medicare-backend-eval
  }
} finally {
  $env:AI_API_KEY = $savedKey
  Remove-Item Env:AGENT_EVAL_MODE
  Remove-Item Env:AGENT_EVAL_MODEL -ErrorAction SilentlyContinue
}

$readiness = 'http://127.0.0.1:8090/api/v1/actuator/health/readiness'
$deadline = (Get-Date).AddSeconds(120)
do {
  Start-Sleep -Seconds 2
  if ((docker inspect -f '{{.State.Running}}' medicare-backend-eval) -ne 'true') {
    throw 'The eval backend stopped while starting. See: docker logs medicare-backend-eval'
  }
  try { $ready = (Invoke-RestMethod -Uri $readiness -TimeoutSec 5).status -eq 'UP' } catch { $ready = $false }
} while (-not $ready -and (Get-Date) -lt $deadline)
if (-not $ready) { throw 'The eval backend is not UP. See: docker logs medicare-backend-eval' }
Write-Host "Agent eval stack is UP in $Mode mode on port 8090."
