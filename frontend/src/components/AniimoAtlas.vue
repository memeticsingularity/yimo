<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { ApiError, api } from '@/api/client'
import type { AniimoAtlas, AniimoCreature, AniimoForm } from '@/api/aniimo'
import AniimoDetail from '@/components/AniimoDetail.vue'
import AniimoTypeChart from '@/components/AniimoTypeChart.vue'
import { elementColor, elementSoftBg } from '@/utils/aniimo'

const ROWS_KEY = 'yimo:aniimo:rows-per-page'
const VIEW_KEY = 'yimo:aniimo:view-mode'
const FILTER_KEY = 'yimo:aniimo:filters'
const savedRows = (() => {
  const raw = window.localStorage.getItem(ROWS_KEY)
  return raw === '2' || raw === '3' || raw === '4' ? Number(raw) : ('auto' as const)
})()

/** 本地记忆的图鉴筛选条件（浏览器级；损坏或缺失时返回 null，用默认值）。 */
interface SavedAtlasFilters {
  keyword: string
  album: string
  element: string
  role: string
  stage: string
  habitat: string
  form: string
  home: number | ''
  traversal: string
  explore: string
  sortBy: string
}

function loadSavedFilters(): SavedAtlasFilters | null {
  try {
    const raw: unknown = JSON.parse(window.localStorage.getItem(FILTER_KEY) ?? 'null')
    if (raw && typeof raw === 'object') {
      return raw as SavedAtlasFilters
    }
  } catch {
    // localStorage 不可用或内容损坏时从头开始
  }
  return null
}

interface CardItem {
  key: string
  creature: AniimoCreature
  form: AniimoForm
  formIndex: number
  multi: boolean
}

const atlas = ref<AniimoAtlas | null>(null)
const loading = ref(true)
const errorMessage = ref('')
const viewMode = ref<'species' | 'forms'>(window.localStorage.getItem(VIEW_KEY) === 'forms' ? 'forms' : 'species')

const keyword = ref('')
const selectedAlbum = ref('')
const selectedElement = ref('')
const selectedRole = ref('')
const selectedStage = ref('')
const selectedHabitat = ref('')
const selectedForm = ref('')
const selectedHome = ref<number | '' | undefined>('')
const selectedTraversal = ref<'fly' | 'swim' | 'climb' | ''>('')
const selectedExplore = ref('')
const sortBy = ref<'number' | 'stats' | 'forms' | 'homeLevel' | 'traversalLevel'>('number')

/** 数据恢复完再允许写回，避免初始化阶段把上次保存的筛选覆盖掉。 */
const filtersReady = ref(false)
let filterSaveTimer: number | undefined

// Element Plus 的 el-select 清空时会赋 undefined，统一转成 '' 避免严格比较把全部数据过滤掉
const activeHomeId = computed(() => (typeof selectedHome.value === 'number' ? selectedHome.value : null))

// 视图自适应分页：列数随容器宽度、行数随视口高度自动计算，也可手动指定行数
const gridEl = ref<HTMLElement | null>(null)
const columns = ref(6)
const autoRows = ref(2)
const rowsOverride = ref<'auto' | number>(savedRows)
const currentPage = ref(1)
let resizeObserver: ResizeObserver | undefined
let carouselTimer: number | undefined

// 物种模式下的多形态轮播状态：creatureId -> 当前形态下标
const slideMap = ref<Record<string, number>>({})
const hoveredCards = new Set<string>()
const holdUntil: Record<string, number> = {}

const rowsPerPage = computed(() => (rowsOverride.value === 'auto' ? autoRows.value : rowsOverride.value))
const pageSize = computed(() => Math.max(1, columns.value * rowsPerPage.value))
const totalPages = computed(() => Math.max(1, Math.ceil(displayCards.value.length / pageSize.value)))
const pagedList = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return displayCards.value.slice(start, start + pageSize.value)
})

function updateLayout() {
  const width = gridEl.value?.clientWidth ?? window.innerWidth
  const isMobile = window.innerWidth <= 760
  const gap = isMobile ? 10 : 14
  const minW = isMobile ? 156 : 196
  columns.value = Math.max(1, Math.floor((width + gap) / (minW + gap)))
  const firstCard = gridEl.value?.querySelector<HTMLElement>('.dex-card')
  const cardH = firstCard?.getBoundingClientRect().height || (isMobile ? 250 : 286)
  // 扣除顶部导航/tab条、页头、筛选面板与底部分页器后，剩余高度能放下的完整行数
  const reserved = isMobile ? 390 : 380
  const minRows = !isMobile && window.innerHeight >= 700 ? 2 : 1
  autoRows.value = Math.max(minRows, Math.min(6, Math.floor((window.innerHeight - reserved + gap) / (cardH + gap))))
}

function roleIcon(name: string): string | null {
  return atlas.value?.roles.find((r) => r.name === name)?.icon ?? null
}

function elementIcon(name: string): string | null {
  return atlas.value?.elements.find((e) => e.name === name)?.icon ?? null
}

interface MergedBadge {
  key: string
  name: string
  icon: string | null
  color: string
  level: number | null
  kind: 'element' | 'home' | 'role'
  isMax: boolean
}

/** 各家园技能 / 移动能力的实际满级（例如制香、光最高只有 3 级，攀爬最高也是 3 级）。 */
const homeMaxByName = computed(() => {
  const map: Record<string, number> = {}
  for (const c of atlas.value?.creatures ?? []) {
    for (const f of c.forms) {
      for (const h of f.homes) map[h.name] = Math.max(map[h.name] ?? 0, h.level)
    }
  }
  return map
})
const travMaxByName = computed(() => {
  const map: Record<string, number> = {}
  for (const c of atlas.value?.creatures ?? []) {
    for (const f of c.forms) {
      for (const t of f.traversalSkills ?? []) map[t.name] = Math.max(map[t.name] ?? 0, t.level)
    }
  }
  return map
})

