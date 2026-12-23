# GET /api/graph

关系图切片：从目标节点出发按方向做 BFS，只返回可达节点与相关边。不带 `rootId` 时返回全量图。

## 查询参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `rootId` | string | 空 | 目标物品 id；为空返回全量图 |
| `depth` | number | 3 | 最大层数，上限 32 |
| `direction` | string | both | `down`（做它需要什么）/ `up`（它能用来做什么）/ `both` |
| `limit` | number | 600 | 最大节点数，上限 5000 |

## 请求示例

```http
GET /api/graph?rootId=plank&depth=3&direction=both
```

## 响应

```json
{
  "nodes": [
    {
      "id": "plank",
      "name": "木板",
      "icon": "🪵",
      "category": "material",
      "source": "craft",
      "tier": 1,
      "craftable": true,
      "level": 0
    },
    {
      "id": "log",
      "name": "原木",
      "icon": "🪵",
      "category": "material",
      "source": "gather",
      "tier": 1,
      "craftable": false,
      "level": 1
    }
  ],
  "edges": [
    {
      "from": "plank",
      "to": "log",
      "kind": "ingredient",
      "recipeId": "recipe:plank",
      "recipeName": "木板",
      "qty": 1
    }
  ],
  "truncated": false
}
```

边方向是「消费方 → 被消费方」；`level` 是距离查询目标的最短层数。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 400 | `rootId` 不存在或 `direction` 非法 |

## 调用方

`frontend/src/App.vue`（合成页关系图）。
