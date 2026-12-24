# 抢蛋大作战地图模块

站点入口：`http://localhost:5201/#egg` 是「抢蛋大作战」说明页，
`http://localhost:5201/#egg-map` 是「抢蛋大作战 · 地图」（顶部「首页 / 产物依赖图鉴 /
抢蛋大作战 / 抢蛋大作战 · 地图」导航 + 已打开页面 tab 条；首页为 `#/home`，旧的 `#egg` 仍兼容）。

## 1. 模块在哪

在 MuMu 模拟器里，千岛 App 的实际包名是 `tech.echoing.kuril`（v6.67.0），
「伊莫图鉴」是它的小程序容器 EchoMini 里的小程序：

| 项 | 值 |
| --- | --- |
| 小程序 appId | `echoKA6HmUQBF9ZbO38z` |
| 小程序包目录 | `/data/data/tech.echoing.kuril/kuril_mini_app/mini_app_run/echoKA6HmUQBF9ZbO38z/<version>/main` |
| 列表页 | `pages/egg-atlas/index`（标题「抢蛋小抄」） |
| 详情页 | `pages/egg-atlas/detail`（标题「抢蛋地图详情」） |
| 数据所在 | `logic.js` 内 `y0` / `P7` / `G3` 三个 `JSON.parse` 字面量 |
| 数据来源标注 | `y0.source = client 4157649`；`G3.source = https://map.lcx.cab/ym/index.php`（capturedAt 2026-09-23） |
| 旧版点位 | `P7`（30 张地图，1158 个点位，`categoryCounts` 与 `mapCount` 一致） |

结论：页面不是运行时由接口下发，而是整个地图库（含点位）内置在小程序包里。需要更新时重新拉包 + 重跑导出脚本即可。

### 拉包命令

```powershell
adb -s 127.0.0.1:16384 root
adb -s 127.0.0.1:16384 pull `
  /data/data/tech.echoing.kuril/kuril_mini_app/mini_app_run/echoKA6HmUQBF9ZbO38z `
  work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z
node scripts/extract-egg-maps.mjs
python -X utf8 scripts/build-egg-boss-routes.py
```

脚本会自动取 `work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z/` 下版本号最大的目录（当前是 `69`），
也可以 `--miniapp work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z/69` 指定。

`extract-egg-maps.mjs` 导出底图与点位后，可再运行 `scripts/build-egg-boss-routes.py`
（依赖 Python 3.10+ / Pillow / numpy）：默认以高置信亮地板（`lum>105`，避开 S2 洞穴暗色岩脊）
+ Chamfer 离墙净宽 + 8 方向 Dijkstra 求含首领地图的「正门 / 副门 → 首领房」居中最短路，
仅对深色门框断连的门回退到 `lum>70` + 15px 闭运算 + 暗区厚度惩罚；再经约束拉普拉斯平滑
与带亮地板碰撞校验的 RDP 抽稀，回写 `egg-maps.json` 中每张首领图的
`bossRoutes.main / bossRoutes.sub`（含平滑折线 `path`、分段 `steps`、距离对比与
「开局往左到第一个大房间后，一路往上到底」式口诀 `tip`）。

`scripts/build-egg-gate-exits.py` 计算每个入口房间上下左右四个方向的出门通路，归并为两级筛选
维度写回 `gateExits.main / sub`：`cat` = single(单通) / singleBlocked(单禁，三岔) / double(双通) /
quad(四方厅)，`form` = 英文方向码（单通 up/down/left/right，单禁为被挡方向，双通 up_down 等组合）。
**底图无法区分门洞图标与高墙**（40px 暗块两者相同），自动识别仅作占位（verified=false），
权威值来自 `scripts/gate-exits-override.json` 的人工标注（verified=true），改标注后重跑本脚本即可。
列表页「出口方向」筛选条按当前视角门（正门/副门）服务端过滤；旧「副门相对位置」筛选已隐藏。

## 2. 数据模型

导出脚本照搬小程序的合并逻辑：

- `Q6()`：把宝箱 `[id, x, y, quality, floor?]` 数组展开成点位
  （`category=宝箱`、`id=chest-<id>`、`quality=2..5`、`floor=1/2` 表示楼上），
  与 `points` 合并，得到最终 `points` 与 `pointCount`。
- `Z6()`：`current` = `y0.current` 的 35 张；`historical` = `P7` 旧版地图中
  不在当前轮换里的 7 张（A43、A44、A46、A47、A51、A52、A60），状态按 `y0.out` 标为
  `out`（已退出轮换）/ `unlisted`（轮换待核对）。
