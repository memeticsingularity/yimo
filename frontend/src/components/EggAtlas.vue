<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ApiError, api } from '@/api/client'
import type { EggMap, EggMapData } from '@/api/types'
import EggMapDetail from '@/components/EggMapDetail.vue'
import {
  assetUrl,
  categoryIconUrl,
  difficultyBadge,
  dungeonSeason,
  gatePreviewStyle,
  mapImageUrl,
  relativeDirections,
  type GateSide,
} from '@/utils/egg'

const PAGE_SIZE = 9
const LAST_MAP_KEY = 'yimo:egg:last-map'

const data = ref<EggMapData | null>(null)
const loading = ref(true)
const errorMessage = ref('')

const scope = ref<'all' | 'current' | 'historical'>('all')
const gate = ref<GateSide>('main')
const difficulty = ref('')
const direction = ref('')
const dungeonFilter = ref<'all' | 's1' | 's2'>('all')
const bossFilter = ref<'all' | 'yes' | 'no'>('all')
const page = ref(1)
const lastViewed = ref('')
const activeMap = ref<EggMap | null>(null)

const sourceMaps = computed(() => {
  const all = data.value
  if (!all) {
    return []
  }
  if (scope.value === 'current') {
    return all.current
  }
  if (scope.value === 'historical') {
    return all.historical
  }
  return [...all.current, ...all.historical]
})

const filteredMaps = computed(() =>
  sourceMaps.value.filter((map) => {
    if (difficulty.value && !map.difficulties.includes(difficulty.value)) {
      return false
    }
    if (direction.value && !relativeDirections(map, gate.value).includes(direction.value)) {
      return false
    }
    if (dungeonFilter.value !== 'all' && dungeonSeason(map) !== dungeonFilter.value) {
      return false
    }
    if (bossFilter.value === 'yes' && !hasBoss(map)) {
      return false
    }
    if (bossFilter.value === 'no' && hasBoss(map)) {
      return false
    }
    return true
  }),
)

const totalPages = computed(() => Math.max(1, Math.ceil(filteredMaps.value.length / PAGE_SIZE)))
const pagedMaps = computed(() =>
  filteredMaps.value.slice((page.value - 1) * PAGE_SIZE, page.value * PAGE_SIZE),
)

const scopeOptions = [
  { value: 'all' as const, label: 'ALL' },
  { value: 'current' as const, label: '当前' },
  { value: 'historical' as const, label: '历史' },
]
const bossOptions = [
  { value: 'all' as const, label: 'ALL' },
  { value: 'yes' as const, label: '有' },
  { value: 'no' as const, label: '无' },
]
const dungeonOptions = [
  { value: 'all' as const, label: 'ALL' },
  { value: 's1' as const, label: 'S1' },
  { value: 's2' as const, label: 'S2' },
]

watch([scope, gate, difficulty, direction, dungeonFilter, bossFilter], () => {
  page.value = 1
})

watch(totalPages, (total) => {
  if (page.value > total) {
    page.value = total
  }
})

function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return error instanceof Error ? error.message : String(error)
}

