# PUT /api/settings/egg-map-filters

整份保存抢蛋地图筛选条件（幂等 PUT）。请求体和响应体都是筛选条件本身。

## 请求

```http
PUT /api/settings/egg-map-filters
Content-Type: application/json

{
  "scope": "all",
  "gate": "main",
  "difficulty": "chaos",
  "direction": "",
  "dungeon": "s1",
  "boss": "all"
}
```

六个字段含义与取值见 [GET /api/settings/egg-map-filters](egg-map-filters-get.md)。缺省或空串会归一化为默认值（`scope=all`、`gate=main`、`dungeon=all`、`boss=all`、`difficulty`/`direction` 为空）。

## 响应

保存后的完整筛选条件，结构同 GET。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 400 | `scope` / `gate` / `dungeon` / `boss` 不在枚举内，或 `difficulty` / `direction` 不在 `GET /api/egg-maps/meta` 给出的选项内 |
| 500 | 写入 `settings.json` 失败 |

## 调用方

`frontend/src/components/EggAtlas.vue` 在筛选变化 200ms 后、以及离开页面时调用。
