# GET /api/stations/{id}

单个设施的等级列表与每级解锁的配方 / 内容。

## 路径参数

| 参数 | 说明 |
| --- | --- |
| `id` | 设施 id，例如 `aroma-table` |

## 响应

```json
{
  "id": "aroma-table",
  "name": "调香台",
  "icon": "🕯️",
  "category": "station",
  "subcategory": "incense",
  "description": "调香用的工作站",
  "maxLevel": 3,
  "levels": [
    {
      "level": 1,
      "requiredHomeLevel": 2,
      "unlockText": "家园等级 2",
      "environment": "室内",
      "outputs": ["香晶"],
      "unlocks": [{ "type": "recipe", "station": null, "text": "解锁 高速配方·香晶" }],
      "recipes": [
        {
          "id": "recipe:aromathyst-quick",
          "name": "高速配方·香晶",
          "outputItemId": "aromathyst",
          "outputName": "香晶",
          "outputIcon": "🕯️",
          "outputQty": 2,
          "stationId": "aroma-table",
          "stationName": "调香台",
          "seconds": 30,
          "unlock": "家园等级 3",
          "notes": null,
          "tags": [],
          "ingredients": [
            { "itemId": "honey", "name": "蜂蜜", "icon": "🍯", "qty": 1 }
          ]
        }
      ],
      "note": null
    }
  ]
}
```

## 错误

| 状态码 | 场景 |
| --- | --- |
| 404 | 设施不存在 |

## 调用方

`frontend/src/App.vue` 设施面板；`GET /api/stations` 内部复用同一组装逻辑。
