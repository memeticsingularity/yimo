<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ApiError, api } from '@/api/client'
import type { EggMap, EggMapData, EggMapFilters } from '@/api/types'
import EggFilterBar from '@/components/EggFilterBar.vue'
import EggMapCard from '@/components/EggMapCard.vue'
import EggMapDetail from '@/components/EggMapDetail.vue'
import { dungeonSeason, relativeDirections } from '@/utils/egg'

/**
 * 「抢蛋大作战 · 地图」页面。
 *
 * 这个页面只做两件事：筛选 + 展示结果（玩法说明在 EggGuide）。
 * 筛选条、结果卡片、详情弹层分别拆成 EggFilterBar / EggMapCard / EggMapDetail。
 *
 * 筛选条件通过 /api/v1/local-config 的 eggMapFilters 持久化到每个本地仓库的
 * backend/local/settings.json（该目录已 .gitignore），下次打开自动恢复。
 */

/** 每页 9 张，和千岛小抄的 3×3 栅格一致。 */
const PAGE_SIZE = 9
/** 上次查看的地图 id，按浏览器保存，不属于仓库级配置。 */
const LAST_MAP_KEY = 'yimo:egg:last-map'

const data = ref<EggMapData | null>(null)
const loading = ref(true)
const errorMessage = ref('')

/** 六个筛选维度；同时通过下面的 computed 暴露成一个 EggMapFilters 对象给筛选条。 */
const scope = ref<EggMapFilters['scope']>('all')
const gate = ref<EggMapFilters['gate']>('main')
const difficulty = ref('')
const direction = ref('')
const dungeonFilter = ref<EggMapFilters['dungeon']>('all')
const bossFilter = ref<EggMapFilters['boss']>('all')

/**
 * 给 EggFilterBar 用的单一筛选对象（v-model）。
 * get 拼成对象、set 拆回上面的 ref，现有过滤和持久化逻辑仍直接读那几个 ref。
 */
const filters = computed<EggMapFilters>({
  get: () => ({
    scope: scope.value,
    gate: gate.value,
    difficulty: difficulty.value,
    direction: direction.value,
    dungeon: dungeonFilter.value,
    boss: bossFilter.value,
  }),
  set: (value) => {
    scope.value = value.scope
    gate.value = value.gate
    difficulty.value = value.difficulty
    direction.value = value.direction
    dungeonFilter.value = value.dungeon
    bossFilter.value = value.boss
  },
})

/** 数据 + 本地配置都恢复完才允许写回，避免初始化阶段把已有配置覆盖掉。 */
const filtersReady = ref(false)
let saveTimer: number | undefined
const page = ref(1)
const lastViewed = ref('')
const activeMap = ref<EggMap | null>(null)

/** ALL = 当前 + 历史；历史地图只来自旧版 P7 数据。 */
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

/** 难度 / 另一扇门的相对方位 / 失落地宫赛季 / 首领，全部在前端过滤。 */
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

