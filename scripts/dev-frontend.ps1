# 启动前端 dev server（默认 http://localhost:5173，/api 已代理到 8080）
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $root 'frontend')
try {
    if (-not (Test-Path 'node_modules')) {
        Write-Host '首次运行，先安装依赖……' -ForegroundColor Cyan
        npm install
    }
    npm run dev
} finally {
    Pop-Location
}
