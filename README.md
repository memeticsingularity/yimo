# 伊莫 · 产物依赖图鉴（yimo-wiki）

给《伊莫》（Aniimo）的家园玩法做的一个**产物依赖查询器**：输入一个产物，它只保留与这个产物相关的东西，
告诉你**还需要哪些材料、每种要多少、按什么顺序做、在哪个工作站做、一共多少合成次数与耗时**。

它不是「数据库里存一堆表然后 join」，而是把 JSON 编排成一张有向图，在内存里做切片与展开——
所以想要的那种 neo4j 效果（只显示相关子图）是接口层面的天然结果，而不是前端 hack。

```
后端 Spring Boot 4.1.2 (Java 21 / Jackson 3)   ← REST /api/**  →   前端 Vue 3.5 + Vite 8 + Element Plus + ECharts
                        ↑                                                    ↑
             backend/data/*.json（唯一数据源）                        依赖树 / 材料清单 / 合成步骤 / 关系图
```

## 目录结构

```
yimo/
├─ backend/                     Spring Boot 后端（前后端分离，无数据库）
│  ├─ data/                     ★ 游戏数据，唯一数据源，按主题拆成多个 JSON
│  │  ├─ items.json             产物 / 材料 / 工作站条目
│  │  ├─ recipes.json           配方（产物 ← 材料）
│  │  └─ stations.json          工作站元信息
│  └─ src/main/java/com/yimo/wiki/
│     ├─ domain/                域模型 + GameData（不可变数据快照与索引）
│     ├─ data/                  DataLoader（文件系统热重载 / classpath 兜底）、GameDataService
│     ├─ graph/                 CraftPlanner（依赖展开）、GraphService（子图切片）
│     └─ api/                   REST 控制器、DTO、统一错误处理
├─ frontend/                    Vue 3 + TS 前端
│  └─ src/
│     ├─ api/                   fetch 封装与 DTO 类型
│     ├─ components/            依赖树 / 材料表格 / 步骤时间线 / 工作站面板 / ECharts 关系图 / 库存编辑器
│     └─ App.vue                搜索 + 计划 + 关系图的主界面
├─ docs/                        设计说明与数据格式
│  └─ api/                      ★ REST 接口文档，一个接口一个 md（入口 docs/api/README.md）
└─ scripts/                     启动与冒烟测试脚本
```

## 技术栈与版本

| 层 | 选型 | 说明 |
| --- | --- | --- |
| 后端框架 | Spring Boot **4.1.2**（Spring Framework 7） | 4.1.2 是撰写时的最新正式版；`spring-boot-starter-web` 已废弃，用 `spring-boot-starter-webmvc` |
| JSON | Jackson **3**（`tools.jackson.*`） | Boot 4 已切换到 Jackson 3，包名从 `com.fasterxml.jackson.databind` 变成 `tools.jackson.databind` |
| 运行环境 | Java 21+（本机用 JDK 25 验证） | Boot 4 基线为 Java 17 |
| 存储 | **无数据库**，JSON 文件 | 数据是可手改、可 diff、可版本管理的纯文本 |
| 前端 | Vue 3.5.44 + TypeScript + Vite 8 | `vue-tsc` 做类型校验 |
| 组件库 | Element Plus 2.14.7 | 表格、标签、时间线、输入、弹层等 |
| 可视化 | ECharts 6.1.0（`graph` 力导向图） | 只按需引入 graph 图表，控制包体 |

> TypeScript 固定在 5.9.3：npm 上最新的 7.x 是 Go 原生重写版，`vue-tsc` 依赖 TS 的编译器 API，尚不兼容。

## 快速开始

### 0. 一键启动（推荐）

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
# 自动打开浏览器
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -Open
# 停止本项目的 8201 / 5201 进程
powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1
```

`start-all.ps1` 会各开一个 PowerShell 窗口跑 `dev-backend.ps1` / `dev-frontend.ps1`，
并轮询到后端 `/api/meta` 和前端首页都就绪后打印地址（最长约 150 秒）。抢蛋地图入口是
`http://localhost:5201/#egg`。端口已在监听时会自动跳过对应端。

