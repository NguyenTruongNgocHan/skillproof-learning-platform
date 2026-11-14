$ErrorActionPreference = "Stop"
$compose = Join-Path $PSScriptRoot "docker-compose.yml"
$payload = Join-Path $PSScriptRoot "s3-it-payload.txt"
$download = Join-Path $PSScriptRoot "s3-it-payload-downloaded.txt"
Set-Content -LiteralPath $payload -Value "skillproof-s3-integration"
try {
    & (Join-Path $PSScriptRoot "init-bucket.ps1")
    $mount = "type=bind,source=$PSScriptRoot,target=/workspace"
    # Compose service networking rather than a hardcoded Docker network name.
    $common = @("compose", "-f", $compose, "run", "--rm", "--no-deps", "--volume", $mount, "--entrypoint", "aws", "minio-init")
    # minio-init normally exports aliases in its shell. The test invokes AWS directly.
    $env:AWS_EC2_METADATA_DISABLED = "true"
    $common = @("compose", "-f", $compose, "run", "--rm", "--no-deps", "--volume", $mount, "-e", "AWS_ACCESS_KEY_ID=skillproof", "-e", "AWS_SECRET_ACCESS_KEY=skillproof123", "--entrypoint", "aws", "minio-init")
    & docker @common s3 cp /workspace/s3-it-payload.txt s3://skillproof-media/it/s3-it-payload.txt --endpoint-url http://minio:9000
    if ($LASTEXITCODE -ne 0) { throw "S3 upload failed." }
    & docker @common s3 cp s3://skillproof-media/it/s3-it-payload.txt /workspace/s3-it-payload-downloaded.txt --endpoint-url http://minio:9000
    if ($LASTEXITCODE -ne 0) { throw "S3 download failed." }
    if ((Get-FileHash $payload).Hash -ne (Get-FileHash $download).Hash) { throw "S3 hash mismatch." }
    & docker @common s3 rm s3://skillproof-media/it/s3-it-payload.txt --endpoint-url http://minio:9000
    if ($LASTEXITCODE -ne 0) { throw "S3 delete failed." }
    Write-Output "S3 upload/download/delete: PASS"
} finally { Remove-Item -LiteralPath $payload, $download -Force -ErrorAction SilentlyContinue }
