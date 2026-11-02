# 接口冒烟测试：后端需已启动（默认 http://localhost:8080）
# 用法： pwsh -File scripts/smoke-test.ps1 [-BaseUrl http://localhost:8080]
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$failures = 0

function Invoke-Api {
    param(
        [string]$Path,
        [string]$Method = 'GET',
        [object]$Body = $null
    )
    $uri = "$BaseUrl$Path"
    $params = @{ Uri = $uri; Method = $Method; TimeoutSec = 20 }
    if ($Body -ne $null) {
        $params.Body = ($Body | ConvertTo-Json -Depth 8)
        $params.ContentType = 'application/json; charset=utf-8'
    }
    return Invoke-RestMethod @params
}

function Assert-That {
    param([string]$Name, [scriptblock]$Check)
    try {
        $result = & $Check
        if ($result) {
            Write-Host "  PASS  $Name" -ForegroundColor Green
        } else {
            Write-Host "  FAIL  $Name" -ForegroundColor Red
            $script:failures++
        }
    } catch {
        Write-Host "  FAIL  $Name -> $($_.Exception.Message)" -ForegroundColor Red
        $script:failures++
    }
}

Write-Host "冒烟测试 $BaseUrl" -ForegroundColor Cyan

$meta = Invoke-Api '/api/v1/meta'
Assert-That 'meta 返回物品与配方数量' { $meta.itemCount -gt 0 -and $meta.recipeCount -gt 0 }
Assert-That 'meta 显示数据来源文件' { $meta.dataSources.Count -gt 0 }

$list = Invoke-Api '/api/v1/items?keyword=%E9%A6%99%E6%99%B6'
Assert-That '按中文关键字搜到香晶' { $list.items.Count -ge 1 -and $list.items[0].id -eq 'aromathyst' }

$detail = Invoke-Api '/api/v1/items/aromathyst'
Assert-That '详情包含产出配方' { $detail.producedBy.Count -ge 1 }
Assert-That '详情包含用途' { $detail.usedBy.Count -ge 1 }

$plan = Invoke-Api '/api/v1/craft/plan' 'POST' @{
    targetId    = 'grand-aviary'
    quantity    = 1
    owned       = @{}
    maxDepth    = 16
    includeStations = $true
}
Assert-That '计划展开出依赖树' { $plan.tree.children.Count -gt 0 }
Assert-That '计划给出基础材料清单' { $plan.rawMaterials.Count -ge 5 }
Assert-That '计划给出合成步骤' { $plan.steps.Count -ge 5 }
Assert-That '步骤是有序的（最后一个才是目标）' { $plan.steps[-1].outputItemId -eq 'grand-aviary' }
Assert-That '计划没有数据告警' { $plan.warnings.Count -eq 0 }

$owned = Invoke-Api '/api/v1/craft/plan' 'POST' @{
    targetId = 'plank'
    quantity = 1
    owned    = @{ log = 1 }
}
Assert-That '库存抵扣后仍需 1 个原木' { $owned.rawMaterials[0].qty -eq 1 }

$graph = Invoke-Api '/api/v1/graph?rootId=aromathyst&depth=3&direction=both'
Assert-That '关系图只包含相关节点' { $graph.nodes.Count -ge 4 -and $graph.nodes.Count -lt $meta.itemCount }

$up = Invoke-Api '/api/v1/graph?rootId=honey&direction=up&depth=2'
Assert-That '反向遍历能找到消费方' { @($up.nodes | Where-Object { $_.id -eq 'aromathyst' }).Count -eq 1 }

try {
    Invoke-Api '/api/v1/items/not-exist' | Out-Null
    Write-Host '  FAIL  未知物品应返回 404' -ForegroundColor Red
    $failures++
} catch {
    if ($_.Exception.Response.StatusCode.value__ -eq 404) {
        Write-Host '  PASS  未知物品返回 404' -ForegroundColor Green
    } else {
        Write-Host "  FAIL  未知物品返回了 $($_.Exception.Response.StatusCode.value__)" -ForegroundColor Red
        $failures++
    }
}

if ($failures -eq 0) {
    Write-Host '全部通过 ✅' -ForegroundColor Green
    exit 0
} else {
    Write-Host "$failures 项失败 ❌" -ForegroundColor Red
    exit 1
}
