import type { AniimoElement, AniimoStats } from '@/api/aniimo'

/** 小程序内置的九元素配色（n0.elements）。 */
export const ELEMENT_COLORS: Record<string, string> = {
  火: '#e26161',
  水: '#529de7',
  草: '#51b17a',
  电: '#d9b414',
  冰: '#45b6c9',
  土: '#b59a6d',
  风: '#3a67c4',
  光: '#e89b2e',
  暗: '#9467c2',
}

export function elementColor(name: string, elements?: AniimoElement[]): string {
  return elements?.find((e) => e.name === name)?.color ?? ELEMENT_COLORS[name] ?? '#7d8b99'
}

export function elementSoftBg(name: string, elements?: AniimoElement[]): string {
  const hex = elementColor(name, elements).replace('#', '')
  const r = parseInt(hex.slice(0, 2), 16)
  const g = parseInt(hex.slice(2, 4), 16)
  const b = parseInt(hex.slice(4, 6), 16)
  return `rgba(${r}, ${g}, ${b}, 0.13)`
}

export const STAT_DEFS: { key: keyof AniimoStats; label: string }[] = [
  { key: 'hp', label: '生命' },
  { key: 'attack', label: '攻击' },
  { key: 'defense', label: '物防' },
  { key: 'break', label: '击破' },
  { key: 'resistance', label: '魔防' },
  { key: 'energy', label: '回能' },
]

export function statTotal(stats: AniimoStats): number {
  return STAT_DEFS.reduce((sum, s) => sum + (stats[s.key] ?? 0), 0)
}

export const QUALITY_META: Record<number, { label: string; color: string; bg: string; border: string }> = {
  1: { label: '普通', color: '#6b7785', bg: '#f4f6f8', border: '#d7dee6' },
  2: { label: '优良', color: '#2e9e5b', bg: '#f0faf4', border: '#b7e4c7' },
  3: { label: '稀有', color: '#2b93d1', bg: '#f0f8fe', border: '#b5ddf5' },
  4: { label: '史诗', color: '#a14fd0', bg: '#faf3fd', border: '#e3c4f3' },
  5: { label: '传说', color: '#c9901b', bg: '#fffaf0', border: '#f2d48a' },
}

export const ROLE_COLORS: Record<string, string> = {
  输出: '#d9574f',
  破防: '#c07b2d',
  辅助: '#3a8ee6',
  治疗: '#36a269',
  聚能: '#8466c9',
}

export function multiplierLabel(value: number): string {
  if (value > 1) return '克制'
  if (value < 1) return '抵抗'
  return '一般'
}
