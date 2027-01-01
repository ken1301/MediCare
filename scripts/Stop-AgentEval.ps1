# Remove the agent eval containers and the medicare_eval database. Demo data is not touched.
[CmdletBinding()]
param()

# Docker writes notes to stderr; the exit codes below say whether something failed.
$ErrorActionPreference = 'Continue'
$names = 'medicare-backend-eval', 'medicare-ai-eval', 'medicare-eval-recorder', 'medicare-eval-redis'
$running = @(docker ps -a --format '{{.Names}}' | Where-Object { $names -contains $_ })
if ($running.Count -gt 0) {
  docker rm -f $running | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'Could not remove the eval containers.' }
}
docker exec medicare-db sh -c 'dropdb -U $POSTGRES_USER --if-exists --force medicare_eval 2>/dev/null'
if ($LASTEXITCODE -ne 0) { throw 'Could not drop medicare_eval.' }
Write-Host 'Agent eval stack removed.'