- 当前地图中 A31–A60 的 23 张都带 `legacy`（旧版点位），详情页可以切换查看。
- `difficulties`：`novice / hard / nightmare / chaos`（新手 / 困难 / 噩梦 / 混沌）；
  `A31–A40` 固定 `nightmare/chaos`，旧版 A41–A60 沿用 G3 的 difficulty。
- 失落地宫：`tide=true` 的是 S2 赛季新增地图「晶矿洞」（千岛里带「潮汐」字样），当前 10 张
  （A71–A80）；其余为 S1（没有名字）。当前轮换里 S1 25 张、S2 10 张，历史地图 7 张均为 S1。
- 方位：`a4()` 取当前门与另一扇门的坐标差，`|dx| > 10` / `|dy| > 10` 才计入对应方向，
  所以一张图可以同时匹配「左上」两个方向。
- 缩略图取景：`gatePreview` 把当前视角的门放大到 `100 / 0.67 = 149.25%` 后居中。
- 坐标范围是 1024×1024 的地图画布（点位 `x / 10.24 %`）。

### 数量（2026-12-20 抽取）

| 项 | 数量 |
| --- | --- |
| 当前轮换地图 | 35 张 / 7626 点位（基础点位 423 + 宝箱 7203） |
| 历史地图 | 7 张 / 206 点位 |
| 当前地图附带的旧版点位 | 23 张 |
| 旧版数据总量 | 30 张 / 1158 点位 |
| 地图底图 | 65 张 webp |
| 类别图标 | 9 个 webp |

类别：正门、副门、蛋巢、钥匙房、宝箱、限时挑战、传送入口、传送出口、首领。

## 3. 产物与接口

导出脚本输出：

- `backend/data/egg-maps.json`（1.6 MB，`schemaVersion` / `source` / `extractedAt` / `categories` /
  `difficultyOptions` / `directionOptions` / `current` / `historical`）
- `frontend/public/egg/maps/*.webp`（35 张当前 + 23 张旧版 + 7 张历史 = 65）
- `frontend/public/egg/icons/*.webp`（9 个）

后端：

- `EggMapService`：读取 `yimo.data-dir` 下的 `egg-maps.json`（按 mtime 缓存），
  找不到文件时回落到 classpath（`mvn package` 已把 `backend/data` 打进 jar）。
  列表接口 `GET /api/egg-maps` 在筛选分页的同时返回 `facets` 分面计数——
  每个维度选项在「其余条件不变、仅该维度换成此选项」时的命中数，前端据此把
  零命中的筛选项禁用置灰（互斥逻辑，如 难度=新手→首领·有=0、S2→单通=0）。
- `GET /api/egg-maps/meta`：筛选项、类别与统计（不含地图明细）。
- `GET /api/egg-maps`：**服务端筛选 + 分页**，只返回卡片摘要（门坐标、首领路线概要，不含点位）；
  参数：`scope` / `gate` / `difficulty` / `direction` / `dungeon` / `boss` / `page` / `pageSize`。
- `GET /api/egg-maps/{id}`：进入详情页时才请求，返回完整点位、旧版点位与首领路线折线；
  支持按 id 或 code 查询。
- 与合成数据分开装载，不进入 `GameData` 的配方图；文件里的 `version` 等字段不会覆盖配方数据版本。

前端：

- `frontend/src/components/HomeView.vue`：首页（物品/配方/工作站/地图/点位统计与模块入口卡片）；
  `App.vue` 负责顶部导航、已打开页面 tab 条与 hash 路由。
- `frontend/src/components/EggGuide.vue`：抢蛋说明页（hero、进局提示、9 个点位图例、4 步用法、
  失落地宫 S1/S2 说明、数据统计与「打开抢蛋地图」入口）。
- `frontend/src/components/EggAtlas.vue`：地图页（不含 hero / 说明，只有单行筛选条 + 结果）：
  负责筛选状态、本地设置恢复/保存、向后端请求筛选分页结果，以及打开详情时再请求单图；
  筛选条、卡片、详情分别拆成
  `EggFilterBar.vue` / `EggMapCard.vue` / `EggMapDetail.vue`。
  筛选条为 ALL / 当前 / 历史（默认 ALL）、失落地宫（ALL / S1 / S2）、初始位置正门/副门、
  另一扇门相对位置、难度、首领（ALL / 有 / 无）；9 张一页分页、上次查看、门距；
  含首领的地图卡片右上角有「首领」标识，左下角按当前视角门显示开局方向箭头与
  简短走法标签（如「← 一路向左」「← 先左后上」，本门更近时附「近」标，悬停看完整口诀）。
