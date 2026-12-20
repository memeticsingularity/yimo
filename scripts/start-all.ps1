# 一键启动站点：后端 8080 + 前端 5173（各开一个 PowerShell 窗口）
# 用法： powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 [-Open]
param([switch]$Open)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backendScript = Join-Path $PSScriptRoot 'dev-backend.ps1'
$frontendScript = Join-Path $PSScriptRoot 'dev-frontend.ps1'
$hostExe = (Get-Process -Id $PID).Path

function Test-TcpPort([int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if ($async.AsyncWaitHandle.WaitOne(300)) {
            $client.EndConnect($async)
            return $true
        }
        return $false
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Test-HttpReady([string]$Url) {
    try {
        $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3
        return $response.StatusCode -ge 200 -and $response.StatusCode -lt 500
    } catch {
        return $false
    }
}

if (Test-TcpPort 8080) {
    Write-Host '后端 8080 已在监听，跳过启动' -ForegroundColor Yellow
} else {
    Write-Host '启动后端（新窗口）……' -ForegroundColor Cyan
    $backendArgs = "-NoExit -ExecutionPolicy Bypass -File `"$backendScript`""
    Start-Process -FilePath $hostExe -WorkingDirectory $root -ArgumentList $backendArgs
}

if (Test-TcpPort 5173) {
    Write-Host '前端 5173 已在监听，跳过启动' -ForegroundColor Yellow
} else {
    Write-Host '启动前端（新窗口）……' -ForegroundColor Cyan
    $frontendArgs = "-NoExit -ExecutionPolicy Bypass -File `"$frontendScript`""
    Start-Process -FilePath $hostExe -WorkingDirectory $root -ArgumentList $frontendArgs
}

Write-Host '等待后端 / 前端就绪（最长约 150 秒）……' -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds(150)
$backendReady = $false
$frontendReady = $false
while ((Get-Date) -lt $deadline -and -not ($backendReady -and $frontendReady)) {
    if (-not $backendReady) { $backendReady = Test-HttpReady 'http://localhost:8080/api/v1/meta' }
    if (-not $frontendReady) { $frontendReady = Test-HttpReady 'http://localhost:5173/' }
    if (-not ($backendReady -and $frontendReady)) { Start-Sleep -Seconds 2 }
}

Write-Host ''
if ($backendReady) {
    Write-Host '  ✓ 后端  http://localhost:8080' -ForegroundColor Green
} else {
    Write-Host '  ✗ 后端未就绪：看后端窗口的报错，或手动运行 scripts\dev-backend.ps1' -ForegroundColor Red
}
if ($frontendReady) {
    Write-Host '  ✓ 前端  http://localhost:5173' -ForegroundColor Green
    Write-Host '    抢蛋地图： http://localhost:5173/#egg' -ForegroundColor Green
} else {
    Write-Host '  ✗ 前端未就绪：看前端窗口的报错，或手动运行 scripts\dev-frontend.ps1' -ForegroundColor Red
}
if ($Open -and $frontendReady) {
    Start-Process 'http://localhost:5173/'
}
