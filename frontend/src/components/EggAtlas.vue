<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ApiError, api } from '@/api/client'
import type { EggMap, EggMapData } from '@/api/types'
import EggMapDetail from '@/components/EggMapDetail.vue'
import {
  assetUrl,
  categoryIconUrl,
  difficultyBadge,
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

const scope = ref<'current' | 'historical'>('current')
const gate = ref<GateSide>('main')
const difficulty = ref('')
const direction = ref('')
const page = ref(1)
const lastViewed = ref('')
const activeMap = ref<EggMap | null>(null)

const currentLabel = computed(() => data.value?.difficultyOptions.filter((item) => item.value).map((item) => item.label) ?? [])

const sourceMaps = computed(() =>
  scope.value === 'current' ? (data.value?.current ?? []) : (data.value?.historical ?? []),
)

const filteredMaps = computed(() =>
  sourceMaps.value.filter((map) => {
    if (difficulty.value && !map.difficulties.includes(difficulty.value)) {
      return false
    }
    if (direction.value && !relativeDirections(map, gate.value).includes(direction.value)) {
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
  { value: 'current' as const, label: '当前轮换' },
  { value: 'historical' as const, label: '历史地图' },
]

watch([scope, gate, difficulty, direction], () => {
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
  difficulty.value = ''
  direction.value = ''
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
    <div class="egg-topbar">
      <span class="egg-topbar-dot" aria-hidden="true"></span>
      <span>抢蛋小抄</span>
      <span class="egg-topbar-sep">/</span>
      <span class="egg-topbar-muted">伊莫 · 小队摸蛋</span>
    </div>

    <header class="egg-hero">
      <div class="egg-orbit egg-orbit-large" aria-hidden="true"></div>
      <div class="egg-orbit egg-orbit-small" aria-hidden="true"></div>
      <p class="egg-hero-kicker">伊莫 · 小队摸蛋</p>
      <h2 class="egg-hero-title">抢蛋大作战</h2>
      <p class="egg-hero-subtitle">先认地图，再找蛋和金宝箱。</p>
      <div class="egg-hero-meta">
        <span class="egg-pill egg-pill-gold">{{ data?.current.length ?? '—' }} 张当前轮换地图</span>
        <span class="egg-pill">{{ currentLabel.join(' · ') }}</span>
      </div>
    </header>

    <section class="egg-help">
      <div class="egg-help-title">
        <span class="egg-help-mark" aria-hidden="true"></span>
        <span>进局后这样找</span>
      </div>
      <p>
        先确认你看到的是正门还是副门，再按难度和另一扇门的相对方位筛选；缩略图中央的发光门标就是当前视角。
      </p>
    </section>

    <div class="egg-section-heading">
      <div>
        <p class="egg-section-kicker">快速认图</p>
        <h3 class="egg-section-title">找到自己在哪张图</h3>
      </div>
      <span class="egg-section-count">{{ filteredMaps.length }} / {{ sourceMaps.length }}</span>
    </div>

    <section class="egg-picker" aria-label="抢蛋地图筛选">
      <div class="egg-picker-row egg-picker-row-split">
        <button
          v-for="option in scopeOptions"
          :key="option.value"
          type="button"
          class="egg-big-chip"
          :class="{ 'egg-big-chip-active': scope === option.value }"
          :aria-pressed="scope === option.value"
          @click="scope = option.value"
        >
          {{ option.label }}
        </button>
      </div>

      <div class="egg-picker-row egg-picker-row-split">
        <button
          type="button"
          class="egg-big-chip"
          :class="{ 'egg-big-chip-active': gate === 'main' }"
          :aria-pressed="gate === 'main'"
          @click="gate = 'main'"
        >
          正门
        </button>
        <button
          type="button"
          class="egg-big-chip"
          :class="{ 'egg-big-chip-active': gate === 'sub' }"
          :aria-pressed="gate === 'sub'"
          @click="gate = 'sub'"
        >
          副门
        </button>
      </div>

      <div class="egg-filter-row">
        <span class="egg-filter-label">难度</span>
        <div class="egg-filter-options">
          <button
            v-for="option in data?.difficultyOptions ?? []"
            :key="option.value || 'all'"
            type="button"
            class="egg-chip"
            :class="{ 'egg-chip-active': difficulty === option.value }"
            :aria-pressed="difficulty === option.value"
            @click="difficulty = option.value"
          >
            {{ option.label }}
          </button>
        </div>
      </div>

      <div class="egg-filter-row">
        <span class="egg-filter-label">{{ gate === 'main' ? '副门在正门' : '正门在副门' }}</span>
        <div class="egg-filter-options">
          <button
            v-for="option in data?.directionOptions ?? []"
            :key="option.value || 'all'"
            type="button"
            class="egg-chip"
            :class="{ 'egg-chip-active': direction === option.value }"
            :aria-pressed="direction === option.value"
            @click="direction = option.value"
          >
            {{ option.label }}
          </button>
        </div>
      </div>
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

.egg-topbar {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.04em;
  padding: 0 2px 12px;
}

.egg-topbar-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--egg-gold);
  box-shadow: 0 0 0 3px rgba(232, 196, 107, 0.25);
}

.egg-topbar-sep,
.egg-topbar-muted {
  color: rgba(23, 63, 75, 0.55);
  font-weight: 500;
}

.egg-hero {
  position: relative;
  overflow: hidden;
  border-radius: 22px;
  padding: 30px 34px 28px;
  color: #eef6f4;
  background:
    linear-gradient(120deg, #123b47 0%, #1a4d59 58%, #164550 100%);
  box-shadow: 0 14px 36px rgba(16, 43, 51, 0.28);
}

.egg-orbit {
  position: absolute;
  border: 1px solid rgba(255, 255, 255, 0.11);
  border-radius: 50%;
  pointer-events: none;
}

.egg-orbit-large {
  width: 360px;
  height: 360px;
  right: -120px;
  top: -150px;
}

.egg-orbit-small {
  width: 190px;
  height: 190px;
  right: -10px;
  top: -80px;
}

.egg-hero-kicker {
  margin: 0 0 10px;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.18em;
  color: #f2d27d;
}

.egg-hero-title {
  margin: 0;
  font-size: clamp(32px, 4.4vw, 48px);
  font-weight: 800;
  letter-spacing: 0.04em;
  line-height: 1.08;
  text-shadow: 0 2px 0 rgba(0, 0, 0, 0.18);
}

.egg-hero-subtitle {
  margin: 10px 0 0;
  font-size: 16px;
  color: rgba(238, 246, 244, 0.86);
}

.egg-hero-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 20px;
}

.egg-pill {
  display: inline-flex;
  align-items: center;
  padding: 7px 15px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  background: rgba(255, 255, 255, 0.06);
  font-size: 13px;
  font-weight: 600;
  color: #eaf4f2;
}

.egg-pill-gold {
  background: var(--egg-gold);
  border-color: transparent;
  color: var(--egg-gold-ink);
}

.egg-help {
  margin-top: 16px;
  background: #ffffff;
  border: 1px solid var(--egg-line);
  border-radius: 16px;
  padding: 18px 22px 18px 26px;
  position: relative;
  box-shadow: 0 6px 18px rgba(20, 55, 64, 0.06);
}

.egg-help::before {
  content: '';
  position: absolute;
  left: 14px;
  top: 20px;
  bottom: 20px;
  width: 4px;
  border-radius: 4px;
  background: var(--egg-gold);
}

.egg-help-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 17px;
  font-weight: 800;
  color: #173f4b;
}

.egg-help-mark {
  width: 18px;
  height: 3px;
  border-radius: 2px;
  background: var(--egg-gold);
}

.egg-help p {
  margin: 9px 0 0;
  font-size: 14px;
  line-height: 1.75;
  color: #31535d;
}

.egg-section-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin: 24px 4px 12px;
}

.egg-section-kicker {
  margin: 0 0 3px;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.16em;
  color: #b08a2f;
}

.egg-section-title {
  margin: 0;
  font-size: 24px;
  font-weight: 800;
  letter-spacing: 0.02em;
  color: #143a45;
}

.egg-section-count {
  font-size: 14px;
  font-weight: 700;
  color: rgba(23, 63, 75, 0.62);
  white-space: nowrap;
}

.egg-picker {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 18px 16px;
  border-radius: 22px;
  background: linear-gradient(160deg, #17424f 0%, #143b47 100%);
  box-shadow: 0 14px 30px rgba(16, 43, 51, 0.2);
}

.egg-picker-row {
  display: flex;
  gap: 10px;
}

.egg-big-chip {
  flex: 1 1 0;
  min-height: 44px;
  border-radius: 12px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.06);
  color: #d7e7e4;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    transform 0.15s ease;
}

.egg-big-chip:hover {
  background: rgba(255, 255, 255, 0.11);
}

.egg-big-chip-active {
  background: var(--egg-gold);
  border-color: transparent;
  color: var(--egg-gold-ink);
  box-shadow: 0 6px 16px rgba(0, 0, 0, 0.16);
}

.egg-filter-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.egg-filter-label {
  flex: 0 0 auto;
  width: 100px;
  text-align: right;
  font-size: 13px;
  font-weight: 600;
  color: rgba(228, 241, 238, 0.75);
  white-space: nowrap;
}

.egg-filter-options {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  flex: 1 1 auto;
}

.egg-chip {
  min-height: 38px;
  padding: 0 17px;
  border-radius: 10px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.05);
  color: #d7e7e4;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.egg-chip:hover {
  background: rgba(255, 255, 255, 0.1);
}

.egg-chip-active {
  background: var(--egg-gold);
  border-color: transparent;
  color: var(--egg-gold-ink);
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

  .egg-hero {
    padding: 24px 20px 22px;
  }

  .egg-grid {
    grid-template-columns: 1fr;
  }

  .egg-filter-row {
    align-items: flex-start;
    flex-direction: column;
    gap: 6px;
  }

  .egg-filter-label {
    width: auto;
    text-align: left;
    padding-left: 2px;
  }

  .egg-picker-row {
    flex-direction: column;
  }
}
</style>
