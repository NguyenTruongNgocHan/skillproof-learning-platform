param([string]$EnvFile = "")
$ErrorActionPreference = "Stop"
$backendRoot = Split-Path $PSScriptRoot -Parent
if ([string]::IsNullOrWhiteSpace($EnvFile)) { $EnvFile = Join-Path $backendRoot ".env" }
. (Join-Path $PSScriptRoot "LocalEnvironment.ps1")
Import-SkillProofEnvironment $EnvFile

if ([string]::IsNullOrWhiteSpace($env:DB_URL) -or [string]::IsNullOrWhiteSpace($env:DB_USERNAME) -or [string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
  throw "Set DB_URL, DB_USERNAME, and DB_PASSWORD in the backend .env first."
}
$env:POSTGRES_IT_ENABLED = "true"
$env:TEST_DATABASE_URL = $env:DB_URL
$env:TEST_DATABASE_USER = $env:DB_USERNAME
$env:TEST_DATABASE_PASSWORD = $env:DB_PASSWORD

Push-Location $backendRoot
try {
  & "$backendRoot\mvnw.cmd" -Dtest=ApiContractIntegrationTest,PostgreSqlSchemaIntegrationTest test
  if ($LASTEXITCODE -ne 0) { throw "API/PostgreSQL integration tests failed with exit code $LASTEXITCODE." }
} finally {
  Pop-Location
}
