<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { EggCategory, EggMap, EggPoint } from '@/api/types'
import {
  FLOOR_FILTERS,
  QUALITY_FILTERS,
  categoryIconUrl,
  chestMatches,
  difficultyBadge,
  mapImageUrl,
  pointKey,
  pointLayer,
  pointNotes,
  pointTitle,
  qualityColor,
  type FloorFilter,
  type GateSide,
} from '@/utils/egg'

/**
 * 全屏地图详情：底图 + 点位标记、拖拽/缩放、类别图层、
 * 宝箱品质/楼层筛选、新版/旧版点位切换、完成标记与首领路线叠加。
 */
const props = defineProps<{
  map: EggMap
  categories: EggCategory[]
  /** 外层列表「初始位置」筛选，进入详情时作为首领路线的默认起点 */
  initialGate?: GateSide
}>()

const emit = defineEmits<{ close: [] }>()

const PROGRESS_KEY = 'yimo:egg:progress'
const MIN_ZOOM = 1
const MAX_ZOOM = 6

function loadProgress(): Set<string> {
  try {
    const raw: unknown = JSON.parse(window.localStorage.getItem(PROGRESS_KEY) ?? '[]')
    if (Array.isArray(raw)) {
      return new Set(raw.filter((item): item is string => typeof item === 'string'))
    }
  } catch {
    // localStorage 不可用或内容损坏时从头开始
  }
  return new Set()
}

const legacyOn = ref(false)
const visible = ref<string[]>([])
const chestQuality = ref(5)
const floor = ref<FloorFilter>('all')
const routeGate = ref<GateSide>(props.initialGate ?? 'main')
const showBossRoute = ref(true)
const selected = ref<EggPoint | null>(null)
const progress = ref<Set<string>>(loadProgress())
const zoom = ref(MIN_ZOOM)
const pan = ref({ x: 0, y: 0 })
const dragging = ref(false)
const mapError = ref(false)
const stageEl = ref<HTMLDivElement | null>(null)
/** 地图底图实际是 1024×1024 的 raster；放大超过原始像素密度后切到 pixelated，避免插值发糊。 */
const stageWidth = ref(0)
let dragStart = { x: 0, y: 0, panX: 0, panY: 0 }
let resizeObserver: ResizeObserver | undefined

const view = computed(() => (legacyOn.value && props.map.legacy ? props.map.legacy : props.map))
const allPoints = computed(() => view.value.points)
const pointTotal = computed(() => view.value.pointCount ?? allPoints.value.length)
const imageFile = computed(() => view.value.image)

const rawCounts = computed(() => {
  const counts = new Map<string, number>()
  for (const point of allPoints.value) {
    counts.set(point.category, (counts.get(point.category) ?? 0) + 1)
    if (point.portalExit) {
      counts.set('传送出口', (counts.get('传送出口') ?? 0) + 1)
    }
  }
  return counts
})

const categoryChips = computed(() =>
  props.categories
    .filter((category) => rawCounts.value.has(category.name))
    .map((category) => ({ ...category, count: rawCounts.value.get(category.name) ?? 0 })),
)

const showChestFilters = computed(
  () => visible.value.includes('宝箱') && allPoints.value.some((point) => point.quality),
)

const markers = computed(() => {
  const result: { point: EggPoint; layer: string }[] = []
  for (const point of allPoints.value) {
    if (point.quality && !chestMatches(point, chestQuality.value, floor.value)) {
      continue
    }
    const layer = pointLayer(point, visible.value)
    if (layer) {
      result.push({ point, layer })
    }
  }
  return result
})

const completedCount = computed(
  () => allPoints.value.filter((point) => progress.value.has(pointKey(props.map.code, point))).length,
)

const selectedLayer = computed(() =>
  selected.value ? pointLayer(selected.value, visible.value) || selected.value.category : '',
)

const selectedDone = computed(
  () => !!selected.value && progress.value.has(pointKey(props.map.code, selected.value)),
)

const statusLabel = computed(() => {
  if (legacyOn.value) {
    return '旧版点位'
  }
  if (props.map.status === 'out') {
    return '已退出轮换'
  }
  if (props.map.status === 'unlisted') {
    return '轮换待核对'
  }
  return `${difficultyBadge(props.map)}${props.map.tide ? ' · 潮汐' : ''}`
})

