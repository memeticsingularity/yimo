# 启动后端（默认 http://localhost:8201）
# 优先用 PATH 里的 mvn，其次用 IntelliJ 自带的 Maven，最后尝试 mvnw。
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$pom = Join-Path $root 'backend\pom.xml'

function Resolve-Maven {
    $cmd = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $idea = Join-Path $env:LOCALAPPDATA 'Programs\IntelliJ IDEA Community Edition\plugins\maven-plugin\lib\maven3\bin\mvn.cmd'
    if (Test-Path $idea) { return $idea }

    $wrapper = Join-Path $root 'backend\mvnw.cmd'
    if (Test-Path $wrapper) { return $wrapper }

    throw '找不到 Maven。请把 mvn 加到 PATH，或在 IDEA 里直接运行 YimoWikiApplication。'
}

$mvn = Resolve-Maven
Write-Host "使用 Maven: $mvn" -ForegroundColor Cyan
Write-Host "项目: $pom" -ForegroundColor Cyan

Push-Location (Join-Path $root 'backend')
try {
    & $mvn spring-boot:run
} finally {
    Pop-Location
}
