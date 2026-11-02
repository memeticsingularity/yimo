/**
 * 枚举值 → 中文标签 / 标签颜色。
 */

export const sourceLabels: Record<string, string> = {
  gather: '采集',
  drop: '掉落',
  craft: '合成',
  shop: '商店',
  quest: '任务',
  unknown: '未知',
}

export type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

export const sourceTagTypes: Record<string, TagType> = {
  gather: 'success',
  drop: 'warning',
  craft: 'primary',
  shop: 'info',
  quest: 'danger',
  unknown: 'info',
}

export const categoryLabels: Record<string, string> = {
  material: '材料',
  incense: '香品',
  furniture: '家具',
  building: '建筑',
  station: '工作站',
  misc: '其它',
  unknown: '未知',
}

export function sourceLabel(source: string): string {
  return sourceLabels[source] ?? source
}

export function sourceTagType(source: string): TagType {
  return sourceTagTypes[source] ?? 'info'
}

export function categoryLabel(category: string): string {
  return categoryLabels[category] ?? category
}

export function formatSeconds(seconds: number | null | undefined): string {
  if (seconds == null || seconds <= 0) {
    return '—'
  }
  const minutes = Math.floor(seconds / 60)
  const rest = Math.round(seconds % 60)
  if (minutes === 0) {
    return `${rest} 秒`
  }
  if (rest === 0) {
    return `${minutes} 分`
  }
  return `${minutes} 分 ${rest} 秒`
}
