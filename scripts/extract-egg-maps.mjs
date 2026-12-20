#!/usr/bin/env node
/**
 * 从千岛「伊莫图鉴」小程序包里抽取「抢蛋大作战」地图数据。
 *
 * 输入：从 MuMu 模拟器拉下来的小程序目录，结构为
 *   <miniapp>/<version>/main/logic.js
 *   <miniapp>/<version>/main/static/*.webp
 * 默认会去 work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z 下找最大的版本号目录。
 *
 * 输出：
 *   backend/data/egg-maps.json          —— 35 张当前轮换 + 7 张历史地图（已合并宝箱点位）
 *   frontend/public/egg/maps/*.webp     —— 当前/旧版地图底图
 *   frontend/public/egg/icons/*.webp    —— 正门、副门、蛋巢、钥匙房等图标
 *
 * 用法：
 *   node scripts/extract-egg-maps.mjs
 *   node scripts/extract-egg-maps.mjs --miniapp work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z/69
 *
 * 数据源：logic.js 里 y0 / P7 / G3 三个 JSON.parse 字面量（客户端内置数据）；
 * 原始标注见 y0.source、G3.source。算法照搬小程序：Q6 合并宝箱、Z6 组装 current/historical。
 */
import fs from 'node:fs'
import path from 'node:path'
import vm from 'node:vm'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const repoRoot = path.resolve(__dirname, '..')

function argValue(name) {
  const index = process.argv.indexOf(name)
  return index >= 0 ? process.argv[index + 1] : undefined
}

const MINI_APP_ID = 'echoKA6HmUQBF9ZbO38z'

function findMainDir() {
  const explicit = argValue('--miniapp')
  const candidates = []
  if (explicit) {
    const p = path.resolve(repoRoot, explicit)
    candidates.push(p, path.join(p, 'main'))
  } else {
    const base = path.join(repoRoot, 'work', 'qiandao_miniapp', MINI_APP_ID)
    if (fs.existsSync(base)) {
      for (const entry of fs.readdirSync(base, { withFileTypes: true })) {
        if (entry.isDirectory()) {
          candidates.push(path.join(base, entry.name, 'main'))
        }
      }
      candidates.sort((a, b) => {
        const av = Number(path.basename(path.dirname(a)))
        const bv = Number(path.basename(path.dirname(b)))
        return (Number.isFinite(bv) ? bv : 0) - (Number.isFinite(av) ? av : 0)
      })
    }
  }
  const main = candidates.find((dir) => fs.existsSync(path.join(dir, 'logic.js')))
  if (!main) {
    throw new Error(
      `找不到小程序 logic.js。请先拉包，或显式传 --miniapp <路径>。\n` +
        `  adb -s 127.0.0.1:16384 root\n` +
        `  adb -s 127.0.0.1:16384 pull /data/data/tech.echoing.kuril/kuril_mini_app/mini_app_run/${MINI_APP_ID} ` +
        `work/qiandao_miniapp/${MINI_APP_ID}`,
    )
  }
  return main
}

/** 取 logic.js 里 `varName=JSON.parse('...')` 的 JSON 字面量（JS 单引号字符串转义）。 */
function extractJsonVar(source, varName) {
  const key = varName + "=JSON.parse('"
  const start = source.indexOf(key)
  if (start < 0) throw new Error(`logic.js 里找不到 ${varName}=JSON.parse(...)`)
  let i = start + key.length
  let raw = ''
  for (; i < source.length; i++) {
    const ch = source[i]
    if (ch === '\\') {
      raw += ch + (source[i + 1] ?? '')
      i++
    } else if (ch === "'") {
      break
    } else {
      raw += ch
    }
  }
  if (i >= source.length) throw new Error(`${varName} 的字符串没有闭合`)
  const text = vm.runInNewContext("'" + raw + "'")
  return JSON.parse(text)
}

/** 把 minified 变量名 -> 文件名 的映射和 W3/O3 的 code -> 变量名 映射抠出来。 */
function extractImageMaps(source) {
  const fileByVar = {}
  const assignment = /([A-Za-z0-9_$]+)="\/echoKA6HmUQBF9ZbO38z\/main\/static\/([^"]+)"/g
  for (let m = assignment.exec(source); m; m = assignment.exec(source)) {
    fileByVar[m[1]] = m[2]
  }

  function objectMap(varName) {
    const prefix = varName + '={'
    const start = source.indexOf(prefix)
    if (start < 0) throw new Error(`找不到 ${varName} 对象`)
    const end = source.indexOf('}', start)
    const body = source.slice(start + prefix.length, end)
    const result = {}
    for (const pair of body.split(',')) {
      const sep = pair.indexOf(':')
      if (sep < 0) continue
      const code = pair.slice(0, sep).replace(/^\{/, '').trim()
      const variable = pair.slice(sep + 1).trim()
      result[code] = variable
    }
    return result
  }

  const currentVars = objectMap('O3')
  const legacyVars = objectMap('W3')
  const resolve = (code, vars) => {
    const variable = vars[code]
    const file = variable ? fileByVar[variable] : undefined
    if (!file) throw new Error(`地图 ${code} 没有找到图片（变量 ${variable}）`)
    return file
  }
  return { currentVars, legacyVars, resolve }
}

