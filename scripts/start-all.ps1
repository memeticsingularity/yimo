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

# 与万象手账 launch-wiki.ps1 同款隐藏启动：.NET ProcessStartInfo + cmd 重定向日志，
# 不出现任何窗口（嵌套 powershell -WindowStyle Hidden 会触发杀软启发式，这个写法不会）。
function Start-HiddenProcess {
    param(
        [string]$FilePath,
        [string]$Arguments,
        [string]$WorkingDirectory
    )
    $startInfo = New-Object System.Diagnostics.ProcessStartInfo
    $startInfo.FileName = $FilePath
    $startInfo.Arguments = $Arguments
    $startInfo.WorkingDirectory = $WorkingDirectory
    $startInfo.WindowStyle = [System.Diagnostics.ProcessWindowStyle]::Hidden
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    [System.Diagnostics.Process]::Start($startInfo) | Out-Null
}

if (Test-TcpPort 8201) {
    Write-Host '后端 8201 已在监听，跳过启动' -ForegroundColor Yellow
} else {
    Write-Host '启动后端（隐藏，日志见 work\logs\dev-backend.log）……' -ForegroundColor Cyan
    $apiLog = Join-Path $logDir 'dev-backend.log'
    $apiCommand = '/d /s /c ""' + $hostExe + '" -NoProfile -ExecutionPolicy Bypass -File "' + $backendScript + '" >> "' + $apiLog + '" 2>&1"'
    Start-HiddenProcess -FilePath $env:ComSpec -Arguments $apiCommand -WorkingDirectory $root
}

if (Test-TcpPort 5201) {
    Write-Host '前端 5201 已在监听，跳过启动' -ForegroundColor Yellow
} else {
    Write-Host '启动前端（隐藏，日志见 work\logs\dev-frontend.log）……' -ForegroundColor Cyan
    $webLog = Join-Path $logDir 'dev-frontend.log'
    $webCommand = '/d /s /c ""' + $hostExe + '" -NoProfile -ExecutionPolicy Bypass -File "' + $frontendScript + '" >> "' + $webLog + '" 2>&1"'
    Start-HiddenProcess -FilePath $env:ComSpec -Arguments $webCommand -WorkingDirectory $root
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
