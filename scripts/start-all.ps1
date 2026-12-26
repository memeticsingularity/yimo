# 一键启动站点：后端 8201 + 前端 5201（均为隐藏窗口，输出重定向到 work\logs\dev-*.log）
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

$logDir = Join-Path $root 'work\logs'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

if (Test-TcpPort 8201) {
    Write-Host '后端 8201 已在监听，跳过启动' -ForegroundColor Yellow
} else {
    Write-Host '启动后端（隐藏窗口，日志见 work\logs\dev-backend.*.log）……' -ForegroundColor Cyan
    $backendArgs = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$backendScript`""
    Start-Process -FilePath $hostExe -WorkingDirectory $root -ArgumentList $backendArgs `
        -WindowStyle Hidden -RedirectStandardOutput (Join-Path $logDir 'dev-backend.out.log') `
        -RedirectStandardError (Join-Path $logDir 'dev-backend.err.log')
}

if (Test-TcpPort 5201) {
    Write-Host '前端 5201 已在监听，跳过启动' -ForegroundColor Yellow
} else {
    Write-Host '启动前端（隐藏窗口，日志见 work\logs\dev-frontend.*.log）……' -ForegroundColor Cyan
    $frontendArgs = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$frontendScript`""
    Start-Process -FilePath $hostExe -WorkingDirectory $root -ArgumentList $frontendArgs `
        -WindowStyle Hidden -RedirectStandardOutput (Join-Path $logDir 'dev-frontend.out.log') `
        -RedirectStandardError (Join-Path $logDir 'dev-frontend.err.log')
}

Write-Host '等待后端 / 前端就绪（最长约 150 秒）……' -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds(150)
$backendReady = $false
$frontendReady = $false
while ((Get-Date) -lt $deadline -and -not ($backendReady -and $frontendReady)) {
    if (-not $backendReady) { $backendReady = Test-HttpReady 'http://localhost:8201/api/meta' }
    if (-not $frontendReady) { $frontendReady = Test-HttpReady 'http://localhost:5201/' }
    if (-not ($backendReady -and $frontendReady)) { Start-Sleep -Seconds 2 }
}

Write-Host ''
if ($backendReady) {
    Write-Host '  ✓ 后端  http://localhost:8201' -ForegroundColor Green
} else {
    Write-Host '  ✗ 后端未就绪：看后端窗口的报错，或手动运行 scripts\dev-backend.ps1' -ForegroundColor Red
}
if ($frontendReady) {
    Write-Host '  ✓ 前端  http://localhost:5201' -ForegroundColor Green
    Write-Host '    抢蛋地图： http://localhost:5201/#egg' -ForegroundColor Green
} else {
    Write-Host '  ✗ 前端未就绪：看前端窗口的报错，或手动运行 scripts\dev-frontend.ps1' -ForegroundColor Red
}
if ($frontendReady) {
    $edge = $null
    foreach ($c in @(
        (Join-Path ${env:ProgramFiles(x86)} 'Microsoft\Edge\Application\msedge.exe'),
        (Join-Path $env:ProgramFiles 'Microsoft\Edge\Application\msedge.exe'),
        (Join-Path $env:LOCALAPPDATA 'Microsoft\Edge\Application\msedge.exe')
    )) { if ($c -and (Test-Path -LiteralPath $c)) { $edge = $c; break } }
    if ($edge) { Start-Process -FilePath $edge -ArgumentList @('http://localhost:5201/') } else { Start-Process 'http://localhost:5201/' }
}
