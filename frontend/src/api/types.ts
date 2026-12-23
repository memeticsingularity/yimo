/**
 * 与后端 DTO 一一对应的类型（后端是 record，字段名即 JSON 键名）。
 */

export interface ItemSummary {
  id: string
  name: string
  englishName: string | null
  icon: string
  category: string
  source: string
  tier: number
  craftable: boolean
  tags: string[]
}

export interface ItemList {
  total: number
  items: ItemSummary[]
}

export interface IngredientView {
  itemId: string
  name: string
  icon: string
  qty: number
}

export interface RecipeView {
  id: string
  name: string
  outputItemId: string
  outputName: string
  outputIcon: string
  outputQty: number
  stationId: string | null
  stationName: string | null
  seconds: number | null
  unlock: string | null
  notes: string | null
  tags: string[]
  ingredients: IngredientView[]
}

export interface ItemDetail {
  id: string
  name: string
  englishName: string | null
  icon: string
  category: string
  source: string
  tier: number
  description: string | null
  tags: string[]
  craftable: boolean
  producedBy: RecipeView[]
  usedBy: RecipeView[]
}

export interface TreeNode {
  itemId: string
  name: string
  englishName: string | null
  icon: string
  category: string
  source: string
  tier: number
  qty: number
  ownedUsed: number
  raw: boolean
  truncated: boolean
  cycle: boolean
  recipeId: string | null
  recipeName: string | null
  stationId: string | null
  stationName: string | null
  craftRuns: number
  producedQty: number
  surplus: number
  children: TreeNode[]
}

export interface MaterialLine {
  itemId: string
  name: string
  icon: string
  category: string
  source: string
  qty: number
  description: string | null
  tags: string[]
}

export interface IngredientLine {
  itemId: string
  name: string
  icon: string
  qtyPerRun: number
  qtyTotal: number
}

export interface CraftStep {
  step: number
  recipeId: string
  recipeName: string
  outputItemId: string
  outputName: string
  outputIcon: string
  stationId: string | null
  stationName: string | null
  runs: number
  outputQtyPerRun: number
  totalOutput: number
  secondsPerRun: number | null
  totalSeconds: number | null
  ingredients: IngredientLine[]
}

export interface StationUsage {
  id: string
  name: string
  icon: string
  unlock: string | null
  recipeCount: number
}

export interface PlanResult {
  targetId: string
  targetName: string
  targetIcon: string
  quantity: number
  maxDepth: number
  tree: TreeNode
  rawMaterials: MaterialLine[]
  steps: CraftStep[]
  stations: StationUsage[]
  stationRequirements: TreeNode[]
  totalCraftRuns: number
  totalSeconds: number | null
  warnings: string[]
}

export interface PlanRequest {
  targetId: string
  quantity: number
  owned: Record<string, number>
  maxDepth: number
  recipeOverrides?: Record<string, string>
  includeStations: boolean
}

export interface GraphNode {
  id: string
  name: string
  icon: string
  category: string
  source: string
  tier: number
  craftable: boolean
  level: number
}

export interface GraphEdge {
  from: string
  to: string
  kind: string
  recipeId: string
  recipeName: string
  qty: number
}

export interface GraphPayload {
  nodes: GraphNode[]
  edges: GraphEdge[]
  truncated: boolean
}

export interface StationView {
  id: string
  name: string
  icon: string
  description: string | null
  unlock: string | null
  craftable: boolean
}

export interface Meta {
  version: string
  updatedAt: string | null
  loadedAt: string
  itemCount: number
  recipeCount: number
  stationCount: number
  categories: string[]
  sourceKinds: string[]
  stations: StationView[]
  dataSources: string[]
  warnings: string[]
}

export interface LevelNeed {
  stationId: string
  stationName: string
  stationLevel: number | null
  requiredHomeLevel: number | null
  reason: string
}

export interface StationRef {
  id: string
  name: string
  icon: string
  level: number | null
  requiredHomeLevel: number | null
  category: string | null
}

export interface ComponentRef {
  id: string
  name: string
  level: number
  requiredHomeLevel: number | null
  unlockText: string
}

export interface ItemRequirements {
  itemId: string
  name: string
  icon: string
  recipe: RecipeView | null
  station: StationRef | null
  requiredHomeLevel: number | null
  unlockedByComponent: ComponentRef | null
  environment: string | null
  workloadSeconds: number | null
  energy: number | null
  levelNeeds: LevelNeed[]
  maxRequiredHomeLevel: number
  warnings: string[]
}

export interface StationLevelDetail {
  level: number
  requiredHomeLevel: number | null
  unlockText: string | null
  environment: string | null
  outputs: string[] | null
  unlocks: { type: string; station: string | null; text: string }[] | null
  recipes: RecipeView[]
  note: string | null
}

export interface StationDetail {
  id: string
  name: string
  icon: string
  category: string
  subcategory: string | null
  description: string | null
  maxLevel: number
  levels: StationLevelDetail[]
}