const DIFFICULTY_LABELS = {
  novice: '新手',
  hard: '困难',
  nightmare: '噩梦',
  chaos: '混沌',
}
const DIFFICULTY_OPTIONS = [
  { value: '', label: '不限' },
  { value: 'novice', label: '新手' },
  { value: 'hard', label: '困难' },
  { value: 'nightmare', label: '噩梦' },
  { value: 'chaos', label: '混沌' },
]
const DIRECTION_OPTIONS = [
  { value: '', label: '不限' },
  { value: 'up', label: '上' },
  { value: 'down', label: '下' },
  { value: 'left', label: '左' },
  { value: 'right', label: '右' },
]
// 与原小程序 $3 一致
const CATEGORIES = [
  { name: '正门', short: '正', color: '#7c73ff', ink: '#ffffff' },
  { name: '副门', short: '副', color: '#d26dff', ink: '#ffffff' },
  { name: '蛋巢', short: '蛋', color: '#f6c84a', ink: '#201b0d' },
  { name: '钥匙房', short: '钥', color: '#f0a84a', ink: '#23170a' },
  { name: '宝箱', short: '箱', color: '#f8f5ec', ink: '#8a7257' },
  { name: '限时挑战', short: '时', color: '#ff7968', ink: '#2b0b08' },
  { name: '传送入口', short: '入', color: '#64d9cc', ink: '#112d39' },
  { name: '传送出口', short: '出', color: '#ff964a', ink: '#412112' },
  { name: '首领', short: '首', color: '#df7678', ink: '#291014' },
]

// 图标在包里的原始文件名 -> 站点上用的文件名
const ICONS = {
  'main-gate': '1sgypiiqi74if_main-gate-original.webp',
  'sub-gate': '1sgypiiqi74if_sub-gate-original.webp',
  'egg-nest': '1sgypiiqi74if_egg-nest-original.webp',
  'key-room': '1sgypiiqi74if_key-room-original.webp',
  'treasure-chest': '1sgypiiqi74if_treasure-chest-original.webp',
  'time-challenge': '1sgypiiqi74if_time-challenge-original.webp',
  'portal-entry': '1sgypiiqi74if_portal-entry.webp',
  'portal-exit': '1sgypiiqi74if_portal-exit.webp',
  boss: '229wy2db6tnoz_partner-breezy-plains-field-boss-1ef340f35a.webp',
}

function uniqueSorted(values) {
  return [...new Set(values)]
}

/** 照搬小程序 Q6：把 [id,x,y,quality,floor?] 的宝箱数组合并成点位。 */
function mergeChests(map) {
  const chests = (map.chests ?? []).map(([id, x, y, quality, floor]) => ({
    id: `chest-${id}`,
    realId: `chest-${id}`,
    category: '宝箱',
    x,
    y,
    quality,
    ...(floor ? { floor } : {}),
  }))
  const points = [...map.points, ...chests]
  return { points, pointCount: points.length }
}

function difficultyLabels(values) {
  return values.map((value) => DIFFICULTY_LABELS[value] ?? value)
}

function buildLegacy(p7Map, g3ByCode) {
  const code = p7Map.code
  const g3 = g3ByCode.get(code)
  // 原小程序：A31-A40 固定噩梦/混沌，其余沿用 G3 的 difficulty
  const difficulties =
    code <= 'A40' ? ['nightmare', 'chaos'] : g3 ? [g3.difficulty] : ['nightmare', 'chaos']
  return {
    id: p7Map.id,
    code,
    difficulties,
    difficultyLabels: difficultyLabels(difficulties),
    image: `${code}-legacy.webp`,
    pointCount: p7Map.points.length,
    points: p7Map.points,
  }
}

