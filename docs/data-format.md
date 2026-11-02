# 数据格式（v0.2）

游戏内容全部来自 `backend/data/*.json`。可以多文件、任意拆，加载时合并成一份。
字段都可选，**未知字段会被忽略**，方便你从旧版本逐步迁移。

## 文件清单

| 文件 | 内容 |
| --- | --- |
| `items.json` | 物品（含种子 / 原材料 / 加工品 / 升级材料） |
| `recipes.json` | 配方（含设施等级要求、组件解锁） |
| `stations.json` | 功能设施与组件（等级制） |
| `levels.json` | 房车（家园）等级：升级条件与解锁内容 |

## items.json

```json
{
  "version": "0.2.0",
  "updatedAt": "2026-11-02",
  "items": [
    {
      "id": "maple-syrup",
      "name": "枫糖汁",
      "category": "ingredient",
      "subcategory": "加工品",
      "tier": 2,
      "icon": "🍯",
      "source": "plant",
      "tags": ["家园材料"],
      "description": "……",
      "environment": "冰冻",
      "workload": 2400,
      "energy": 45570
    }
  ]
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | string | 唯一标识，配方引用它。**改名会让配方失联** |
| `name` | string | 中文名 |
| `category` | string | 大类：资源产物四大类建议 `seed` / `raw` / `processed` / `upgrade`，其余自由 |
| `subcategory` | string | 小类：农作物/水果/花卉/树木/奇幻作物；研磨/烹饪/纺织……；木工/熔炉 |
| `source` | string | 获取方式：`plant` 种植 / `gather` 采集 / `craft` 加工 / `shop` 商店 |
| `environment` | string | 推荐环境（如 冰冻） |
| `workload` | int | 单次工作量（秒） |
| `energy` | int | 提供的能量值 |

## recipes.json

```json
{
  "recipes": [
    {
      "id": "recipe:caramel-nut-slice",
      "name": "抓夹烹饪炉·焦糖坚果片",
      "output": { "itemId": "caramel-nut-slice", "qty": 1 },
      "ingredients": [
        { "itemId": "nuts", "qty": 1 },
        { "itemId": "maple-syrup", "qty": 9 }
      ],
      "station": "claw-cooking-stove",
      "stationLevel": 5,
      "unlockByComponent": "eco-module",
      "seconds": 243,
      "priority": 0
    }
  ]
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `station` | string | 设施 id，对应 stations.json |
| `stationLevel` | int | 需要的设施等级（抓夹烹饪炉 **5 级**） |
| `unlockByComponent` | string | 解锁此配方的组件 id（生态模块 Lv.8 解锁林地高速配方） |
| `seconds` | int | 单次耗时（秒） |
| `priority` | int | 同一产出多条配方时，数值大者优先作为默认配方 |

## stations.json（等级制）

```json
{
  "stations": [
    {
      "id": "woodland",
      "name": "林地",
      "icon": "🌲",
      "category": "原材料生产",
      "subcategory": "种植",
      "levels": [
        {
          "level": 3,
          "requiredHomeLevel": 15,
          "unlockText": "房车达到 15 级",
          "environment": "冰冻",
          "outputs": ["枫树种子"],
          "unlocks": [
            { "type": "recipe", "station": "woodland", "text": "高速配方·椰子" }
          ]
        }
      ]
    }
  ]
}
```

- `category`：三大类功能设施（原材料生产 / 功能设施 / 辅助设施），组件写 `组件`；
- 每级 `requiredHomeLevel` 是**追溯链的关键**：做产物需要的设施等级 → 折算成房车等级；
- 组件级的 `unlocks` 里 `type: "recipe"` 表示给某设施解锁新配方，和 recipes.json 的 `unlockByComponent` 互相对应（填一边即可，两边都填会互相印证）。

## levels.json（房车等级）

```json
{
  "levels": [
    {
      "level": 22,
      "name": "房车 Lv.22",
      "requirements": [
        { "type": "score", "name": "宜居值", "value": 24000 },
        { "type": "building", "name": "8级田地", "count": 40 },
        { "type": "building", "name": "水井", "count": 4 }
      ],
      "unlocks": [
        { "type": "feature", "text": "家园可放置 47 只伊莫" },
        { "type": "station", "target": "handwork-module", "text": "手工作业模块可升至 Lv.8" }
      ]
    }
  ]
}
```

## 合并与告警规则

- `id` 重复：后来者胜出并告警；
- 配方产出不在 items 里：告警但仍参与计算；
- 配方材料不在 items 里：告警并按**基础材料**处理（不会继续展开）；
- 配方引用了未知设施 / 组件：告警；
- `source: "craft"` 的物品没有任何配方：加载时告警，前端按基础材料展示；
- 配方依赖图出现环路：加载时逐条列出，计算时自动截断。

## 热重载

改完任意 JSON 后 `POST /api/v1/admin/reload`（或前端「重载数据」按钮），不重启生效。
