# GET /api/items/{id}/requirements

反向追溯：做这个产物需要什么等级的家园 / 设施 / 组件，以及环境、耗时与能量。

## 路径参数

| 参数 | 说明 |
| --- | --- |
| `id` | 物品 id |

## 响应

```json
{
  "itemId": "grand-aviary",
  "name": "大鸟笼",
  "icon": "🏠",
  "recipe": null,
  "station": {
    "id": "carpentry",
    "name": "木工台",
    "icon": "🪚",
    "level": 3,
    "requiredHomeLevel": 5,
    "category": "station"
  },
  "requiredHomeLevel": 5,
  "unlockedByComponent": {
    "id": "carpentry",
    "name": "木工台",
    "level": 3,
    "requiredHomeLevel": 5,
    "unlockText": "家园等级 5"
  },
  "environment": "室内",
  "workloadSeconds": 120,
  "energy": 30,
  "levelNeeds": [
    {
      "stationId": "carpentry",
      "stationName": "木工台",
      "stationLevel": 3,
      "requiredHomeLevel": 5,
      "reason": "该产物需要木工台 3 级"
    }
  ],
  "maxRequiredHomeLevel": 5,
  "warnings": []
}
```

## 错误

| 状态码 | 场景 |
| --- | --- |
| 404 | 物品不存在 |

## 调用方

`frontend/src/components/RequirementsPanel.vue`。