function badgeIsMax(name: string, level: number | null): boolean {
  if (level === null) return false
  // 无论是否选中筛选技能，所有达到自身满级的家园/移动能力数字都标绿
  return level >= (homeMaxByName.value[name] ?? travMaxByName.value[name] ?? 4)
}

/** 把属性、家园等级与定位合并成一行：属性若自带家园等级则直接带上数字，再追加家园独占技能与定位图标。 */
function mergedBadges(form: AniimoForm): MergedBadge[] {
  const result: MergedBadge[] = []
  for (const el of form.elements) {
    const home = form.homes.find((h) => h.name === el)
    const lv = home?.level ?? null
    result.push({
      key: `el-${el}`,
      name: el,
      icon: home?.icon ?? elementIcon(el),
      color: home?.color ?? elementColor(el, atlas.value?.elements),
      level: lv,
      kind: 'element',
      isMax: badgeIsMax(el, lv),
    })
  }
  for (const h of form.homes) {
    if (form.elements.includes(h.name)) continue
    result.push({
      key: `home-${h.id ?? h.key}`,
      name: h.name,
      icon: h.icon,
      color: h.color ?? '#7d8b99',
      level: h.level,
      kind: 'home',
      isMax: badgeIsMax(h.name, h.level),
    })
  }
  for (const r of form.roles) {
    result.push({ key: `role-${r}`, name: r, icon: roleIcon(r), color: '', level: null, kind: 'role', isMax: false })
  }
  for (const t of form.traversalSkills ?? []) {
    result.push({ key: `tr-${t.id}`, name: t.name, icon: t.icon, color: t.color, level: t.level, kind: 'home', isMax: badgeIsMax(t.name, t.level) })
  }
  return result
}

function slideIndex(creature: AniimoCreature): number {
  const manual = slideMap.value[creature.id]
  if (manual !== undefined) return manual
  if (selectedForm.value) {
    const idx = creature.forms.findIndex((f) => f.name === selectedForm.value)
    if (idx >= 0) return idx
  }
  return 0
}

const selectedHomeDef = computed(() =>
  activeHomeId.value === null ? null : (atlas.value?.homeAbilities.find((a) => a.id === activeHomeId.value) ?? null),
)
const selectedTraversalDef = computed(() =>
  selectedTraversal.value ? (atlas.value?.traversalAbilities.find((a) => a.id === selectedTraversal.value) ?? null) : null,
)
const sortSkillLabel = computed(() => {
  if (selectedHomeDef.value) return `按「${selectedHomeDef.value.name}」等级`
  if (selectedTraversalDef.value) return `按「${selectedTraversalDef.value.name}」等级`
  return ''
})

function homeLevelOf(form: AniimoForm): number {
  if (activeHomeId.value === null) return 0
  return form.homes.find((h) => h.id === activeHomeId.value)?.level ?? 0
}
function traversalLevelOf(form: AniimoForm): number {
  if (!selectedTraversal.value) return 0
  return form.traversalSkills?.find((t) => t.id === selectedTraversal.value)?.level ?? 0
}
function hasExploreSkill(form: AniimoForm): boolean {
  if (!selectedExplore.value) return true
  return form.explorationSkills.some((e) => e.name === selectedExplore.value)
}

/** 满级描边：优先跟随当前选中的家园/移动技能（按该技能实际满级判定）；未选技能时按各家园技能满级均分。 */
function solidBorder(color: string): string {
  return `linear-gradient(${color}, ${color})`
}
function maxHomeBorder(form: AniimoForm): string | null {
  if (selectedHomeDef.value) {
    const hit = form.homes.some((h) => h.id === activeHomeId.value && h.level >= (homeMaxByName.value[h.name] ?? 4))
    return hit ? solidBorder(selectedHomeDef.value.color ?? '#7d8b99') : null
  }
  if (selectedTraversalDef.value) {
    const hit = (form.traversalSkills ?? []).some((t) => t.id === selectedTraversal.value && t.level >= (travMaxByName.value[t.name] ?? 3))
    return hit ? solidBorder(selectedTraversalDef.value.color) : null
  }
  if (!form.homes.length) return null
  const top = form.homes.filter((h) => h.level >= (homeMaxByName.value[h.name] ?? 4))
  if (!top.length) return null
  if (top.length === 1) return solidBorder(top[0]!.color ?? '#7d8b99')
  const step = 100 / top.length
  const stops = top
    .map((h, i) => `${h.color ?? '#7d8b99'} ${(i * step).toFixed(2)}% ${((i + 1) * step).toFixed(2)}%`)
    .join(', ')
  return `conic-gradient(${stops})`
}

function setSlide(creature: AniimoCreature, index: number, manual = false) {
  const count = creature.forms.length
  if (count <= 1) return
  slideMap.value[creature.id] = ((index % count) + count) % count
  if (manual) holdUntil[creature.id] = Date.now() + 8000
}

function stepSlide(creature: AniimoCreature, delta: number, event?: MouseEvent) {
  event?.stopPropagation()
  event?.preventDefault()
  setSlide(creature, slideIndex(creature) + delta, true)
}

function pickSlide(creature: AniimoCreature, index: number, event: MouseEvent) {
  event.stopPropagation()
  event.preventDefault()
  setSlide(creature, index, true)
}

function tickCarousel() {
  if (viewMode.value !== 'species' || selectedCreature.value || document.visibilityState !== 'visible') return
  const now = Date.now()
  for (const item of pagedList.value) {
    if (!item.multi || hoveredCards.has(item.creature.id)) continue
    if ((holdUntil[item.creature.id] ?? 0) > now) continue
    setSlide(item.creature, slideIndex(item.creature) + 1)
  }
}

const selectedCreature = ref<AniimoCreature | null>(null)
const selectedFormKey = ref<string | undefined>(undefined)
const showTypeChart = ref(false)

function describeError(error: unknown): string {
  if (error instanceof ApiError) return error.message
  return error instanceof Error ? error.message : String(error)
}

