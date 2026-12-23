# GET /api/stations

全部设施（工作站）及组件列表，每项包含每级解锁、所需家园等级与该级可产配方。

## 响应

```json
[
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
        "unlocks": [],
        "recipes": [],
        "note": null
      }
    ]
  }
]
```

单设施结构详见 [GET /api/stations/{id}](stations-detail.md)。

## 调用方

`frontend/src/App.vue` 设施面板。
