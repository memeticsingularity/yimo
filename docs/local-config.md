# 本地私有配置

每个本地仓库可以有一份**不进 git** 的配置，放在 `backend/local/settings.json`
（目录 `backend/local/` 已加入 `.gitignore`，首次写入时自动创建）。

用途是记住本机/本仓库自己的偏好，例如抢蛋地图上次选的筛选条件（S2、混沌难度等），
不会因为 `git pull` 或换电脑被覆盖。它只存在本机，后端通过接口读写。

## 接口

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/api/v1/local-config` | 读取当前配置；文件不存在时返回 `{}` |
| PATCH | `/api/v1/local-config` | 按对象递归合并后写回，推荐用法 |
| PUT | `/api/v1/local-config` | 整份替换 |

PATCH 示例：

```powershell
curl.exe -X PATCH http://localhost:8201/api/v1/local-config `
  -H "Content-Type: application/json" `
  -d '{"eggMapFilters":{"scope":"all","gate":"main","difficulty":"chaos","direction":"","dungeon":"s2","boss":"all"}}'
```

`settings.json` 里会得到：

```json
{
  "eggMapFilters": {
    "scope": "all",
    "gate": "main",
    "difficulty": "chaos",
    "direction": "",
    "dungeon": "s2",
    "boss": "all"
  }
}
```

## 目前谁在用它

- 抢蛋地图页（`frontend/src/components/EggAtlas.vue`）：筛选条件变化 200ms 后自动 PATCH
  `eggMapFilters`；下次打开地图页先 GET 恢复。字段：
  - `scope`: `all | current | historical`
  - `gate`: `main | sub`
  - `difficulty`: 难度 value，空串表示不限
  - `direction`: 方位 value，空串表示不限
  - `dungeon`: `all | s1 | s2`（S2 = 晶矿洞/潮汐）
  - `boss`: `all | yes | no`
- 上次查看的地图 id、点位完成标记仍然在浏览器 `localStorage`（`yimo:egg:last-map` /
  `yimo:egg:progress`），按浏览器保存，不跟仓库走。
- 伊莫图鉴的筛选条件（关键词/图鉴册/属性/定位/阶段/分布区域/形态/家园/移动/探索技能/排序）
  记在浏览器 `localStorage` 的 `yimo:aniimo:filters`，恢复时逐项对照当前数据校验，
  非法值自动忽略；每页行数与视图模式仍在 `yimo:aniimo:rows-per-page` / `yimo:aniimo:view-mode`。

## 重置

直接删除 `backend/local/settings.json` 即可（目录会被再次自动创建）。

`yimo.local-config-dir`（`application.yml`，默认 `./local`）可以改配置目录位置。