const zoomPercent = computed(() => Math.round(((zoom.value - MIN_ZOOM) / (MAX_ZOOM - MIN_ZOOM)) * 100))

const canvasStyle = computed(() => ({
  transform: `translate(${pan.value.x}px, ${pan.value.y}px) scale(${zoom.value})`,
}))

const mapPixelated = computed(() => stageWidth.value * zoom.value > 1024 * 1.02)

const hasBossRoutes = computed(() => Boolean(props.map.bossRoutes?.main || props.map.bossRoutes?.sub))
const activeRoute = computed(() => props.map.bossRoutes?.[routeGate.value])
/** 旧版点位没有首领且门坐标不同，切到旧版时自动收起新版路线，避免错位 */
const visibleRoute = computed(() =>
  showBossRoute.value && !legacyOn.value ? activeRoute.value : undefined,
)
const routePolyline = computed(
  () => visibleRoute.value?.path.map(([x, y]) => `${x},${y}`).join(' ') ?? '',
)
const routeStart = computed(() => visibleRoute.value?.path[0])
const routeEnd = computed(() => {
  const path = visibleRoute.value?.path
  return path && path.length > 0 ? path[path.length - 1] : undefined
})
const routeStepsText = computed(() => {
  const steps = activeRoute.value?.steps ?? []
  const head = steps.slice(0, 7).map((step) => step.dir).join(' → ')
  return steps.length > 7 ? `${head} → …` : head
})

watch(
  () => props.initialGate,
  (gate) => {
    if (gate && props.map.bossRoutes?.[gate]) {
      routeGate.value = gate
    }
  },
)

function resetView() {
  zoom.value = MIN_ZOOM
  pan.value = { x: 0, y: 0 }
}

watch(
  [() => props.map.code, legacyOn],
  () => {
    visible.value = categoryChips.value.map((category) => category.name)
    chestQuality.value = 5
    floor.value = 'all'
    selected.value = null
    mapError.value = false
    resetView()
  },
  { immediate: true },
)

watch(
  () => props.map.code,
  () => {
    legacyOn.value = false
  },
)

function persistProgress() {
  try {
    window.localStorage.setItem(PROGRESS_KEY, JSON.stringify([...progress.value]))
  } catch {
    // 忽略隐私模式等场景下的写入失败
  }
}

function isDone(point: EggPoint): boolean {
  return progress.value.has(pointKey(props.map.code, point))
}

function setDone(done: boolean) {
  if (!selected.value) {
    return
  }
  const next = new Set(progress.value)
  const key = pointKey(props.map.code, selected.value)
  if (done) {
    next.add(key)
  } else {
    next.delete(key)
  }
  progress.value = next
  persistProgress()
}

function clearMapProgress() {
  const prefix = `${props.map.code}:`
  progress.value = new Set([...progress.value].filter((key) => !key.startsWith(prefix)))
  persistProgress()
}

function toggleCategory(name: string) {
  visible.value = visible.value.includes(name)
    ? visible.value.filter((item) => item !== name)
    : [...visible.value, name]
  if (selected.value && !pointLayer(selected.value, visible.value)) {
    selected.value = null
  }
}

function toggleAllCategories() {
  if (visible.value.length > 0) {
    visible.value = []
    selected.value = null
  } else {
    visible.value = categoryChips.value.map((category) => category.name)
  }
}

function toggleLegacy() {
  legacyOn.value = !legacyOn.value
}

function selectPoint(point: EggPoint) {
  selected.value = point
}

function markerStyle(point: EggPoint): Record<string, string> {
  return {
    left: `${point.x / 10.24}%`,
    top: `${point.y / 10.24}%`,
    '--marker-scale': String(1 / zoom.value),
  }
}

function setZoom(value: number) {
  zoom.value = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, Math.round(value * 100) / 100))
}

function zoomBy(delta: number) {
  setZoom(zoom.value + delta)
}

function onZoomInput(event: Event) {
  const value = Number((event.target as HTMLInputElement).value)
  setZoom(MIN_ZOOM + (value / 100) * (MAX_ZOOM - MIN_ZOOM))
}

function onPointerDown(event: PointerEvent) {
  if ((event.target as HTMLElement).closest('.egg-marker')) {
    return
  }
  dragging.value = true
  dragStart = {
    x: event.clientX,
    y: event.clientY,
    panX: pan.value.x,
    panY: pan.value.y,
  }
  stageEl.value?.setPointerCapture?.(event.pointerId)
}

