/** 与 backend/data/aniimo.json 对应的伊莫图鉴类型（由 scripts/extract-aniimo.mjs 导出）。 */

export interface AniimoElement {
  name: string
  key: string
  color: string
  icon: string | null
}

export interface AniimoRole {
  name: string
  key: string
  icon: string | null
}

export interface AniimoStats {
  hp?: number
  attack?: number
  defense?: number
  break?: number
  resistance?: number
  energy?: number
}

export interface AniimoSkill {
  name: string
  icon: string | null
  category: string
  power: string | null
  description: string
  elements: string[]
  types: string[]
  tags: string[]
  consume: string | null
  cooldown: number | null
  breakPercent: number | null
  ultimateCost: number | null
  unlocks: string[]
}

export interface AniimoExplorationSkill {
  name: string
  description: string
  icon: string | null
}

export interface AniimoSpawnRules {
  appearanceCondition: string | null
  refreshRule: string | null
}

export interface AniimoAcquisitionEvent {
  title: string
  startLabel: string | null
  endDate: string | null
}

export interface AniimoTrait {
  name: string
  description: string
  icon: string | null
}

export interface AniimoEquipmentTier {
  quality: number
  cp: number
  bonuses: { key: string; name: string; value: string }[]
}

export interface AniimoEquipment {
  slug: string
  name: string
  icon: string | null
  description: string
  perLevel: { key: string; name: string; rate: number }[]
  tiers: AniimoEquipmentTier[]
  energy: { energy: number; description: string; qualities: number[] }[]
}

export interface AniimoHome {
  id?: number
  key: string
  name: string
  level: number
  color?: string
  description?: string
  icon: string | null
}

export interface AniimoAscension {
  tier: number
  level: number
  bonus: string
  materials: { id: string; name: string; amount: number }[]
}

export interface AniimoResearchTask {
  name: string
  bonus: string
  tiers: string
  rewards: string[]
  milestones: string[]
}

export interface AniimoResearch {
  research: AniimoResearchTask[]
  catchChance?: string
  breakBonus?: string
  behindBonus?: string
  gender?: string
  sleep?: string
  nature?: { name: string; chance: string }[]
  regions?: { name: string; detail: string; weather: string[] }[]
  dimensions?: { heightMax: number; heightMin: number; weightMax: number; weightMin: number }
}

export interface AniimoTraversalSkill {
  id: 'fly' | 'swim' | 'climb'
  name: string
  level: number
  color: string
  icon: string | null
}

export interface AniimoForm {
  key: string
  slug: string
  name: string
  prototypeId: number | string | null
  image: string
  head: string | null
  description: string
  elements: string[]
  roles: string[]
  stage: string | null
  stats: AniimoStats
  totalStats: number
  skills: AniimoSkill[]
  traits: AniimoTrait[]
  explorationSkills: AniimoExplorationSkill[]
  traversalSkills: AniimoTraversalSkill[]
  habitats: string[]
  acquisitionText: string | null
  acquisitionEvent: AniimoAcquisitionEvent | null
  spawnRules: AniimoSpawnRules | null
  recommendedStats: string[]
  elementLevels: Record<string, number> | null
  ecologyObservations: { name: string; clue: string; description: string; action: string }[]
  homes: AniimoHome[]
  recommendedEquipment: AniimoEquipment[]
  ascensions: AniimoAscension[]
  evolutionConditions: unknown
  research: AniimoResearch | null
}

export interface AniimoEvolution {
  id: string
  name: string
  parentId: string | null
  condition: string | null
  conditions: { kind: string; text: string }[]
}

export interface AniimoTypeMatchup {
  strongAgainst: string[]
  weakAgainst: string[]
  vulnerableTo: string[]
  resistantTo: string[]
}