onMounted(async () => {
  try {
    atlas.value = await api.aniimo()
    await nextTick()
    updateLayout()
    const saved = loadSavedFilters()
    if (saved) {
      restoreFilters(saved)
    }
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    filtersReady.value = true
    loading.value = false
  }
  if (gridEl.value) {
    resizeObserver = new ResizeObserver(() => updateLayout())
    resizeObserver.observe(gridEl.value)
  }
  window.addEventListener('resize', updateLayout)
  carouselTimer = window.setInterval(tickCarousel, 4000)
})

onBeforeUnmount(() => {
  window.clearTimeout(filterSaveTimer)
  writeFilters()
  resizeObserver?.disconnect()
  window.removeEventListener('resize', updateLayout)
  if (carouselTimer) window.clearInterval(carouselTimer)
})

/** 立即把当前筛选写进 localStorage（定时器与卸载时共用）。 */
function writeFilters() {
  if (!filtersReady.value) return
  const payload: SavedAtlasFilters = {
    keyword: keyword.value,
    album: selectedAlbum.value,
    element: selectedElement.value,
    role: selectedRole.value,
    stage: selectedStage.value,
    habitat: selectedHabitat.value,
    form: selectedForm.value,
    home: activeHomeId.value ?? '',
    traversal: selectedTraversal.value,
    explore: selectedExplore.value,
    sortBy: sortBy.value,
  }
  window.localStorage.setItem(FILTER_KEY, JSON.stringify(payload))
}

/** 把上次保存的筛选恢复到各 ref；逐项对照当前数据校验，非法值直接忽略。 */
function restoreFilters(saved: SavedAtlasFilters) {
  const data = atlas.value
  if (!data) return
  if (typeof saved.keyword === 'string' && saved.keyword.length <= 50) {
    keyword.value = saved.keyword
  }
  const albums = ['风吻平原', '潮音群岛', 'prismana', 'prismana-S1', 'prismana-S2', 'event-S1', 'event-S2']
  if (albums.includes(saved.album)) {
    selectedAlbum.value = saved.album
  }
  if (data.elements.some((el) => el.name === saved.element)) {
    selectedElement.value = saved.element
  }
  if (data.roles.some((r) => r.name === saved.role)) {
    selectedRole.value = saved.role
  }
  if (data.stages.includes(saved.stage)) {
    selectedStage.value = saved.stage
  }
  if (data.habitats.includes(saved.habitat)) {
    selectedHabitat.value = saved.habitat
  }
  if (data.creatures.some((c) => c.forms.some((f) => f.name === saved.form))) {
    selectedForm.value = saved.form
  }
  // 家园 / 移动技能互斥，先恢复家园（它的 watcher 会清掉移动技能并设 sortBy）
  if (typeof saved.home === 'number' && data.homeAbilities.some((a) => a.id === saved.home)) {
    selectedHome.value = saved.home
  } else if (
    (saved.traversal === 'fly' || saved.traversal === 'swim' || saved.traversal === 'climb') &&
    data.traversalAbilities.some((a) => a.id === saved.traversal)
  ) {
    selectedTraversal.value = saved.traversal
  }
  if (data.creatures.some((c) => c.forms.some((f) => f.explorationSkills.some((e) => e.name === saved.explore)))) {
    selectedExplore.value = saved.explore
  }
  // 排序依赖当前选中的技能，没选中对应技能时退回编号排序
  if (saved.sortBy === 'stats' || saved.sortBy === 'forms') {
    sortBy.value = saved.sortBy
  } else if (saved.sortBy === 'homeLevel' && activeHomeId.value !== null) {
    sortBy.value = 'homeLevel'
  } else if (saved.sortBy === 'traversalLevel' && selectedTraversal.value) {
    sortBy.value = 'traversalLevel'
  }
}

/** 筛选变化后 300ms 再写 localStorage，避免连点/连续打字刷写。 */
function scheduleFilterSave() {
  if (!filtersReady.value) return
  window.clearTimeout(filterSaveTimer)
  filterSaveTimer = window.setTimeout(writeFilters, 300)
}

const filtered = computed(() => {
  if (!atlas.value) return []
  const kw = keyword.value.trim().toLowerCase()
  const list = atlas.value.creatures.filter((c) => {
    if (selectedAlbum.value === 'prismana') {
      if (!c.hasPrismana) return false
    } else if (selectedAlbum.value === 'prismana-S1' || selectedAlbum.value === 'prismana-S2') {
      if (!c.prismanaSeasons.includes(selectedAlbum.value.slice(-2) as 'S1' | 'S2')) return false
    } else if (selectedAlbum.value === 'event-S1' || selectedAlbum.value === 'event-S2') {
      if (c.seasonCollection !== selectedAlbum.value.slice(-2)) return false
    } else if (selectedAlbum.value && c.album !== selectedAlbum.value) {
      return false
    }
    if (selectedElement.value && !c.forms.some((f) => f.elements.includes(selectedElement.value))) return false
    if (selectedRole.value && !c.forms.some((f) => f.roles.includes(selectedRole.value))) return false
    if (selectedStage.value && !c.forms.some((f) => f.stage === selectedStage.value)) return false
    if (selectedHabitat.value && !c.habitats.includes(selectedHabitat.value)) return false
    if (selectedForm.value && !c.forms.some((f) => f.name === selectedForm.value)) return false
    if (activeHomeId.value !== null && !c.forms.some((f) => f.homes.some((h) => h.id === activeHomeId.value))) return false
    if (selectedTraversal.value && !c.forms.some((f) => f.traversalSkills?.some((t) => t.id === selectedTraversal.value))) return false
    if (selectedExplore.value && !c.forms.some((f) => f.explorationSkills.some((e) => e.name === selectedExplore.value))) return false
    if (!kw) return true
    const haystack = [
      c.id,
      c.dexNumber,
      c.name,
      ...c.aliases,
      ...c.habitats,
      ...c.forms.flatMap((f) => [
        f.name,
        ...f.skills.map((s) => s.name),
        ...f.traits.map((t) => t.name),
        ...f.homes.map((h) => h.name),
        ...f.recommendedStats,
      ]),
    ]
      .join(' ')
      .toLowerCase()
    return haystack.includes(kw)
  })
  const sorted = [...list]
  if (sortBy.value === 'stats') sorted.sort((a, b) => b.totalStats - a.totalStats || a.sortOrder - b.sortOrder)
  else if (sortBy.value === 'forms') sorted.sort((a, b) => b.formCount - a.formCount || a.sortOrder - b.sortOrder)
  else if (sortBy.value === 'homeLevel' && activeHomeId.value !== null) {
    const lv = (c: AniimoCreature) => Math.max(0, ...c.forms.map((f) => homeLevelOf(f)))
    sorted.sort((a, b) => lv(b) - lv(a) || a.sortOrder - b.sortOrder)
  }
  else if (sortBy.value === 'traversalLevel' && selectedTraversal.value) {
    const lv = (c: AniimoCreature) => Math.max(0, ...c.forms.map((f) => traversalLevelOf(f)))
    sorted.sort((a, b) => lv(b) - lv(a) || a.sortOrder - b.sortOrder)
  }
  else sorted.sort((a, b) => a.sortOrder - b.sortOrder)
  return sorted
})

