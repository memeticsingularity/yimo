import type { EggMapSummary, EggPoint } from '@/api/types'

/**
 * 「抢蛋大作战」地图工具函数。
 *
 * 这里的方位、缩略图取景、点位标题/说明等规则都照搬千岛「伊莫图鉴」小程序，
 * 数据由 scripts/extract-egg-maps.mjs 从 logic.js 导出。
 */

const BASE_URL = import.meta.env.BASE_URL

export function assetUrl(path: string): string {
  return `${BASE_URL}${path}`
}

export function mapImageUrl(file: string): string {
  return assetUrl(`egg/maps/${file}`)
}

const CATEGORY_ICON_FILES: Record<string, string> = {
  正门: 'main-gate.webp',
  副门: 'sub-gate.webp',
  蛋巢: 'egg-nest.webp',
  钥匙房: 'key-room.webp',
  宝箱: 'treasure-chest.webp',
  限时挑战: 'time-challenge.webp',
  传送入口: 'portal-entry.webp',
  传送出口: 'portal-exit.webp',
  首领: 'boss.webp',
}

export function categoryIconUrl(category: string): string {
  return assetUrl(`egg/icons/${CATEGORY_ICON_FILES[category] ?? 'main-gate.webp'}`)
}

export type GateSide = 'main' | 'sub'

/** 列表摘要带 gatePoints 坐标；详情渲染时也有完整 points，两者都能取到门位置。 */
export interface GateSource {
  gatePoints?: Partial<Record<GateSide, { x: number; y: number }>>
  points?: EggPoint[]
}

export function gatePoint(map: GateSource, gate: GateSide): { x: number; y: number } | undefined {
  const fromSummary = map.gatePoints?.[gate]
  if (fromSummary) {
    return fromSummary
  }
  return map.points?.find((point) => point.category === (gate === 'sub' ? '副门' : '正门'))
}

export const DIRECTION_THRESHOLD = 10

/** 另一扇门相对于当前视角门的方位。阈值与小程序一致：坐标差绝对值 > 10 才算一个方向。 */
export function relativeDirections(map: GateSource, gate: GateSide): string[] {
  const from = gatePoint(map, gate)
  const other = gatePoint(map, gate === 'sub' ? 'main' : 'sub')
  if (!from || !other) {
    return []
  }
  const dx = other.x - from.x
  const dy = other.y - from.y
  const result: string[] = []
  if (Math.abs(dx) > DIRECTION_THRESHOLD) {
    result.push(dx < 0 ? 'left' : 'right')
  }
  if (Math.abs(dy) > DIRECTION_THRESHOLD) {
    result.push(dy < 0 ? 'up' : 'down')
  }
  return result
}

/**
 * 缩略图取景：把当前视角的门放到卡片中央，并放大到 149.25%（100 / 0.67）。
 * 返回的样式直接贴在 <img> 上，卡片容器负责 overflow: hidden。
 */
export function gatePreviewStyle(map: GateSource, gate: GateSide): Record<string, string> {
  const point = gatePoint(map, gate)
  const x = point?.x ?? 512
  const y = point?.y ?? 512
  const scale = 100 / 0.67
  return {
    width: `${scale}%`,
    height: `${scale}%`,
    left: `${50 - (x / 1024) * scale}%`,
    top: `${50 - (y / 1024) * scale}%`,
  }
}

export function difficultyBadge(map: Pick<EggMapSummary, 'difficultyLabels'>): string {
  return map.difficultyLabels.join('/')
}

const DIRECTION_ARROWS: Record<string, string> = {
  左: '←',
  右: '→',
  上: '↑',
  下: '↓',
  左上: '↖',
  右上: '↗',
  左下: '↙',
  右下: '↘',
}

export function directionArrow(dir: string): string {
  return DIRECTION_ARROWS[dir] ?? '•'
}