function onPointerMove(event: PointerEvent) {
  if (!dragging.value) {
    return
  }
  pan.value = {
    x: dragStart.panX + event.clientX - dragStart.x,
    y: dragStart.panY + event.clientY - dragStart.y,
  }
}

function endDrag() {
  dragging.value = false
}

function onWheel(event: WheelEvent) {
  setZoom(zoom.value + (event.deltaY < 0 ? 0.3 : -0.3))
}

function onKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape') {
    return
  }
  if (selected.value) {
    selected.value = null
  } else {
    emit('close')
  }
}

function updateStageWidth() {
  stageWidth.value = stageEl.value?.clientWidth ?? 0
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  updateStageWidth()
  if (stageEl.value && typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(updateStageWidth)
    resizeObserver.observe(stageEl.value)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  resizeObserver?.disconnect()
})
</script>

<template>
  <Teleport to="body">
    <div class="egg-detail-overlay" @click.self="emit('close')">
      <div class="egg-detail" role="dialog" aria-modal="true" :aria-label="`地图 ${map.code} 详情`">
        <header class="egg-detail-head">
          <div class="egg-detail-head-left">
            <button type="button" class="egg-back-button" @click="emit('close')">← 返回地图列表</button>
            <div>
              <p class="egg-detail-kicker">抢蛋大作战地图</p>
              <h2 class="egg-detail-title">地图 {{ map.id }} · {{ map.code }}</h2>
            </div>
          </div>
          <div class="egg-detail-badges">
            <span class="egg-detail-badge">{{ statusLabel }}</span>
            <span class="egg-detail-badge">◈ {{ pointTotal }}</span>
          </div>
        </header>

        <div class="egg-detail-main">
          <section class="egg-map-panel">
            <div
              ref="stageEl"
              class="egg-stage"
              :class="{ 'egg-stage-dragging': dragging }"
              @pointerdown="onPointerDown"
              @pointermove="onPointerMove"
              @pointerup="endDrag"
              @pointercancel="endDrag"
              @pointerleave="endDrag"
              @wheel.prevent="onWheel"
            >
              <div class="egg-canvas" :style="canvasStyle">
                <img
                  class="egg-map-img"
                  :class="{ 'egg-map-img-pixelated': mapPixelated }"
                  :src="mapImageUrl(imageFile)"
                  :alt="`地图 ${map.code} 大图`"
                  draggable="false"
                  @error="mapError = true"
                />
                <svg
                  v-if="visibleRoute"
                  class="egg-route-svg"
                  viewBox="0 0 1024 1024"
                  aria-hidden="true"
                >
                  <polyline
                    :points="routePolyline"
                    fill="none"
                    stroke="rgba(30, 12, 14, 0.82)"
                    :stroke-width="7 / zoom"
                    stroke-linejoin="round"
                    stroke-linecap="round"
                  />
                  <polyline
                    :points="routePolyline"
                    fill="none"
                    stroke="#ff7a6e"
                    :stroke-width="4.5 / zoom"
                    stroke-linejoin="round"
                    stroke-linecap="round"
                  />
                  <circle
                    v-if="routeStart"
                    :cx="routeStart[0]"
                    :cy="routeStart[1]"
                    :r="9 / zoom"
                    :fill="routeGate === 'sub' ? '#d26dff' : '#7c9cff'"
                    stroke="#ffffff"
                    :stroke-width="2.5 / zoom"
                  />
                  <circle
                    v-if="routeEnd"
                    :cx="routeEnd[0]"
                    :cy="routeEnd[1]"
                    :r="13 / zoom"
                    fill="none"
                    stroke="#ff7a6e"
                    :stroke-width="3 / zoom"
                  />
                </svg>
                <button
                  v-for="marker in markers"
                  :key="`${marker.point.id}`"
                  type="button"
                  class="egg-marker"
                  :class="{
                    'egg-marker-maybe': marker.point.maybe && marker.layer !== '传送出口',
                    'egg-marker-done': isDone(marker.point),
                    'egg-marker-selected': selected === marker.point,
                    'egg-marker-focused': marker.point === selected,
                    // 宝箱用「品质填充 + 楼层边框」两套颜色共同表达
                    'egg-marker-floor-ground': !!marker.point.quality && !marker.point.floor,
                    'egg-marker-floor-upper': !!marker.point.quality && !!marker.point.floor,
                  }"
                  :style="markerStyle(marker.point)"
                  :aria-label="`${pointTitle(marker.point)}，${isDone(marker.point) ? '已完成' : '未完成'}`"
                  @click.stop="selectPoint(marker.point)"
                >
                  <span
                    v-if="marker.point.quality"
                    class="egg-marker-quality"
                    :style="{ backgroundColor: qualityColor(marker.point.quality) }"
                    aria-hidden="true"
                  >
                    箱
                  </span>
                  <img
                    v-else
                    class="egg-marker-icon"
                    :src="categoryIconUrl(marker.layer)"
                    alt=""
                    aria-hidden="true"
                    draggable="false"
                  />
                </button>
              </div>
              <div v-if="mapError" class="egg-map-error">
                <p>地图图片加载失败</p>
                <span>请刷新页面再试</span>
              </div>
            </div>

            <div class="egg-zoom-bar" aria-label="地图缩放控制">
              <button type="button" class="egg-zoom-button" aria-label="复位地图" @click="resetView">↻ 复位</button>
              <button type="button" class="egg-zoom-button" aria-label="缩小地图" @click="zoomBy(-0.5)">－</button>
              <input
                class="egg-zoom-slider"
                type="range"
                min="0"
                max="100"
                step="1"
                :value="zoomPercent"
                aria-label="地图缩放百分比"
                @input="onZoomInput"
              />
              <button type="button" class="egg-zoom-button" aria-label="放大地图" @click="zoomBy(0.5)">＋</button>
              <span class="egg-zoom-value">缩放 {{ zoomPercent }}%</span>
            </div>
            <p class="egg-map-hint">拖动平移 · 滚轮缩放 · 点击点位查看说明</p>
          </section>

          <aside class="egg-detail-side">
            <section v-if="hasBossRoutes" class="egg-side-panel egg-route-panel">
              <div class="egg-side-head">
                <h3>首领路线</h3>
                <button
                  type="button"
                  class="egg-route-switch"
                  :class="{ 'egg-route-switch-on': showBossRoute && !legacyOn }"
                  role="switch"
                  :aria-checked="showBossRoute && !legacyOn"
                  :disabled="legacyOn"
                  @click="showBossRoute = !showBossRoute"
                >
                  <span class="egg-route-switch-knob" aria-hidden="true"></span>
                  <span>{{ legacyOn ? '旧版不可用' : showBossRoute ? '已显示' : '已隐藏' }}</span>
                </button>
              </div>

              <div class="egg-route-controls">
                <div class="egg-mini-chips" role="group" aria-label="路线起始门">
                  <button
                    v-for="option in (['main', 'sub'] as const)"
                    :key="option"
                    type="button"
                    class="egg-mini-chip"
                    :class="{ 'egg-mini-chip-active': routeGate === option }"
                    :aria-pressed="routeGate === option"
                    @click="routeGate = option"
                  >
                    {{ option === 'main' ? '正门' : '副门' }}
                    <span v-if="map.bossRoutes?.[option]?.closer" class="egg-route-near">更近</span>
                  </button>
                </div>
                <button
                  v-if="initialGate && routeGate !== initialGate"
                  type="button"
                  class="egg-link-button"
                  @click="routeGate = initialGate"
                >
                  跟随列表（{{ initialGate === 'main' ? '正门' : '副门' }}）
                </button>
              </div>

              <template v-if="activeRoute">
                <p class="egg-route-tip">💡 {{ activeRoute.tip }}</p>
                <p class="egg-route-meta" :class="{ 'egg-route-meta-warn': !activeRoute.closer }">
                  {{
                    activeRoute.closer
                      ? '本门离首领更近，可优先考虑直冲首领'
                      : '另一扇门离首领更近，直奔首领注意遭遇'
                  }}
                </p>
                <p v-if="routeStepsText" class="egg-route-steps">行进方向：{{ routeStepsText }}</p>
                <p v-if="legacyOn" class="egg-side-hint">当前为旧版点位视图，切回「新版点位」即可查看首领路线。</p>
              </template>
            </section>

            <section v-if="selected" class="egg-side-panel egg-point-panel">
              <div class="egg-point-head">
                <img
                  class="egg-point-icon"
                  :src="categoryIconUrl(selectedLayer)"
                  alt=""
                  aria-hidden="true"
                  draggable="false"
                />
                <div class="egg-point-copy">
                  <p class="egg-point-meta">地图 {{ map.id }} · {{ map.code }}</p>
                  <h3 class="egg-point-title">{{ pointTitle(selected) }}</h3>
                </div>
                <button type="button" class="egg-icon-button" aria-label="关闭点位详情" @click="selected = null">
                  ×
                </button>
              </div>

              <ul v-if="pointNotes(selected).length > 0" class="egg-point-notes">
                <li v-for="note in pointNotes(selected)" :key="note">{{ note }}</li>
              </ul>

              <div class="egg-point-status">
                <div class="egg-state-buttons">
                  <button
                    type="button"
                    class="egg-state-button"
                    :class="{ 'egg-state-button-active': !selectedDone }"
                    @click="setDone(false)"
                  >
                    ○ 未完成
                  </button>
                  <button
                    type="button"
                    class="egg-state-button"
                    :class="{ 'egg-state-button-active': selectedDone }"
                    @click="setDone(true)"
                  >
                    ✓ 已完成
                  </button>
                </div>
                <p class="egg-side-hint">
                  {{ selectedDone ? '该点位已标记完成，地图标识已同步更新' : '该点位当前未完成' }} · 自动保存在当前浏览器
                </p>
              </div>
            </section>

            <section class="egg-side-panel">
              <div class="egg-side-head">
                <h3>点位图层</h3>
                <span class="egg-side-progress">✓ {{ completedCount }}/{{ pointTotal }}</span>
              </div>
              <p class="egg-side-status">
                {{ markers.length === pointTotal ? '已显示全部点位' : `当前显示 ${markers.length} 个点位` }}
              </p>

              <div class="egg-chip-list">
                <button
                  v-for="chip in categoryChips"
                  :key="chip.name"
                  type="button"
                  class="egg-layer-chip"
                  :class="{ 'egg-layer-chip-active': visible.includes(chip.name) }"
                  :aria-pressed="visible.includes(chip.name)"
                  @click="toggleCategory(chip.name)"
                >
                  <img :src="categoryIconUrl(chip.name)" alt="" aria-hidden="true" draggable="false" />
                  <span>{{ chip.name }}</span>
                  <span class="egg-layer-count">{{ chip.count }}</span>
                </button>
              </div>

              <div class="egg-side-actions">
                <button v-if="map.legacy" type="button" class="egg-link-button" @click="toggleLegacy">
                  {{ legacyOn ? '返回新版点位' : '查看旧版点位' }}
                </button>
                <button type="button" class="egg-link-button" @click="toggleAllCategories">
                  {{ visible.length > 0 ? '全部隐藏' : '全部显示' }}
                </button>
                <button
                  v-if="completedCount > 0"
                  type="button"
                  class="egg-link-button egg-link-danger"
                  @click="clearMapProgress"
                >
                  清除本图完成标记
                </button>
              </div>

              <div v-if="showChestFilters" class="egg-chest-filters">
                <div class="egg-filter-line">
                  <span class="egg-side-label">品质</span>
                  <div class="egg-mini-chips">
                    <button
                      v-for="quality in QUALITY_FILTERS"
                      :key="quality.value"
                      type="button"
                      class="egg-mini-chip"
                      :class="{
                        'egg-mini-chip-active': chestQuality === quality.value,
                        'egg-mini-chip-quality': quality.value !== 0,
                      }"
                      :style="quality.value ? { '--quality-color': quality.color } : undefined"
                      :aria-pressed="chestQuality === quality.value"
                      @click="chestQuality = quality.value"
                    >
                      {{ quality.label }}
                    </button>
                  </div>
                </div>
                <div class="egg-filter-line">
                  <span class="egg-side-label">楼层</span>
                  <div class="egg-mini-chips">
                    <button
                      v-for="item in FLOOR_FILTERS"
                      :key="item.value"
                      type="button"
                      class="egg-mini-chip"
                      :class="{ 'egg-mini-chip-active': floor === item.value }"
                      :aria-pressed="floor === item.value"
                      @click="floor = item.value"
                    >
                      {{ item.label }}
                    </button>
                  </div>
                </div>
                <!-- 品质决定填充色，楼层决定边框色 -->
                <p class="egg-floor-legend">
                  <span class="egg-floor-legend-title">宝箱边框</span>
                  <span><i class="egg-floor-swatch egg-floor-swatch-ground"></i>地面</span>
                  <span><i class="egg-floor-swatch egg-floor-swatch-upper"></i>楼上</span>
                </p>
              </div>

              <p class="egg-side-hint">
                当前数据：
                {{ legacyOn ? '旧版点位（历史标注）' : map.status === 'current' ? '当前轮换点位' : '历史地图点位' }}
                。点地图上的点位查看说明。
              </p>
            </section>
          </aside>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.egg-detail-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  align-items: stretch;
  justify-content: center;
  padding: 0;
  overflow: hidden;
  background: #e7efee;
  backdrop-filter: none;
}

