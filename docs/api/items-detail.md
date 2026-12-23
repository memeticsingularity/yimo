# GET /api/items/{id}

单个物品的详情：怎么造出来（`producedBy`）与能用来做什么（`usedBy`）。

## 路径参数

| 参数 | 说明 |
| --- | --- |
| `id` | 物品 id，例如 `plank` |

## 响应

```json
{
  "id": "plank",
  "name": "木板",
  "englishName": "Plank",
  "icon": "🪵",
  "category": "material",
  "source": "craft",
  "tier": 1,
  "description": "基础建材",
  "tags": ["建材"],
  "craftable": true,
  "producedBy": [
    {
      "id": "recipe:plank",
      "name": "木板",
      "outputItemId": "plank",
      "outputName": "木板",
      "outputIcon": "🪵",
      "outputQty": 1,
      "stationId": "sawmill",
      "stationName": "锯木台",
      "seconds": 10,
      "unlock": null,
      "notes": null,
      "tags": [],
      "ingredients": [
        { "itemId": "log", "name": "原木", "icon": "🪵", "qty": 1 }
      ]
    }
  ],
  "usedBy": []
}
```

## 错误

| 状态码 | 场景 |
| --- | --- |
| 404 | 物品不存在（ProblemDetail） |

## 调用方

`frontend/src/App.vue` 选中物品后加载详情。
