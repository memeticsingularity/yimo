# 接口冒烟测试：后端需已启动（默认 http://localhost:8201）
# 用法： pwsh -File scripts/smoke-test.ps1 [-BaseUrl http://localhost:8201]
param(
    [string]$BaseUrl = 'http://localhost:8201'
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
    if ($Body -ne $null) {
        # 带中文的请求体必须按 UTF-8 字节发送；PS 5.1 的 Invoke-RestMethod 会按 Latin-1 编码字符串体，
        # 响应也没有 charset，双向都会乱码。WebClient + UTF8 编码两侧都正确。
        $client = New-Object System.Net.WebClient
        $client.Encoding = [System.Text.Encoding]::UTF8
        $client.Headers.Add('Content-Type', 'application/json; charset=utf-8')
        try {
            return ($client.UploadString($uri, $Method, ($Body | ConvertTo-Json -Depth 8)) | ConvertFrom-Json)
        } finally {
            $client.Dispose()
        }
    }
    $params = @{ Uri = $uri; Method = $Method; TimeoutSec = 20 }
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

$meta = Invoke-Api '/api/meta'
Assert-That 'meta 返回物品与配方数量' { $meta.itemCount -gt 0 -and $meta.recipeCount -gt 0 }
Assert-That 'meta 显示数据来源文件' { $meta.dataSources.Count -gt 0 }

$list = Invoke-Api '/api/items?keyword=%E6%9C%A8%E6%9D%BF'
Assert-That '按中文关键字搜到木板' { $list.items.Count -ge 1 -and $list.items[0].id -eq 'plank' }

$detail = Invoke-Api '/api/items/plank'
Assert-That '详情包含产出配方' { $detail.producedBy.Count -ge 1 }
$logDetail = Invoke-Api '/api/items/log'
Assert-That '详情包含用途' { $logDetail.usedBy.Count -ge 1 }

$plan = Invoke-Api '/api/craft/plan' 'POST' @{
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

$owned = Invoke-Api '/api/craft/plan' 'POST' @{
    targetId = 'plank'
    quantity = 1
    owned    = @{ log = 1 }
}
Assert-That '库存抵扣后仍需 1 个原木' { $owned.rawMaterials[0].qty -eq 1 }

$graph = Invoke-Api '/api/graph?rootId=plank&depth=3&direction=both'
Assert-That '关系图只包含相关节点' { $graph.nodes.Count -ge 2 -and $graph.nodes.Count -lt $meta.itemCount }

$up = Invoke-Api '/api/graph?rootId=log&direction=up&depth=2'
Assert-That '反向遍历能找到消费方' { @($up.nodes | Where-Object { $_.id -eq 'plank' }).Count -eq 1 }

$eggMeta = Invoke-ApiUtf8 '/api/egg-maps/meta'
Assert-That '抢蛋地图：元信息显示当前 35 / 历史 7 / 点位 7832' {
    $eggMeta.counts.currentMaps -eq 35 -and
    $eggMeta.counts.historicalMaps -eq 7 -and
    $eggMeta.counts.totalPoints -eq 7832
}
$eggPage = Invoke-ApiUtf8 '/api/egg-maps?page=1&pageSize=9'
Assert-That '抢蛋地图：列表服务端分页且摘要不含点位' {
    $eggPage.total -eq 42 -and
    $eggPage.items.Count -eq 9 -and
    $null -eq $eggPage.items[0].points -and
    $eggPage.items[0].hasBoss -eq $true
}
$eggFiltered = Invoke-ApiUtf8 '/api/egg-maps?scope=all&gate=main&dungeon=s2&boss=all'
Assert-That '抢蛋地图：服务端按 S2 筛出 10 张' { $eggFiltered.total -eq 10 }
$eggA31 = Invoke-ApiUtf8 '/api/egg-maps/A31'
Assert-That '抢蛋地图：A31 详情含正/副门点位与门距 107' {
    $eggA31.points.Count -eq 278 -and
    @($eggA31.points | Where-Object { $_.category -eq '正门' }).Count -eq 1 -and
    @($eggA31.points | Where-Object { $_.category -eq '副门' }).Count -eq 1 -and
    $eggA31.doorDistance -eq 107
}
$eggNovice = Invoke-ApiUtf8 '/api/egg-maps?difficulty=novice&pageSize=1'
Assert-That '抢蛋地图：分面计数标记互斥选项（新手图无首领、S2 无单通）' {
    $eggNovice.facets.boss.yes -eq 0 -and $eggNovice.facets.boss.no -gt 0
}
$eggS2 = Invoke-ApiUtf8 '/api/egg-maps?dungeon=s2&pageSize=1'
Assert-That '抢蛋地图：S2 分面计数中单通为 0' { $eggS2.facets.exitCat.single -eq 0 }

$aniimoMeta = Invoke-ApiUtf8 '/api/creatures/meta'
Assert-That '伊莫图鉴：元信息给出 139 只 / 342 形态与 9×9 属性克制' {
    $aniimoMeta.stats.speciesCount -eq 139 -and
    $aniimoMeta.stats.formCount -eq 342 -and
    $aniimoMeta.elements.Count -eq 9 -and
    $aniimoMeta.typeChart.matrix.'火'.'草' -gt 1
}
$aniimoPage = Invoke-ApiUtf8 '/api/creatures?page=1&pageSize=9'
Assert-That '伊莫图鉴：139 只伊莫 / 342 个形态' {
    $aniimoPage.total -eq 139 -and
    $aniimoPage.items.Count -eq 9 -and
    $aniimoPage.items[0].creature.forms.Count -eq 3 -and
    $null -eq $aniimoPage.items[0].form.skills
}
$aniimoFiltered = Invoke-ApiUtf8 '/api/creatures?album=prismana&page=1&pageSize=9'
Assert-That '伊莫图鉴：服务端按虹光形态筛选' { $aniimoFiltered.total -gt 0 }
$emberpup = Invoke-ApiUtf8 '/api/creatures/001'
Assert-That '伊莫图鉴：001 小炭犬六维总和 382 且含 3 个形态与推荐装备' {
    $emberpup.name -eq '小炭犬' -and
    $emberpup.totalStats -eq 382 -and
    $emberpup.forms.Count -eq 3 -and
    $emberpup.forms[0].recommendedEquipment.Count -ge 1
}
$steamTurtle = Invoke-ApiUtf8 '/api/creatures/10007291'
Assert-That '伊莫图鉴：10007291 火汽龟展示编号为 121 且含 3 条生态观察' {
    $steamTurtle.name -eq '火汽龟' -and
    $steamTurtle.dexNumber -eq '121' -and
    $steamTurtle.ecologyObservations.Count -eq 3 -and
    $steamTurtle.forms[0].recommendedEquipment.Count -ge 1
}

$eggFilters = Invoke-ApiUtf8 '/api/settings/egg-map-filters'
Assert-That '抢蛋地图筛选设置响应就是筛选条件本身' {
    $null -ne $eggFilters.scope -and
    $null -ne $eggFilters.gate -and
    $null -ne $eggFilters.difficulty -and
    $null -ne $eggFilters.exitCat -and
    $null -ne $eggFilters.exitForm -and
    $null -ne $eggFilters.dungeon -and
    $null -ne $eggFilters.boss
}
$eggFiltersSaved = Invoke-Api '/api/settings/egg-map-filters' 'PUT' @{
    scope      = $eggFilters.scope
    gate       = $eggFilters.gate
    difficulty = $eggFilters.difficulty
    exitCat    = $eggFilters.exitCat
    exitForm   = $eggFilters.exitForm
    dungeon    = $eggFilters.dungeon
    boss       = $eggFilters.boss
}
Assert-That '抢蛋地图筛选设置 PUT 原样返回并幂等' {
    $eggFiltersSaved.scope -eq $eggFilters.scope -and
    $eggFiltersSaved.gate -eq $eggFilters.gate -and
    $eggFiltersSaved.difficulty -eq $eggFilters.difficulty -and
    $eggFiltersSaved.exitCat -eq $eggFilters.exitCat -and
    $eggFiltersSaved.exitForm -eq $eggFilters.exitForm -and
    $eggFiltersSaved.dungeon -eq $eggFilters.dungeon -and
    $eggFiltersSaved.boss -eq $eggFilters.boss
}

try {
    Invoke-Api '/api/items/not-exist' | Out-Null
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
