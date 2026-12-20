<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { ApiError, api } from '@/api/client'
import type { AniimoAtlas, AniimoCreature } from '@/api/aniimo'
import AniimoDetail from '@/components/AniimoDetail.vue'
import AniimoTypeChart from '@/components/AniimoTypeChart.vue'
import { elementColor, elementSoftBg } from '@/utils/aniimo'

const atlas = ref<AniimoAtlas | null>(null)
const loading = ref(true)
const errorMessage = ref('')

const keyword = ref('')
const selectedElement = ref('')
const selectedRole = ref('')
const selectedStage = ref('')
const selectedHabitat = ref('')
const sortBy = ref<'number' | 'stats' | 'forms'>('number')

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
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
})

const filtered = computed(() => {
  if (!atlas.value) return []
  const kw = keyword.value.trim().toLowerCase()
  const list = atlas.value.creatures.filter((c) => {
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
  () => Boolean(keyword.value || selectedElement.value || selectedRole.value || selectedStage.value || selectedHabitat.value),
)

function resetFilters() {
  keyword.value = ''
  selectedElement.value = ''
  selectedRole.value = ''
  selectedStage.value = ''
  selectedHabitat.value = ''
}

function openDetail(creature: AniimoCreature) {
  selectedCreature.value = creature
  selectedFormKey.value = undefined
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
              class="chip"
              :class="{ active: selectedRole === role.name }"
              @click="selectedRole = selectedRole === role.name ? '' : role.name"
            >
              {{ role.name }}
            </button>
          </div>
        </div>
      </section>

      <div class="result-bar">
        <span>共匹配 <strong>{{ filtered.length }}</strong> / {{ atlas.stats.speciesCount }} 只伊莫</span>
        <el-button v-if="hasFilters" size="small" text type="primary" @click="resetFilters">清除全部筛选</el-button>
      </div>

      <section v-if="filtered.length" class="dex-grid">
        <button
          v-for="c in filtered"
          :key="c.id"
          type="button"
          class="dex-card"
          @click="openDetail(c)"
        >
          <div
            class="card-art"
            :style="{ background: `radial-gradient(circle at 50% 60%, ${elementSoftBg(c.elements[0] ?? '火', atlas.elements)} 0%, #f5f8fc 75%)` }"
          >
            <span class="card-no">
              NO.{{ c.dexNumber }}
              <em v-if="c.dexRegion || c.isSeasonNew" class="card-s2">S2</em>
            </span>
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
              <span v-for="r in c.roles" :key="r" class="mini-role">{{ r }}</span>
              <span v-if="c.stage" class="mini-stage">{{ c.stage }}</span>
            </div>
            <p class="card-habitats">{{ c.habitats.slice(0, 3).join(' · ') || '暂无分布记录' }}</p>
          </div>
        </button>
      </section>
      <el-empty v-else description="没有符合筛选条件的伊莫，试试清除筛选" />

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
.filter-label { width: 36px; font-size: 13px; font-weight: 700; color: var(--el-text-color-secondary); }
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

.result-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.result-bar strong { color: var(--el-color-primary); font-size: 15px; }

.dex-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(196px, 1fr));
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
.card-no {
  position: absolute;
  top: 9px;
  left: 10px;
  padding: 2px 6px;
  border-radius: 5px;
  background: rgba(255, 255, 255, 0.78);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.04em;
  color: #63778c;
  max-width: 72%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.card-no.long { font-size: 10px; letter-spacing: 0; }
:global(html.dark) .card-no { background: rgba(20, 28, 38, 0.72); color: #a9b8c8; }
.card-s2 {
  margin-left: 4px;
  padding: 0 4px;
  border-radius: 4px;
  background: #e8f0fe;
  color: #3b6cb7;
  font-size: 10px;
  font-style: normal;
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
.mini-role { padding: 1px 6px; border-radius: 5px; background: var(--el-fill-color); color: var(--el-text-color-regular); font-size: 11px; }
.mini-stage { font-size: 11px; color: var(--el-text-color-secondary); margin-left: auto; }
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
