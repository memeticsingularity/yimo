# GET /api/items/{id}/tree

只返回依赖树结构；需要材料清单、合成步骤与工作站成本时请用 [POST /api/craft/plan](craft-plan.md)。

## 路径参数

| 参数 | 说明 |
| --- | --- |
| `id` | 目标物品 id |

## 查询参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `qty` | number | 1 | 目标数量 |
| `recipeId` | string | 空 | 指定使用某条配方（同一产出有多条配方时） |

## 请求示例

```http
GET /api/items/grand-aviary/tree?qty=2
```

## 响应

递归 `TreeNode`：

```json
{
  "itemId": "grand-aviary",
  "name": "大鸟笼",
  "englishName": null,
  "icon": "🏠",
  "category": "furniture",
  "source": "craft",
  "tier": 3,
  "qty": 2,
  "ownedUsed": 0,
  "raw": false,
  "truncated": false,
  "cycle": false,
  "recipeId": "recipe:grand-aviary",
  "recipeName": "大鸟笼",
  "stationId": "carpentry",
  "stationName": "木工台",
  "craftRuns": 2,
  "producedQty": 2,
  "surplus": 0,
  "children": []
}
```

各字段含义见 [../data-format.md](../data-format.md) 与 README 的图算法约定。

## 错误

未知物品返回 `404 ProblemDetail`；环会在 `cycle=true` 处截断而不是报错。