.egg-detail {
  --egg-ink: #173f4b;
  --egg-gold: #e8c46b;
  --egg-gold-ink: #2f2a12;
  --egg-line: rgba(23, 63, 75, 0.14);
  width: 100%;
  height: 100vh;
  max-height: 100vh;
  overflow: auto;
  padding: 20px 24px 24px;
  border-radius: 0;
  border: 0;
  background:
    radial-gradient(1200px 480px at 85% -10%, rgba(255, 255, 255, 0.85), transparent 70%),
    linear-gradient(160deg, #e8f1ef 0%, #eff5f4 45%, #e2ecea 100%);
  color: var(--egg-ink);
  box-shadow: none;
}

.egg-detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.egg-detail-head-left {
  display: flex;
  align-items: center;
  gap: 16px;
  min-width: 0;
}

.egg-back-button {
  flex: 0 0 auto;
  height: 40px;
  padding: 0 16px;
  border-radius: 12px;
  border: 1px solid var(--egg-line);
  background: #ffffff;
  color: var(--egg-ink);
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.egg-back-button:hover {
  background: #eef5f4;
}

.egg-detail-kicker {
  margin: 0 0 4px;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.16em;
  color: #b08a2f;
}

.egg-detail-title {
  margin: 0;
  font-size: 24px;
  font-weight: 800;
  letter-spacing: 0.02em;
  color: #143a45;
}

.egg-detail-badges {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.egg-detail-badge {
  display: inline-flex;
  align-items: center;
  padding: 7px 13px;
  border-radius: 999px;
  border: 1px solid var(--egg-line);
  background: rgba(255, 255, 255, 0.72);
  color: #31535d;
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
}

.egg-detail-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 372px;
  gap: 20px;
  align-items: start;
}

.egg-map-panel {
  min-width: 0;
}

.egg-stage {
  position: relative;
  width: 100%;
  max-width: min(100%, calc(100vh - 200px));
  margin: 0 auto;
  aspect-ratio: 1 / 1;
  overflow: hidden;
  border-radius: 16px;
  border: 1px solid rgba(23, 63, 75, 0.16);
  background: #ffffff;
  box-shadow: 0 10px 28px rgba(20, 55, 64, 0.1);
  cursor: grab;
  touch-action: none;
  user-select: none;
}

.egg-stage-dragging {
  cursor: grabbing;
}

.egg-canvas {
  position: absolute;
  inset: 0;
  transform-origin: center center;
  will-change: transform;
}

.egg-map-img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: fill;
  pointer-events: none;
  user-select: none;
}

/* 放大超过底图原始分辨率时用最近邻，避免被双线性插值糊成一片 */
.egg-map-img-pixelated {
  image-rendering: pixelated;
}

/* 首领路线叠加层：随底图一起平移缩放，但线宽/端点按 1/zoom 补偿保持清晰 */
.egg-route-svg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}