async function loadEggMaps() {
  loading.value = true
  errorMessage.value = ''
  try {
    data.value = await api.eggMaps()
    lastViewed.value = window.localStorage.getItem(LAST_MAP_KEY) ?? ''
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
}

function openMap(map: EggMap) {
  lastViewed.value = map.id
  window.localStorage.setItem(LAST_MAP_KEY, map.id)
  activeMap.value = map
}

function resetFilters() {
  scope.value = 'all'
  gate.value = 'main'
  difficulty.value = ''
  direction.value = ''
  dungeonFilter.value = 'all'
  bossFilter.value = 'all'
}

function cardStatus(map: EggMap): string {
  if (map.id === lastViewed.value) {
    return '上次查看'
  }
  if (map.status === 'out') {
    return '已退出轮换'
  }
  if (map.status === 'unlisted') {
    return '轮换待核对'
  }
  if (map.doorDistance) {
    return `${map.tide ? '潮汐 · ' : ''}门距 ${map.doorDistance} 米`
  }
  return ''
}

function hasBoss(map: EggMap): boolean {
  return map.points.some((point) => point.category === '首领')
}

onMounted(() => {
  void loadEggMaps()
})
</script>

<template>
  <div class="egg-page">
    <section class="egg-filters" aria-label="抢蛋地图筛选">
      <div class="egg-filter-group">
        <button
          v-for="option in scopeOptions"
          :key="option.value"
          type="button"
          class="egg-filter-chip egg-scope-chip"
          :class="{ 'egg-filter-chip-active': scope === option.value }"
          :aria-pressed="scope === option.value"
          @click="scope = option.value"
        >
          {{ option.label }}
        </button>
      </div>


      <div class="egg-filter-group">
        <span class="egg-filter-label">失落地宫</span>
        <button
          v-for="option in dungeonOptions"
          :key="option.value"
          type="button"
          class="egg-filter-chip"
          :class="{ 'egg-filter-chip-active': dungeonFilter === option.value }"
          :aria-pressed="dungeonFilter === option.value"
          :title="option.value === 's2' ? 'S2：晶矿洞（潮汐图）' : undefined"
          @click="dungeonFilter = option.value"
        >
          {{ option.label }}
        </button>
      </div>


      <div class="egg-filter-group">
        <span class="egg-filter-label">初始位置</span>
        <button
          type="button"
          class="egg-filter-chip"
          :class="{ 'egg-filter-chip-active': gate === 'main' }"
          :aria-pressed="gate === 'main'"
          @click="gate = 'main'"
        >
          正门
        </button>
        <button
          type="button"
          class="egg-filter-chip"
          :class="{ 'egg-filter-chip-active': gate === 'sub' }"
          :aria-pressed="gate === 'sub'"
          @click="gate = 'sub'"
        >
          副门
        </button>
      </div>


      <div class="egg-filter-group">
        <span class="egg-filter-label">{{ gate === 'main' ? '副门相对位置' : '正门相对位置' }}</span>
        <button
          v-for="option in data?.directionOptions ?? []"
          :key="option.value || 'all'"
          type="button"
          class="egg-filter-chip"
          :class="{ 'egg-filter-chip-active': direction === option.value }"
          :aria-pressed="direction === option.value"
          @click="direction = option.value"
        >
          {{ option.label }}
        </button>
      </div>


      <div class="egg-filter-group">
        <span class="egg-filter-label">难度</span>
        <button
          v-for="option in data?.difficultyOptions ?? []"
          :key="option.value || 'all'"
          type="button"
          class="egg-filter-chip"
          :class="{ 'egg-filter-chip-active': difficulty === option.value }"
          :aria-pressed="difficulty === option.value"
          @click="difficulty = option.value"
        >
          {{ option.label }}
        </button>
      </div>


      <div class="egg-filter-group">
        <span class="egg-filter-label">首领</span>
        <button
          v-for="option in bossOptions"
          :key="option.value"
          type="button"
          class="egg-filter-chip"
          :class="{ 'egg-filter-chip-active': bossFilter === option.value }"
          :aria-pressed="bossFilter === option.value"
          @click="bossFilter = option.value"
        >
          {{ option.label }}
        </button>
      </div>

      <span class="egg-filter-count">{{ filteredMaps.length }} / {{ sourceMaps.length }}</span>
    </section>

    <div v-if="loading" class="egg-state">
      <p class="egg-state-title">正在读取地图数据……</p>
      <p class="egg-state-copy">数据来自后端 /api/v1/egg-maps</p>
    </div>

    <div v-else-if="errorMessage" class="egg-state egg-state-error">
      <p class="egg-state-title">地图数据加载失败</p>
      <p class="egg-state-copy">{{ errorMessage }}</p>
      <button type="button" class="egg-reset-button" @click="loadEggMaps">重试</button>
    </div>

    <template v-else>
      <div v-if="pagedMaps.length > 0" class="egg-grid">
        <button
          v-for="map in pagedMaps"
          :key="`${map.status}:${map.code}`"
          type="button"
          class="egg-card"
          :aria-label="`地图${Number(map.id)}，${map.code}，${difficultyBadge(map)}${hasBoss(map) ? '，有首领' : ''}，查看交互大图`"
          @click="openMap(map)"
        >
          <span class="egg-card-art">
            <img
              class="egg-card-img"
              :src="mapImageUrl(map.image)"
              :alt="`地图 ${map.code} 缩略图`"
              :style="gatePreviewStyle(map, gate)"
              draggable="false"
            />
            <img
              class="egg-card-gate"
              :src="assetUrl(gate === 'main' ? 'egg/icons/main-gate.webp' : 'egg/icons/sub-gate.webp')"
              alt=""
              aria-hidden="true"
            />
          </span>
          <span class="egg-card-label">{{ map.code }} · {{ difficultyBadge(map) }}</span>
          <span v-if="hasBoss(map)" class="egg-card-boss" title="本图有首领">
            <img :src="categoryIconUrl('首领')" alt="" aria-hidden="true" draggable="false" />
            首领
          </span>
          <span v-if="cardStatus(map)" class="egg-card-chip">{{ cardStatus(map) }}</span>
        </button>
      </div>

      <div v-else class="egg-state">
        <p class="egg-state-title">没有符合条件的地图</p>
        <p class="egg-state-copy">放宽难度或方位条件再试试。</p>
        <button type="button" class="egg-reset-button" @click="resetFilters">清除筛选</button>
      </div>

      <div v-if="totalPages > 1" class="egg-pager" aria-label="地图分页">
        <button
          v-for="index in totalPages"
          :key="index"
          type="button"
          class="egg-page-button"
          :class="{ 'egg-page-button-active': page === index }"
          :aria-label="`第${index}页`"
          :aria-current="page === index ? 'page' : undefined"
          @click="page = index"
        >
          {{ index }}
        </button>
      </div>
    </template>

    <p v-if="data" class="egg-source">
      数据源：{{ data.source }} · 抽取日期 {{ data.extractedAt }} · 当前轮换 {{ data.current.length }} 张 / 历史
      {{ data.historical.length }} 张
    </p>

    <EggMapDetail
      v-if="activeMap && data"
      :map="activeMap"
      :categories="data.categories"
      @close="activeMap = null"
    />
  </div>
</template>

<style scoped>
.egg-page {
  --egg-ink: #173f4b;
  --egg-ink-soft: #1f4c58;
  --egg-gold: #e8c46b;
  --egg-gold-ink: #2f2a12;
  --egg-paper: #f3f8f7;
  --egg-line: rgba(23, 63, 75, 0.13);
  color: var(--egg-ink);
  background:
    radial-gradient(1200px 480px at 85% -10%, rgba(255, 255, 255, 0.8), transparent 70%),
    linear-gradient(160deg, #e8f1ef 0%, #eff5f4 45%, #e2ecea 100%);
  border-radius: 22px;
  padding: 22px 22px 18px;
  box-shadow: 0 10px 40px rgba(18, 49, 58, 0.08);
}

.egg-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px 10px;
  padding: 8px 12px;
  border-radius: 14px;
  background: linear-gradient(160deg, #17424f 0%, #143b47 100%);
  box-shadow: 0 8px 20px rgba(16, 43, 51, 0.16);
}

.egg-filter-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.egg-filter-label {
  font-size: 12px;
  font-weight: 600;
  color: rgba(228, 241, 238, 0.72);
  white-space: nowrap;
  margin-right: 2px;
}

.egg-filter-chip {
  min-height: 30px;
  padding: 0 8px;
  border-radius: 8px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.05);
  color: #d7e7e4;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.egg-filter-chip:hover {
  background: rgba(255, 255, 255, 0.1);
}

.egg-filter-chip-active {
  background: var(--egg-gold);
  border-color: transparent;
  color: var(--egg-gold-ink);
}

.egg-scope-chip {
  font-weight: 700;
  letter-spacing: 0.02em;
}

.egg-filter-count {
  margin-left: auto;
  padding: 0 4px;
  font-size: 12px;
  font-weight: 700;
  color: rgba(228, 241, 238, 0.72);
  white-space: nowrap;
}

.egg-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 16px;
}

