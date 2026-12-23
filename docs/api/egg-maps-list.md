# GET /api/egg-maps

抢蛋地图列表：**服务端**按条件筛选并分页，只返回卡片摘要（不含点位）。进入详情页后再请求 `GET /api/egg-maps/{id}`。

## 查询参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `scope` | string | `all` | `all` / `current` / `historical` |
| `gate` | string | `main` | `main` / `sub`；决定缩略图门标与「另一扇门相对位置」的视角 |
| `difficulty` | string | 空 | 难度 value（`novice` / `hard` / `nightmare` / `chaos`），空表示不限 |
| `direction` | string | 空 | 另一扇门相对方位：`up` / `down` / `left` / `right`，空表示不限 |
| `dungeon` | string | `all` | `all` / `s1` / `s2`（S2 = 晶矿洞 / 潮汐图） |
| `boss` | string | `all` | `all` / `yes` / `no` |
| `page` | number | 1 | 页码，从 1 开始 |
| `pageSize` | number | 9 | 每页数量，1–60（超过 60 按 60 处理） |

`difficulty` / `direction` 必须来自 `GET /api/egg-maps/meta` 的选项，未知值返回 400。

## 请求示例

```http
GET /api/egg-maps?scope=all&gate=main&dungeon=s2&boss=all&page=1&pageSize=9
```

## 响应

```json
{
  "page": 1,
  "pageSize": 9,
  "total": 10,
  "totalPages": 2,
  "scopeTotal": 42,
  "items": [
    {
      "id": "01",
      "code": "A31",
      "status": "current",
      "difficulties": ["nightmare", "chaos"],
      "difficultyLabels": ["噩梦", "混沌"],
      "doorDistance": 107,
      "image": "A31.webp",
      "pointCount": 278,
      "hasBoss": true,
      "gatePoints": {
        "main": { "x": 523.79, "y": 786.27 },
        "sub": { "x": 257.82, "y": 588.52 }
      },
      "bossRoutes": {
        "main": {
          "gate": "main",
          "distanceM": 160,
          "otherDistanceM": 84,
          "closer": false,
          "tip": "开局先往左出门，沿主廊往上走到首领房",
          "entryDir": "左",
          "shortTip": "先往左"
        }
      }
    }
  ]
}
```

| 字段 | 说明 |
| --- | --- |
| `total` | 当前筛选条件命中的地图数 |
| `totalPages` | 最小为 1 |
| `scopeTotal` | 仅按 `scope` 统计的总数，用于显示「命中 / 总数」 |
| `items[].hasBoss` | 本图是否有首领（卡片右上角标识） |
| `items[].gatePoints` | 正 / 副门坐标，用于卡片缩略图取景 |
| `items[].bossRoutes` | 首领路线**概要**（口诀、开头方向、距离对比），不含 `path` / `steps` |
| `items[].points` | 不在列表返回；详情接口才给 |

## 调用方

`frontend/src/components/EggAtlas.vue`：筛选条变化、翻页时调用。
