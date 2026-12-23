# GET /api/egg-maps/meta

抢蛋大作战地图模块的静态元信息：数据来源、筛选项、点位类别与统计。列表页筛选条、首页统计、说明页图例都用它，不携带地图明细。

## 请求

```http
GET /api/egg-maps/meta
```

## 响应

```json
{
  "schemaVersion": 1,
  "source": "client 4157649",
  "extractedAt": "2026-12-20",
  "difficultyOptions": [
    { "value": "", "label": "不限" },
    { "value": "novice", "label": "新手" },
    { "value": "hard", "label": "困难" },
    { "value": "nightmare", "label": "噩梦" },
    { "value": "chaos", "label": "混沌" }
  ],
  "directionOptions": [
    { "value": "", "label": "不限" },
    { "value": "up", "label": "上" },
    { "value": "down", "label": "下" },
    { "value": "left", "label": "左" },
    { "value": "right", "label": "右" }
  ],
  "categories": [
    { "name": "正门", "short": "正", "color": "#7c9cff", "ink": "#ffffff" }
  ],
  "counts": {
    "currentMaps": 35,
    "historicalMaps": 7,
    "totalMaps": 42,
    "currentPoints": 7626,
    "historicalPoints": 206,
    "totalPoints": 7832,
    "s2CurrentMaps": 10
  }
}
```

| 字段 | 说明 |
| --- | --- |
| `difficultyOptions` / `directionOptions` | 筛选条的可选项；`value` 为空串表示不限 |
| `categories` | 9 类点位（正门 / 副门 / 蛋巢 / 钥匙房 / 宝箱 / 限时挑战 / 传送入口 / 传送出口 / 首领） |
| `counts` | 当前轮换 / 历史地图数量与点位总数；`s2CurrentMaps` 是当前轮换里带潮汐（S2 晶矿洞）的地图数 |

## 调用方

- `EggAtlas.vue`：渲染筛选条并校验本地保存的筛选值。
- `EggGuide.vue`：说明页图例与统计。
- `HomeView.vue`：首页地图 / 点位统计。