.egg-card {
  position: relative;
  display: block;
  padding: 0;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  border-radius: 15px;
  border: 1px solid rgba(9, 20, 30, 0.55);
  background: #0a0f18;
  cursor: pointer;
  text-align: left;
  transition:
    transform 0.16s ease,
    box-shadow 0.16s ease;
}

.egg-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 14px 30px rgba(11, 31, 40, 0.28);
}

.egg-card-art {
  position: absolute;
  inset: 0;
  overflow: hidden;
  background: #0a0f18;
}

.egg-card-img {
  position: absolute;
  max-width: none;
  pointer-events: none;
  user-select: none;
}

.egg-card-gate {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 30px;
  height: 30px;
  object-fit: contain;
  transform: translate(-50%, -50%);
  filter: drop-shadow(0 2px 8px rgba(0, 0, 0, 0.65));
}

.egg-card-label {
  position: absolute;
  left: 10px;
  top: 10px;
  padding: 5px 10px;
  border-left: 3px solid var(--egg-gold);
  border-radius: 6px;
  background: rgba(2, 10, 16, 0.72);
  color: #f7f2e2;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.02em;
  backdrop-filter: blur(3px);
}

.egg-card-boss {
  position: absolute;
  right: 10px;
  top: 10px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 8px 4px 6px;
  border-radius: 7px;
  border: 1px solid rgba(255, 122, 116, 0.65);
  background: rgba(28, 6, 8, 0.78);
  color: #ffb3ae;
  font-size: 12px;
  font-weight: 800;
  line-height: 1;
  backdrop-filter: blur(3px);
}