.egg-marker {
  position: absolute;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  cursor: pointer;
  transform: translate(-50%, -50%) scale(var(--marker-scale, 1));
  transform-origin: center center;
}

.egg-marker-icon {
  width: 27px;
  height: 27px;
  object-fit: contain;
  pointer-events: none;
  filter: drop-shadow(0 2px 5px rgba(0, 0, 0, 0.65));
}

.egg-marker-maybe {
  opacity: 0.62;
}

.egg-marker-done::after {
  content: '✓';
  position: absolute;
  top: -7px;
  right: -7px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 17px;
  height: 17px;
  border-radius: 50%;
  background: #43cf94;
  color: #062519;
  font-size: 11px;
  font-weight: 800;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.4);
}

.egg-marker-selected,
.egg-marker-focused {
  outline: 2px solid #f2d27d;
  outline-offset: 2px;
}

.egg-marker-quality {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border-radius: 6px;
  border: 2px solid #ffffff;
  color: #1d1a10;
  font-size: 12px;
  font-weight: 800;
  box-shadow:
    0 0 0 1px rgba(0, 0, 0, 0.3),
    0 2px 5px rgba(0, 0, 0, 0.35);
}

/* 宝箱楼层用边框色区分：地面白框、楼上橙框；填充色仍然表示品质 */
.egg-marker-floor-ground .egg-marker-quality {
  border-color: #ffffff;
}

