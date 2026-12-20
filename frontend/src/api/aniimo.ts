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
  key: string
  name: string
  level: number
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

export interface AniimoForm {
  key: string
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
  /** 地图册：风吻平原 / 潮音群岛 / 其他 */
  album: string
  /** 赛季典藏：S1 / S2 */
  season: string
  /** 是否活动/手册/传说之旅等赛季限定获取 */
  isSeasonCollection: boolean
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

export interface AniimoAtlas {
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
  habitats: string[]
  elements: AniimoElement[]
  roles: AniimoRole[]
  typeChart: { elements: string[]; matrix: Record<string, Record<string, number>> }
  equipment: AniimoEquipment[]
  creatures: AniimoCreature[]
}
