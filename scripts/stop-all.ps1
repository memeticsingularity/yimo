# 停止本项目的开发服务（只处理命令行里带项目路径 / 明显是本项目的 8201、5201 监听进程）
$ErrorActionPreference = 'Stop'
$root = (Split-Path -Parent $PSScriptRoot).ToLowerInvariant()
$ports = 8201, 5201
$stopped = 0

foreach ($port in $ports) {
    $connections = Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue
    foreach ($connection in $connections) {
        $processId = $connection.OwningProcess
        $process = Get-Process -Id $processId -ErrorAction SilentlyContinue
        if (-not $process) { continue }

        $commandLine = ''
        try {
            $commandLine = (Get-CimInstance Win32_Process -Filter "ProcessId=$processId" -ErrorAction SilentlyContinue).CommandLine
        } catch {
            $commandLine = ''
        }

        $lower = if ($commandLine) { $commandLine.ToLowerInvariant() } else { '' }
        $owned = $lower.Contains($root) -or $lower -match 'com\.yimo\.wiki|yimo-wiki|vite'
        if (-not $owned) {
            Write-Host "端口 $port 被 $($process.ProcessName) (PID $processId) 占用，但看起来不是本项目进程，跳过" -ForegroundColor Yellow
            continue
        }

        Write-Host "结束端口 $port 的进程 $($process.ProcessName) (PID $processId)" -ForegroundColor Cyan
        Stop-Process -Id $processId -Force
        $stopped++
    }
}

if ($stopped -eq 0) {
    Write-Host '没有需要停止的本项目进程。' -ForegroundColor Yellow
} else {
    Write-Host "已停止 $stopped 个进程。" -ForegroundColor Green
}