.egg-marker-floor-upper .egg-marker-quality {
  border-color: #ff8a3d;
}

.egg-map-error {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  background: rgba(255, 255, 255, 0.94);
  text-align: center;
  color: #173f4b;
}

.egg-map-error p {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
}

.egg-map-error span {
  font-size: 13px;
  color: #5d7a82;
}

.egg-zoom-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  max-width: min(100%, calc(100vh - 200px));
  margin: 12px auto 0;
}

.egg-zoom-button {
  flex: 0 0 auto;
  height: 34px;
  padding: 0 12px;
  border-radius: 9px;
  border: 1px solid var(--egg-line);
  background: #ffffff;
  color: var(--egg-ink);
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
}

.egg-zoom-button:hover {
  background: #eef5f4;
}

.egg-zoom-slider {
  flex: 1 1 auto;
  min-width: 80px;
  accent-color: #c9a33a;
}

.egg-zoom-value {
  flex: 0 0 auto;
  font-size: 13px;
  font-weight: 700;
  color: #48656d;
  white-space: nowrap;
}

.egg-map-hint {
  max-width: min(100%, calc(100vh - 200px));
  margin: 8px auto 0;
  font-size: 12px;
  color: #6b858d;
  text-align: center;
}

.egg-detail-side {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.egg-side-panel {
  padding: 16px;
  border-radius: 15px;
  border: 1px solid var(--egg-line);
  background: #ffffff;
  box-shadow: 0 6px 18px rgba(20, 55, 64, 0.06);
}

.egg-side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.egg-side-head h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 800;
  color: #143a45;
}