const displayCards = computed<CardItem[]>(() => {
  if (viewMode.value === 'species') {
    return filtered.value.map((c) => {
      const idx = slideIndex(c)
      return { key: c.id, creature: c, form: c.forms[idx] ?? c.forms[0]!, formIndex: idx, multi: c.forms.length > 1 }
    })
  }
  // 形态模式：把多形态全部展开，且元素/定位/阶段/区域筛选精确到单个形态
  const cards: CardItem[] = []
  for (const c of filtered.value) {
    c.forms.forEach((f, idx) => {
      if (selectedElement.value && !f.elements.includes(selectedElement.value)) return
      if (selectedRole.value && !f.roles.includes(selectedRole.value)) return
      if (selectedStage.value && f.stage !== selectedStage.value) return
      if (selectedHabitat.value && !f.habitats.includes(selectedHabitat.value)) return
      if (selectedForm.value && f.name !== selectedForm.value) return
      if (activeHomeId.value !== null && !f.homes.some((h) => h.id === activeHomeId.value)) return
      if (selectedTraversal.value && !f.traversalSkills?.some((t) => t.id === selectedTraversal.value)) return
      if (!hasExploreSkill(f)) return
      cards.push({ key: `${c.id}:${f.key}`, creature: c, form: f, formIndex: idx, multi: false })
    })
  }
  if (sortBy.value === 'stats') {
    cards.sort((a, b) => b.form.totalStats - a.form.totalStats || a.creature.sortOrder - b.creature.sortOrder || a.formIndex - b.formIndex)
  } else if (sortBy.value === 'homeLevel' && activeHomeId.value !== null) {
    cards.sort(
      (a, b) =>
        homeLevelOf(b.form) - homeLevelOf(a.form) ||
        a.creature.sortOrder - b.creature.sortOrder ||
        a.formIndex - b.formIndex,
    )
  } else if (sortBy.value === 'traversalLevel' && selectedTraversal.value) {
    cards.sort(
      (a, b) =>
        traversalLevelOf(b.form) - traversalLevelOf(a.form) ||
        a.creature.sortOrder - b.creature.sortOrder ||
        a.formIndex - b.formIndex,
    )
  }
  return cards
})

const hasFilters = computed(
  () =>
    Boolean(
      keyword.value ||
        selectedAlbum.value ||
        selectedElement.value ||
        selectedRole.value ||
        selectedStage.value ||
        selectedHabitat.value ||
        selectedForm.value ||
        activeHomeId.value !== null ||
        selectedTraversal.value ||
        selectedExplore.value,
    ),
)

function resetFilters() {
  keyword.value = ''
  selectedAlbum.value = ''
  selectedElement.value = ''
  selectedRole.value = ''
  selectedStage.value = ''
  selectedHabitat.value = ''
  selectedForm.value = ''
  selectedHome.value = ''
  selectedTraversal.value = ''
  selectedExplore.value = ''
  if (sortBy.value === 'homeLevel' || sortBy.value === 'traversalLevel') sortBy.value = 'number'
}

watch(
  [keyword, selectedAlbum, selectedElement, selectedRole, selectedStage, selectedHabitat, selectedForm, selectedHome, selectedTraversal, selectedExplore, sortBy],
  () => {
    currentPage.value = 1
    scheduleFilterSave()
  },
)
watch(selectedHome, (id) => {
  if (typeof id === 'number') {
    selectedTraversal.value = ''
    sortBy.value = 'homeLevel'
  } else if (sortBy.value === 'homeLevel') {
    sortBy.value = 'number'
  }
})
watch(selectedTraversal, (id) => {
  if (id) {
    selectedHome.value = ''
    sortBy.value = 'traversalLevel'
  } else if (sortBy.value === 'traversalLevel') {
    sortBy.value = 'number'
  }
})
watch(viewMode, (mode) => {
  window.localStorage.setItem(VIEW_KEY, mode)
  currentPage.value = 1
  nextTick(() => updateLayout())
})
watch([totalPages, pageSize], () => {
  if (currentPage.value > totalPages.value) currentPage.value = totalPages.value
})
watch(rowsOverride, (val) => {
  window.localStorage.setItem(ROWS_KEY, String(val))
  currentPage.value = 1
})

function goPage(page: number) {
  currentPage.value = page
  const top = document.querySelector('.result-bar')?.getBoundingClientRect().top
  if (top !== undefined && top < 110) {
    window.scrollTo({ top: window.scrollY + top - 120, behavior: 'smooth' })
  }
}

