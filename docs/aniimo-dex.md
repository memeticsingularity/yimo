# 伊莫图鉴模块

站点入口：`http://localhost:5173/#/aniimo`（顶部导航「🐾 伊莫图鉴」，首页第一张卡片直达）。

## 1. 数据来源与提取链路

与抢蛋地图共用 MuMu 模拟器里的千岛 App（`tech.echoing.kuril`）「伊莫图鉴」小程序包
（appId `echoKA6HmUQBF9ZbO38z`，本次导出包版本 `69`）。伊莫资料同样**内置在小程序 `logic.js` 的
`JSON.parse` 字面量**中，不是运行时接口下发：

| 小程序变量 | 内容 |
| --- | --- |
| `O2` | 139 只伊莫主表（含 `forms` 多形态数组：立绘、简介、元素、定位、阶段、六维、技能、特性、探索技能、分布区域、进化条件、生态观察） |
| `n0` | 形态档案（96×96 头像路径、家园工作适应性 `homes`、属性/定位元数据） |
| `B1` + `form.recommendedEquipment` | 各形态推荐装备 slug 列表 + `records` 装备详情（基础效果、每级成长、稀有/史诗/传说三档 CP 与伤害加深、耗能词条；含新版挂在 form 上的推荐搭配） |
| `T2` + `form.progression` | 各形态共鸣升星（1–6 阶所需等级、加成、晶露与元素石材料） |
| `du` | 部分 S2 伊莫的研究手册任务、捕捉成功率、性格、作息与区域等级 |
| `go` + `form.acquisitionText` / `spawnRules` / `recommendedStats` | 获取方式、出没条件与刷新规则、推荐主属性；导出时与顶层字段合并 |
| `a5` | 9×9 属性克制矩阵（火/水/草/电/冰/土/风/光/暗，克制 1.6× / 同系或抵抗 0.625× / 一般 1×） |
| `Na` + `S0` | `packed-image:*` 到两张 2048×2048 WebP 雪碧图的帧坐标映射（`S0.frames` 含 `x/y/width/height/side/dx/dy`） |

> **编号说明**：列表与详情展示统一使用小程序的 `nu()` 规则：`String(displayNumber || clientDexNumber || id).padStart(3, '0')`。
> 例如 `10007291 火汽龟` 的展示编号为 **NO.121**；部分 S2 条目（如 `084 珊壳鱼`）与主世界存在同号，页面上会带 `S2` 角标区分，
> 原始原型 ID 仅在详情副标题以小字 `ID xxxxx` 保留。

### 一键导出命令

```powershell
adb -s 127.0.0.1:16384 root
adb -s 127.0.0.1:16384 pull `
  /data/data/tech.echoing.kuril/kuril_mini_app/mini_app_run/echoKA6HmUQBF9ZbO38z `
  work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z

node scripts/extract-aniimo.mjs
# 内部会自动调用：python -X utf8 scripts/slice-aniimo-assets.py work/aniimo_extract/manifest.json
```

- 首次运行会把立绘 PNG 与技能图标并发下载到 `work/aniimo_extract/cache/`（gitignored），
  之后重跑直接命中缓存（约 3 秒）。
- 立绘自动裁掉透明边距并导出为 ≤640px 的 WebP（采用**临时文件 + 原子替换**，且重跑时会自动重生成任何 ≤100 字节的损坏文件，
  导出末尾带完整性校验）；图鉴头像、元素/定位/家园/装备图标按 `S0.frames` 从雪碧图精确切出（保留 `dx/dy` 对齐）。
- 排序与编号：列表与详情展示统一使用小程序的 `nu()` 规则（`displayNumber` 补零到 3 位，如 `10007291 火汽龟` → `NO.121`），
  排序按 `Number(dexNumber)` 升序，同号时主世界排在 S2 之前。
- **图鉴册与赛季**：地图册（`album`）结合 `Z2.byCreature.mapHabitats`、`dexRegion` 与 S2 子区域（冰风海岸 / 潮岚之屿 /
  激流峡谷 / 垂天崖瀑 / 夕阳海原 / 凛寒霜境 / 新月海湾 / 绯虹湿地）归为「风吻平原 / 潮音群岛 / 其他」；
  赛季（`season`）按 `isSeasonNew` / `catalogWave` / S2 区域归为 `S1 / S2`；同行手册、传说之旅、赛季成就与
  「伊莫大发现 / 奇想共鸣」等活动获取条目标记 `isSeasonCollection`。

