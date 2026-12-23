# API 文档

后端默认地址 `http://localhost:8201`，前端开发服务器 `http://localhost:5201` 会把 `/api/**` 原样代理到后端。

命名约定：

- 不加 `/v1` 之类的版本前缀，路径直接从资源模块开始，例如 `/api/items`、`/api/egg-maps`、`/api/creatures`。
- 一个 Controller 对应一个模块；接口路径、响应体与模块名保持一致，例如 `GET /api/settings/egg-map-filters` 的响应就是筛选条件本身，不再套一层 `eggMapFilters`。
- 列表接口只返回卡片摘要并支持服务端筛选 / 排序 / 分页；完整详情由 `/{id}` 单独返回。
- 错误统一为 RFC 9457 `ProblemDetail`：`title` / `detail` / `status`，参数校验失败还会带 `fields`。
- 响应体没有 `charset`，中文按 UTF-8 字节返回；PowerShell 5.1 直接 `Invoke-RestMethod` 会乱码，需要显式按 UTF-8 解码。

## 数据集与运维

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/meta` | 数据集版本、数量、数据文件与告警 | [GET /api/meta](meta.md) |
| POST | `/api/admin/reload` | 重新装载 `backend/data`（需开启 `yimo.allow-reload`） | [POST /api/admin/reload](admin-reload.md) |

## 物品（Items）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/items` | 搜索 / 浏览物品 | [GET /api/items](items-list.md) |
| GET | `/api/items/{id}` | 物品详情（怎么造 / 能做什么） | [GET /api/items/{id}](items-detail.md) |
| GET | `/api/items/{id}/tree` | 依赖树 | [GET /api/items/{id}/tree](items-tree.md) |
| GET | `/api/items/{id}/requirements` | 反向前置条件（家园 / 设施等级） | [GET /api/items/{id}/requirements](items-requirements.md) |

## 合成计划（Craft）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| POST | `/api/craft/plan` | 依赖树 + 材料清单 + 合成步骤 + 工作站成本 | [POST /api/craft/plan](craft-plan.md) |

## 关系图（Graph）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/graph` | 关系图切片（可按目标节点与方向过滤） | [GET /api/graph](graph.md) |

## 设施（Stations）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/stations` | 全部设施及组件 | [GET /api/stations](stations-list.md) |
| GET | `/api/stations/{id}` | 单设施每级解锁与配方 | [GET /api/stations/{id}](stations-detail.md) |

## 抢蛋大作战（Egg Maps）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/egg-maps/meta` | 筛选项、点位类别与统计 | [GET /api/egg-maps/meta](egg-maps-meta.md) |
| GET | `/api/egg-maps` | 地图列表（服务端筛选 + 分页，只返回摘要） | [GET /api/egg-maps](egg-maps-list.md) |
| GET | `/api/egg-maps/{id}` | 单张地图完整点位、旧版点位与首领路线 | [GET /api/egg-maps/{id}](egg-maps-detail.md) |

## 伊莫图鉴（Creatures）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/creatures/meta` | 筛选项、属性克制表、编号索引与统计 | [GET /api/creatures/meta](creatures-meta.md) |
| GET | `/api/creatures` | 伊莫 / 形态列表（服务端筛选、排序、分页，只返回摘要） | [GET /api/creatures](creatures-list.md) |
| GET | `/api/creatures/{id}` | 单只伊莫完整资料 | [GET /api/creatures/{id}](creatures-detail.md) |

## 本机设置（Settings）

| 方法 | 路径 | 说明 | 文档 |
| --- | --- | --- | --- |
| GET | `/api/settings/egg-map-filters` | 读取抢蛋地图筛选条件 | [GET /api/settings/egg-map-filters](egg-map-filters-get.md) |
| PUT | `/api/settings/egg-map-filters` | 整份保存抢蛋地图筛选条件 | [PUT /api/settings/egg-map-filters](egg-map-filters-put.md) |

设置落在 `backend/local/settings.json`（`yimo.local-config-dir`，gitignore，不进仓库）。

## 返回体约定

- 日期字段为 ISO-8601 字符串或 `null`。
- 列表分页统一返回 `page`（从 1 开始）、`pageSize`、`total`、`totalPages`、`items`；`totalPages` 最小为 1。
- 地图 / 伊莫列表的 `items` 字段说明见各自文档；只有 `/{id}` 详情会返回重字段（点位、技能、装备、研究等）。