function openDetail(item: CardItem) {
  const { creature, form } = item
  selectedCreature.value = creature
  // 从虹光筛选进入时，直接定位到虹光形态页签
  selectedFormKey.value =
    viewMode.value === 'forms' || item.multi
      ? form.key
      : selectedAlbum.value.startsWith('prismana')
        ? (creature.forms.find((f) => f.key === 'Prismana Form' || /虹光/.test(f.name))?.key ?? undefined)
        : undefined
}

function jumpToCreature(id: string) {
  const target = atlas.value?.creatures.find((c) => c.id === id)
  if (target) {
    selectedCreature.value = target
    selectedFormKey.value = target.defaultFormKey
  }
}
</script>

<template>
  <div class="aniimo-page">
    <div class="page-heading">
      <span class="page-heading-icon" aria-hidden="true">🐾</span>
      <div class="heading-copy">
        <h1>伊莫图鉴</h1>
        <p>查看伊莫的立绘、多形态、六维属性、技能特性、进化链与推荐装备。</p>
      </div>
      <div v-if="atlas" class="heading-actions">
        <span class="dex-count">{{ atlas.stats.speciesCount }} 只 · {{ atlas.stats.formCount }} 形态</span>
        <div class="view-switch" role="tablist" aria-label="图鉴展示模式">
          <button type="button" :class="{ active: viewMode === 'species' }" @click="viewMode = 'species'">🐾 物种</button>
          <button type="button" :class="{ active: viewMode === 'forms' }" @click="viewMode = 'forms'">🧩 形态</button>
        </div>
        <el-button size="small" plain type="primary" @click="showTypeChart = true">9×9 属性克制表</el-button>
      </div>
    </div>

    <el-alert v-if="errorMessage" type="error" :title="errorMessage" show-icon :closable="false" />
    <div v-else-if="loading" v-loading="true" class="loading-box" />

    <template v-else-if="atlas">
      <section class="filter-panel">
        <div class="filter-row top-row">
          <el-input
            v-model="keyword"
            :prefix-icon="Search"
            clearable
            placeholder="搜索编号、名称、技能、特性、家园能力或分布区域…"
            class="kw-input"
          />
          <el-select v-model="selectedForm" placeholder="全部形态" clearable filterable class="filter-select">
            <el-option v-for="fn in atlas.formNames" :key="fn" :label="fn" :value="fn" />
          </el-select>
          <el-select v-model="selectedHabitat" placeholder="全部分布区域" clearable filterable class="filter-select wide">
            <el-option v-for="h in atlas.habitats" :key="h" :label="h" :value="h" />
          </el-select>
          <el-select v-model="sortBy" class="filter-select sort-wide">
            <el-option label="按图鉴编号" value="number" />
            <el-option label="按六维总和" value="stats" />
            <el-option label="按形态数量" value="forms" />
            <el-option v-if="sortSkillLabel" :label="sortSkillLabel" :value="activeHomeId !== null ? 'homeLevel' : 'traversalLevel'" />
          </el-select>
        </div>

        <div class="filter-row">
          <span class="filter-label">图鉴册</span>
          <div class="chip-group">
            <button type="button" class="chip" :class="{ active: !selectedAlbum }" @click="selectedAlbum = ''">全部</button>
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === '风吻平原' }"
              @click="selectedAlbum = selectedAlbum === '风吻平原' ? '' : '风吻平原'"
            >🌱 风吻平原</button>
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === '潮音群岛' }"
              @click="selectedAlbum = selectedAlbum === '潮音群岛' ? '' : '潮音群岛'"
            >🌊 潮音群岛</button>
            <span class="chip-divider" aria-hidden="true" />
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === 'prismana' }"
              @click="selectedAlbum = selectedAlbum === 'prismana' ? '' : 'prismana'"
            >🌈 虹光形态</button>
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === 'prismana-S1' }"
              @click="selectedAlbum = selectedAlbum === 'prismana-S1' ? '' : 'prismana-S1'"
            >S1 虹光</button>
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === 'prismana-S2' }"
              @click="selectedAlbum = selectedAlbum === 'prismana-S2' ? '' : 'prismana-S2'"
            >S2 虹光</button>
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === 'event-S1' }"
              @click="selectedAlbum = selectedAlbum === 'event-S1' ? '' : 'event-S1'"
            >S1 活动典藏</button>
            <button
              type="button"
              class="chip"
              :class="{ active: selectedAlbum === 'event-S2' }"
              @click="selectedAlbum = selectedAlbum === 'event-S2' ? '' : 'event-S2'"
            >S2 活动典藏</button>
          </div>
        </div>

        <div class="filter-row">
          <span class="filter-label">阶段</span>
          <div class="chip-group">
            <button type="button" class="chip" :class="{ active: !selectedStage }" @click="selectedStage = ''">全部</button>
            <button
              v-for="s in atlas.stages"
              :key="s"
              type="button"
              class="chip"
              :class="{ active: selectedStage === s }"
              @click="selectedStage = selectedStage === s ? '' : s"
            >{{ s }}</button>
          </div>
        </div>

        <div class="filter-row">
          <span class="filter-label">属性</span>
          <div class="chip-group">
            <button type="button" class="chip" :class="{ active: !selectedElement }" @click="selectedElement = ''">全部</button>
            <button
              v-for="el in atlas.elements"
              :key="el.name"
              type="button"
              class="chip el-chip"
              :class="{ active: selectedElement === el.name }"
              :style="{ '--c': elementColor(el.name, atlas.elements), '--bg': elementSoftBg(el.name, atlas.elements) }"
              @click="selectedElement = selectedElement === el.name ? '' : el.name"
            >
              <img v-if="el.icon" :src="el.icon" :alt="el.name" />
              {{ el.name }}
            </button>
          </div>
        </div>

        <div class="filter-row">
          <span class="filter-label">定位</span>
          <div class="chip-group">
            <button type="button" class="chip" :class="{ active: !selectedRole }" @click="selectedRole = ''">全部</button>
            <button
              v-for="role in atlas.roles"
              :key="role.name"
              type="button"
              class="chip role-chip"
              :class="{ active: selectedRole === role.name }"
              @click="selectedRole = selectedRole === role.name ? '' : role.name"
            >
              <img v-if="role.icon" :src="role.icon" :alt="role.name" />
              {{ role.name }}
            </button>
          </div>
        </div>

        <div class="filter-row">
          <span class="filter-label">家园</span>
          <div class="chip-group">
            <button type="button" class="chip" :class="{ active: activeHomeId === null }" @click="selectedHome = ''">全部</button>
            <button
              v-for="ha in atlas.homeAbilities"
              :key="ha.id"
              type="button"
              class="chip home-chip"
              :class="{ active: activeHomeId === ha.id }"
              :style="{ '--c': ha.color ?? '#7d8b99' }"
              @click="selectedHome = activeHomeId === ha.id ? '' : ha.id"
            >
              <i :style="{ background: ha.color ?? '#7d8b99' }"><img v-if="ha.icon" :src="ha.icon" :alt="ha.name" /></i>
              {{ ha.name }}
            </button>
          </div>
        </div>

        <div class="filter-row">
          <span class="filter-label">探索</span>
          <div class="chip-group explore-strip">
            <button
              type="button"
              class="chip"
              :class="{ active: !selectedTraversal && !selectedExplore }"
              @click="selectedTraversal = ''; selectedExplore = ''"
            >全部</button>
            <button
              v-for="ta in atlas.traversalAbilities"
              :key="ta.id"
              type="button"
              class="chip home-chip"
              :class="{ active: selectedTraversal === ta.id }"
              :style="{ '--c': ta.color }"
              @click="selectedTraversal = selectedTraversal === ta.id ? '' : ta.id"
            >
              <i :style="{ background: ta.color }"><img v-if="ta.icon" :src="ta.icon" :alt="ta.name" /></i>
              {{ ta.name }}
            </button>
            <span class="chip-divider" aria-hidden="true" />
            <button
              v-for="ex in atlas.explorationSkillNames"
              :key="ex"
              type="button"
              class="chip"
              :class="{ active: selectedExplore === ex }"
              @click="selectedExplore = selectedExplore === ex ? '' : ex"
            >{{ ex }}</button>
          </div>
        </div>
      </section>

      <div ref="gridEl" class="dex-results">
        <div class="result-bar">
          <span>
            <template v-if="viewMode === 'species'">共匹配 <strong>{{ filtered.length }}</strong> / {{ atlas.stats.speciesCount }} 只伊莫</template>
            <template v-else>共展示 <strong>{{ displayCards.length }}</strong> / {{ atlas.stats.formCount }} 个形态</template>
            <em class="page-size-hint">· 每页 {{ pageSize }} 张（{{ columns }} 列 × {{ rowsPerPage }} 行）</em>
          </span>
          <div class="result-actions">
            <el-select v-model="rowsOverride" size="small" class="rows-select" aria-label="每页行数">
              <el-option :label="`自适应行数（${autoRows} 行）`" value="auto" />
              <el-option label="固定 2 行" :value="2" />
              <el-option label="固定 3 行" :value="3" />
              <el-option label="固定 4 行" :value="4" />
            </el-select>
            <el-button v-if="hasFilters" size="small" text type="primary" @click="resetFilters">清除全部筛选</el-button>
          </div>
        </div>

        <section v-if="displayCards.length" class="dex-grid" :style="{ gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))` }">
          <button
            v-for="item in pagedList"
            :key="item.key"
            type="button"
            class="dex-card"
            :class="{ 'has-max-home': !!maxHomeBorder(item.form) }"
            :style="{ '--home-border': maxHomeBorder(item.form) ?? 'transparent' }"
            @click="openDetail(item)"
            @mouseenter="hoveredCards.add(item.creature.id)"
            @mouseleave="hoveredCards.delete(item.creature.id)"
          >
            <div
              class="card-art"
              :style="{ background: `radial-gradient(circle at 50% 60%, ${elementSoftBg(item.form.elements[0] ?? '火', atlas.elements)} 0%, #f5f8fc 75%)` }"
            >
              <div class="card-badges-tl">
                <span class="card-no">NO.{{ item.creature.dexNumber }}</span>
                <em v-if="item.creature.seasonCollection" class="card-season" :class="item.creature.seasonCollection.toLowerCase()">
                  {{ item.creature.seasonCollection }} 典藏
                </em>
                <em v-else-if="item.creature.hasPrismana" class="card-prismana">🌈 虹光</em>
              </div>
              <span v-if="item.multi" class="card-forms">{{ item.creature.formCount }} 形态</span>
              <Transition name="card-slide" mode="out-in">
                <img :key="item.form.image" :src="item.form.image" :alt="`${item.creature.name} ${item.form.name}`" loading="lazy" />
              </Transition>
              <template v-if="item.multi">
                <button type="button" class="slide-arrow prev" aria-label="上一个形态" @click="stepSlide(item.creature, -1, $event)">‹</button>
                <button type="button" class="slide-arrow next" aria-label="下一个形态" @click="stepSlide(item.creature, 1, $event)">›</button>
                <div class="slide-dots" role="tablist" aria-label="切换形态">
                  <i
                    v-for="(f, idx) in item.creature.forms"
                    :key="f.key"
                    :class="{ active: idx === item.formIndex }"
                    @click="pickSlide(item.creature, idx, $event)"
                  />
                </div>
              </template>
            </div>
            <div class="card-body">
              <div class="card-title-row">
                <h3>
                  {{ item.creature.name }}
                  <small v-if="viewMode === 'forms' || item.form.key !== item.creature.defaultFormKey">{{ item.form.name }}</small>
                </h3>
                <span v-if="item.form.stage" class="card-stage">{{ item.form.stage }}</span>
              </div>
              <div class="card-badges merged-row">
                <span
                  v-for="b in mergedBadges(item.form)"
                  :key="b.key"
                  class="home-lv"
                  :title="b.level !== null ? `${b.name} Lv.${b.level}` : b.name"
                >
                  <i :class="{ role: b.kind === 'role' }" :style="b.kind === 'role' ? undefined : { background: b.color }">
                    <img v-if="b.icon" :src="b.icon" :alt="b.name" />
                  </i>
                  <b v-if="b.level !== null" :class="{ 'is-max': b.isMax }">{{ b.level }}</b>
                </span>
              </div>
              <p class="card-habitats" :title="`${item.creature.album} · ${item.form.habitats.join(' · ')}`">
                <span class="card-album" :class="{ tidal: item.creature.album === '潮音群岛' }">{{ item.creature.album }}</span>
                {{ item.form.habitats.slice(0, 2).join(' · ') || '活动/进化获取' }}
              </p>
            </div>
          </button>
        </section>
        <el-empty v-else description="没有符合筛选条件的伊莫或形态，试试清除筛选" />

        <div v-if="displayCards.length > pageSize" class="dex-pager">
          <el-pagination
            :current-page="currentPage"
            :page-size="pageSize"
            :total="displayCards.length"
            layout="prev, pager, next, jumper"
            background
            @current-change="goPage"
          />
        </div>
      </div>

      <p class="data-foot">
        数据来源：{{ atlas.source.app }}（包版本 {{ atlas.source.packageVersion }}）·
        仅用于个人研究与学习，资源版权归原厂商所有。
      </p>
    </template>

    <AniimoDetail
      v-if="selectedCreature && atlas"
      :creature="selectedCreature"
      :atlas="atlas"
      :initial-form-key="selectedFormKey"
      @close="selectedCreature = null"
      @select-creature="jumpToCreature"
    />
    <AniimoTypeChart v-if="atlas" v-model="showTypeChart" :atlas="atlas" />
  </div>
