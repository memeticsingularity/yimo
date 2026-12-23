# GET /api/egg-maps/{id}

单张抢蛋地图的完整数据：全部点位、可选的旧版点位、以及首领路线的完整折线与分段路标。只有打开详情页时才请求。

## 路径参数

| 参数 | 说明 |
| --- | --- |
| `id` | 地图 id（如 `01`）或地图代码（如 `A31`，忽略大小写） |

## 请求示例

```http
GET /api/egg-maps/A31
```

## 响应

```json
{
  "id": "01",
  "code": "A31",
  "status": "current",
  "difficulties": ["nightmare", "chaos"],
  "difficultyLabels": ["噩梦", "混沌"],
  "doorDistance": 107,
  "image": "A31.webp",
  "pointCount": 278,
  "points": [
    { "id": 1, "realId": 1, "category": "正门", "x": 523.79, "y": 786.27 },
    { "id": 2, "realId": 2, "category": "副门", "x": 257.82, "y": 588.52 },
    { "id": 3, "realId": "chest-91", "category": "宝箱", "x": 570.65, "y": 341.01, "quality": 3 }
  ],
  "legacy": {
    "id": "01",
    "code": "A31",
    "difficulties": ["nightmare"],
    "difficultyLabels": ["噩梦"],
    "image": "A31-legacy.webp",
    "pointCount": 42,
    "points": []
  },
  "bossRoutes": {
    "main": {
      "gate": "main",
      "distanceM": 160,
      "otherDistanceM": 84,
      "closer": false,
      "tip": "开局先往左出门，沿主廊往上走到首领房",
      "entryDir": "左",
      "shortTip": "先往左",
      "path": [[524, 786], [446, 785]],
      "steps": [{ "dir": "左", "m": 24 }, { "dir": "上", "m": 13 }]
    }
  }
}
```

- `points` 是 1024×1024 画布坐标，`x / 10.24` 即百分比位置。
- 有首领的地图带 `bossRoutes.main / bossRoutes.sub`；`path` 为平滑后的折线，`steps` 为分段方向与米数。
- 旧版点位只有部分当前地图带 `legacy`；详情页可切换。
- 没有首领或旧版数据时对应字段省略。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 404 | 地图 id 不存在（ProblemDetail） |

## 调用方

`frontend/src/components/EggAtlas.vue` 的 `openMap()` 调用后把结果传给 `EggMapDetail.vue`。