export interface AniimoCreature {
  id: string
  /** 与小程序 nu() 一致的展示编号（如 10007291 火汽龟为 121） */
  dexNumber: string
  dexRegion: string | null
  isSeasonNew: boolean
  /** 地图册（纯地理维度，可跨赛季）：风吻平原 / 潮音群岛 / 其他 */
  album: string
  /** 是否拥有虹光形态 */
  hasPrismana: boolean
  /** 虹光形态所属赛季（如 ['S1']、['S2']） */
  prismanaSeasons: ('S1' | 'S2')[]
  /** 赛季活动典藏（S1 逐风启程 / S2 鸣海拾音），非活动限定为 null */
  seasonCollection: 'S1' | 'S2' | null
  seasonEventTitle: string | null
  subRegions: string[]
  number: number
  aliases: string[]
  sortOrder: number
  name: string
  stage: string | null
  elements: string[]
  roles: string[]
  defaultFormKey: string
  formCount: number
  baseStats: AniimoStats
  totalStats: number
  image: string
  head: string | null
  description: string
  habitats: string[]
  acquisitionText: string | null
  evolutions: AniimoEvolution[]
  ecologyObservations: { name: string; clue: string; description: string; action: string }[]
  forms: AniimoForm[]
  typeMatchup: AniimoTypeMatchup
}

/** 图鉴元信息：筛选条、属性克制表、编号索引与各技能满级。 */
export interface AniimoMeta {
  schemaVersion: number
  source: {
    app: string
    appId: string
    packageVersion: string
    clientConfigVersion: string | null
    typeChartVerifiedAt: string | null
    extractedAt: string
  }
  stats: { speciesCount: number; formCount: number; equipmentCount: number }
  stages: string[]
  formNames: string[]
  maxHomeLevel: number
  habitats: string[]
  elements: AniimoElement[]
  roles: AniimoRole[]
  homeAbilities: AniimoHome[]
  traversalAbilities: AniimoTraversalSkill[]
  explorationSkillNames: string[]
  seasons: { key: 'S1' | 'S2'; name: string; range: string }[]
  typeChart: { elements: string[]; matrix: Record<string, Record<string, number>> }
  /** 全图鉴单项属性最高值（详情六维条的比例尺）。 */
  maxStatsValue: number
  homeMaxByName: Record<string, number>
  traversalMaxByName: Record<string, number>
  creatureIndex: {
    id: string
    dexNumber: string
    name: string
    defaultFormKey: string
    sortOrder: number
  }[]
}

/** 列表卡片用的形态摘要：不含技能、装备、研究与升星等详情字段。 */
export interface AniimoFormSummary {
  key: string
  name: string
  image: string
  elements: string[]
  roles: string[]
  stage: string | null
  homes: AniimoHome[]
  traversalSkills: AniimoTraversalSkill[]
  habitats: string[]
}

/** 列表卡片用的伊莫摘要；forms 含全部形态摘要，供物种模式卡片轮播。 */
export interface AniimoCreatureSummary {
  id: string
  dexNumber: string
  album: string
  hasPrismana: boolean
  prismanaSeasons: ('S1' | 'S2')[]
  seasonCollection: 'S1' | 'S2' | null
  seasonEventTitle: string | null
  sortOrder: number
  name: string
  stage: string | null
  elements: string[]
  roles: string[]
  defaultFormKey: string
  formCount: number
  totalStats: number
  image: string
  head: string | null
  habitats: string[]
  forms: AniimoFormSummary[]
}

/** 列表接口返回的一张卡片。 */
export interface AniimoListCard {
  key: string
  creature: AniimoCreatureSummary
  form: AniimoFormSummary
  formIndex: number
  multi: boolean
}

export interface AniimoList {
  viewMode: 'species' | 'forms'
  page: number
  pageSize: number
  total: number
  totalPages: number
  items: AniimoListCard[]
}

export interface AniimoQuery {
  keyword?: string
  album?: string
  element?: string
  role?: string
  stage?: string
  habitat?: string
  form?: string
  home?: number
  traversal?: string
  explore?: string
  sortBy?: 'number' | 'stats' | 'forms' | 'homeLevel' | 'traversalLevel'
  viewMode?: 'species' | 'forms'
  page?: number
  pageSize?: number
}
