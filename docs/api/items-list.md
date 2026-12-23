# GET /api/items

搜索或浏览物品 / 材料 / 工作站。前端搜索框的远程数据源。

## 查询参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `keyword` | string | 空 | 匹配 id、名称、英文名、标签；完全匹配 > 前缀匹配 > 包含 |
| `category` | string | 空 | 按分类过滤 |
| `source` | string | 空 | 按来源过滤（craft / gather / drop / shop / quest） |
| `limit` | number | 500 | 最大返回条数，上限 500 |

## 请求示例

```http
GET /api/items?keyword=木板
GET /api/items?category=material&limit=50
```

## 响应

```json
{
  "total": 1,
  "items": [
    {
      "id": "plank",
      "name": "木板",
      "englishName": "Plank",
      "icon": "🪵",
      "category": "material",
      "source": "craft",
      "tier": 1,
      "craftable": true,
      "tags": ["建材"]
    }
  ]
}
```

`total` 是筛选命中总数（分页前），`items` 是截断到 `limit` 后的摘要。

## 调用方

- `App.vue` 的分类浏览与搜索。
- `HomeView.vue` 只使用 `GET /api/meta` 的计数，不调用本接口。

## 错误

`limit` 为非法数字时由 Spring 返回 `400`。
