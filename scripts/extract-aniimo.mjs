#!/usr/bin/env node
/**
 * 从 MuMu 模拟器里的千岛「伊莫图鉴」小程序包抽取《伊莫》生物图鉴数据与美术资源。
 *
 * 前置：先拉取小程序包（与抢蛋地图同一个包）
 *   adb -s 127.0.0.1:16384 root
 *   adb -s 127.0.0.1:16384 pull /data/data/tech.echoing.kuril/kuril_mini_app/mini_app_run/echoKA6HmUQBF9ZbO38z work/qiandao_miniapp/echoKA6HmUQBF9ZbO38z
 *
 * 用法：
 *   node scripts/extract-aniimo.mjs
 *
 * 输出：
 *   backend/data/aniimo.json                     —— 139 只伊莫 / 342 个形态（属性、六维、技能、特性、
 *                                                    进化、推荐装备、共鸣升星、研究手册、生态观察、9×9 克制表）
 *   frontend/public/aniimo/creatures/*.webp      —— 各形态立绘（裁透明边 + 640px WebP）
 *   frontend/public/aniimo/heads/*.webp          —— 96×96 图鉴头像（从 2048px 雪碧图切出）
 *   frontend/public/aniimo/icons/{elements,roles,equipment,homes,skills}/*.webp
 */
import fs from 'node:fs'
import path from 'node:path'
import vm from 'node:vm'
import crypto from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const repoRoot = path.resolve(__dirname, '..')
const MINI_APP_ID = 'echoKA6HmUQBF9ZbO38z'
const PUBLIC_DIR = path.join(repoRoot, 'frontend', 'public', 'aniimo')
const WORK_DIR = path.join(repoRoot, 'work', 'aniimo_extract')
const CACHE_DIR = path.join(WORK_DIR, 'cache')

function argValue(name) {
  const index = process.argv.indexOf(name)
  return index >= 0 ? process.argv[index + 1] : undefined
}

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
        if (entry.isDirectory()) candidates.push(path.join(base, entry.name, 'main'))
      }
      candidates.sort((a, b) => {
        const av = Number(path.basename(path.dirname(a)))
        const bv = Number(path.basename(path.dirname(b)))
        return (Number.isFinite(bv) ? bv : 0) - (Number.isFinite(av) ? av : 0)
      })
    }
  }
  const main = candidates.find((dir) => fs.existsSync(path.join(dir, 'logic.js')))
  if (!main) throw new Error('找不到小程序 logic.js，请先用 adb pull 拉取小程序包。')
  return main
}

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
  return JSON.parse(vm.runInNewContext("'" + raw + "'"))
}

const slugify = (text) => String(text).replace(/\s+/g, '-').replace(/[^\w\u4e00-\u9fa5-]/g, '')
const formSlug = (creatureId, formKey) => `${creatureId}-${slugify(formKey)}`

async function downloadCached(url, cacheKey) {
  if (typeof url !== 'string' || !/^https?:\/\//i.test(url)) {
    return null
  }
  const ext = cacheKey.endsWith('.webp') ? '.webp' : '.png'
  const file = path.join(CACHE_DIR, crypto.createHash('sha1').update(cacheKey).digest('hex') + ext)
  if (fs.existsSync(file) && fs.statSync(file).size > 100) return file
  const res = await fetch(url, { signal: AbortSignal.timeout(30000) })
  if (!res.ok) throw new Error(`下载失败 HTTP ${res.status}: ${url}`)
  const buf = Buffer.from(await res.arrayBuffer())
  fs.mkdirSync(CACHE_DIR, { recursive: true })
  fs.writeFileSync(file, buf)
  return file
}

async function pool(tasks, concurrency = 12) {
  const queue = [...tasks]
  let done = 0
  await Promise.all(
    Array.from({ length: Math.min(concurrency, queue.length) }, async () => {
      while (queue.length) {
        const task = queue.shift()
        await task()
        done++
        if (done % 50 === 0 || done === tasks.length) {
          process.stdout.write(`\r资源下载进度 ${done}/${tasks.length}   `)
        }
      }
    }),
  )
  if (tasks.length) process.stdout.write('\n')
}

