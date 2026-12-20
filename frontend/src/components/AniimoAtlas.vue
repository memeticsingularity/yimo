<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { ApiError, api } from '@/api/client'
import type { AniimoAtlas, AniimoCreature } from '@/api/aniimo'
import AniimoDetail from '@/components/AniimoDetail.vue'
import AniimoTypeChart from '@/components/AniimoTypeChart.vue'
import { elementColor, elementSoftBg } from '@/utils/aniimo'

const ROWS_KEY = 'yimo:aniimo:rows-per-page'
const savedRows = (() => {
  const raw = window.localStorage.getItem(ROWS_KEY)
  return raw === '2' || raw === '3' || raw === '4' ? Number(raw) : ('auto' as const)
})()

const atlas = ref<AniimoAtlas | null>(null)
const loading = ref(true)
const errorMessage = ref('')

const keyword = ref('')
const selectedAlbum = ref('')
const selectedElement = ref('')
const selectedRole = ref('')
const selectedStage = ref('')
const selectedHabitat = ref('')
const sortBy = ref<'number' | 'stats' | 'forms'>('number')

// 视图自适应分页：列数随容器宽度、行数随视口高度自动计算，也可手动指定行数
const gridEl = ref<HTMLElement | null>(null)
const columns = ref(6)
const autoRows = ref(2)
const rowsOverride = ref<'auto' | number>(savedRows)
const currentPage = ref(1)
let resizeObserver: ResizeObserver | undefined

const rowsPerPage = computed(() => (rowsOverride.value === 'auto' ? autoRows.value : rowsOverride.value))
const pageSize = computed(() => Math.max(1, columns.value * rowsPerPage.value))
const totalPages = computed(() => Math.max(1, Math.ceil(filtered.value.length / pageSize.value)))
const pagedList = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return filtered.value.slice(start, start + pageSize.value)
})

function updateLayout() {
  const width = gridEl.value?.clientWidth ?? window.innerWidth
  const isMobile = window.innerWidth <= 760
  const gap = isMobile ? 10 : 14
  const minW = isMobile ? 156 : 196
  columns.value = Math.max(1, Math.floor((width + gap) / (minW + gap)))
  const firstCard = gridEl.value?.querySelector<HTMLElement>('.dex-card')
  const cardH = firstCard?.getBoundingClientRect().height || (isMobile ? 232 : 262)
  // 扣除顶部导航/tab条、页头、筛选面板与底部分页器后，剩余高度能放下的完整行数
  const reserved = isMobile ? 390 : 380
  const minRows = !isMobile && window.innerHeight >= 700 ? 2 : 1
  autoRows.value = Math.max(minRows, Math.min(6, Math.floor((window.innerHeight - reserved + gap) / (cardH + gap))))
}

function roleIcon(name: string): string | null {
  return atlas.value?.roles.find((r) => r.name === name)?.icon ?? null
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
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
  if (gridEl.value) {
    resizeObserver = new ResizeObserver(() => updateLayout())
    resizeObserver.observe(gridEl.value)
  }
  window.addEventListener('resize', updateLayout)
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('resize', updateLayout)
})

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
  else sorted.sort((a, b) => a.sortOrder - b.sortOrder)
  return sorted
})

const hasFilters = computed(
  () =>
    Boolean(
      keyword.value || selectedAlbum.value || selectedElement.value || selectedRole.value || selectedStage.value || selectedHabitat.value,
    ),
)

function resetFilters() {
  keyword.value = ''
  selectedAlbum.value = ''
  selectedElement.value = ''
  selectedRole.value = ''
  selectedStage.value = ''
  selectedHabitat.value = ''
}