.egg-side-progress {
  font-size: 14px;
  font-weight: 800;
  color: #b08a2f;
}

/* 首领路线面板 */
.egg-route-panel {
  border-color: rgba(255, 122, 110, 0.38);
}

.egg-route-switch {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 30px;
  padding: 2px 10px 2px 4px;
  border-radius: 999px;
  border: 1px solid var(--egg-line);
  background: #f1f5f4;
  color: #6f8a92;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
}

.egg-route-switch:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}

.egg-route-switch-knob {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #ffffff;
  box-shadow: 0 1px 4px rgba(20, 55, 64, 0.22);
  transition: transform 0.16s ease;
}

.egg-route-switch-on {
  border-color: transparent;
  background: #ff7a6e;
  color: #3d0f0c;
}

.egg-route-switch-on .egg-route-switch-knob {
  transform: translateX(3px);
}

.egg-route-controls {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.egg-route-near {
  margin-left: 4px;
  padding: 1px 5px;
  border-radius: 5px;
  background: rgba(23, 63, 75, 0.1);
  font-size: 10px;
  font-weight: 800;
}

.egg-route-tip {
  margin: 12px 0 0;
  padding: 9px 11px;
  border-radius: 9px;
  background: #fff3f1;
  color: #8c312b;
  font-size: 14px;
  font-weight: 700;
  line-height: 1.55;
}

.egg-route-meta {
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: #48656d;
}

.egg-route-meta-warn {
  color: #b0563f;
}

.egg-route-steps {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: #7a939b;
}

.egg-side-status {
  margin: 6px 0 12px;
  font-size: 13px;
  color: #5d7a82;
}

.egg-chip-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.egg-layer-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 0 11px;
  border-radius: 10px;
  border: 1px solid var(--egg-line);
  background: #f7faf9;
  color: #6f8a92;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  opacity: 0.66;
}