async function main() {
  const mainDir = findMainDir()
  const version = path.basename(path.dirname(mainDir))
  const logic = fs.readFileSync(path.join(mainDir, 'logic.js'), 'utf8')
  const staticDir = path.join(mainDir, 'static')
  fs.mkdirSync(CACHE_DIR, { recursive: true })

  const O2 = extractJsonVar(logic, 'O2')
  const n0 = extractJsonVar(logic, 'n0')
  const B1 = extractJsonVar(logic, 'B1')
  const T2 = extractJsonVar(logic, 'T2')
  const a5 = extractJsonVar(logic, 'a5')
  const du = extractJsonVar(logic, 'du')
  const go = extractJsonVar(logic, 'go')
  const Na = extractJsonVar(logic, 'Na')
  const S0 = extractJsonVar(logic, 'S0')
  const Ba = extractJsonVar(logic, 'Ba')
  const Z2 = extractJsonVar(logic, 'Z2')
  const G2 = extractJsonVar(logic, 'G2')
  const Q2 = extractJsonVar(logic, 'Q2')

  // 潮音群岛地图册的子区域（注意：地图册与 S1/S2 赛季是正交维度，地图可跨赛季）
  const S2_SUBREGIONS = new Set(['新月海湾', '绯虹湿地', '冰风海岸', '潮岚之屿', '激流峡谷', '垂天崖瀑', '夕阳海原', '凛寒霜境'])
  // S1「逐风启程」：2026-09-16 ~ 2026-12-10；S2「鸣海拾音」：2026-12-10 起
  const S1_END_DATE = '2026-12-10'
  const S2_PRISMANA_RE = /鸣海拾音|S2「地脉丰盈」|12\s*月\s*(14|21|28)\s*日|1\s*月\s*4\s*日/
  const S1_COLLECTION_RE = /同行手册|赛季成就|奇想共鸣|伊莫大发现|传说之旅·逐风启程|邂逅火伴|合养精灵/

  // 1. 下载两张 2048×2048 原始雪碧图（用 sha256 校验，与 S0.pages 对齐）
  const atlasUrls = [
    'https://assets.qiandaocdn.com/admin-upload/734999763084431353bb2bf1c12208e1.webp',
    'https://assets.qiandaocdn.com/admin-upload/82f1fd0cbc1e92265211cf0dc79d6062.webp',
  ]
  const atlases = []
  for (let i = 0; i < S0.pages.length; i++) {
    const file = await downloadCached(atlasUrls[i], `atlas-0${i}.webp`)
    const sha = crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex')
    if (sha !== S0.pages[i].sha256) throw new Error(`雪碧图 atlas-0${i} 校验和不匹配`)
    atlases.push(file)
  }

  // 建立 packed-image 反查与 static 文件名索引
  const frameByBasename = new Map()
  for (const key of Object.keys(S0.frames)) {
    const base = path.basename(key)
    if (!frameByBasename.has(base) || key.includes('recommended-equipment/')) {
      frameByBasename.set(base, key)
    }
  }
  const packedFrame = (rawPath) => {
    if (!rawPath) return null
    const direct = Na[rawPath]
    if (direct?.startsWith('packed-image:') && S0.frames[direct.slice(13)]) return direct.slice(13)
    const guess = rawPath.replace(/^\/game\//, '').replace(/\.png$/i, '.webp')
    const base = path.basename(guess)
    return frameByBasename.get(base) ?? null
  }

  // client-asset: 技能图标映射（na 字典 + logic.js 里 static/s2skill_*.webp 的映射）
  const clientAssetUrl = { ...extractJsonVar(logic, 'na') }
  const staticByVar = {}
  for (const m of logic.matchAll(/([A-Za-z0-9_$]+)="\/echoKA6HmUQBF9ZbO38z\/main\/static\/([^"]+)"/g)) {
    staticByVar[m[1]] = m[2]
  }
  for (const m of logic.matchAll(/([A-Za-z0-9_$]+)="([^"]*(?:Wiki_Aniimo|s2skill)_\d+[^"]*)"/g)) {
    if (staticByVar[m[1]]) {
      const tag = m[2].match(/(?:Wiki_Aniimo|s2skill)_\d+/)?.[0]
      if (tag) clientAssetUrl[`client-asset:${tag}`] = path.join(staticDir, staticByVar[m[1]])
    }
  }

  const iconTasks = [] // { frame, out, size }
  const imageTasks = [] // { src(cache file), out, maxSide }
  const iconSeen = new Set()
  const imageSeen = new Set()

  function registerPackedIcon(rawPath, outRel, size = 96) {
    const frame = packedFrame(rawPath)
    if (!frame) return null
    const out = path.join(PUBLIC_DIR, outRel)
    if (!iconSeen.has(out)) {
      iconSeen.add(out)
      iconTasks.push({ frame, out, size })
    }
    return `/aniimo/${outRel.replace(/\\/g, '/')}`
  }

  // 元素与定位图标
  const elements = n0.elements.map((el) => ({
    name: el.name,
    key: el.key,
    color: el.color,
    icon: registerPackedIcon(el.icon, `icons/elements/${el.name}.webp`, 64),
  }))
  // 注意：n0.roles 里的旧译名「破防 / 聚能」与实际条目数据（O2.forms.roles）的「击破 / 回能」不一致，
  // 这里按实际数据命名并复用同一套 occupation 雪碧图图标
  const ROLE_DEFS = [
    { name: '输出', key: 'Attacker', sprite: '/game/ui/ui_img_filter_occupation_output.png' },
    { name: '击破', key: 'Breaker', sprite: '/game/ui/ui_img_filter_occupation_break.png' },
    { name: '辅助', key: 'Support', sprite: '/game/ui/ui_img_filter_occupation_assist.png' },
    { name: '治疗', key: 'Healer', sprite: '/game/ui/ui_img_filter_occupation_treatment.png' },
    { name: '回能', key: 'Energy', sprite: '/game/ui/ui_img_filter_occupation_energy.png' },
  ]
  const roles = ROLE_DEFS.map((role) => ({
    name: role.name,
    key: role.key,
    icon: registerPackedIcon(role.sprite, `icons/roles/${role.name}.webp`, 64),
  }))

  // 家园技能字典（与小程序 logic.js 内 e5 完全一致），图标统一用白色剪影放在对应主题色圆底上
  const HOME_ABILITY_DEFS = [
    { id: 1000, key: 'Fire', name: '火', color: '#e26161', sprite: '/game/aniimo/abilities/ui_bg_fire.png', description: '擅长火元素的伊莫可以在家园中进行烹饪、冶炼、供暖等行为。' },
    { id: 1001, key: 'Grass', name: '草', color: '#51b17a', sprite: '/game/aniimo/abilities/ui_bg_grass.png', description: '擅长草元素的伊莫可以在家园中进行播种、采集等行为。' },
    { id: 1002, key: 'Water', name: '水', color: '#529de7', sprite: '/game/aniimo/abilities/ui_bg_water.png', description: '擅长水元素的伊莫可以在家园中进行酿造、浇水、打水等行为。' },
    { id: 1003, key: 'Earth', name: '土', color: '#bea77b', sprite: '/game/aniimo/abilities/ui_bg_earth.png', description: '擅长土元素的伊莫可以在家园中进行开垦、采矿等行为。' },
    { id: 1004, key: 'Lightning', name: '电', color: '#e0c21a', sprite: '/game/aniimo/abilities/ui_bg_electricity.png', description: '擅长电元素的伊莫可以在家园中进行电力加工。' },
    { id: 1005, key: 'Ice', name: '冰', color: '#45c1d6', sprite: '/game/aniimo/abilities/ui_bg_ice.png', description: '擅长冰元素的伊莫可以在家园中供冷。' },
    { id: 1006, key: 'Wind', name: '风', color: '#2a52be', sprite: '/game/aniimo/abilities/ui_bg_wind.png', description: '擅长风元素的伊莫可以在家园中进行风力加工。' },
    { id: 1007, key: 'Dark', name: '暗', color: '#a373d2', sprite: '/game/aniimo/abilities/ui_bg_shadow.png', description: '擅长暗元素的伊莫可以在家园中进行收割、砍伐、烘干、腌制行为。' },
    { id: 1008, key: 'Light', name: '光', color: '#f6a93c', sprite: '/game/aniimo/abilities/ui_bg_light.png', description: '擅长光元素的伊莫可以在家园中进行发光等行为。' },
    { id: 1100, key: 'Hauling', name: '搬运', color: '#6285cc', sprite: '/game/aniimo/abilities/ui_img_ability_transport.png', description: '擅长搬运的伊莫可以将设施中囤积的产物拾取并搬运至家园仓库。' },
    { id: 1101, key: 'Artisanship', name: '手工', color: '#71b258', sprite: '/game/aniimo/abilities/ui_img_ability_cropping.png', description: '擅长手工的伊莫可以制造出一些手工制品。' },
    { id: 1102, key: 'Play', name: '游玩', color: '#e77894', sprite: '/game/aniimo/abilities/ui_img_ability_play.png', description: '热爱游玩的伊莫会开心的留下一些产物。' },
    { id: 1103, key: 'Perfumery', name: '制香', color: '#b579dc', sprite: '/game/aniimo/abilities/ui_img_ability_incense_making.png', description: '擅长制香的伊莫可以在制香台进行工作。' },
  ]
  const homeAbilities = HOME_ABILITY_DEFS.map((def) => ({
    id: def.id,
    key: def.key,
    name: def.name,
    color: def.color,
    description: def.description,
    icon: registerPackedIcon(def.sprite, `icons/home-abilities/${def.id}.webp`, 64),
  }))
  const homeAbilityById = Object.fromEntries(homeAbilities.map((a) => [a.id, a]))

  // 大世界移动能力（飞行 / 游泳 / 攀爬，Q2 表含 1–3 级等级与 static 剪影图标）
  const TRAVERSAL_DEFS = [
    { id: 'fly', name: '飞行', color: '#5a9fe0', file: '1echq9r0blrbw_fly.png' },
    { id: 'swim', name: '游泳', color: '#3fb3cf', file: '1echq9r0blrbw_swim.png' },
    { id: 'climb', name: '攀爬', color: '#b59a6d', file: '1echq9r0blrbw_climb.png' },
  ]
  const traversalAbilities = TRAVERSAL_DEFS.map((def) => {
    const srcFile = path.join(staticDir, def.file)
    const out = path.join(PUBLIC_DIR, 'icons', 'traversal', `${def.id}.webp`)
    if (fs.existsSync(srcFile) && (!fs.existsSync(out) || fs.statSync(out).size <= 100)) {
      if (!imageSeen.has(out)) {
        imageSeen.add(out)
        imageTasks.push({ src: srcFile, out, maxSide: 64 })
      }
    }
    return { id: def.id, name: def.name, color: def.color, icon: `/aniimo/icons/traversal/${def.id}.webp` }
  })
  const traversalById = Object.fromEntries(traversalAbilities.map((a) => [a.id, a]))
  const explorationNames = new Set()

  // 推荐装备：B1.records 全量导出，并从雪碧图切出高清图标
  const equipment = Object.entries(B1.records).map(([slug, item]) => {
    const iconFile = path.basename(item.icon ?? '').replace(/\.png$/i, '.webp')
    const frame = frameByBasename.get(iconFile)
    const icon = frame
      ? (() => {
          const out = path.join(PUBLIC_DIR, 'icons', 'equipment', `${slug}.webp`)
          if (!iconSeen.has(out)) {
            iconSeen.add(out)
            iconTasks.push({ frame, out, size: 128 })
          }
          return `/aniimo/icons/equipment/${slug}.webp`
        })()
      : null
    return {
      slug,
      name: item.name,
      icon,
      description: item.description,
      perLevel: item.perLevel ?? [],
      tiers: (item.tiers ?? []).map((tier) => ({
        quality: tier.quality,
        cp: tier.cp,
        bonuses: tier.bonuses ?? [],
      })),
      energy: item.energy ?? [],
    }
  })
  const equipmentBySlug = Object.fromEntries(equipment.map((item) => [item.slug, item]))

  const downloads = []
  const creatures = []
  const allHabitats = new Set()
  const stages = new Set()
  const formNames = new Set()
  let maxHomeLevel = 0

  /** 统一导出技能 / 特性 / 探索技能图标（支持 https CDN 与 client-asset:* 两种来源）。 */
  function exportAbilityIcon(rawIcon, kind, preferredId) {
    if (!rawIcon) return null
    const target = rawIcon.startsWith('client-asset:') ? clientAssetUrl[rawIcon] : rawIcon
    if (typeof target !== 'string') return null
    const isRemote = /^https?:\/\//i.test(target)
    const isLocal = !isRemote && fs.existsSync(target)
    if (!isRemote && !isLocal) return null
    const baseName = preferredId ?? crypto.createHash('md5').update(target).digest('hex').slice(0, 10)
    const out = path.join(PUBLIC_DIR, 'icons', kind, `${baseName}.webp`)
    if (!imageSeen.has(out)) {
      imageSeen.add(out)
      downloads.push(async () => {
        if (isRemote) {
          const cached = await downloadCached(target, `${kind}-${baseName}.${target.endsWith('.webp') ? 'webp' : 'png'}`)
          if (cached) imageTasks.push({ src: cached, out, maxSide: 128 })
        } else {
          imageTasks.push({ src: target, out, maxSide: 128 })
        }
      })
    }
    return `/aniimo/icons/${kind}/${baseName}.webp`
  }

  for (const c of O2) {
    const baseFormKey = c.formKey ?? c.forms?.[0]?.key ?? 'Basic Form'
    const defaultForm = c.forms?.find((f) => f.key === baseFormKey) ?? c.forms?.[0] ?? c
    // 照搬小程序 nu()：String(displayNumber || clientDexNumber || id).padStart(3, '0')
    const dexNumber = String(c.displayNumber || c.clientDexNumber || c.id).padStart(3, '0')
    const habitatsAll = [...new Set((c.forms ?? []).flatMap((f) => f.habitats ?? []))]
    const subRegions = (Z2.byCreature?.[c.id]?.mapHabitats ?? []).filter((m) => S2_SUBREGIONS.has(m))
    // 地图册归属（纯地理维度，不绑定赛季）
    const inTidal =
      c.dexRegion === '300301' ||
      c.dexRegion === 'wiki-s2' ||
      habitatsAll.some((h) => S2_SUBREGIONS.has(h)) ||
      (Z2.byCreature?.[c.id]?.mapHabitats ?? []).some((m) => S2_SUBREGIONS.has(m))
    let album = inTidal ? '潮音群岛' : '风吻平原'
    if (!(c.habitats ?? []).length && !(Z2.byCreature?.[c.id]?.mapHabitats ?? []).length && !inTidal) {
      album = '其他'
    }
    // 赛季活动典藏：按活动开始日期（2026-12-10 为 S1/S2 分界）与活动文本判定
    const eventEntry = (c.forms ?? []).map((f) => f.acquisitionEvent).find(Boolean)
    const allAcquisition = (c.forms ?? []).map((f) => f.acquisitionText ?? '').join(' ')
    let seasonCollection = null
    if (eventEntry?.startDate) seasonCollection = eventEntry.startDate >= S1_END_DATE ? 'S2' : 'S1'
    else if (/鸣海拾音/.test(allAcquisition)) seasonCollection = 'S2'
    else if (S1_COLLECTION_RE.test(allAcquisition) || c.id === '6999300' || c.id === '1021300') seasonCollection = 'S1'

    // 虹光形态所属赛季（S2 地脉丰盈虹光会跨地图刷新，如澡叶蛙同时出现在绯虹湿地与云上草原）
    const prismanaSeasons = new Set()
    for (const f of c.forms ?? []) {
      const isPrismana = f.key === 'Prismana Form' || /虹光/.test(f.name) || /虹光/.test(c.form ?? '')
      if (!isPrismana) continue
      const acq = f.acquisitionText ?? ''
      if (S2_PRISMANA_RE.test(acq) || c.catalogWave === '2026-12-10' || (f.acquisitionEvent?.startDate ?? '') >= S1_END_DATE) {
        prismanaSeasons.add('S2')
      } else {
        prismanaSeasons.add('S1')
      }
    }
    const forms = []

    for (const f of c.forms ?? []) {
      const key = `${c.id}:${f.key}`
      const slug = formSlug(c.id, f.key)
      const profile = n0.profiles[key]
      const equipEntry = B1.byForm[key]
      const progEntry = T2.byForm[key]
      const researchEntry = du[key]
      const stage = f.stage ?? c.stage ?? profile?.stage ?? null
      if (stage) stages.add(stage)
      if (f.name) formNames.add(f.name)
      for (const h of f.habitats ?? c.habitats ?? []) allHabitats.add(h)

      // 立绘：优先 CDN 高清 PNG（裁透明边），其次解析 client-asset:Wiki_Aniimo_*，再退回 Ba 里的官方 webp
      const clientArt = f.image?.startsWith('client-asset:') ? clientAssetUrl[f.image] : null
      const artSource = /^https?:\/\//i.test(f.image ?? '')
        ? f.image
        : typeof clientArt === 'string' && (clientArt.startsWith('https://') || fs.existsSync(clientArt))
          ? clientArt
          : Ba[profile?.art]
      const outImage = path.join(PUBLIC_DIR, 'creatures', `${slug}.webp`)
      if (!imageSeen.has(outImage) && artSource) {
        imageSeen.add(outImage)
        downloads.push(async () => {
          if (artSource.startsWith('https://')) {
            const cached = await downloadCached(artSource, `${slug}.${artSource.endsWith('.webp') ? 'webp' : 'png'}`)
            if (cached) imageTasks.push({ src: cached, out: outImage, maxSide: 640 })
          } else if (fs.existsSync(artSource)) {
            imageTasks.push({ src: artSource, out: outImage, maxSide: 640 })
          }
        })
      }

      const headIcon = profile?.head ? registerPackedIcon(profile.head, `heads/${slug}.webp`, 96) : null

      const stats = f.stats ?? {}
      const totalStats = Object.values(stats).reduce((sum, v) => sum + (Number(v) || 0), 0)
      const skills = (f.skills ?? []).map((s) => ({
        name: s.name,
        icon: exportAbilityIcon(s.icon, 'skills', s.clientAbilityId),
        category: s.category,
        power: s.power,
        description: s.description,
        elements: s.elements ?? [],
        types: s.types ?? [],
        tags: s.tags ?? [],
        consume: s.consume,
        cooldown: s.cooldown,
        breakPercent: s.breakPercent ?? null,
        ultimateCost: s.ultimateCost ?? null,
        unlocks: (s.unlocks ?? []).map((u) => (typeof u === 'string' ? u : (u.text ?? u.description ?? JSON.stringify(u)))),
      }))

      // 新版官方 Wiki 条目把推荐装备 / 生态观察 / 升星 / 获取方式挂在 form 上，需要与顶层和 B1/T2 合并
      const equipSlugs = [...new Set([...(equipEntry?.items ?? []), ...(f.recommendedEquipment ?? [])])]
      const recommendedEquipment = equipSlugs.map((slug) => equipmentBySlug[slug]).filter(Boolean)
      const ascensions = progEntry?.ascensions?.length ? progEntry.ascensions : (f.progression?.ascensions ?? [])
      const acquisitionText = f.acquisitionText ?? c.acquisitionText ?? go.byCreature?.[c.id]?.acquisitionText ?? null
      const ecologyObservations = f.ecologyObservations?.length ? f.ecologyObservations : (c.ecologyObservations ?? [])

      const spawnRules =
        f.spawnRules && (f.spawnRules.appearanceCondition || f.spawnRules.refreshRule)
          ? {
              appearanceCondition: f.spawnRules.appearanceCondition || null,
              refreshRule: f.spawnRules.refreshRule || null,
            }
          : null

      forms.push({
        key: f.key,
        slug,
        name: f.name,
        prototypeId: f.clientPrototypeId ?? profile?.speciesId ?? null,
        image: `/aniimo/creatures/${slug}.webp`,
        head: headIcon,
        description: f.description ?? '',
        elements: f.elements ?? [],
        roles: f.roles ?? [],
        stage,
        stats,
        totalStats,
        skills,
        traits: (f.traits ?? []).map((t) => ({
          name: t.name,
          description: t.description,
          icon: exportAbilityIcon(t.icon, 'traits', t.clientFeatureId),
        })),
        explorationSkills: (f.explorationSkills ?? []).map((e) => {
          explorationNames.add(e.name)
          return {
            name: e.name,
            description: e.description,
            icon: exportAbilityIcon(e.icon, 'exploration'),
          }
        }),
        traversalSkills: (Q2.byForm?.[c.id]?.[f.key] ?? []).map(({ id, level }) => {
          const def = traversalById[id]
          return def ? { id: def.id, name: def.name, level, color: def.color, icon: def.icon } : null
        }).filter(Boolean),
        habitats: f.habitats ?? [],
        acquisitionText,
        acquisitionEvent: f.acquisitionEvent
          ? { title: f.acquisitionEvent.title, startLabel: f.acquisitionEvent.startLabel ?? f.acquisitionEvent.startDate, endDate: f.acquisitionEvent.endDate }
          : null,
        spawnRules,
        recommendedStats: f.recommendedStats ?? [],
        elementLevels: f.elementLevels ?? null,
        ecologyObservations: ecologyObservations.map((o) => ({
          name: o.name,
          clue: o.clue,
          description: o.description,
          action: o.action,
        })),
        homes: (() => {
          const raw = G2.byForm?.[c.id]?.[f.key]
          // 未实装的黯虹形态（Umbrabow Form）在 G2 中暂无记录，沿用该伊莫基础形态的家园技能
          const list = raw?.length ? raw : (G2.byForm?.[c.id]?.[baseFormKey] ?? [])
          return list.map(({ id, level }) => {
            if (level > maxHomeLevel) maxHomeLevel = level
            const def = homeAbilityById[id]
            return def
              ? { id: def.id, key: def.key, name: def.name, level, color: def.color, description: def.description, icon: def.icon }
              : null
          }).filter(Boolean)
        })(),
        recommendedEquipment,
        ascensions: ascensions.map((a) => ({
          tier: a.tier,
          level: a.level,
          bonus: a.bonus,
          materials: (a.materials ?? []).map((mat) => ({ id: mat.id, name: mat.name, amount: mat.amount })),
        })),
        evolutionConditions: f.evolutionConditions ?? null,
        research: researchEntry ?? null,
      })
    }

    const acquisition = defaultForm.acquisitionText ?? c.acquisitionText ?? go.byCreature?.[c.id]?.acquisitionText ?? null
    const ecologyMap = new Map()
    for (const o of [...(c.ecologyObservations ?? []), ...forms.flatMap((f) => f.ecologyObservations)]) {
      if (!ecologyMap.has(o.name)) ecologyMap.set(o.name, o)
    }
    creatures.push({
      id: c.id,
      // 与小程序一致的图鉴展示编号（如 10007291 火汽龟 -> NO.121）
      dexNumber,
      dexRegion: c.dexRegion ?? null,
      isSeasonNew: Boolean(c.isSeasonNew || c.catalogWave === '2026-12-10'),
      album,
      hasPrismana: prismanaSeasons.size > 0,
      prismanaSeasons: [...prismanaSeasons].sort(),
      seasonCollection,
      seasonEventTitle: eventEntry?.title ?? null,
      subRegions: [...new Set([...subRegions, ...habitatsAll.filter((h) => S2_SUBREGIONS.has(h))])],
      number: Number(c.id),
      // 默认按展示编号升序（与小程序 Number(nu(a))-Number(nu(b)) 一致），同号时主世界排在 S2 区域之前
      sortOrder: Number(dexNumber) * 10 + (c.dexRegion ? 1 : 0),
      name: c.name,
      aliases: c.aliases ?? [],
      stage: defaultForm.stage ?? null,
      elements: defaultForm.elements ?? [],
      roles: defaultForm.roles ?? [],
      defaultFormKey: baseFormKey,
      formCount: forms.length,
      baseStats: defaultForm.stats ?? {},
      totalStats: Object.values(defaultForm.stats ?? {}).reduce((s, v) => s + (Number(v) || 0), 0),
      image: `/aniimo/creatures/${formSlug(c.id, baseFormKey)}.webp`,
      head: forms.find((f) => f.key === baseFormKey)?.head ?? null,
      description: defaultForm.description ?? '',
      habitats: [...new Set(forms.flatMap((f) => f.habitats))],
      acquisitionText: acquisition,
      evolutions: (c.evolutions ?? []).map((e) => ({
        id: e.id,
        name: e.name,
        parentId: e.parentId,
        condition: e.condition,
        conditions: (e.conditions ?? []).map((cond) => ({ kind: cond.kind, text: cond.text })),
      })),
      ecologyObservations: [...ecologyMap.values()],
      forms,
    })
  }

  // 计算每只伊莫的属性克制摘要（攻击端克制 / 被克制；防守端受克制 / 抵抗）
  const matrix = a5.matrix
  const elementNames = a5.elements
  for (const c of creatures) {
    const strong = new Set()
    const weak = new Set()
    const resist = new Set()
    const vulnerable = new Set()
    for (const el of c.elements) {
      for (const target of elementNames) {
        const atk = matrix[el]?.[target] ?? 1
        const def = matrix[target]?.[el] ?? 1
        if (atk > 1) strong.add(target)
        else if (atk < 1) weak.add(target)
        if (def > 1) vulnerable.add(target)
        else if (def < 1) resist.add(target)
      }
    }
    c.typeMatchup = {
      strongAgainst: [...strong],
      weakAgainst: [...weak],
      vulnerableTo: [...vulnerable],
      resistantTo: [...resist],
    }
  }

  await pool(downloads, 12)
  console.log(`已缓存下载 ${imageTasks.length} 个图片文件`)

  const manifest = {
    publicDir: PUBLIC_DIR,
    edge: S0.edge,
    atlases,
    frames: S0.frames,
    icons: iconTasks,
    images: imageTasks,
  }
  fs.mkdirSync(WORK_DIR, { recursive: true })
  const manifestPath = path.join(WORK_DIR, 'manifest.json')
  fs.writeFileSync(manifestPath, JSON.stringify(manifest), 'utf8')
  const py = spawnSync('python', ['-X', 'utf8', path.join(repoRoot, 'scripts', 'slice-aniimo-assets.py'), manifestPath], {
    stdio: 'inherit',
  })
  if (py.status !== 0) throw new Error('slice-aniimo-assets.py 执行失败')

  // 兜底：个别形态没有独立立绘时沿用基础形态立绘，避免出现破图
  const validImage = (rel) => {
    const p = path.join(PUBLIC_DIR, rel.replace(/^\/aniimo\//, ''))
    return fs.existsSync(p) && fs.statSync(p).size > 100
  }
  for (const c of creatures) {
    const fallback = `/aniimo/creatures/${formSlug(c.id, c.defaultFormKey)}.webp`
    for (const f of c.forms) {
      if (!validImage(f.image)) {
        console.warn(`形态 ${c.id}:${f.key} 无独立立绘，回退到基础形态`)
        f.image = fallback
      }
    }
  }
  // 完整性校验：所有形态立绘与头像必须存在且非 0 字节
  const noHomeForms = []
  for (const c of creatures) {
    if (!validImage(c.image)) throw new Error(`导出后缺少有效立绘：${c.id} ${c.name} -> ${c.image}`)
    for (const f of c.forms) {
      if (!validImage(f.image)) throw new Error(`导出后缺少有效形态立绘：${c.id} ${f.key}`)
      if (!f.homes.length) noHomeForms.push(`${c.id}:${f.key}`)
    }
  }
  if (noHomeForms.length) console.warn(`以下 ${noHomeForms.length} 个形态未在家园技能表 G2 中找到记录：${noHomeForms.slice(0, 10).join('、')}`)

  const payload = {
    schemaVersion: 1,
    source: {
      app: '千岛 App · 伊莫图鉴',
      appId: MINI_APP_ID,
      packageVersion: version,
      clientConfigVersion: n0.snapshot ?? a5.clientConfigVersion ?? null,
      typeChartVerifiedAt: a5.verifiedAt ?? null,
      extractedAt: new Date().toISOString(),
    },
    stats: {
      speciesCount: creatures.length,
      formCount: formsCount(creatures),
      equipmentCount: equipment.length,
    },
    stages: [...stages],
    formNames: [...formNames].sort((a, b) => {
      if (a === '基础形态') return -1
      if (b === '基础形态') return 1
      if (/虹光/.test(a) !== /虹光/.test(b)) return /虹光/.test(a) ? 1 : -1
      return a.localeCompare(b, 'zh-CN')
    }),
    maxHomeLevel,
    habitats: [...allHabitats].sort((a, b) => a.localeCompare(b, 'zh-CN')),
    elements,
    roles,
    homeAbilities,
    traversalAbilities,
    explorationSkillNames: [...explorationNames].sort((a, b) => a.localeCompare(b, 'zh-CN')),
    seasons: [
      { key: 'S1', name: '逐风启程', range: '2026-09-16 ~ 2026-12-10' },
      { key: 'S2', name: '鸣海拾音', range: '2026-12-10 起' },
    ],
    typeChart: { elements: elementNames, matrix },
    equipment,
    creatures,
  }

  const outFile = path.join(repoRoot, 'backend', 'data', 'aniimo.json')
  fs.writeFileSync(outFile, JSON.stringify(payload, null, 2) + '\n', 'utf8')
  const mb = (fs.statSync(outFile).size / 1024 / 1024).toFixed(2)
  console.log(
    `导出 ${creatures.length} 只伊莫 / ${payload.stats.formCount} 个形态，` +
      `推荐装备 ${equipment.length} 件，克制矩阵 ${elementNames.length}×${elementNames.length}`,
  )
  console.log(`数据文件：${path.relative(repoRoot, outFile)}（${mb} MB）`)
}

function formsCount(creatures) {
  return creatures.reduce((sum, c) => sum + c.forms.length, 0)
}

main().catch((err) => {
  console.error(err)
  process.exit(1)
})
