function Set-ProcessEnvIfEmpty([string]$Name, [string]$Value) {
  $current = [Environment]::GetEnvironmentVariable($Name, "Process")
  if ([string]::IsNullOrWhiteSpace($current)) {
    [Environment]::SetEnvironmentVariable($Name, $Value, "Process")
  }
}

function Convert-EnvDurationToSeconds([string]$Value, [string]$Name) {
  if ($Value -match '^\d+$') { return [long]$Value }
  if ($Value -notmatch '^(\d+)(ms|s|m|h|d)$') {
    throw "$Name must be an integer or a duration such as 15m or 30d."
  }
  $amount = [long]$Matches[1]
  switch ($Matches[2]) {
    'ms' { return [long][Math]::Ceiling($amount / 1000.0) }
    's'  { return $amount }
    'm'  { return $amount * 60 }
    'h'  { return $amount * 3600 }
    'd'  { return $amount * 86400 }
  }
}

function Import-SkillProofEnvironment([string]$EnvPath, [switch]$AllowExternalMail) {
  $backendRoot = Split-Path $PSScriptRoot -Parent
  $examplePath = Join-Path $backendRoot ".env.example"
  if (-not (Test-Path $EnvPath)) {
    Copy-Item $examplePath $EnvPath
    Write-Host "Created local environment file: $EnvPath"
  }

  foreach ($line in Get-Content -LiteralPath $EnvPath) {
    if ($line -match '^\s*(?:#|$)' -or $line -notmatch '^\s*([^=\s]+)\s*=(.*)$') { continue }
    $name = $Matches[1].Trim()
    $value = $Matches[2].Trim()
    if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'")))) {
      $value = $value.Substring(1, $value.Length - 2)
    }
    [Environment]::SetEnvironmentVariable($name, $value, "Process")
  }

  # Compatibility aliases for the environment file supplied with the previous backend.
  $aliases = @{
    "MEDIA_S3_ENDPOINT" = "S3_ENDPOINT"
    "MEDIA_S3_REGION" = "S3_REGION"
    "MEDIA_S3_BUCKET" = "S3_BUCKET"
    "MEDIA_S3_ACCESS_KEY" = "S3_ACCESS_KEY"
    "MEDIA_S3_SECRET_KEY" = "S3_SECRET_KEY"
    "GOOGLE_CLIENT_ID" = "GOOGLE_OAUTH_CLIENT_ID"
    "FRONTEND_ORIGIN" = "CORS_ALLOWED_ORIGINS"
    "MAIL_STARTTLS" = "MAIL_SMTP_STARTTLS"
  }
  foreach ($oldName in $aliases.Keys) {
    $oldValue = [Environment]::GetEnvironmentVariable($oldName, "Process")
    Set-ProcessEnvIfEmpty $aliases[$oldName] $oldValue
  }

  $legacyCallback = [Environment]::GetEnvironmentVariable("ZALOPAY_CALLBACK_URL", "Process")
  if ($legacyCallback -match '/api/payments/zalopay/callback$') {
    [Environment]::SetEnvironmentVariable(
      "ZALOPAY_CALLBACK_URL",
      ($legacyCallback -replace '/api/payments/zalopay/callback$', '/api/v1/commerce/zalopay/callback'),
      "Process")
  }

  $legacyAccessTtl = [Environment]::GetEnvironmentVariable("ACCESS_TOKEN_TTL", "Process")
  if (-not [string]::IsNullOrWhiteSpace($legacyAccessTtl)) {
    $seconds = Convert-EnvDurationToSeconds $legacyAccessTtl "ACCESS_TOKEN_TTL"
    [Environment]::SetEnvironmentVariable("JWT_ACCESS_TTL_SECONDS", "$seconds", "Process")
  }

  $legacyRefreshTtl = [Environment]::GetEnvironmentVariable("REFRESH_TOKEN_TTL", "Process")
  if (-not [string]::IsNullOrWhiteSpace($legacyRefreshTtl)) {
    $seconds = Convert-EnvDurationToSeconds $legacyRefreshTtl "REFRESH_TOKEN_TTL"
    if (($seconds % 86400) -ne 0) {
      throw "REFRESH_TOKEN_TTL must resolve to a whole number of days for the current backend."
    }
    [Environment]::SetEnvironmentVariable("JWT_REFRESH_TTL_DAYS", "$([long]($seconds / 86400))", "Process")
  }

  Set-ProcessEnvIfEmpty "FRONTEND_URL" "http://localhost:5173"
  Set-ProcessEnvIfEmpty "CORS_ALLOWED_ORIGINS" "http://localhost:5173"
  Set-ProcessEnvIfEmpty "S3_ENDPOINT" "http://localhost:9000"
  Set-ProcessEnvIfEmpty "S3_REGION" "us-east-1"
  Set-ProcessEnvIfEmpty "S3_BUCKET" "skillproof-media"
  Set-ProcessEnvIfEmpty "S3_PROVIDER" "MINIO"
  Set-ProcessEnvIfEmpty "S3_ACCESS_KEY" "skillproof"
  Set-ProcessEnvIfEmpty "S3_SECRET_KEY" "skillproof123"
  Set-ProcessEnvIfEmpty "MAIL_FROM" "noreply@skillproof.local"

  if (-not $AllowExternalMail) {
    # Keep demo verification/reset emails local even if the supplied .env has SMTP credentials.
    [Environment]::SetEnvironmentVariable("MAIL_HOST", "localhost", "Process")
    [Environment]::SetEnvironmentVariable("MAIL_PORT", "1025", "Process")
    [Environment]::SetEnvironmentVariable("MAIL_USERNAME", "", "Process")
    [Environment]::SetEnvironmentVariable("MAIL_PASSWORD", "", "Process")
    [Environment]::SetEnvironmentVariable("MAIL_SMTP_AUTH", "false", "Process")
    [Environment]::SetEnvironmentVariable("MAIL_SMTP_STARTTLS", "false", "Process")
  }
}