.egg-card-boss img {
  width: 17px;
  height: 17px;
  object-fit: contain;
}

.egg-card-chip {
  position: absolute;
  right: 10px;
  bottom: 10px;
  padding: 5px 10px;
  border-radius: 8px;
  background: rgba(1, 8, 12, 0.82);
  color: #e9dfc0;
  font-size: 13px;
  font-weight: 600;
  backdrop-filter: blur(3px);
}

.egg-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  margin-top: 16px;
  padding: 34px 20px;
  border-radius: 16px;
  border: 1px dashed rgba(23, 63, 75, 0.25);
  background: rgba(255, 255, 255, 0.66);
  text-align: center;
}

.egg-state-title {
  margin: 0;
  font-size: 17px;
  font-weight: 800;
}

.egg-state-copy {
  margin: 0;
  font-size: 14px;
  color: #48656d;
}

.egg-state-error .egg-state-title {
  color: #a32626;
}

.egg-reset-button {
  margin-top: 8px;
  padding: 8px 16px;
  border-radius: 10px;
  border: 1px solid rgba(23, 63, 75, 0.25);
  background: #fff;
  color: #143a45;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.egg-pager {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-top: 20px;
}

.egg-page-button {
  min-width: 38px;
  height: 38px;
  border-radius: 10px;
  border: 1px solid rgba(23, 63, 75, 0.18);
  background: rgba(255, 255, 255, 0.82);
  color: #1e4a55;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.egg-page-button-active {
  background: var(--egg-gold);
  border-color: transparent;
  color: var(--egg-gold-ink);
  box-shadow: 0 6px 14px rgba(180, 143, 46, 0.28);
}

.egg-source {
  margin: 18px 4px 0;
  font-size: 12px;
  line-height: 1.6;
  color: rgba(23, 63, 75, 0.6);
}

@media (max-width: 980px) {
  .egg-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .egg-page {
    padding: 14px 12px 16px;
    border-radius: 16px;
  }

  .egg-grid {
    grid-template-columns: 1fr;
  }

  .egg-filters {
    padding: 10px;
  }

}
</style>