function main() {
  const mainDir = findMainDir()
  const logic = fs.readFileSync(path.join(mainDir, 'logic.js'), 'utf8')
  const staticDir = path.join(mainDir, 'static')

  const y0 = extractJsonVar(logic, 'y0')
  const p7 = extractJsonVar(logic, 'P7')
  const g3 = extractJsonVar(logic, 'G3')
  const imageMaps = extractImageMaps(logic)

  const currentCodes = Object.keys(y0.current)
  const g3ByCode = new Map(g3.maps.map((m) => [m.code, m]))
  const legacyByCode = {}
  for (const p7Map of p7.maps) {
    legacyByCode[p7Map.code] = buildLegacy(p7Map, g3ByCode)
  }

  const current = Object.entries(y0.current).map(([code, raw]) => {
    const { points, pointCount } = mergeChests(raw)
    return {
      id: raw.id,
      code,
      status: 'current',
      difficulties: raw.difficulties,
      difficultyLabels: difficultyLabels(raw.difficulties),
      doorDistance: raw.doorDistance ?? null,
      ...(raw.tide ? { tide: true } : {}),
      image: `${code}.webp`,
      pointCount,
      points,
      ...(legacyByCode[code] ? { legacy: legacyByCode[code] } : {}),
    }
  })

  const historical = Object.values(legacyByCode)
    .filter((legacyMap) => !currentCodes.includes(legacyMap.code))
    .map((legacyMap) => ({
      ...legacyMap,
      status: y0.out.includes(legacyMap.code) ? 'out' : 'unlisted',
    }))

  const payload = {
    schemaVersion: 1,
    source: `千岛「伊莫图鉴」小程序（${MINI_APP_ID}）内置数据 · 原始标注 ${y0.source} / ${g3.source}`,
    extractedAt: new Date().toISOString().slice(0, 10),
    difficultyOptions: DIFFICULTY_OPTIONS,
    directionOptions: DIRECTION_OPTIONS,
    categories: CATEGORIES,
    current,
    historical,
  }

  const dataDir = path.join(repoRoot, 'backend', 'data')
  const mapOutDir = path.join(repoRoot, 'frontend', 'public', 'egg', 'maps')
  const iconOutDir = path.join(repoRoot, 'frontend', 'public', 'egg', 'icons')
  fs.mkdirSync(dataDir, { recursive: true })
  fs.mkdirSync(mapOutDir, { recursive: true })
  fs.mkdirSync(iconOutDir, { recursive: true })

  const mapFiles = []
  for (const map of current) {
    mapFiles.push([imageMaps.resolve(map.code, imageMaps.currentVars), `${map.code}.webp`])
    if (map.legacy) {
      mapFiles.push([imageMaps.resolve(map.code, imageMaps.legacyVars), `${map.code}-legacy.webp`])
    }
  }
  for (const map of historical) {
    mapFiles.push([imageMaps.resolve(map.code, imageMaps.legacyVars), `${map.code}-legacy.webp`])
  }
  const seen = new Set()
  for (const [sourceName, targetName] of mapFiles) {
    if (seen.has(targetName)) continue
    seen.add(targetName)
    fs.copyFileSync(path.join(staticDir, sourceName), path.join(mapOutDir, targetName))
  }

  for (const [targetName, sourceName] of Object.entries(ICONS)) {
    const sourcePath = path.join(staticDir, sourceName)
    if (!fs.existsSync(sourcePath)) {
      throw new Error(`图标文件不存在：${sourceName}`)
    }
    fs.copyFileSync(sourcePath, path.join(iconOutDir, `${targetName}.webp`))
  }

  const outFile = path.join(dataDir, 'egg-maps.json')
  fs.writeFileSync(outFile, JSON.stringify(payload, null, 2) + '\n', 'utf8')

  // 完整性自检
  for (const map of [...current, ...historical]) {
    const gates = map.points.filter((p) => p.category === '正门' || p.category === '副门')
    if (gates.length !== 2) {
      throw new Error(`地图 ${map.code} 的正/副门数量不是 2（${gates.length}）`)
    }
    if (!fs.existsSync(path.join(mapOutDir, map.image))) {
      throw new Error(`地图 ${map.code} 的底图未落地：${map.image}`)
    }
  }

  const countPoints = (maps) => maps.reduce((sum, m) => sum + m.pointCount, 0)
  console.log(`小程序目录：${path.relative(repoRoot, mainDir)}`)
  console.log(
    `当前轮换 ${current.length} 张 / ${countPoints(current)} 点位；` +
      `历史 ${historical.length} 张 / ${countPoints(historical)} 点位`,
  )
  console.log(`当前地图旧版点位覆盖：${current.filter((m) => m.legacy).length} 张`)
  console.log(`输出：${path.relative(repoRoot, outFile)}`)
  console.log(`地图底图 ${seen.size} 张 -> frontend/public/egg/maps`)
  console.log(`点位图标 ${Object.keys(ICONS).length} 个 -> frontend/public/egg/icons`)
  console.log(`类别：${uniqueSorted([...current, ...historical].flatMap((m) => m.points.map((p) => p.category))).join('、')}`)
}

main()
