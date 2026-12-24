<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ApiError, api } from '@/api/client'
import type { EggMap, EggMapFilters, EggMapList, EggMapMeta, EggMapSummary } from '@/api/types'
import EggFilterBar from '@/components/EggFilterBar.vue'
import EggMapCard from '@/components/EggMapCard.vue'
import EggMapDetail from '@/components/EggMapDetail.vue'

/**
 * 「抢蛋大作战 · 地图」页面。
 *
 * 筛选与分页都交给后端（GET /api/egg-maps），前端只保存筛选条件和页码；
 * 打开详情时才按 id 请求该图完整点位（GET /api/egg-maps/{id}）。
 * 筛选条件通过设置接口的 egg-map-filters 资源持久化到每个本地仓库的
 * backend/local/settings.json（该目录已 .gitignore），下次打开自动恢复。
 */

/** 上次查看的地图 id，按浏览器保存，不属于仓库级配置。 */
const LAST_MAP_KEY = 'yimo:egg:last-map'

const meta = ref<EggMapMeta | null>(null)
const maps = ref<EggMapSummary[]>([])
const pageInfo = ref({ total: 0, totalPages: 1, scopeTotal: 0 })
/** 每页条数（9 与千岛小抄的 3×3 栅格一致），切换后立即重新请求。 */
const pageSize = ref(9)
/** 分面计数：零命中的筛选项禁用置灰。 */
const facets = ref<EggMapList['facets']>({})
const loading = ref(true)
const listLoading = ref(false)
const errorMessage = ref('')

/** 六个筛选维度；同时通过下面的 computed 暴露成一个 EggMapFilters 对象给筛选条。 */
const scope = ref<EggMapFilters['scope']>('all')
const gate = ref<EggMapFilters['gate']>('main')
const difficulty = ref('')
const exitCat = ref<EggMapFilters['exitCat']>('')
const exitForm = ref('')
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
    exitCat: exitCat.value,
    exitForm: exitForm.value,
    dungeon: dungeonFilter.value,
    boss: bossFilter.value,
  }),
  set: (value) => {
    scope.value = value.scope
    gate.value = value.gate
    difficulty.value = value.difficulty
    exitCat.value = value.exitCat
    exitForm.value = value.exitForm
    dungeonFilter.value = value.dungeon
    bossFilter.value = value.boss
  },
})

/** 数据 + 本地配置都恢复完才允许写回/发列表请求，避免初始化阶段覆盖已有配置。 */
const filtersReady = ref(false)
let saveTimer: number | undefined
let fetchTimer: number | undefined
const page = ref(1)
const lastViewed = ref('')
const detailMap = ref<EggMap | null>(null)
const detailLoading = ref(false)
const detailError = ref('')

function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return error instanceof Error ? error.message : String(error)
}

let fetchSequence = 0
/** 按当前 ref 里的筛选条件向后端请求一页地图摘要。 */
async function fetchMaps() {
  if (!meta.value) {
    return
  }
  const sequence = ++fetchSequence
  listLoading.value = true
  try {
    const result = await api.eggMaps({
      scope: scope.value,
      gate: gate.value,
      difficulty: difficulty.value || undefined,
      exitCat: exitCat.value || undefined,
      exitForm: exitForm.value || undefined,
      dungeon: dungeonFilter.value,
      boss: bossFilter.value,
      page: page.value,
      pageSize: pageSize.value,
    })
    if (sequence !== fetchSequence) {
      return
    }
    maps.value = result.items
    pageInfo.value = {
      total: result.total,
      totalPages: result.totalPages,
      scopeTotal: result.scopeTotal,
    }
    facets.value = result.facets ?? {}
    if (page.value > result.totalPages) {
      page.value = result.totalPages
    }
  } catch (error) {
    if (sequence === fetchSequence) {
      errorMessage.value = describeError(error)
    }
  } finally {
    if (sequence === fetchSequence) {
      listLoading.value = false
    }
  }
}

/** 筛选条件连点时稍等再请求，避免每个点击都打一次接口。 */
function scheduleFetch() {
  if (!filtersReady.value) {
    return
  }
  window.clearTimeout(fetchTimer)
  fetchTimer = window.setTimeout(() => {
    void fetchMaps()
  }, 80)
}

watch([scope, gate, difficulty, exitCat, exitForm, dungeonFilter, bossFilter], () => {
  page.value = 1
  scheduleSave()
  scheduleFetch()
})