### 1. 后端

```powershell
cd backend
mvn spring-boot:run          # 没装 Maven 就用 .\mvnw.cmd spring-boot:run，或直接在 IDEA 里运行 YimoWikiApplication
# 启动后 http://localhost:8201/api/meta
```

仓库里带 Maven Wrapper（`backend/mvnw.cmd`），不装 Maven 也能构建；
`scripts/dev-backend.ps1` 会自动在 PATH、IDEA 自带 Maven、mvnw 之间挑一个。

### 2. 前端

```powershell
cd frontend
npm install
npm run dev                  # http://localhost:5201
```

Vite 已把 `/api` 代理到 `http://localhost:8201`，所以前端不需要配 CORS。
若前后端分开部署，构建前设置 `VITE_API_BASE=https://your-api-host`，并同步 `yimo.cors-allowed-origins`。

### 3. 测试

```powershell
cd backend
mvn test                     # 单元测试：展开 / 取整 / 库存抵扣 / 环 / 拓扑序 / 子图切片 / 数据装载

# 后端启动后，另开一个窗口做接口级冒烟测试（Windows PowerShell 5.1 与 PowerShell 7 均可）
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
```

脚本都是 **UTF-8 with BOM** 保存的：Windows PowerShell 5.1 会按系统编码读无 BOM 文件，
中文注释会让它语法报错。用别的编辑器改脚本时请保留 BOM。

顺带一提：PS 5.1 的 `Invoke-RestMethod` 会把没有 `charset` 的 JSON 当成 Latin-1 解码，
所以直接 `Invoke-RestMethod` 看到的中文是乱码——接口本身返回的是正确的 UTF-8 字节，浏览器与 curl 都正常。

## 抢蛋大作战地图

站点顶部是「首页 / 产物依赖图鉴 / 抢蛋大作战 / 抢蛋大作战 · 地图」导航，下面还有一条已打开页面的 tab 条，
两者一起固定在页面顶部；
可以用 hash 直达：`#/home`、`#/craft`、`#/egg`、`#/egg-map`（旧的 `#egg`、`#craft` 也兼容）。

- 数据来自千岛「伊莫图鉴」小程序的 `pages/egg-atlas/*`（内置 `y0` / `P7` / `G3` 数据），
  完整链路、字段说明和校验记录见 [docs/egg-maps.md](docs/egg-maps.md)。
- 当前轮换 **35 张 / 7626 点位**，历史地图 **7 张 / 206 点位**；数据文件 `backend/data/egg-maps.json`
  由 `node scripts/extract-egg-maps.mjs` 导出，再运行 `python -X utf8 scripts/build-egg-boss-routes.py`
  可为 13 张含首领地图补充「正门 / 副门 → 首领房」最短步行路线与一句话口诀（`bossRoutes`），
  底图与图标在 `frontend/public/egg/`。
- 列表页首领卡片左下角直接显示开局方向箭头与走法标签（如「← 一路向左」「← 先左后上」）；
  详情页侧栏「首领路线」卡片默认开启路线叠加，起始门自动跟随外层「初始位置」筛选，
  详情内可切换正/副门，并显示「一路向左，穿厅直达首领」等口诀与双门远近提示。
- 列表接口返回分面计数（facets）：每个筛选项在「其余条件不变」下的命中数，0 命中的选项
  自动禁用置灰（如难度=新手时「首领·有」不可用、S2 时「单通」不可用）；分页条常驻
  「共 N 条 + 每页 N 条」下拉，不足一页也完整呈现。
- 抢蛋拆成两个页面：`#/egg` 是「抢蛋大作战」说明页（图例、用法、地图入口），
  `#/egg-map` 是「抢蛋大作战 · 地图」——不含说明，只有一行筛选条和结果卡片。