// ---------- 抢蛋大作战地图（千岛「伊莫图鉴」小程序导出数据） ----------

export interface EggCategory {
  name: string
  short: string
  color: string
  ink: string
}

export interface EggOption {
  value: string
  label: string
}

export interface EggPoint {
  id: string | number
  realId?: string | number
  category: string
  x: number
  y: number
  tier?: string
  nestChance?: number
  fixedLoot?: string[]
  maybe?: boolean
  prototypeId?: string
  quality?: number
  floor?: number
  second?: boolean
  portalExit?: boolean
}

export interface EggLegacyMap {
  id: string
  code: string
  difficulties: string[]
  difficultyLabels: string[]
  image: string
  pointCount: number
  points: EggPoint[]
}

export interface EggRouteStep {
  dir: string
  m: number
}

/** 由 scripts/build-egg-gate-exits.py 生成的入口房间「出门可通行方向」。 */
export interface EggGateExit {
  /** single=单通 / singleBlocked=单禁 / double=双通 / quad=四方厅 */
  cat: 'single' | 'singleBlocked' | 'double' | 'quad'
  /** 单通=唯一通路方向；单禁=被挡方向；双通=组合编码 ud/lr/ul/ur/dl/dr；四方厅为空 */
  form: string
  openDirs: string[]
}

/** 由 scripts/build-egg-boss-routes.py 生成的「入口门 → 首领房」最短步行路线。 */
export interface EggBossRoute {
  gate: 'main' | 'sub'
  distanceM: number
  otherDistanceM: number
  closer: boolean
  tip: string
  /** 出门第一段方向（左/右/上/下/左上…），用于列表卡片箭头 */
  entryDir: string
  /** 列表卡片用的超短开局标签（如「一路向左」「先左后上」） */
  shortTip: string
  /** 1024×1024 画布坐标折线 */
  path: [number, number][]
  steps: EggRouteStep[]
}

/** 列表卡片需要的首领路线概要（不含折线与分段路标）。 */
export type EggBossRouteSummary = Pick<
  EggBossRoute,
  'gate' | 'distanceM' | 'otherDistanceM' | 'closer' | 'tip' | 'entryDir' | 'shortTip'
>

export interface EggGatePoint {
  x: number
  y: number
}

/** 地图摘要：列表接口返回的卡片数据，不含点位与完整路线。 */
export interface EggMapSummary {
  id: string
  code: string
  status: 'current' | 'out' | 'unlisted'
  difficulties: string[]
  difficultyLabels: string[]
  doorDistance?: number | null
  tide?: boolean
  image: string
  pointCount: number
  hasBoss: boolean
  gatePoints?: Partial<Record<'main' | 'sub', EggGatePoint>>
  bossRoutes?: Partial<Record<'main' | 'sub', EggBossRouteSummary>>
}

/** 地图详情：只有进入详情页时才请求完整点位。 */
export interface EggMap extends EggMapSummary {
  points: EggPoint[]
  legacy?: EggLegacyMap
  bossRoutes?: Partial<Record<'main' | 'sub', EggBossRoute>>
  gateExits?: Partial<Record<'main' | 'sub', EggGateExit>>
}

export interface EggMapMeta {
  schemaVersion: number
  source: string
  extractedAt: string
  difficultyOptions: EggOption[]
  directionOptions: EggOption[]
  categories: EggCategory[]
  counts: {
    currentMaps: number
    historicalMaps: number
    totalMaps: number
    currentPoints: number
    historicalPoints: number
    totalPoints: number
    s2CurrentMaps: number
  }
}

export interface EggMapList {
  page: number
  pageSize: number
  /** 当前筛选条件下命中的地图数。 */
  total: number
  totalPages: number
  /** 仅按 scope 统计的地图数，用于显示「命中 / 总数」。 */
  scopeTotal: number
  /** 分面计数：各维度选项在「其余条件不变」下的命中数，0 表示该选项当前不可用。 */
  facets: {
    scope?: Record<string, number>
    gate?: Record<string, number>
    difficulty?: Record<string, number>
    exitCat?: Record<string, number>
    exitForm?: Record<string, number>
    dungeon?: Record<string, number>
    boss?: Record<string, number>
  }
  items: EggMapSummary[]
}

export interface EggMapQuery {
  scope?: 'all' | 'current' | 'historical'
  gate?: 'main' | 'sub'
  difficulty?: string
  exitCat?: string
  exitForm?: string
  dungeon?: 'all' | 's1' | 's2'
  boss?: 'all' | 'yes' | 'no'
  page?: number
  pageSize?: number
}

export interface EggMapFilters {
  scope: 'all' | 'current' | 'historical'
  gate: 'main' | 'sub'
  difficulty: string
  exitCat: '' | 'single' | 'singleBlocked' | 'double' | 'quad'
  exitForm: string
  dungeon: 'all' | 's1' | 's2'
  boss: 'all' | 'yes' | 'no'
}