watch(page, () => {
  scheduleFetch()
})

watch(pageSize, () => {
  page.value = 1
  scheduleFetch()
})

/**
 * 并行拉地图元信息（筛选项/统计）和本地设置：
 * 一起就绪并恢复筛选后再请求列表，保证用户看到卡片时筛选已经恢复完，
 * 不会出现「刚点完筛选又被配置加载覆盖」的竞态。
 */
async function loadEggMaps() {
  loading.value = true
  filtersReady.value = false
  errorMessage.value = ''
  page.value = 1
  try {
    const [metaInfo, saved] = await Promise.all([
      api.eggMapsMeta(),
      api.eggMapFilters().catch(() => null),
    ])
    meta.value = metaInfo
    lastViewed.value = window.localStorage.getItem(LAST_MAP_KEY) ?? ''
    if (saved) {
      restoreFilters(saved)
    }
    // 等 restoreFilters 触发的 watcher 跑完（此时 filtersReady 还是 false，不会发请求/写回）
    await nextTick()
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    filtersReady.value = true
    loading.value = false
  }
  if (!errorMessage.value) {
    await fetchMaps()
  }
}

/** 把保存的筛选条件恢复到各个 ref；非法值直接忽略，保留默认。 */
function restoreFilters(saved: Partial<EggMapFilters>) {
  if (saved.scope === 'all' || saved.scope === 'current' || saved.scope === 'historical') {
    scope.value = saved.scope
  }
  if (saved.gate === 'main' || saved.gate === 'sub') {
    gate.value = saved.gate
  }
  const difficultyValues = new Set((meta.value?.difficultyOptions ?? []).map((item) => item.value))
  if (typeof saved.difficulty === 'string' && difficultyValues.has(saved.difficulty)) {
    difficulty.value = saved.difficulty
  }
  const exitCatValues: EggMapFilters['exitCat'][] = ['', 'single', 'singleBlocked', 'double', 'quad']
  if (exitCatValues.includes(saved.exitCat as EggMapFilters['exitCat'])) {
    exitCat.value = saved.exitCat as EggMapFilters['exitCat']
  }
  const exitFormValues: Record<string, string[]> = {
    single: ['up', 'right', 'down', 'left'],
    singleBlocked: ['up', 'right', 'down', 'left'],
    double: ['up_down', 'left_right', 'up_left', 'up_right', 'down_left', 'down_right'],
    quad: [],
  }
  if (
    typeof saved.exitForm === 'string' &&
    exitFormValues[exitCat.value]?.includes(saved.exitForm)
  ) {
    exitForm.value = saved.exitForm
  }
  if (saved.dungeon === 'all' || saved.dungeon === 's1' || saved.dungeon === 's2') {
    dungeonFilter.value = saved.dungeon
  }
  if (saved.boss === 'all' || saved.boss === 'yes' || saved.boss === 'no') {
    bossFilter.value = saved.boss
  }
}

/** 筛选项变化后 200ms 再保存，避免连点产生一串请求。 */
function scheduleSave() {
  if (!filtersReady.value) {
    return
  }
  window.clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => {
    void api.saveEggMapFilters(filters.value).catch(() => {
      // 设置写入失败不影响地图使用
    })
  }, 200)
}

let detailSequence = 0
/** 打开全屏详情时再按 id 请求完整点位；顺手记住这次看的地图，列表里会标「上次查看」。 */
async function openMap(map: EggMapSummary) {
  lastViewed.value = map.id
  window.localStorage.setItem(LAST_MAP_KEY, map.id)
  const sequence = ++detailSequence
  detailError.value = ''
  detailMap.value = null
  detailLoading.value = true
  try {
    const full = await api.eggMap(map.id)
    if (sequence === detailSequence) {
      detailMap.value = full
    }
  } catch (error) {
    if (sequence === detailSequence) {
      detailError.value = describeError(error)
    }
  } finally {
    if (sequence === detailSequence) {
      detailLoading.value = false
    }
  }
}

function closeDetail() {
  detailSequence++
  detailMap.value = null
  detailError.value = ''
  detailLoading.value = false
}

/** 空结果时清空全部筛选，watch 会顺带把默认值写回设置并重新请求。 */
function resetFilters() {
  scope.value = 'all'
  gate.value = 'main'
  difficulty.value = ''
  exitCat.value = ''
  exitForm.value = ''
  dungeonFilter.value = 'all'
  bossFilter.value = 'all'
}

