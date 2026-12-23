# POST /api/craft/plan

核心接口：输入目标产物，返回依赖树、基础材料清单、有序合成步骤与工作站成本。

## 请求体

| 字段 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `targetId` | string | 是 | — | 目标产物 id |
| `quantity` | number | 否 | 1 | 目标数量，1–9999 |
| `owned` | object | 否 | `{}` | 已有库存 `{ itemId: 数量 }`，从上层开始抵扣 |
| `maxDepth` | number | 否 | 16 | 展开深度上限（最大 32） |
| `recipeOverrides` | object | 否 | `{}` | `{ itemId: recipeId }`，指定某物品用哪条配方 |
| `includeStations` | boolean | 否 | `true` | 是否额外计算工作站本身的建造需求 |

## 请求示例

```http
POST /api/craft/plan
Content-Type: application/json

{
  "targetId": "grand-aviary",
  "quantity": 1,
  "owned": { "log": 4 },
  "maxDepth": 16,
  "recipeOverrides": {},
  "includeStations": true
}
```

## 响应

```json
{
  "targetId": "grand-aviary",
  "targetName": "大鸟笼",
  "targetIcon": "🏠",
  "quantity": 1,
  "maxDepth": 16,
  "tree": { "itemId": "grand-aviary", "children": [] },
  "rawMaterials": [
    { "itemId": "log", "name": "原木", "icon": "🪵", "category": "material", "source": "gather", "qty": 4, "description": null, "tags": [] }
  ],
  "steps": [
    {
      "step": 1,
      "recipeId": "recipe:plank",
      "recipeName": "木板",
      "outputItemId": "plank",
      "outputName": "木板",
      "outputIcon": "🪵",
      "stationId": "sawmill",
      "stationName": "锯木台",
      "runs": 4,
      "outputQtyPerRun": 1,
      "totalOutput": 4,
      "secondsPerRun": 10,
      "totalSeconds": 40,
      "ingredients": [
        { "itemId": "log", "name": "原木", "icon": "🪵", "qtyPerRun": 1, "qtyTotal": 4 }
      ]
    }
  ],
  "stations": [
    { "id": "sawmill", "name": "锯木台", "icon": "🪚", "unlock": "家园等级 2", "recipeCount": 2 }
  ],
  "stationRequirements": [],
  "totalCraftRuns": 4,
  "totalSeconds": 40,
  "warnings": []
}
```

步骤按拓扑序排列（底层材料在前，目标在后）。`tree`、`stationRequirements` 的节点结构与 [GET /api/items/{id}/tree](items-tree.md) 相同。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 400 | `targetId` 为空、`quantity` 越界等校验失败，响应带 `fields` |
| 404 | 目标物品不存在 |

## 调用方

`frontend/src/App.vue`。
