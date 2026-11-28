param(
  [string]$ContainerName = "skillproof-postgres",
  [string]$Database = "skillproof",
  [string]$Username = "skillproof"
)
$ErrorActionPreference = "Stop"
$backendRoot = Split-Path $PSScriptRoot -Parent
$seedFile = Join-Path $backendRoot "dataset\seed_data.sql"
if (-not (Test-Path $seedFile)) { throw "Seed SQL not found: $seedFile" }
$hasBattleSkillMarker = Select-String -Path $seedFile -SimpleMatch "-- Battle skill runtime marker: DB_DERIVED_V3" -Quiet
if (-not $hasBattleSkillMarker) {
  throw "This seed file is outdated. Replace backend\dataset\seed_data.sql with the latest V001-V027 dataset before importing."
}

$migrationVersion = docker exec $ContainerName psql -U $Username -d $Database -Atc "SELECT version FROM flyway_schema_history WHERE version = '027' AND success = TRUE LIMIT 1"
if ($LASTEXITCODE -ne 0) { throw "Cannot query Flyway history. Start the backend once so Flyway can apply V001-V027." }
if ([string]::IsNullOrWhiteSpace(($migrationVersion | Out-String).Trim())) {
  throw "Flyway V027 is not applied yet. Start the backend, wait for startup to finish, then retry."
}

docker cp $seedFile "${ContainerName}:/tmp/skillproof-seed.sql"
if ($LASTEXITCODE -ne 0) { throw "Could not copy seed SQL into PostgreSQL container." }
docker exec $ContainerName psql -v ON_ERROR_STOP=1 -U $Username -d $Database -f /tmp/skillproof-seed.sql
if ($LASTEXITCODE -ne 0) { throw "Seed import failed. PostgreSQL rolled back the seed transaction; inspect the first SQL error before retrying." }
Write-Host "Seed imported successfully into $Database."