- 后端接口拆成三份：`GET /api/egg-maps/meta`（筛选项与统计）、
  `GET /api/egg-maps`（**服务端筛选 + 分页**，只返回卡片摘要）、
  `GET /api/egg-maps/{id}`（进入详情页才请求完整点位与首领路线）。地图页筛选条是
  ALL/当前/历史、失落地宫（ALL/S1/S2，S2=晶矿洞/潮汐）、初始位置正门/副门、
  出口方向（不限/单通/单禁/双通/四方厅 + 第二级形态：单通选通路方向、单禁选被挡方向、双通选方向组合）、
  难度（默认 ALL）、首领（ALL/有/无），有首领的地图卡片右上角带「首领」标识；
  详情页全屏浅色主题，默认只显示金品质宝箱；宝箱用品质颜色填充（绿/蓝/紫/金）、
  楼层颜色描边（地面白框、楼上橙框）；放大超过底图原始分辨率时切 pixelated 避免插值发糊。
  另有点位图层、品质/楼层筛选、旧版点位切换和本地点位完成标记。
- 地图筛选条件通过 `GET/PUT /api/settings/egg-map-filters` 自动记到
  `backend/local/settings.json`（gitignore 的本地私有目录），响应体就是筛选条件本身；
  下次打开自动恢复。说明页和图例在 [`docs/egg-maps.md`](docs/egg-maps.md)，
  完整接口文档在 [`docs/api/`](docs/api/README.md)。

## 伊莫图鉴

顶部导航「🐾 伊莫图鉴」或首页卡片直达 `http://localhost:5201/#/aniimo`：

- 从 MuMu 模拟器的千岛「伊莫图鉴」小程序包导出 **139 只伊莫 / 342 个形态**（约 3.6 MB 数据 +
  342 张裁边 WebP 立绘、210 个图鉴头像、九元素/定位/家园/装备图标），完整链路与字段说明见
  [docs/aniimo-dex.md](docs/aniimo-dex.md)。
- 重新导出：拉包后运行 `node scripts/extract-aniimo.mjs`（自动下载缓存、切雪碧图并生成
  `backend/data/aniimo.json`）。
- 支持按编号/名称/技能/特性/分布区域搜索，按地图册（风吻平原 / 潮音群岛）、S1/S2 虹光形态与活动典藏、
  九元素、定位（带图标）、阶段、分布区域筛选，并按视口大小动态分页；
  详情页包含多形态切换、六维属性条、推荐装备（稀有/史诗/传说三档）、技能特性、分支进化链跳转、
  共鸣升星、研究手册与生态观察，并内置可交互的 **9×9 属性克制表**。
- 后端接口同样拆成三份：`GET /api/creatures/meta`（筛选项 / 属性克制表 / 索引）、
  `GET /api/creatures`（**服务端筛选、排序、分页**，只返回卡片摘要）、
  `GET /api/creatures/{id}`（进入详情弹层才请求技能 / 装备 / 研究等完整资料）。

## 数据怎么加

改 `backend/data/*.json` → 调一次 `POST /api/admin/reload`（页面上有「重载数据」按钮），**不用重启**。
JSON 允许拆成任意多个文件，加载器会递归合并，所以可以按主题慢慢补：`items-materials.json`、`recipes-incense.json`……

```jsonc
// items.json —— 一个物品 / 材料 / 工作站条目
{
  "id": "aromathyst",          // 稳定标识，配方都引用它
  "name": "香晶",
  "englishName": "Aromathyst",
  "category": "incense",       // material / incense / furniture / building / station / misc
  "tier": 2,                   // 层级，用于排序与视觉分级
  "icon": "🕯️",
  "source": "craft",           // craft / gather / drop / shop / quest
  "tags": ["调香", "家园"],
  "description": "调香台产出的基础香晶"
}
```

```jsonc
// recipes.json —— 一条配方
{
  "id": "recipe:aromathyst-quick",
  "name": "高速配方·香晶",
  "output": { "itemId": "aromathyst", "qty": 2 },
  "ingredients": [
    { "itemId": "honey", "qty": 1 },
    { "itemId": "crystal-powder", "qty": 1 }
  ],
  "station": "aroma-table",    // 工作站 id，省略表示徒手
  "seconds": 30,
  "priority": 20,              // 同一产出有多条配方时，数值大的优先
  "unlock": "家园等级 3",
  "notes": "同产出的第二条配方"
}
```

