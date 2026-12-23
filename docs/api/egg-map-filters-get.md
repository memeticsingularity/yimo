# GET /api/settings/egg-map-filters

读取本机保存的抢蛋地图筛选条件。响应体就是这个设置资源本身，不套 `eggMapFilters` 之类的键。

## 请求

```http
GET /api/settings/egg-map-filters
```

无参数。

## 响应

```json
{
  "scope": "all",
  "gate": "main",
  "difficulty": "chaos",
  "direction": "",
  "dungeon": "s1",
  "boss": "all"
}
```

| 字段 | 取值 | 含义 |
| --- | --- | --- |
| `scope` | `all` / `current` / `historical` | 当前轮换 / 历史 / 全部 |
| `gate` | `main` / `sub` | 初始位置：正门 / 副门 |
| `difficulty` | 难度 value 或 `""` | 空串表示不限；取值来自 `GET /api/egg-maps/meta` 的 `difficultyOptions` |
| `direction` | 方位 value 或 `""` | 另一扇门相对位置；取值来自 `directionOptions` |
| `dungeon` | `all` / `s1` / `s2` | 失落地宫赛季 |
| `boss` | `all` / `yes` / `no` | 是否有首领 |

没有保存过或文件里缺字段时，用默认值补齐（上面示例除难度 / 地宫外即默认值）。

## 存储位置

`backend/local/settings.json` 的 `eggMapFilters` 键下（目录已 gitignore，不进仓库）。

## 错误

读取到损坏的 JSON 时返回 `500 ProblemDetail`。

## 调用方

`frontend/src/components/EggAtlas.vue` 初始化时调用，恢复上次筛选。