/** 失落地宫赛季：数据里带潮汐（tide）的是 S2 新增的「晶矿洞」，其余是 S1。 */
export function dungeonSeason(map: Pick<EggMapSummary, 'tide'>): 's1' | 's2' {
  return map.tide ? 's2' : 's1'
}

export function pointKey(mapCode: string, point: EggPoint): string {
  return `${mapCode}:${point.realId ?? point.id}`
}

export const QUALITY_FILTERS = [
  { value: 0, label: '全部', color: '' },
  { value: 2, label: '绿', color: '#80ca9f' },
  { value: 3, label: '蓝', color: '#7cbdeb' },
  { value: 4, label: '紫', color: '#c69def' },
  { value: 5, label: '金', color: '#f0c45e' },
] as const

export const QUALITY_LABELS: Record<number, string> = {
  2: '绿',
  3: '蓝',
  4: '紫',
  5: '金',
}

export function qualityColor(quality: number): string {
  return QUALITY_FILTERS.find((item) => item.value === quality)?.color ?? '#f8f5ec'
}

export const FLOOR_FILTERS = [
  { value: 'all', label: '全部' },
  { value: 'ground', label: '地面' },
  { value: 'upper', label: '楼上' },
] as const

export type FloorFilter = (typeof FLOOR_FILTERS)[number]['value']

export const KEY_ROOMS: Record<string, { label: string; item: string }> = {
  blue: { label: '蓝钥匙房', item: '锈铁钥匙' },
  purple: { label: '紫钥匙房', item: '镀银钥匙' },
  gold: { label: '金钥匙房', item: '鎏金钥匙' },
}

export function pointTitle(point: EggPoint): string {
  if (point.portalExit) {
    return '传送出口 · 候选挑战'
  }
  if (point.tier) {
    return KEY_ROOMS[point.tier]?.label ?? point.category
  }
  if (point.quality) {
    return `${QUALITY_LABELS[point.quality] ?? point.quality}色宝箱位`
  }
  if (point.second) {
    return '第二蛋巢'
  }
  if (point.category === '首领') {
    return '首领房'
  }
  return point.category
}

export function pointNotes(point: EggPoint): string[] {
  if (point.category === '传送入口') {
    return [
      '入口和出口分布在不同区域。出口与候选挑战位置重合。',
      '涨潮时部分区域被淹，队伍找到潮汐珍珠可加快退潮。',
    ]
  }
  if (point.portalExit) {
    return ['此处是传送出口，也是限时挑战候选位置。挑战房以本局为准。']
  }
  if (point.tier) {
    const notes = [`需要${KEY_ROOMS[point.tier]?.item ?? '钥匙'}开启`]
    if (point.fixedLoot?.length) {
      notes.push(`固定掉落容器 ${point.fixedLoot.length} 个`)
    }
    notes.push(point.nestChance ? `出蛋巢概率 ${point.nestChance}%` : '此钥匙房没有蛋巢')
    return notes
  }
  if (point.quality) {
    return [point.floor ? '楼上' : '地面', '候选刷新位置，图标表示可能出现的最高品质']
  }
  if (point.maybe) {
    return [point.category === '蛋巢' ? '候选巢位，单局可能出现' : '候选挑战房，单局位置可能不同']
  }
  return []
}

/** 一个点位可能同时是「限时挑战」和「传送出口」，显示时只归入一个图层。 */
export function pointLayer(point: EggPoint, visibleCategories: string[]): string {
  if (point.portalExit && visibleCategories.includes('传送出口')) {
    return '传送出口'
  }
  return visibleCategories.includes(point.category) ? point.category : ''
}

export function chestMatches(point: EggPoint, quality: number, floor: FloorFilter): boolean {
  if (!point.quality) {
    return true
  }
  if (quality && point.quality !== quality) {
    return false
  }
  if (floor === 'upper' && !point.floor) {
    return false
  }
  if (floor === 'ground' && point.floor) {
    return false
  }
  return true
}
