$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$composeFile = Join-Path $root "deploy\docker-compose.yml"
$envFile = Join-Path $root ".env"

docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "[错误] Docker Desktop 尚未启动，请先打开 Docker Desktop 后再运行此脚本。" -ForegroundColor Red
    exit 1
}

if (Test-Path $envFile) {
    Write-Host "正在使用 .env 启动 MySQL 8、Redis Stack 与 MinIO..." -ForegroundColor Cyan
    docker compose --env-file $envFile -f $composeFile up -d
} else {
    Write-Host "未检测到 .env，使用默认开发环境变量启动 MySQL 8、Redis Stack 与 MinIO..." -ForegroundColor Cyan
    docker compose -f $composeFile up -d
}

if ($LASTEXITCODE -eq 0) {
    Write-Host "`n当前容器状态：" -ForegroundColor Green
    docker compose -f $composeFile ps
}