</template>

<style scoped>
.page-heading {
  display: flex;
  align-items: center;
  gap: 12px;
}
.page-heading-icon { font-size: 26px; }
.page-heading h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 800;
  letter-spacing: 0.02em;
}
.page-heading p {
  margin: 3px 0 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.aniimo-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.heading-copy { flex: 1; min-width: 0; }
.heading-actions { display: flex; align-items: center; gap: 12px; }
.dex-count { font-size: 13px; font-weight: 700; color: var(--el-text-color-secondary); }
.view-switch {
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  border-radius: 9px;
  background: var(--el-fill-color);
}
.view-switch button {
  padding: 5px 11px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--el-text-color-regular);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}
.view-switch button.active {
  background: var(--el-bg-color);
  color: var(--el-color-primary);
  font-weight: 800;
  box-shadow: 0 1px 4px rgba(20, 40, 60, 0.12);
}
.loading-box { height: 320px; }

.filter-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 12px;
  background: var(--el-bg-color);
}
.filter-row { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; }
.top-row { padding-bottom: 10px; border-bottom: 1px dashed var(--el-border-color-lighter); }
.kw-input { width: 340px; max-width: 100%; }
.filter-select { width: 140px; }
.filter-select.wide { width: 180px; }
.filter-select.home-filter { width: 150px; }
.filter-select.sort, .filter-select.sort-wide { width: 150px; }
.filter-select.sort-wide { width: 196px; margin-left: auto; }
.home-select-opt { display: inline-flex; align-items: center; gap: 7px; }
.home-select-opt i {
  width: 16px;
  height: 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
}
.home-select-opt i img { width: 10px; height: 10px; filter: brightness(0) invert(1); }
.filter-label { flex: 0 0 auto; min-width: 42px; font-size: 13px; font-weight: 700; color: var(--el-text-color-secondary); }
.chip-group { display: flex; flex-wrap: wrap; gap: 6px; }
.chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 999px;
  background: var(--el-bg-color);
  color: var(--el-text-color-regular);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.14s ease;
}
.chip:hover { border-color: var(--el-color-primary-light-5); }
.chip.active {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-weight: 700;
}
.el-chip img {
  width: 17px;
  height: 17px;
  padding: 2px;
  box-sizing: border-box;
  border-radius: 50%;
  background: var(--c);
}
.el-chip.active {
  border-color: var(--c);
  background: var(--bg);
  color: var(--c);
}
.role-chip img { width: 14px; height: 14px; opacity: 0.8; }
.role-chip.active img { opacity: 1; filter: brightness(0) saturate(100%) invert(32%) sepia(60%) saturate(1200%) hue-rotate(185deg); }
.home-chip i {
  width: 16px;
  height: 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
}
.home-chip i img { width: 10px; height: 10px; object-fit: contain; filter: brightness(0) invert(1); }
.home-chip.active {
  border-color: var(--c);
  background: color-mix(in srgb, var(--c) 12%, transparent);
  color: var(--c);
}
.explore-strip {
  flex: 1 1 0;
  min-width: 0;
  max-width: 100%;
  flex-wrap: wrap;
  overflow: visible;
}
.explore-strip .chip { flex: 0 0 auto; }