- `frontend/src/components/EggMapDetail.vue`：全屏浅色详情（地图拖拽/滚轮缩放/滑杆、
  类别图层、宝箱品质/地面/楼上筛选——**品质默认只选「金」**、新版/旧版点位切换、点位说明、完成标记）。
  宝箱标记同时用两套颜色：**填充色=品质（绿/蓝/紫/金，与品质筛选按钮同色），边框色=楼层
  （地面白框、楼上橙框）**，侧栏有边框颜色图例。
  含首领地图在侧栏顶部显示「首领路线」卡片：**展示开关默认开启**，起始门默认跟随外层
  「初始位置」筛选（`EggAtlas` 传入 `:initial-gate="filters.gate"`），详情内可切换正/副门
  （可一键「跟随列表」），并展示一句话口诀（如 A71 正门「一路向左（西），穿厅直达首领」）、
  双门距离对比与分段路标；底图上以 SVG `<polyline>` 叠加珊瑚红路线，线宽/端点按 `1/zoom`
  补偿保持清晰。切到旧版点位时自动收起路线并禁用开关，避免旧门坐标错位。
  底图只有 1024×1024，显示宽度超过原始像素密度（stageWidth × zoom > 1024）时给图片加
  `image-rendering: pixelated`，避免放大后被双线性插值糊掉；缩小回 100% 会恢复平滑。
- `frontend/src/utils/egg.ts`：方位、缩略图取景、点位标题与说明等规则。
- 地图筛选条件：`GET/PUT /api/settings/egg-map-filters`，落在 gitignore 的
  `backend/local/settings.json`，每个 clone 独立（详见 [local-config.md](local-config.md)）。
- localStorage：`yimo:egg:last-map`（上次查看的地图 id）、`yimo:egg:progress`（已完成点位
  `<code>:<realId>` 数组）、`yimo:open-tabs`（顶部 tab 条）。

## 4. 已验证（2026-12-24）

| 检查 | 结果 |
| --- | --- |
| `node scripts/extract-egg-maps.mjs` | 当前 35 / 7626，历史 7 / 206，底图 65，图标 9；正副门齐全性自检通过 |
| 与截图核对 | A31 `doorDistance=107`，列表显示「门距 107 米」 |
| `npm run build`（vue-tsc + vite） | 通过 |
| `mvn -q -DskipTests compile` | 通过 |
| `scripts/smoke-test.ps1` | 25 项全过（含抢蛋地图 meta / 列表筛选分页 / A31 详情 / 筛选设置 GET+PUT 断言） |
| `scripts/start-all.ps1` | 两个窗口启动，~150 秒内等就绪，8201 / 5201 均 OK |
| 无头 Edge 打开首页 | 默认首页；统计 7 物品 / 4 配方 / 6 工作站 / 42 地图 / 7832 点位；4 张入口卡片；顶部导航 + tab 条可用 |
| 无头 Edge 打开 `/#/egg` 说明页 | 9 个点位图例、4 步用法、地图入口；无地图卡片 |
| 无头 Edge 打开 `/#/egg-map` 地图页 | 无说明块；筛选条 6 组同一行；ALL 默认 42/42；失落地宫 S2 10/42；首屏 9 张卡片；筛选/翻页由 `GET /api/egg-maps?...` 服务端返回，点卡片才请求 `GET /api/egg-maps/{id}`；控制台无页面错误 |
| 无头打开 A31 详情 | 详情占满 1440×1000 且为浅色；默认品质「金」，地图上 43 个点（楼上 19 / 地面 12 个金箱 + 非宝箱）；宝箱边框色白/橙、品质选中色与点位一致；切旧版后 42 个点位；完成标记 1/278 → 清除后 0/42 |
| 无头切筛选 | 历史 7/7；当前轮换 + 新手 7/35；正门 + 困难 6/35 |
| 本地设置记忆筛选 | 选 S2 后 PUT `/api/settings/egg-map-filters` → `backend/local/settings.json`；刷新后 GET 恢复 10/42 且 S2 高亮 |

## 5. 已知边界 / 未验证

- 触屏双指缩放没有复刻（桌面是拖拽平移 + 滚轮/滑杆缩放）；小程序原版的双指手势和惯性未搬。
- 地图底图源文件只有 1024×1024，放大后的 pixelated 只能让边缘更利，不能凭空增加细节；
  想要真正高分辨率需要找到更高清的底图源重新导出。
- 不读小程序的云端同步字段 `eggRotation`：直接使用包内的标准朝向；
  `yimo:egg:progress` 是浏览器本地存储，不跨设备同步。
- 「当前轮换」按包内 `y0.current` 固定 35 张；没有实现小程序里云端下发轮换表覆盖内置数据的分支。
- 历史地图只保留与 `P7` 有交集的 7 张；若小程序后续把某张当前地图移出轮换，
  重新导出后 `historical` 会自动变化，页脚计数和 `smoke-test.ps1` 里的 35 / 7 断言需要同步改。
