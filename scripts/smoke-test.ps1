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

function Invoke-ApiUtf8 {
    param([string]$Path)
    # PS 5.1 的 Invoke-RestMethod 会把没有 charset 的 JSON 当 Latin-1 解，中文比较会误判；
    # 这里显式按 UTF-8 解码（README 里也记了这个坑）。
    $client = New-Object System.Net.WebClient
    try {
        $client.Encoding = [System.Text.Encoding]::UTF8
        return ($client.DownloadString("$BaseUrl$Path") | ConvertFrom-Json)
    } finally {
        $client.Dispose()
    }
}

Write-Host "冒烟测试 $BaseUrl" -ForegroundColor Cyan

$meta = Invoke-Api '/api/v1/meta'
Assert-That 'meta 返回物品与配方数量' { $meta.itemCount -gt 0 -and $meta.recipeCount -gt 0 }
Assert-That 'meta 显示数据来源文件' { $meta.dataSources.Count -gt 0 }

$list = Invoke-Api '/api/v1/items?keyword=%E6%9C%A8%E6%9D%BF'
Assert-That '按中文关键字搜到木板' { $list.items.Count -ge 1 -and $list.items[0].id -eq 'plank' }

$detail = Invoke-Api '/api/v1/items/plank'
Assert-That '详情包含产出配方' { $detail.producedBy.Count -ge 1 }
$logDetail = Invoke-Api '/api/v1/items/log'
Assert-That '详情包含用途' { $logDetail.usedBy.Count -ge 1 }

$plan = Invoke-Api '/api/v1/craft/plan' 'POST' @{
    targetId    = 'caramel-nut-slice'
    quantity    = 1
    owned       = @{}
    maxDepth    = 16
    includeStations = $true
}
Assert-That '计划展开出依赖树' { $plan.tree.children.Count -gt 0 }
Assert-That '计划给出基础材料清单' { $plan.rawMaterials.Count -ge 2 }
Assert-That '计划给出合成步骤' { $plan.steps.Count -ge 2 }
Assert-That '步骤是有序的（最后一个才是目标）' { $plan.steps[-1].outputItemId -eq 'caramel-nut-slice' }
Assert-That '计划没有数据告警' { $plan.warnings.Count -eq 0 }

$owned = Invoke-Api '/api/v1/craft/plan' 'POST' @{
    targetId = 'plank'
    quantity = 1
    owned    = @{ log = 1 }
}
Assert-That '库存抵扣后仍需 1 个原木' { $owned.rawMaterials[0].qty -eq 1 }

$graph = Invoke-Api '/api/v1/graph?rootId=plank&depth=3&direction=both'
Assert-That '关系图只包含相关节点' { $graph.nodes.Count -ge 2 -and $graph.nodes.Count -lt $meta.itemCount }

$up = Invoke-Api '/api/v1/graph?rootId=log&direction=up&depth=2'
Assert-That '反向遍历能找到消费方' { @($up.nodes | Where-Object { $_.id -eq 'plank' }).Count -eq 1 }

$egg = Invoke-ApiUtf8 '/api/v1/egg-maps'
Assert-That '抢蛋地图：当前轮换 35 张' { $egg.current.Count -eq 35 }
Assert-That '抢蛋地图：历史地图 7 张' { $egg.historical.Count -eq 7 }
$eggA31 = $egg.current | Where-Object { $_.code -eq 'A31' }
Assert-That '抢蛋地图：A31 有正/副门点位与门距 107' {
    $eggA31.points.Count -ge 2 -and
    @($eggA31.points | Where-Object { $_.category -eq '正门' }).Count -eq 1 -and
    @($eggA31.points | Where-Object { $_.category -eq '副门' }).Count -eq 1 -and
    $eggA31.doorDistance -eq 107
}

$aniimo = Invoke-ApiUtf8 '/api/v1/aniimo'
Assert-That '伊莫图鉴：139 只伊莫 / 342 个形态' {
    $aniimo.stats.speciesCount -eq 139 -and $aniimo.stats.formCount -eq 342
}
Assert-That '伊莫图鉴：内置 9×9 属性克制矩阵与 9 种元素' {
    $aniimo.elements.Count -eq 9 -and $aniimo.typeChart.matrix.'火'.'草' -gt 1
}
$emberpup = Invoke-ApiUtf8 '/api/v1/aniimo/001'
Assert-That '伊莫图鉴：001 小炭犬六维总和 382 且含 3 个形态与推荐装备' {
    $emberpup.name -eq '小炭犬' -and
    $emberpup.totalStats -eq 382 -and
    $emberpup.forms.Count -eq 3 -and
    $emberpup.forms[0].recommendedEquipment.Count -ge 1
}
$steamTurtle = Invoke-ApiUtf8 '/api/v1/aniimo/10007291'
Assert-That '伊莫图鉴：10007291 火汽龟展示编号为 121 且含 3 条生态观察' {
    $steamTurtle.name -eq '火汽龟' -and
    $steamTurtle.dexNumber -eq '121' -and
    $steamTurtle.ecologyObservations.Count -eq 3 -and
    $steamTurtle.forms[0].recommendedEquipment.Count -ge 1
}

$localConfig = Invoke-Api '/api/v1/local-config'
Assert-That '本地私有配置接口返回 JSON 对象' { $null -ne $localConfig }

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
