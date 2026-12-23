# GET /api/creatures/{id}

单只伊莫的完整资料：全部形态的立绘、六维、技能、特性、探索 / 移动能力、推荐装备、共鸣升星、研究手册、生态观察与进化链。只有打开详情弹层或跳转进化链时才请求。

## 路径参数

| 参数 | 说明 |
| --- | --- |
| `id` | 伊莫内部 id，例如 `001`、`10007291` |

## 请求示例

```http
GET /api/creatures/001
```

## 响应

```json
{
  "id": "001",
  "dexNumber": "001",
  "dexRegion": null,
  "isSeasonNew": false,
  "album": "风吻平原",
  "hasPrismana": true,
  "prismanaSeasons": ["S1"],
  "seasonCollection": null,
  "seasonEventTitle": null,
  "subRegions": [],
  "number": 1,
  "aliases": [],
  "sortOrder": 1,
  "name": "小炭犬",
  "stage": "新生期",
  "elements": ["火"],
  "roles": ["输出"],
  "defaultFormKey": "Basic Form",
  "formCount": 3,
  "baseStats": { "hp": 60, "attack": 80, "defense": 60, "break": 60, "resistance": 60, "energy": 62 },
  "totalStats": 382,
  "image": "/aniimo/creatures/001.webp",
  "head": "/aniimo/heads/001.webp",
  "description": "…",
  "habitats": ["风吻平原"],
  "acquisitionText": "…",
  "evolutions": [
    { "id": "001", "name": "小炭犬", "parentId": null, "condition": null, "conditions": [] }
  ],
  "ecologyObservations": [
    { "name": "…", "clue": "…", "description": "…", "action": "…" }
  ],
  "forms": [
    {
      "key": "Basic Form",
      "slug": "basic",
      "name": "基础形态",
      "prototypeId": 1,
      "image": "/aniimo/creatures/001-0.webp",
      "head": null,
      "description": "…",
      "elements": ["火"],
      "roles": ["输出"],
      "stage": "新生期",
      "stats": { "hp": 60, "attack": 80, "defense": 60, "break": 60, "resistance": 60, "energy": 62 },
      "totalStats": 382,
      "skills": [],
      "traits": [],
      "explorationSkills": [],
      "traversalSkills": [],
      "habitats": ["风吻平原"],
      "acquisitionText": null,
      "acquisitionEvent": null,
      "spawnRules": null,
      "recommendedStats": [],
      "elementLevels": null,
      "ecologyObservations": [],
      "homes": [{ "id": 1000, "key": "Fire", "name": "火", "level": 1, "color": "#e26161", "icon": "…" }],
      "recommendedEquipment": [
        {
          "slug": "feather",
          "name": "蕴灵之羽",
          "icon": "…",
          "description": "…",
          "perLevel": [],
          "tiers": [{ "quality": 3, "cp": 12, "bonuses": [] }],
          "energy": []
        }
      ],
      "ascensions": [],
      "evolutionConditions": null,
      "research": null
    }
  ],
  "typeMatchup": {
    "strongAgainst": ["草", "冰"],
    "weakAgainst": ["水"],
    "vulnerableTo": ["水"],
    "resistantTo": ["草"]
  }
}
```

字段与前端 `frontend/src/api/aniimo.ts` 的 `AniimoCreature` 类型一一对应。上方示例为节选，技能 / 特性 / 研究 / 升星等数组在真实数据中可能更丰富。

## 错误

| 状态码 | 场景 |
| --- | --- |
| 404 | 伊莫 id 不存在（ProblemDetail） |

## 调用方

- `AniimoAtlas.vue` 的 `openDetail()` / `jumpToCreature()`。
- `AniimoDetail.vue` 内展示与进化链跳转。
