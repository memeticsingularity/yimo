# 数据格式说明

数据目录：`backend/data/`（配置项 `yimo.data-dir`，默认 `./data`，相对后端工作目录）。

- 目录内**所有** `*.json` 文件都会被递归扫描、合并；
- 目录不存在或没有 JSON 时，回落到 jar 内的 `classpath:/data/**/*.json`；
- 每个文件是下面这个结构的**子集**，字段都可以省略：

```json
{
  "version": "0.1.0-demo",
  "updatedAt": "2026-11-02",
  "items": [],
  "recipes": [],
  "stations": []
}
```

合并规则：`items` / `recipes` / `stations` 取并集；`version` / `updatedAt` 以扫描顺序靠后的文件为准。
未知字段会被忽略（宽松反序列化），所以你可以自行加注释性字段而不影响加载。

## items[]

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | string | ✅ | 稳定标识（kebab-case），配方通过它引用物品 |
| `name` | string | ✅ | 中文名，缺省回落为 `id` |
| `englishName` | string | | 英文名，便于对照 wiki |
| `category` | string | | `material` / `incense` / `furniture` / `building` / `station` / `misc`，缺省 `misc` |
| `tier` | int | | 层级，缺省 1；影响排序与筛选 |
| `icon` | string | | emoji 或前端约定的图标 key，缺省 `❔` |
| `source` | string | | `craft` / `gather` / `drop` / `shop` / `quest`，缺省 `craft` |
| `tags` | string[] | | 自由标签，参与搜索 |
| `description` | string | | 说明 |

## recipes[]

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | string | ✅ | 配方标识，建议 `recipe:<产物>` 前缀 |
| `name` | string | | 配方名，缺省回落为 `id` |
| `output.itemId` | string | ✅ | 产出物品 id |
| `output.qty` | int | | 单次产出数量，缺省 1，必须 ≥ 1 |
| `ingredients[]` | object[] | | 每项 `{ "itemId": string, "qty": int }`，`qty` 缺省 1 |
| `station` | string | | 工作站 id（对应 `stations[].id`），省略表示徒手 |
| `seconds` | int | | 单次耗时（秒），用于估算总时长 |
| `priority` | int | | 同一产出多条配方时的默认优先级，**数值越大越优先**，缺省 0；相同则按 `id` 升序 |
| `unlock` | string | | 解锁条件（自由文本，前端原样展示） |
| `notes` | string | | 备注 |
| `tags` | string[] | | 标签 |

## stations[]

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | string | ✅ | 工作站标识，与 `recipes[].station` 对应 |
| `name` | string | ✅ | 名称 |
| `icon` | string | | 图标，缺省 `🛠` |
| `unlock` | string | | 解锁条件 |
| `description` | string | | 说明 |

> 想让「工作站本身的建造需求」也被算出来，需要在 `items[]` 里放一个 **相同 id** 的条目，
> 并给它一条产出配方。否则它只会作为「需要用到的工作站」出现，不会展开成本。

## 校验与告警

装载时会把下列问题写进 `/api/v1/meta` 的 `warnings`（并打日志），**不会**让服务起不来：

| 情况 | 处理 |
| --- | --- |
| 缺少 `id` 的条目 | 跳过该条 |
| `item.id` / `station.id` / `recipe.id` 重复 | 保留先出现的，跳过后来的 |
| 配方没有 `output.itemId` | 跳过该配方 |
| 配方产出不在 `items[]` 中 | 保留配方，告警 |
| 配方引用了不存在的材料 | 保留，该材料按基础材料处理，告警 |
| 配方引用了不存在的工作站 | 保留，告警 |
| 配方向依赖成环 | 装载时告警；展开时截断该分支并在计划 `warnings` 里说明 |
| JSON 语法错误 | 直接报错（`DataLoadingException`），不会半加载 |

## 一个最小编剧

目录里只有一个 `demo.json` 也能跑起来：

```json
{
  "items": [
    { "id": "log", "name": "原木", "source": "gather" },
    { "id": "plank", "name": "木板", "source": "craft", "tier": 2 }
  ],
  "recipes": [
    { "id": "recipe:plank", "output": { "itemId": "plank", "qty": 1 },
      "ingredients": [{ "itemId": "log", "qty": 2 }], "seconds": 5 }
  ]
}
```

然后：

```powershell
curl.exe -X POST http://localhost:8080/api/v1/craft/plan `
  -H "Content-Type: application/json" `
  -d '{"targetId":"plank","quantity":3}'
```

会得到「做 3 个木板 → 3 次合成 → 需要 6 个原木」的完整结果。