watch([keyword, selectedAlbum, selectedElement, selectedRole, selectedStage, selectedHabitat, sortBy], () => {
  currentPage.value = 1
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

function openDetail(creature: AniimoCreature) {
  selectedCreature.value = creature
  // 从虹光筛选进入时，直接定位到虹光形态页签
  selectedFormKey.value = selectedAlbum.value.startsWith('prismana')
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
          <el-select v-model="selectedStage" placeholder="全部阶段" clearable class="filter-select">
            <el-option v-for="s in atlas.stages" :key="s" :label="s" :value="s" />
          </el-select>
          <el-select v-model="selectedHabitat" placeholder="全部分布区域" clearable filterable class="filter-select wide">
            <el-option v-for="h in atlas.habitats" :key="h" :label="h" :value="h" />
          </el-select>
          <el-select v-model="sortBy" class="filter-select sort">
            <el-option label="按图鉴编号" value="number" />
            <el-option label="按六维总和" value="stats" />
            <el-option label="按形态数量" value="forms" />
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
      </section>

      <div ref="gridEl" class="dex-results">
        <div class="result-bar">
          <span>
            共匹配 <strong>{{ filtered.length }}</strong> / {{ atlas.stats.speciesCount }} 只伊莫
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

        <section v-if="filtered.length" class="dex-grid" :style="{ gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))` }">
          <button
            v-for="c in pagedList"
            :key="c.id"
            type="button"
            class="dex-card"
            @click="openDetail(c)"
          >
            <div
              class="card-art"
              :style="{ background: `radial-gradient(circle at 50% 60%, ${elementSoftBg(c.elements[0] ?? '火', atlas.elements)} 0%, #f5f8fc 75%)` }"
            >
              <div class="card-badges-tl">
                <span class="card-no">NO.{{ c.dexNumber }}</span>
                <em v-if="c.seasonCollection" class="card-season" :class="c.seasonCollection.toLowerCase()">
                  {{ c.seasonCollection }} 典藏
                </em>
                <em v-else-if="c.hasPrismana" class="card-prismana">🌈 虹光</em>
              </div>
              <span v-if="c.formCount > 1" class="card-forms">{{ c.formCount }} 形态</span>
              <img :src="c.image" :alt="c.name" loading="lazy" />
            </div>
            <div class="card-body">
              <div class="card-title-row">
                <h3>{{ c.name }}</h3>
                <span class="card-total" title="六维属性总和">⚡ {{ c.totalStats }}</span>
              </div>
              <div class="card-badges">
                <span
                  v-for="el in c.elements"
                  :key="el"
                  class="mini-el"
                  :style="{ background: elementColor(el, atlas.elements) }"
                >{{ el }}</span>
                <span v-for="r in c.roles" :key="r" class="mini-role">
                  <img v-if="roleIcon(r)" :src="roleIcon(r)!" :alt="r" />{{ r }}
                </span>
                <span v-if="c.stage" class="mini-stage">{{ c.stage }}</span>
              </div>
              <p class="card-habitats" :title="`${c.album} · ${c.habitats.join(' · ')}`">
                <span class="card-album" :class="{ tidal: c.album === '潮音群岛' }">{{ c.album }}</span>
                {{ c.habitats.slice(0, 2).join(' · ') || '活动/进化获取' }}
              </p>
            </div>
          </button>
        </section>
        <el-empty v-else description="没有符合筛选条件的伊莫，试试清除筛选" />

        <div v-if="filtered.length > pageSize" class="dex-pager">
          <el-pagination
            :current-page="currentPage"
            :page-size="pageSize"
            :total="filtered.length"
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
.filter-select.sort { width: 140px; margin-left: auto; }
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
.card-title-row h3 { margin: 0; font-size: 16px; font-weight: 800; color: var(--el-text-color-primary); }
.card-total { font-size: 12px; font-weight: 700; color: #b48a2f; white-space: nowrap; }
.card-badges { display: flex; flex-wrap: wrap; align-items: center; gap: 5px; margin-top: 7px; }
.mini-el {
  padding: 1px 8px;
  border-radius: 999px;
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
}
.mini-role {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--el-fill-color);
  color: var(--el-text-color-regular);
  font-size: 11px;
}
.mini-role img { width: 12px; height: 12px; opacity: 0.75; }
.mini-stage { font-size: 11px; color: var(--el-text-color-secondary); margin-left: auto; }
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
