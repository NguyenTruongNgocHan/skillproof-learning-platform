$ErrorActionPreference = "Stop"
$compose = Join-Path $PSScriptRoot "docker-compose.yml"
docker compose -f $compose run --rm minio-init
if ($LASTEXITCODE -ne 0) { throw "Private bucket/CORS initialization failed." }