.dex-results { display: flex; flex-direction: column; gap: 12px; }
.result-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.result-bar strong { color: var(--el-color-primary); font-size: 15px; }
.page-size-hint { font-style: normal; font-size: 12px; color: var(--el-text-color-placeholder); }
.result-actions { display: flex; align-items: center; gap: 10px; }
.rows-select { width: 178px; }
.dex-pager { display: flex; justify-content: center; padding-top: 6px; }

.dex-grid {
  display: grid;
  gap: 14px;
}
.dex-card {
  padding: 0;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 16px;
  overflow: hidden;
  background: var(--el-bg-color);
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: transform 0.16s ease, box-shadow 0.16s ease, border-color 0.16s ease;
}
.dex-card.has-max-home {
  border: 2px solid transparent;
  background:
    linear-gradient(var(--el-bg-color), var(--el-bg-color)) padding-box,
    var(--home-border) border-box;
}
:global(html.dark) .dex-card.has-max-home {
  background:
    linear-gradient(#1d2430, #1d2430) padding-box,
    var(--home-border) border-box;
}
.dex-card:hover {
  transform: translateY(-3px);
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 12px 26px rgba(25, 45, 70, 0.1);
}
.card-art {
  position: relative;
  height: 168px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
:global(html.dark) .card-art { background-image: none !important; background-color: #232c38 !important; }
.card-art img {
  width: 88%;
  height: 88%;
  object-fit: contain;
  filter: drop-shadow(0 6px 10px rgba(25, 40, 60, 0.12));
  transition: transform 0.2s ease;
}
.dex-card:hover .card-art img { transform: scale(1.05); }
.card-slide-enter-active,
.card-slide-leave-active { transition: opacity 0.18s ease, transform 0.18s ease; }
.card-slide-enter-from { opacity: 0; transform: translateX(10px); }
.card-slide-leave-to { opacity: 0; transform: translateX(-10px); }
.slide-arrow {
  position: absolute;
  top: 50%;
  z-index: 3;
  width: 24px;
  height: 24px;
  transform: translateY(-50%);
  border: 0;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.85);
  color: #3b5066;
  font-size: 17px;
  line-height: 1;
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.15s ease;
  box-shadow: 0 2px 6px rgba(20, 35, 55, 0.15);
}
.slide-arrow.prev { left: 6px; }
.slide-arrow.next { right: 6px; }
.dex-card:hover .slide-arrow { opacity: 1; }
.slide-dots {
  position: absolute;
  bottom: 6px;
  left: 50%;
  z-index: 3;
  display: flex;
  gap: 4px;
  transform: translateX(-50%);
}
.slide-dots i {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: rgba(90, 110, 130, 0.35);
  cursor: pointer;
  transition: all 0.18s ease;
}
.slide-dots i.active { width: 15px; background: #24445c; }
.card-badges-tl {
  position: absolute;
  top: 9px;
  left: 10px;
  z-index: 2;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  pointer-events: none;
}
.card-no {
  padding: 2px 6px;
  border-radius: 5px;
  background: rgba(255, 255, 255, 0.85);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.04em;
  line-height: 1.35;
  color: #63778c;
  white-space: nowrap;
}
:global(html.dark) .card-no { background: rgba(20, 28, 38, 0.72); color: #a9b8c8; }
.chip-divider { width: 1px; height: 18px; margin: 0 4px; background: var(--el-border-color); align-self: center; }
.card-season {
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 10px;
  line-height: 1.4;
  font-style: normal;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: 0 1px 3px rgba(25, 40, 60, 0.08);
}
.card-season.s1 { background: #fff1dc; color: #a96b16; }
.card-season.s2 { background: #e3f4ff; color: #2574a9; }
.card-prismana {
  padding: 1px 5px;
  border-radius: 4px;
  background: linear-gradient(90deg, #f3e8ff, #e0f2fe);
  color: #7c4dbb;
  font-size: 10px;
  line-height: 1.4;
  font-style: normal;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: 0 1px 3px rgba(25, 40, 60, 0.08);
}
.card-forms {
  position: absolute;
  top: 9px;
  right: 10px;
  padding: 2px 7px;
  border-radius: 6px;
  background: rgba(24, 59, 77, 0.82);
  color: #ffffff;
  font-size: 11px;
  font-weight: 600;
}
.card-body { padding: 11px 13px 12px; }
.card-title-row { display: flex; justify-content: space-between; align-items: baseline; gap: 8px; }
.card-title-row h3 {
  margin: 0;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 16px;
  font-weight: 800;
  color: var(--el-text-color-primary);
}
.card-title-row h3 small { margin-left: 4px; font-size: 11px; font-weight: 600; color: var(--el-text-color-secondary); white-space: nowrap; }
.card-total, .card-stage { font-size: 12px; font-weight: 700; color: #b48a2f; white-space: nowrap; }
.card-stage {
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--el-fill-color);
  color: var(--el-text-color-secondary);
  font-size: 11px;
  font-weight: 600;
}
.card-badges.merged-row {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 7px;
  margin-top: 8px;
}
.mini-stage { font-size: 11px; color: var(--el-text-color-secondary); margin-left: auto; white-space: nowrap; }
.home-lv { display: inline-flex; align-items: center; gap: 2px; }
.home-lv i {
  width: 18px;
  height: 18px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
}
.home-lv i img { width: 11px; height: 11px; object-fit: contain; filter: brightness(0) invert(1); }
.home-lv i.role { background: var(--el-fill-color); border: 1px solid var(--el-border-color-lighter); }
.home-lv i.role img { filter: none; opacity: 0.8; }
.home-lv b { font-size: 12px; font-weight: 800; color: var(--el-text-color-regular); font-variant-numeric: tabular-nums; }
.home-lv b.is-max {
  padding: 0 4px;
  border-radius: 4px;
  background: rgba(22, 163, 74, 0.13);
  color: #16a34a;
  font-weight: 900;
}
.card-album {
  display: inline-block;
  margin-right: 4px;
  padding: 0 4px;
  border-radius: 4px;
  background: #eef5e9;
  color: #5b8347;
  font-size: 10px;
  font-weight: 700;
}
.card-album.tidal { background: #e8f2fc; color: #3e74ad; }
.card-habitats {
  margin: 8px 0 0;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.data-foot { margin: 4px 0 0; text-align: center; font-size: 12px; color: var(--el-text-color-secondary); }

@media (max-width: 760px) {
  .kw-input { width: 100%; }
  .filter-select.sort { margin-left: 0; }
  .dex-grid { grid-template-columns: repeat(auto-fill, minmax(156px, 1fr)); gap: 10px; }
  .card-art { height: 138px; }
}
</style>
