# GET /api/creatures

伊莫图鉴列表：**服务端**筛选、排序与分页，只返回卡片摘要。完整技能 / 装备 / 研究资料在 `GET /api/creatures/{id}`。

## 查询参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `keyword` | string | 空 | 匹配 id、图鉴编号、名称、别名、分布区域、形态名、技能 / 特性 / 家园技能名、推荐属性；最长 100 字符 |
| `album` | string | 空 | 空 / `风吻平原` / `潮音群岛` / `prismana` / `prismana-S1` / `prismana-S2` / `event-S1` / `event-S2` |
| `element` | string | 空 | 属性名（如 `火`） |
| `role` | string | 空 | 定位名 |
| `stage` | string | 空 | 阶段（如 `新生期`） |
| `habitat` | string | 空 | 分布区域 |
| `form` | string | 空 | 形态名（如 `虹光形态`） |
| `home` | number | 空 | 家园技能 id（如 `1000`），与 `sortBy=homeLevel` 搭配 |
| `traversal` | string | 空 | 移动能力 id：`fly` / `swim` / `climb` |
| `explore` | string | 空 | 探索技能名 |
| `sortBy` | string | `number` | `number`（图鉴编号）/ `stats`（六维总和）/ `forms`（形态数）/ `homeLevel`（需传 `home`）/ `traversalLevel`（需传 `traversal`） |
| `viewMode` | string | `species` | `species`：一只伊莫一张卡片（含全部形态摘要供轮播）；`forms`：一个形态一张卡片 |
| `page` | number | 1 | 页码，从 1 开始 |
| `pageSize` | number | 9 | 每页数量，1–200（超过 200 按 200 处理） |

## 请求示例

```http
GET /api/creatures?keyword=小炭犬&viewMode=species&page=1&pageSize=9
GET /api/creatures?album=prismana&sortBy=stats&page=1&pageSize=24
```

## 响应

```json
{
  "viewMode": "species",
  "page": 1,
  "pageSize": 9,
  "total": 139,
  "totalPages": 16,
  "items": [
    {
      "key": "001",
      "creature": {
        "id": "001",
        "dexNumber": "001",
        "album": "风吻平原",
        "hasPrismana": true,
        "prismanaSeasons": ["S1"],
        "seasonCollection": null,
        "seasonEventTitle": null,
        "sortOrder": 1,
        "name": "小炭犬",
        "stage": "新生期",
        "elements": ["火"],
        "roles": ["输出"],
        "defaultFormKey": "Basic Form",
        "formCount": 3,
        "totalStats": 382,
        "image": "/aniimo/creatures/001.webp",
        "head": "/aniimo/heads/001.webp",
        "habitats": ["风吻平原"],
        "forms": [
          {
            "key": "Basic Form",
            "name": "基础形态",
            "image": "/aniimo/creatures/001-0.webp",
            "elements": ["火"],
            "roles": ["输出"],
            "stage": "新生期",
            "homes": [{ "id": 1000, "name": "火", "level": 1, "color": "#e26161", "icon": "…" }],
            "traversalSkills": [],
            "habitats": ["风吻平原"]
          }
        ]
      },
      "form": { "key": "Basic Form", "name": "基础形态", "image": "/aniimo/creatures/001-0.webp" },
      "formIndex": 0,
      "multi": true
    }
  ]
}
```

### 摘要包含什么

- `creature`：卡片所需的编号、名称、图鉴册、赛季标记、形态数量、立绘与形态摘要。
- `creature.forms[]`：形态立绘、属性 / 定位 / 阶段、家园与移动能力、分布区域。
- `item.form`：当前卡片要展示的形态（物种模式默认第 0 个，传入 `form` 时定位到该形态；形态模式就是该张卡片对应的形态）。
- `item.multi`：物种模式下该伊莫是否有多个形态（用于轮播点）。
- **不包含**：技能、特性、探索技能说明、推荐装备、升星、研究手册、生态观察、进化链、属性克制（这些走详情接口），以及 `creature.evolutions`、`creature.ecologyObservations`。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 400 | 枚举 / 选项非法（如未知 `album`、`viewMode`、`sortBy`，`sortBy=homeLevel` 却没传 `home`）或分页参数非法 |

## 调用方

`frontend/src/components/AniimoAtlas.vue`：筛选条变化、搜索输入（防抖）、翻页、窗口大小变化导致每页数量变化时调用。