watch([scope, gate, difficulty, direction, dungeonFilter, bossFilter], () => {
  page.value = 1
  scheduleSave()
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

/**
 * 并行拉地图数据和本地配置：
 * 一起就绪后再结束 loading，保证用户看到卡片时筛选已经恢复完，不会出现
 * 「刚点完筛选又被配置加载覆盖」的竞态。
 */
async function loadEggMaps() {
  loading.value = true
  filtersReady.value = false
  errorMessage.value = ''
  try {
    const [eggData, config] = await Promise.all([
      api.eggMaps(),
      api.localConfig().catch(() => null),
    ])
    data.value = eggData
    lastViewed.value = window.localStorage.getItem(LAST_MAP_KEY) ?? ''
    if (config) {
      restoreFilters(config)
    }
    // 等 restoreFilters 触发的 watcher 跑完（此时 filtersReady 还是 false，不会写回）
    await nextTick()
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    filtersReady.value = true
    loading.value = false
  }
}

/** 把配置里的 eggMapFilters 恢复到各个 ref；非法值直接忽略，保留默认。 */
function restoreFilters(config: unknown) {
  if (!config || typeof config !== 'object') {
    return
  }
  const saved = (config as Record<string, unknown>).eggMapFilters
  if (!saved || typeof saved !== 'object') {
    return
  }
  const record = saved as Record<string, unknown>
  if (record.scope === 'all' || record.scope === 'current' || record.scope === 'historical') {
    scope.value = record.scope
  }
  if (record.gate === 'main' || record.gate === 'sub') {
    gate.value = record.gate
  }
  const difficultyValues = new Set((data.value?.difficultyOptions ?? []).map((item) => item.value))
  if (typeof record.difficulty === 'string' && difficultyValues.has(record.difficulty)) {
    difficulty.value = record.difficulty
  }
  const directionValues = new Set((data.value?.directionOptions ?? []).map((item) => item.value))
  if (typeof record.direction === 'string' && directionValues.has(record.direction)) {
    direction.value = record.direction
  }
  if (record.dungeon === 'all' || record.dungeon === 's1' || record.dungeon === 's2') {
    dungeonFilter.value = record.dungeon
  }
  if (record.boss === 'all' || record.boss === 'yes' || record.boss === 'no') {
    bossFilter.value = record.boss
  }
}

/** 筛选项变化后 200ms 再 PATCH，避免连点产生一串请求；只提交自己的 eggMapFilters 这个 key。 */
function scheduleSave() {
  if (!filtersReady.value) {
    return
  }
  window.clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => {
    void api.patchLocalConfig({ eggMapFilters: filters.value }).catch(() => {
      // 本地配置写入失败不影响地图使用
    })
  }, 200)
}

/** 打开全屏详情；顺手记住这次看的地图，列表里会标「上次查看」。 */
function openMap(map: EggMap) {
  lastViewed.value = map.id
  window.localStorage.setItem(LAST_MAP_KEY, map.id)
  activeMap.value = map
}

/** 空结果时清空全部筛选，watch 会顺带把默认值写回本地配置。 */
function resetFilters() {
  scope.value = 'all'
  gate.value = 'main'
  difficulty.value = ''
  direction.value = ''
  dungeonFilter.value = 'all'
  bossFilter.value = 'all'
}

function hasBoss(map: EggMap): boolean {
  return map.points.some((point) => point.category === '首领')
}

onMounted(() => {
  void loadEggMaps()
})

onBeforeUnmount(() => {
  if (saveTimer === undefined) {
    return
  }
  window.clearTimeout(saveTimer)
  void api.patchLocalConfig({ eggMapFilters: filters.value }).catch(() => {
    // 离开页面时的最后一次保存，失败也不打扰用户
  })
})
</script>

<template>
  <div class="egg-page">
    <!-- 筛选条：纯展示组件，条件对象通过 v-model 双向绑定 -->
    <EggFilterBar
      v-if="data"
      v-model="filters"
      :data="data"
      :matched-count="filteredMaps.length"
      :total-count="sourceMaps.length"
    />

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
        <!-- 单张地图卡片：缩略图取景、首领标识、门距状态都在组件内部处理 -->
        <EggMapCard
          v-for="map in pagedMaps"
          :key="`${map.status}:${map.code}`"
          :map="map"
          :gate="filters.gate"
          :last-viewed="lastViewed"
          @open="openMap"
        />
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

    <!-- 全屏详情弹层单独拆成 EggMapDetail；首领路线默认跟随外层「初始位置」筛选 -->
    <EggMapDetail
      v-if="activeMap && data"
      :map="activeMap"
      :categories="data.categories"
      :initial-gate="filters.gate"
      @close="activeMap = null"
    />
  </div>
</template>

<style scoped>
.egg-page {
  /* 子组件（筛选条、卡片）里的 var(--egg-*) 都从这里继承 */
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

.egg-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 16px;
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
}
</style>