字段的完整含义见 [docs/data-format.md](docs/data-format.md)。
几个约定，写数据时值得知道：

- **`source: "craft"` 却没有配方** → 会被当作基础材料，并在 `/api/meta` 的 `warnings` 里提示；
- **配方引用了不存在的 item** → 只告警不报错，该材料按基础材料处理（方便先写配方后补条目）；
- **配方成环** → 装载时就检测出来，展开时截断，不会把后端转死；
- **站台也是物品**：工作站的 cost 要能被算出来，就得在 `items.json` 里也有同 id 的条目，并在 `stations.json` 里登记。

## 本地私有配置

`backend/local/` 已加入 `.gitignore`，用来存每个 clone 自己的偏好，不进仓库。
后端用 `GET / PUT /api/settings/egg-map-filters` 读写 `backend/local/settings.json` 里的
抢蛋地图筛选条件（响应体直接是筛选对象），刷新/重开页面后恢复。
接口、字段和重置方式见 [docs/local-config.md](docs/local-config.md)。

## 接口

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/api/meta` | 数据版本、物品/配方/工作站数量、分类、数据来源文件、数据告警 |
| GET | `/api/items?keyword=&category=&source=&limit=` | 搜索 / 浏览（前端输入框的远程数据源） |
| GET | `/api/items/{id}` | 详情：怎么造出来（producedBy）+ 能用来做什么（usedBy） |
| GET | `/api/items/{id}/tree?qty=&recipeId=` | 只要依赖树 |
| GET | `/api/items/{id}/requirements` | **反向追溯**：产物 → 设施等级 → 组件等级 → 折算房车等级，附环境 / 耗时 / 能量 |
| POST | `/api/craft/plan` | **核心**：依赖树 + 材料清单 + 有序合成步骤 + 工作站成本 |
| GET | `/api/graph?rootId=&depth=&direction=down\|up\|both&limit=` | 关系图切片，不带 `rootId` 给全量图 |
| GET | `/api/stations` · `/api/stations/{id}` | 设施与组件详情：每级解锁、所需房车等级、该级可产配方 |
| GET | `/api/egg-maps/meta` | 抢蛋地图筛选项、类别与统计 |
| GET | `/api/egg-maps` | 抢蛋地图列表：服务端筛选 + 分页，返回摘要（不含点位） |
| GET | `/api/egg-maps/{id}` | 单张抢蛋地图完整点位、旧版点位与首领路线 |
| GET | `/api/creatures/meta` | 伊莫图鉴筛选项、属性克制表、编号索引与统计 |
| GET | `/api/creatures` | 伊莫 / 形态列表：服务端筛选、排序、分页，返回卡片摘要 |
| GET | `/api/creatures/{id}` | 单只伊莫完整资料 |
| GET | `/api/settings/egg-map-filters` | 读取本机保存的抢蛋地图筛选条件 |
| PUT | `/api/settings/egg-map-filters` | 整份保存抢蛋地图筛选条件 |
| POST | `/api/admin/reload` | 重新装载 `backend/data`（`yimo.allow-reload=true` 时可用） |

每个接口的字段、示例与错误码见 [`docs/api/`](docs/api/README.md)（一个接口一个 md）。

合成计划请求体：

```jsonc
{
  "targetId": "grand-aviary",   // 必填
  "quantity": 1,                // 目标数量
  "owned": { "log": 4 },        // 已有库存，从上层开始逐级抵扣
  "maxDepth": 16,               // 展开深度上限
  "recipeOverrides": { "aromathyst": "recipe:aromathyst-base" },  // 指定某物品用哪条配方
  "includeStations": true       // 额外算出工作站本身的建造需求
}
```

错误一律是 RFC 9457 `ProblemDetail`（`title` / `detail` / `status`，参数校验失败还带 `fields`）。

## 图算法的约定

1. **边的方向**：`消费方 → 被消费方`。顺着边是「做它需要什么」，逆着边是「它能用来做什么」。
2. **展开**：只要有配方就继续往下，直到没有配方，那些叶子就是基础材料。
3. **取整**：合成次数 = ⌈需求 ÷ 单次产量⌉，多出来的产出在树的节点上用 `surplus` 标出。
4. **库存抵扣**：`owned` 从上往下消耗，抵掉的子树不再展开，也不会出现在材料清单里。
5. **截断**：超深度、遇环、未知物品都会截断并写进 `warnings`，绝不静默死循环。
6. **步骤排序**：对「用到的配方」做拓扑排序（先做底层材料），步骤里的 `runs` 与该配方总需求一致。
7. **子图切片**：从目标节点做定向 BFS，只返回可达节点与它们的边——这就是「过滤掉不相关内容」。

## 验证记录（2026-12-24 更新）

| 项目 | 结果 |
| --- | --- |
| `mvn test` | 35 个测试全绿（AniimoService 6 / EggMapService 5 / CraftPlanner 8 / GraphService 6 / DataLoader 5 / RequirementsService 3 / LocalConfigService 1 / 上下文 1） |
| `scripts/smoke-test.ps1` | 25 项接口断言全绿（新路径 `/api/**`；含抢蛋地图筛选分页 / 详情、伊莫图鉴筛选分页 / 详情、筛选设置 GET/PUT） |
| 伊莫图鉴导出与无头验收（`node scripts/extract-aniimo.mjs`） | 139 只伊莫 / 342 形态立绘；首页统计 139 伊莫；小炭犬六维 382、3 形态切换与 9×9 克制表通过 |
| `npm run build`（`vue-tsc -b` + `vite build`） | 通过，产出 `frontend/dist` |
| `scripts/start-all.ps1` | 后端 8201 / 前端 5201 均就绪，页面与 `/api` 代理可达 |
| `node scripts/extract-egg-maps.mjs` | 当前 35 张 / 7626 点位，历史 7 张 / 206 点位，底图 65 张，图标 9 个 |
| 无头 Edge 冒烟（首页 / 顶部导航） | 默认进入首页，统计 7 物品 / 4 配方 / 6 工作站 / 42 地图 / 7832 点位；4 张入口卡片；顶部导航与 tab 条可切换/关闭页面 |
| 无头 Edge 冒烟（`/#/egg` 说明页） | 9 个点位图例、4 步用法、地图入口按钮；无地图卡片 |
| 无头 Edge 冒烟（`/#/egg-map` 地图页） | 无说明块；筛选条 6 组同一行；ALL 默认 42/42、失落地宫 S2 10/42；首屏 9 张卡片；筛选变化后由 `GET /api/egg-maps?...` 服务端筛选分页返回；点卡片才请求 `GET /api/egg-maps/{id}` 并打开详情；刷新后从 `GET /api/settings/egg-map-filters` 恢复 S2 10/42；无页面错误 |
| 无头 Edge 冒烟（`/#/aniimo` 图鉴页） | 首屏 12 张卡片（6×2）；搜索「小炭犬」由 `GET /api/creatures?keyword=...` 返回 1 张；点卡片才请求 `GET /api/creatures/001` 打开详情；无页面错误 |
| 列表接口体积 | 抢蛋地图列表 3.6 KB（原整包约 1.6 MB）、伊莫图鉴列表 29 KB（原整包约 2 MB）；首页/说明页只用 `/meta`（约 1.3 KB / 20 KB） |

## 已知边界

- 合成数据目前是 `version: 0.2.0` 的 7 个物品 / 4 条配方，仍在补充；
- 目前一个配方只有一个产出物，`output` 单值；多种产出需要扩展 `OutputSpec`；
- 工作站成本只展开一层（避免「造台需要台」的无意义递归）；
- 未做鉴权与写入接口（数据走 git，不通过 API 改）；
- 前端首包约 1.5 MB（gzip 487 kB），因为 Element Plus 是**全量引入**；后续要瘦身可以换
  `unplugin-vue-components` 按需引入，或把 ECharts 关系图做成异步分包。
- 抢蛋地图的触摸手势、云端轮换覆盖等边界见 [docs/egg-maps.md](docs/egg-maps.md)。
- 本地配置只存在当前 clone / 当前机器，不跨设备同步。
