# GET /api/meta

数据集元信息：当前配方数据的版本、数量、分类、数据来源文件与加载告警。

## 请求

```http
GET /api/meta
```

无参数。

## 响应

```json
{
  "version": "0.2.0",
  "updatedAt": "2026-12-20",
  "loadedAt": "2026-12-24T00:00:00+08:00",
  "itemCount": 7,
  "recipeCount": 4,
  "stationCount": 6,
  "categories": ["material", "incense", "furniture", "building", "station", "misc"],
  "sourceKinds": ["craft", "gather", "drop", "shop", "quest"],
  "stations": [
    {
      "id": "aroma-table",
      "name": "调香台",
      "icon": "🕯️",
      "description": "…",
      "unlock": "家园等级 3",
      "craftable": true
    }
  ],
  "dataSources": ["items.json", "recipes.json", "stations.json"],
  "warnings": []
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `version` | string | 配方数据版本 |
| `updatedAt` | string \| null | 数据文件里的更新时间 |
| `loadedAt` | string | 后端本次装载时间 |
| `itemCount` / `recipeCount` / `stationCount` | number | 物品 / 配方 / 工作站数量 |
| `categories` | string[] | 物品分类 |
| `sourceKinds` | string[] | 来源类型 |
| `stations` | object[] | 工作站摘要（含最后一级解锁文案与是否可合成） |
| `dataSources` | string[] | 参与装载的 JSON 文件 |
| `warnings` | string[] | 装卸载告警（如缺配方的 craft 物品、环、重复 id） |

## 调用方

- 首页 `HomeView.vue`：统计各模块数量。
- `App.vue`：合成页初始化。

## 错误

数据装载失败返回 `500 ProblemDetail`。
