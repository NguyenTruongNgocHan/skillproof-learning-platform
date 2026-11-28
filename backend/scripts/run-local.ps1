param(
  [string]$EnvFile = "",
  [switch]$AllowExternalMail
)
$ErrorActionPreference = "Stop"
$backendRoot = Split-Path $PSScriptRoot -Parent
if ([string]::IsNullOrWhiteSpace($EnvFile)) { $EnvFile = Join-Path $backendRoot ".env" }
. (Join-Path $PSScriptRoot "LocalEnvironment.ps1")
Import-SkillProofEnvironment $EnvFile -AllowExternalMail:$AllowExternalMail

Push-Location $backendRoot
try {
  & "$backendRoot\mvnw.cmd" spring-boot:run
  if ($LASTEXITCODE -ne 0) { throw "Spring Boot exited with code $LASTEXITCODE." }
} finally {
  Pop-Location
}