.egg-layer-chip img {
  width: 20px;
  height: 20px;
  object-fit: contain;
}

.egg-layer-chip-active {
  opacity: 1;
  color: #173f4b;
  border-color: rgba(200, 163, 58, 0.55);
  background: #fbf3df;
}

.egg-layer-count {
  font-size: 12px;
  opacity: 0.75;
}

.egg-side-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.egg-link-button {
  padding: 6px 10px;
  border-radius: 8px;
  border: 1px solid var(--egg-line);
  background: transparent;
  color: #31535d;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.egg-link-button:hover {
  background: #eef5f4;
}

.egg-link-danger {
  color: #c2453d;
}

.egg-chest-filters {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--egg-line);
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.egg-filter-line {
  display: flex;
  align-items: center;
  gap: 10px;
}

.egg-side-label {
  flex: 0 0 auto;
  width: 34px;
  font-size: 13px;
  font-weight: 700;
  color: #7a939b;
}

.egg-mini-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.egg-mini-chip {
  min-height: 30px;
  padding: 0 11px;
  border-radius: 8px;
  border: 1px solid var(--egg-line);
  background: #ffffff;
  color: #31535d;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.egg-mini-chip-active {
  background: #e8c46b;
  border-color: transparent;
  color: #2c260f;
}

.egg-mini-chip-quality {
  border-color: var(--quality-color);
}

/* 品质选中后直接用点位同款颜色（绿 / 蓝 / 紫 / 金） */
.egg-mini-chip-quality.egg-mini-chip-active {
  background: var(--quality-color);
  border-color: transparent;
  color: #1f1a0d;
}

.egg-floor-legend {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin: 2px 0 0;
  font-size: 12px;
  color: #5d7a82;
}

.egg-floor-legend-title {
  font-weight: 700;
  color: #7a939b;
}

.egg-floor-swatch {
  display: inline-block;
  width: 12px;
  height: 12px;
  margin-right: 4px;
  border-radius: 3px;
  background: #f0c45e;
  vertical-align: -1px;
}

.egg-floor-swatch-ground {
  border: 2px solid #ffffff;
  box-shadow: 0 0 0 1px rgba(23, 63, 75, 0.35);
}

.egg-floor-swatch-upper {
  border: 2px solid #ff8a3d;
  box-shadow: 0 0 0 1px rgba(23, 63, 75, 0.25);
}

.egg-side-hint {
  margin: 12px 0 0;
  font-size: 12px;
  line-height: 1.65;
  color: #6b858d;
}

.egg-point-panel {
  border-color: rgba(200, 163, 58, 0.48);
}

.egg-point-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.egg-point-icon {
  flex: 0 0 auto;
  width: 38px;
  height: 38px;
  object-fit: contain;
}

.egg-point-copy {
  flex: 1 1 auto;
  min-width: 0;
}

.egg-point-meta {
  margin: 0 0 2px;
  font-size: 12px;
  color: #7a939b;
}

.egg-point-title {
  margin: 0;
  font-size: 18px;
  font-weight: 800;
  color: #143a45;
}

.egg-icon-button {
  flex: 0 0 auto;
  width: 32px;
  height: 32px;
  border-radius: 9px;
  border: 1px solid var(--egg-line);
  background: #ffffff;
  color: #31535d;
  font-size: 20px;
  line-height: 1;
  cursor: pointer;
}

.egg-point-notes {
  margin: 12px 0 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 5px;
  font-size: 14px;
  line-height: 1.6;
  color: #31535d;
}

.egg-point-status {
  margin-top: 14px;
}

.egg-state-buttons {
  display: flex;
  gap: 10px;
}

.egg-state-button {
  flex: 1 1 0;
  min-height: 40px;
  border-radius: 10px;
  border: 1px solid var(--egg-line);
  background: #ffffff;
  color: #31535d;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.egg-state-button-active {
  border-color: transparent;
  background: #e8c46b;
  color: #2c260f;
}

@media (max-width: 1000px) {
  .egg-detail-main {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .egg-detail-overlay {
    padding: 0;
  }

  .egg-detail {
    min-height: 100vh;
    border-radius: 0;
    padding: 16px 14px 24px;
  }

  .egg-detail-head-left {
    flex-wrap: wrap;
  }

  .egg-detail-title {
    font-size: 20px;
  }
}
</style>
