# GET /api/creatures/meta

伊莫图鉴的静态元信息：筛选项、属性克制表、编号索引与详情页需要的比例尺 / 满级表。不携带完整生物列表。

## 请求

```http
GET /api/creatures/meta
```

## 响应

```json
{
  "schemaVersion": 1,
  "source": {
    "app": "千岛",
    "appId": "…",
    "packageVersion": "…",
    "clientConfigVersion": "…",
    "typeChartVerifiedAt": "2026-12-20",
    "extractedAt": "2026-12-20"
  },
  "stats": { "speciesCount": 139, "formCount": 342, "equipmentCount": 7 },
  "stages": ["新生期", "成长期", "成熟期"],
  "formNames": ["基础形态", "虹光形态"],
  "maxHomeLevel": 4,
  "habitats": ["风吻平原", "潮音群岛"],
  "elements": [{ "name": "火", "key": "Fire", "color": "#e26161", "icon": "/aniimo/icons/elements/1.webp" }],
  "roles": [{ "name": "输出", "key": "Attack", "icon": "/aniimo/icons/roles/1.webp" }],
  "homeAbilities": [{ "id": 1000, "key": "Fire", "name": "火", "level": 1, "color": "#e26161", "icon": "…" }],
  "traversalAbilities": [{ "id": "fly", "name": "飞行", "level": 1, "color": "#…", "icon": "…" }],
  "explorationSkillNames": ["采集", "伐木"],
  "seasons": [{ "key": "S1", "name": "逐风启程", "range": "…" }],
  "typeChart": {
    "elements": ["火", "水", "草"],
    "matrix": { "火": { "草": 1.6, "水": 0.625 } }
  },
  "maxStatsValue": 140,
  "homeMaxByName": { "火": 4, "制香": 3 },
  "traversalMaxByName": { "飞行": 3, "攀爬": 3 },
  "creatureIndex": [
    { "id": "001", "dexNumber": "001", "name": "小炭犬", "defaultFormKey": "Basic Form", "sortOrder": 1 }
  ]
}
```

| 字段 | 用途 |
| --- | --- |
| `stats` | 首页与图鉴页头统计 |
| `stages` / `formNames` / `habitats` / `elements` / `roles` / `homeAbilities` / `traversalAbilities` / `explorationSkillNames` | 筛选条选项与卡片徽章的图标 / 颜色 |
| `typeChart` | 9×9 属性克制表 |
| `maxStatsValue` | 详情页六维条的比例尺（全图鉴单项最高值） |
| `homeMaxByName` / `traversalMaxByName` | 各家园 / 移动能力的实际满级，用于标绿与满级描边 |
| `creatureIndex` | 详情页进化链跳转与编号标签所需的轻量索引 |

## 调用方

- `AniimoAtlas.vue`：筛选条、保存的筛选值校验、卡片渲染。
- `HomeView.vue`：首页伊莫数量统计。