onMounted(() => {
  void loadEggMaps()
})

onBeforeUnmount(() => {
  window.clearTimeout(fetchTimer)
  if (saveTimer === undefined) {
    return
  }
  window.clearTimeout(saveTimer)
  void api.saveEggMapFilters(filters.value).catch(() => {
    // 离开页面时的最后一次保存，失败也不打扰用户
  })
})
</script>


<template>
  <div class="egg-page">
    <!-- 筛选条：纯展示组件，条件对象通过 v-model 双向绑定 -->
    <EggFilterBar
      v-if="meta"
      v-model="filters"
      :data="meta"
      :facets="facets"
      :matched-count="pageInfo.total"
      :total-count="pageInfo.scopeTotal"
    />

    <div v-if="loading" class="egg-state">
      <p class="egg-state-title">正在读取地图元信息与筛选条件……</p>
      <p class="egg-state-copy">数据来自后端 /api/egg-maps/meta 与 /api/settings/egg-map-filters</p>
    </div>

    <div v-else-if="errorMessage" class="egg-state egg-state-error">
      <p class="egg-state-title">地图数据加载失败</p>
      <p class="egg-state-copy">{{ errorMessage }}</p>
      <button type="button" class="egg-reset-button" @click="loadEggMaps">重试</button>
    </div>

    <template v-else>
      <div v-if="maps.length > 0" v-loading="listLoading" class="egg-grid">
        <!-- 单张地图卡片：缩略图取景、首领标识、门距状态都在组件内部处理 -->
        <EggMapCard
          v-for="map in maps"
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

      <!-- 分页信息条常驻：共 N 条 + 每页条数，页码按钮仅在多页时出现 -->
      <div class="egg-pager-bar">
        <span class="egg-pager-total">共 {{ pageInfo.total }} 条</span>
        <label class="egg-pager-size">
          每页
          <select v-model.number="pageSize" class="egg-pager-select" aria-label="每页条数">
            <option v-for="size in [9, 18, 36, 60]" :key="size" :value="size">{{ size }} 条</option>
          </select>
        </label>
        <div v-if="pageInfo.totalPages > 1" class="egg-pager" aria-label="地图分页">
          <button
            v-for="index in pageInfo.totalPages"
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
      </div>
    </template>

    <p v-if="meta" class="egg-source">
      数据源：{{ meta.source }} · 抽取日期 {{ meta.extractedAt }} · 当前轮换
      {{ meta.counts.currentMaps }} 张 / 历史 {{ meta.counts.historicalMaps }} 张
    </p>

    <!-- 全屏详情弹层单独拆成 EggMapDetail；只有打开时才按 id 请求完整点位 -->
    <EggMapDetail
      v-if="detailMap && meta"
      :map="detailMap"
      :categories="meta.categories"
      :initial-gate="filters.gate"
      @close="closeDetail"
    />

    <Teleport to="body">
      <div v-if="detailLoading || detailError" class="egg-detail-overlay egg-detail-gate">
        <div class="egg-state">
          <p v-if="detailLoading" class="egg-state-title">正在读取地图详情……</p>
          <template v-else>
            <p class="egg-state-title">地图详情加载失败</p>
            <p class="egg-state-copy">{{ detailError }}</p>
          </template>
          <button type="button" class="egg-reset-button" @click="closeDetail">返回列表</button>
        </div>
      </div>
    </Teleport>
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

.egg-detail-gate {
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(231, 239, 238, 0.96);
}

.egg-detail-gate .egg-state {
  width: min(420px, 100%);
  margin: 0;
  background: #ffffff;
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

.egg-pager-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 16px;
  margin-top: 18px;
  padding: 10px 14px;
  border-radius: 12px;
  border: 1px solid rgba(23, 63, 75, 0.14);
  background: rgba(255, 255, 255, 0.62);
}

.egg-pager-total {
  font-size: 13px;
  font-weight: 700;
  color: #1e4a55;
  white-space: nowrap;
}

.egg-pager-size {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: #48656d;
  white-space: nowrap;
}

.egg-pager-select {
  height: 30px;
  padding: 0 6px;
  border-radius: 8px;
  border: 1px solid rgba(23, 63, 75, 0.2);
  background: #ffffff;
  color: #1e4a55;
  font-size: 13px;
  font-weight: 600;
}

.egg-pager {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-left: auto;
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
