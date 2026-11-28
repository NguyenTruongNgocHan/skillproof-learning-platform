$ErrorActionPreference = "Stop"
$backendRoot = Split-Path $PSScriptRoot -Parent
$previousPostgresIt = $env:POSTGRES_IT_ENABLED
$env:POSTGRES_IT_ENABLED = "false"
Push-Location $backendRoot
try {
  & "$backendRoot\mvnw.cmd" clean verify
  if ($LASTEXITCODE -ne 0) { throw "Maven verify failed with exit code $LASTEXITCODE." }
} finally {
  Pop-Location
  if ($null -eq $previousPostgresIt) { Remove-Item Env:POSTGRES_IT_ENABLED -ErrorAction SilentlyContinue }
  else { $env:POSTGRES_IT_ENABLED = $previousPostgresIt }
}