### 导出数量（2026-12-20）

| 项 | 数量 |
| --- | --- |
| 伊莫 | 139 只（`backend/data/aniimo.json`，约 3.6 MB） |
| 形态 | 342 个（立绘 `frontend/public/aniimo/creatures/*.webp` 全覆盖） |
| 图鉴头像 | 210 个（`heads/*.webp`） |
| 推荐装备 | 7 件（伏击披风、猛兽之牙、爆燃拳套等；覆盖 261 个形态） |
| 属性克制矩阵 | 9 × 9 |

## 2. 后端与接口

- `AniimoService`：与 `EggMapService` 同构，优先读 `yimo.data-dir` 下的 `aniimo.json`
  （按 mtime 缓存），找不到时回落到 jar 内 `classpath:/data/aniimo.json`。
- `GET /api/v1/aniimo`：返回整包（元素、定位、克制矩阵、装备库、139 只伊莫全量资料），
  列表筛选、形态切换均在浏览器本地完成。
- `GET /api/v1/aniimo/{id}`：按编号返回单只伊莫（如 `/api/v1/aniimo/001`），不存在返回 404。

## 3. 前端功能

- `AniimoAtlas.vue`：关键字（编号/名称/技能/特性/家园能力/分布区域）、图鉴册（地图册：风吻平原 / 潮音群岛；
  赛季：S1 / S2 / 活动典藏）、九元素、五定位（带图标）、阶段、分布区域筛选；支持按图鉴编号 / 六维总和 / 形态数量排序。
  网格采用**视口自适应分页**（`ResizeObserver` 按容器宽度算列数、按视口剩余高度算完整行数，也可手动固定 2/3/4 行并记入
  `localStorage`），避免一次性渲染 139 张卡片。
- `AniimoDetail.vue`：全屏浅色详情（`Teleport` + `Esc` 关闭，支持深色模式）：
  - 立绘 + 形态切换（如小炭犬「基础形态 / 高地形态 / 山林形态」，立绘、简介、技能、分布随之切换）；
  - 元素徽章 + 定位 + 克制/被克/抵抗摘要；
  - 简介、家园工作适应性、探索技能、分支进化链（可点击跳转到进化后的伊莫）、获取方式；
  - 深色六维属性卡（总属性 + 生命/攻击/物防/击破/魔防/回能条形图）；
  - 推荐装备卡（复刻小程序的稀有 +3% / 史诗 +5% / 传说 +10% 三档配色与 CP，可展开每级成长与耗能词条）；
  - 技能列表（威力/冷却/耗能/物理或魔法）、特性、分布区域、共鸣升星、研究手册与生态观察。
- `AniimoTypeChart.vue`：可交互 9×9 属性克制表，点击属性可高亮整行并列出克制（×1.6）与被抵抗（×0.625）目标。

## 4. 验证记录（2026-12-20）

| 检查 | 结果 |
| --- | --- |
| `node scripts/extract-aniimo.mjs` | 139 只 / 342 形态，342 张立绘、210 个头像、735 个技能/特性/探索图标全部落地，无回退告警 |
| `mvn test` | 26 个测试全绿（新增 `AniimoServiceTest` 2 项：全量装载、classpath 回退、火汽龟 NO.121 与生态观察校验） |
| `scripts/smoke-test.ps1` | 22 项断言全绿（含小炭犬与火汽龟 NO.121 / 3 条生态观察接口断言） |
| `npm run build`（`vue-tsc -b` + `vite build`） | 通过 |
| 无头 Edge 验收（`work/pw/verify-aniimo.mjs`） | 首页统计 139 伊莫；列表 139 张卡、火属性筛选 19 只；小炭犬详情六维 67/90/60/40/57/68 = 382，猛兽之牙 +3%/+5%/+10%，高地形态切换正常，克制表 81 格；控制台 0 报错 |

## 5. 已知边界

- 推荐装备仅覆盖小程序 `B1` 已收录的 7 件；未收录的携带物（`A` 道具库中的其余装备）暂无推荐搭配关系。
- 小程序中 `L0`（24 件携带物效果库）与 `O2` 推荐装备（`B1.records` 7 件）口径不同，当前页面以与伊莫直接关联的 `B1` 为准。
- 触屏双指缩放在移动端未单独适配；详情页在窄屏下自动折叠为单列布局。
