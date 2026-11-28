param([string]$EnvFile = "")
$ErrorActionPreference = "Stop"
$backendRoot = Split-Path $PSScriptRoot -Parent
if ([string]::IsNullOrWhiteSpace($EnvFile)) { $EnvFile = Join-Path $backendRoot ".env" }
. (Join-Path $PSScriptRoot "LocalEnvironment.ps1")
Import-SkillProofEnvironment $EnvFile

if (-not (Get-Command mc -ErrorAction SilentlyContinue)) {
  throw "MinIO client 'mc' is required for fixture upload. PostgreSQL seed import does not need it."
}
$fixturePath = Join-Path $backendRoot "dataset\object_fixtures\seed"
if (-not (Test-Path $fixturePath)) { throw "Dataset fixture folder not found: $fixturePath" }
$bucket = $env:S3_BUCKET
mc alias set skillproof-local $env:S3_ENDPOINT $env:S3_ACCESS_KEY $env:S3_SECRET_KEY
if ($LASTEXITCODE -ne 0) { throw "Could not configure the MinIO client alias." }
mc mb --ignore-existing "skillproof-local/$bucket"
if ($LASTEXITCODE -ne 0) { throw "Could not ensure the MinIO bucket exists." }
mc cp --recursive $fixturePath "skillproof-local/$bucket/seed/"
if ($LASTEXITCODE -ne 0) { throw "Media fixture upload failed." }
Write-Host "Placeholder media objects uploaded. They are generic binary fixtures, not real media files."
