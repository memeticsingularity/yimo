<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { ApiError, api } from '@/api/client'
import type { GraphPayload, ItemSummary, Meta, PlanResult } from '@/api/types'
import AniimoAtlas from '@/components/AniimoAtlas.vue'
import CraftTree from '@/components/CraftTree.vue'
import EggAtlas from '@/components/EggAtlas.vue'
import EggGuide from '@/components/EggGuide.vue'
import GraphView from '@/components/GraphView.vue'
import HomeView from '@/components/HomeView.vue'
import MaterialTable from '@/components/MaterialTable.vue'
import StationPanel from '@/components/StationPanel.vue'
import StepTimeline from '@/components/StepTimeline.vue'
import StockEditor from '@/components/StockEditor.vue'
import RequirementsPanel from '@/components/RequirementsPanel.vue'
import { categoryLabel, formatSeconds, sourceLabel, sourceTagType } from '@/utils/labels'

/** 顶层页面 key：首页 / 伊莫图鉴 / 产物依赖图鉴 / 抢蛋说明 / 抢蛋地图。hash、顶部导航和 tab 条共用这份定义。 */
type ModuleKey = 'home' | 'aniimo' | 'craft' | 'egg' | 'egg-map'

/** key -> 显示名、图标、hash、document.title；改路由只需要改这里。 */
const MODULE_META: Record<ModuleKey, { label: string; icon: string; hash: string; title: string }> = {
  home: { label: '首页', icon: '🏠', hash: '#/home', title: '伊莫 · 资料库' },
  aniimo: { label: '伊莫图鉴', icon: '🐾', hash: '#/aniimo', title: '伊莫 · 伊莫图鉴' },
  craft: { label: '产物依赖图鉴', icon: '🧪', hash: '#/craft', title: '伊莫 · 产物依赖图鉴' },
  egg: { label: '抢蛋大作战', icon: '🥚', hash: '#/egg', title: '伊莫 · 抢蛋大作战' },
  'egg-map': { label: '抢蛋大作战 · 地图', icon: '🗺️', hash: '#/egg-map', title: '伊莫 · 抢蛋大作战 · 地图' },
}
const MODULE_ORDER: ModuleKey[] = ['home', 'aniimo', 'craft', 'egg', 'egg-map']
const navItems = MODULE_ORDER.map((key) => ({ key, ...MODULE_META[key] }))

const OPEN_TABS_KEY = 'yimo:open-tabs'

/** 已打开页面的 tab 存在 localStorage，首页永远保留；未知/损坏的值会被过滤掉。 */
function loadOpenTabs(): ModuleKey[] {
  try {
    const raw: unknown = JSON.parse(window.localStorage.getItem(OPEN_TABS_KEY) ?? '["home"]')
    if (Array.isArray(raw)) {
      const tabs = raw.filter(
        (item): item is ModuleKey =>
          item === 'home' || item === 'aniimo' || item === 'craft' || item === 'egg' || item === 'egg-map',
      )
      if (!tabs.includes('home')) {
        tabs.unshift('home')
      }
      return [...new Set(tabs)]
    }
  } catch {
    // localStorage 不可用或内容损坏时只保留首页
  }
  return ['home']
}

const activeModule = ref<ModuleKey>('home')
const openTabs = ref<ModuleKey[]>(loadOpenTabs())
const meta = ref<Meta | null>(null)
const selectedId = ref('')
const quantity = ref(1)
const includeStations = ref(true)
const maxDepth = ref(16)
const owned = ref<Record<string, number>>({})

const plan = ref<PlanResult | null>(null)
const graphPayload = ref<GraphPayload | null>(null)
const overviewPayload = ref<GraphPayload | null>(null)
const catalogue = ref<ItemSummary[]>([])
const searchOptions = ref<ItemSummary[]>([])

const loading = ref(false)
const graphLoading = ref(false)
const searchLoading = ref(false)
const activeTab = ref('materials')
const dark = ref(false)
const errorMessage = ref('')
const catalogueFilter = ref('')

/** 把 location.hash 解析成页面 key，兼容旧链接 #egg / #craft 和带斜杠的 #/egg / #/egg-map。 */
function moduleFromHash(): ModuleKey {
  const hash = window.location.hash.replace(/^#\/?/, '')
  if (hash === 'egg') {
    return 'egg'
  }
  if (hash === 'egg-map') {
    return 'egg-map'
  }
  if (hash === 'craft') {
    return 'craft'
  }
  if (hash === 'aniimo' || hash.startsWith('aniimo/')) {
    return 'aniimo'
  }
  return 'home'
}

function saveOpenTabs() {
  try {
    window.localStorage.setItem(OPEN_TABS_KEY, JSON.stringify(openTabs.value))
  } catch {
    // 忽略隐私模式等场景下的写入失败
  }
}

/** 浏览器前进/后退或手动改 hash 时，同步当前页面并补开 tab。 */
function applyHash() {
  const module = moduleFromHash()
  activeModule.value = module
  if (!openTabs.value.includes(module)) {
    openTabs.value = [...openTabs.value, module]
  }
  document.title = MODULE_META[module].title
}

/** 顶部导航 / 首页卡片 / tab 点击统一走这里：开 tab、切页面、写 hash。 */
function switchModule(module: ModuleKey) {
  if (!openTabs.value.includes(module)) {
    openTabs.value = [...openTabs.value, module]
  }
  activeModule.value = module
  const target = MODULE_META[module].hash
  if (window.location.hash !== target) {
    window.location.hash = target
  } else {
    applyHash()
  }
}

/** 关闭 tab；关的是当前页时回退到最后一个 tab（首页不可关闭）。 */
function closeTab(module: ModuleKey) {
  if (module === 'home') {
    return
  }
  openTabs.value = openTabs.value.filter((item) => item !== module)
  if (activeModule.value === module) {
    switchModule(openTabs.value[openTabs.value.length - 1] ?? 'home')
  }
}

watch(openTabs, saveOpenTabs, { deep: true })

const filteredCatalogue = computed(() => {
  const keyword = catalogueFilter.value.trim().toLowerCase()
  const list = keyword
    ? catalogue.value.filter((item) =>
        `${item.name} ${item.englishName ?? ''} ${item.id}`.toLowerCase().includes(keyword),
      )
    : catalogue.value
  return list
})

function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return error instanceof Error ? error.message : String(error)
}

function applyDark(value: boolean) {
  document.documentElement.classList.toggle('dark', value)
  window.localStorage.setItem('yimo-dark', value ? '1' : '0')
}

async function bootstrap() {
  loading.value = true
  try {
    const [metaInfo, items, overview] = await Promise.all([
      api.meta(),
      api.items({ limit: 300 }),
      api.graph({ depth: 3, direction: 'down' }),
    ])
    meta.value = metaInfo
    catalogue.value = items.items
    searchOptions.value = items.items.slice(0, 40)
    overviewPayload.value = overview
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
}

async function searchItems(keyword: string) {
  searchLoading.value = true
  try {
    const result = await api.items({ keyword, limit: 40 })
    searchOptions.value = result.items
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    searchLoading.value = false
  }
}

async function loadPlan() {
  if (!selectedId.value) {
    plan.value = null
    return
  }
  loading.value = true
  errorMessage.value = ''
  try {
    plan.value = await api.plan({
      targetId: selectedId.value,
      quantity: quantity.value,
      owned: owned.value,
      maxDepth: maxDepth.value,
      includeStations: includeStations.value,
    })
  } catch (error) {
    plan.value = null
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
}

async function loadGraph() {
  if (!selectedId.value) {
    graphPayload.value = null
    return
  }
  graphLoading.value = true
  try {
    graphPayload.value = await api.graph({ rootId: selectedId.value, depth: 3, direction: 'both' })
  } catch (error) {
    graphPayload.value = null
    errorMessage.value = describeError(error)
  } finally {
    graphLoading.value = false
  }
}

async function reloadData() {
  try {
    const fresh = await api.reload()
    meta.value = fresh
    ElMessage.success(`数据已重载：${fresh.itemCount} 个物品 / ${fresh.recipeCount} 条配方`)
    await Promise.all([loadPlan(), loadGraph()])
  } catch (error) {
    ElMessage.error(describeError(error))
  }
}

function selectItem(itemId: string) {
  if (!itemId) {
    return
  }
  if (itemId === selectedId.value) {
    void loadPlan()
    return
  }
  selectedId.value = itemId
}

watch([selectedId, quantity, includeStations, maxDepth, owned], () => {
  void loadPlan()
  void loadGraph()
})

onMounted(async () => {
  applyHash()
  window.addEventListener('hashchange', applyHash)
  dark.value = window.localStorage.getItem('yimo-dark') === '1'
  applyDark(dark.value)
  await bootstrap()
  if (catalogue.value.length > 0) {
    selectedId.value = catalogue.value[catalogue.value.length - 1]!.id
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('hashchange', applyHash)
})

watch(dark, (value) => applyDark(value))
</script>

<template>
  <div class="site-shell">
    <div class="site-top">
    <header class="site-header">
      <div class="site-header-inner">
        <button type="button" class="site-brand" @click="switchModule('home')">
          <span class="logo" aria-hidden="true">🥚</span>
          <span class="site-brand-copy">
            <span class="site-brand-title">伊莫 资料库</span>
            <span class="site-brand-sub">Aniimo Wiki</span>
          </span>
        </button>

        <nav class="site-nav" aria-label="站点导航">
          <button
            v-for="item in navItems"
            :key="item.key"
            type="button"
            class="site-nav-tab"
            :class="{ 'site-nav-tab-active': activeModule === item.key }"
            :aria-current="activeModule === item.key ? 'page' : undefined"
            @click="switchModule(item.key)"
          >
            <span aria-hidden="true">{{ item.icon }}</span>
            {{ item.label }}
          </button>
        </nav>

        <div class="header-actions">
          <el-tag v-if="activeModule === 'craft' && meta" size="small" type="info" effect="plain">
            {{ meta.version }} · {{ meta.itemCount }} 物品 / {{ meta.recipeCount }} 配方
          </el-tag>
          <el-button v-if="activeModule === 'craft'" size="small" :icon="Refresh" @click="reloadData">
            重载数据
          </el-button>
          <el-switch v-model="dark" active-text="深色" />
        </div>
      </div>
    </header>

    <div class="tab-strip" role="tablist" aria-label="已打开的页面">
      <div class="tab-strip-inner">
        <div
          v-for="tab in openTabs"
          :key="tab"
          class="page-tab"
          :class="{ 'page-tab-active': activeModule === tab }"
        >
          <button
            type="button"
            class="page-tab-main"
            role="tab"
            :aria-selected="activeModule === tab"
            @click="switchModule(tab)"
          >
            <span aria-hidden="true">{{ MODULE_META[tab].icon }}</span>
            {{ MODULE_META[tab].label }}
          </button>
          <button
            v-if="tab !== 'home'"
            type="button"
            class="page-tab-close"
            :aria-label="`关闭${MODULE_META[tab].label}`"
            @click="closeTab(tab)"
          >
            ×
          </button>
        </div>
      </div>
    </div>
    </div>

    <main class="app-shell">
      <HomeView v-if="activeModule === 'home'" @navigate="switchModule" />

      <template v-else-if="activeModule === 'craft'">
        <div class="page-heading">
          <span class="page-heading-icon" aria-hidden="true">🧪</span>
          <div>
            <h1>产物依赖图鉴</h1>
            <p>输入一个产物，只保留与它相关的配方、材料与合成顺序。</p>
          </div>
        </div>
    <section class="query-bar">
      <el-select
        v-model="selectedId"
        class="target-select"
        filterable
        remote
        clearable
        :remote-method="searchItems"
        :loading="searchLoading"
        placeholder="搜索产物或材料，例如 香晶 / 木板 / 蜂蜜"
      >
        <el-option v-for="option in searchOptions" :key="option.id" :label="option.name" :value="option.id">
          <span class="option-row">
            <span>{{ option.icon }} {{ option.name }}</span>
            <span class="option-meta">{{ categoryLabel(option.category) }} · {{ sourceLabel(option.source) }}</span>
          </span>
        </el-option>
      </el-select>

      <label class="field">
        <span>需要</span>
        <el-input-number v-model="quantity" :min="1" :max="9999" size="small" controls-position="right" />
        <span>个</span>
      </label>

      <label class="field">
        <span>展开深度</span>
        <el-input-number v-model="maxDepth" :min="1" :max="32" size="small" controls-position="right" />
      </label>

      <el-switch v-model="includeStations" active-text="含工作站成本" />

      <el-popover placement="bottom-end" :width="380" trigger="click">
        <template #reference>
          <el-button size="small" plain>
            已有库存<span v-if="Object.keys(owned).length > 0" class="owned-dot">
              {{ Object.keys(owned).length }}</span>
          </el-button>
        </template>
        <StockEditor v-model:owned="owned" :lines="plan?.rawMaterials ?? []" />
      </el-popover>
    </section>

    <el-alert v-if="errorMessage" class="alert" type="error" :title="errorMessage" show-icon :closable="false" />

    <el-alert
      v-if="plan && plan.warnings.length > 0"
      class="alert"
      type="warning"
      :title="`数据提示（${plan.warnings.length}）`"
      show-icon
      :closable="false"
    >
      <ul class="warnings">
        <li v-for="warning in plan.warnings" :key="warning">{{ warning }}</li>
      </ul>
    </el-alert>

    <template v-if="plan">
      <section class="stats">
        <div class="stat">
          <span class="stat-value">{{ plan.targetIcon }} {{ plan.targetName }}</span>
          <span class="stat-label">目标 ×{{ plan.quantity }}</span>
        </div>
        <div class="stat">
          <span class="stat-value">{{ plan.totalCraftRuns }}</span>
          <span class="stat-label">合成次数</span>
        </div>
        <div class="stat">
          <span class="stat-value">{{ plan.rawMaterials.length }}</span>
          <span class="stat-label">基础材料种类</span>
        </div>
        <div class="stat">
          <span class="stat-value">{{ formatSeconds(plan.totalSeconds) }}</span>
          <span class="stat-label">预计耗时</span>
        </div>
        <div class="stat">
          <span class="stat-value">{{ plan.stations.length }}</span>
          <span class="stat-label">涉及工作站</span>
        </div>
      </section>

      <section class="workspace">
        <el-card class="panel panel-tree" shadow="never">
          <template #header>
            <div class="panel-header">
              <span>依赖树</span>
              <span class="panel-hint">点名字可以跳转到那个物品</span>
            </div>
          </template>
          <div v-loading="loading" class="tree-body">
            <CraftTree :node="plan.tree" :depth="0" @select="selectItem" />
          </div>
        </el-card>

        <el-card class="panel panel-detail" shadow="never">
          <el-tabs v-model="activeTab">
            <el-tab-pane label="材料清单" name="materials">
              <MaterialTable :lines="plan.rawMaterials" @select="selectItem" />
            </el-tab-pane>
            <el-tab-pane label="合成步骤" name="steps">
              <StepTimeline :steps="plan.steps" />
            </el-tab-pane>
            <el-tab-pane label="工作站" name="stations">
              <StationPanel
                :stations="plan.stations"
                :requirements="plan.stationRequirements"
                @select="selectItem"
              />
            </el-tab-pane>
            <el-tab-pane label="条件追溯" name="requirements">
              <RequirementsPanel :item-id="selectedId" @select="selectItem" />
            </el-tab-pane>
            <el-tab-pane label="关系图" name="graph">
              <GraphView :payload="graphPayload" :loading="graphLoading" :height="440" @select="selectItem" />
            </el-tab-pane>
          </el-tabs>
        </el-card>
      </section>
    </template>

    <section v-else class="landing">
      <el-card shadow="never" class="panel">
        <template #header>
          <div class="panel-header">
            <span>全量关系图</span>
            <span class="panel-hint">先在上面选一个产物，就只剩跟它相关的部分</span>
          </div>
        </template>
        <GraphView :payload="overviewPayload" :loading="loading" :height="380" @select="selectItem" />
      </el-card>

      <el-card shadow="never" class="panel">
        <template #header>
          <div class="panel-header">
            <span>全部物品（{{ meta?.itemCount ?? catalogue.length }}）</span>
            <el-input v-model="catalogueFilter" size="small" placeholder="过滤" class="catalogue-filter" />
          </div>
        </template>
        <el-table :data="filteredCatalogue" size="small" max-height="320" stripe @row-click="(row: ItemSummary) => selectItem(row.id)">
          <el-table-column label="物品" min-width="160">
            <template #default="{ row }">
              <span>{{ row.icon }} {{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column label="分类" width="100">
            <template #default="{ row }">
              {{ categoryLabel(row.category) }}
            </template>
          </el-table-column>
          <el-table-column label="获取" width="90">
            <template #default="{ row }">
              <el-tag size="small" effect="plain" :type="sourceTagType(row.source)">{{ sourceLabel(row.source) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="层级" width="70" align="right">
            <template #default="{ row }">T{{ row.tier }}</template>
          </el-table-column>
        </el-table>
      </el-card>
    </section>

    <footer class="app-footer">
      <span v-if="meta">数据文件：{{ meta.dataSources.join('、') }}</span>
      <span v-if="meta && meta.warnings.length > 0" class="footer-warn">数据告警 {{ meta.warnings.length }} 条</span>
    </footer>
    </template>

    <AniimoAtlas v-else-if="activeModule === 'aniimo'" />

    <EggGuide v-else-if="activeModule === 'egg'" @navigate="switchModule" />

    <EggAtlas v-else />
    </main>
  </div>
</template>

<style scoped>
.site-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.site-top {
  position: sticky;
  top: 0;
  z-index: 100;
  background: var(--el-bg-color);
}

.site-header {
  background: var(--el-bg-color);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.site-header-inner {
  max-width: 1400px;
  min-height: 58px;
  margin: 0 auto;
  padding: 0 24px;
  display: flex;
  align-items: center;
  gap: 26px;
}

.site-brand {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.logo {
  font-size: 26px;
  line-height: 1;
}

.site-brand-copy {
  display: flex;
  flex-direction: column;
  line-height: 1.15;
}

.site-brand-title {
  font-size: 17px;
  font-weight: 800;
  letter-spacing: 0.02em;
  color: var(--el-text-color-primary);
}

.site-brand-sub {
  font-size: 10px;
  letter-spacing: 0.16em;
  color: var(--el-text-color-secondary);
  text-transform: uppercase;
}

.site-nav {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  padding: 8px 0;
}

.site-nav-tab {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 8px 13px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--el-text-color-regular);
  font-size: 14px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.site-nav-tab:hover {
  background: var(--el-fill-color);
}

.site-nav-tab-active {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-weight: 700;
}

.header-actions {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 10px;
}

.tab-strip {
  background: var(--el-bg-color);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.tab-strip-inner {
  max-width: 1400px;
  margin: 0 auto;
  padding: 6px 24px 0;
  display: flex;
  align-items: flex-end;
  gap: 6px;
  overflow-x: auto;
}

.page-tab {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  border: 1px solid transparent;
  border-bottom: 0;
  border-radius: 8px 8px 0 0;
  background: transparent;
  color: var(--el-text-color-regular);
}

.page-tab-active {
  background: var(--el-fill-color-light);
  border-color: var(--el-border-color-lighter);
  color: var(--el-text-color-primary);
}

.page-tab-main {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 7px 8px 7px 12px;
  border: 0;
  background: transparent;
  color: inherit;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
}

.page-tab-close {
  width: 24px;
  height: 24px;
  margin: 0 4px 0 -4px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--el-text-color-secondary);
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
}

.page-tab-close:hover {
  background: var(--el-fill-color-dark);
  color: var(--el-text-color-primary);
}

.app-shell {
  width: 100%;
  max-width: 1400px;
  margin: 0 auto;
  padding: 18px 24px 40px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-heading {
  display: flex;
  align-items: center;
  gap: 12px;
}

.page-heading-icon {
  font-size: 26px;
}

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

@media (max-width: 900px) {
  .site-header-inner {
    flex-wrap: wrap;
    gap: 4px 14px;
    padding: 8px 16px 0;
  }

  .site-nav {
    order: 3;
    width: 100%;
    padding: 0 0 6px;
  }

  .tab-strip-inner {
    padding: 6px 16px 0;
  }

  .app-shell {
    padding: 14px 14px 32px;
  }
}

.query-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background: var(--el-bg-color);
}

.target-select {
  width: 320px;
}

.option-row {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}

.option-meta {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.field {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.owned-dot {
  margin-left: 4px;
  font-size: 11px;
  color: var(--el-color-primary);
}

.alert {
  margin: 0;
}

.warnings {
  margin: 4px 0 0;
  padding-left: 18px;
  font-size: 12px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 14px;
  border-radius: 10px;
  border: 1px solid var(--el-border-color-lighter);
  background: var(--el-fill-color-lighter);
}

.stat-value {
  font-size: 15px;
  font-weight: 650;
}

.stat-label {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.workspace,
.landing {
  display: grid;
  grid-template-columns: minmax(340px, 1fr) minmax(420px, 1.35fr);
  gap: 16px;
  align-items: start;
}

.landing {
  grid-template-columns: 1fr;
}

.panel {
  border-radius: 10px;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 13px;
  font-weight: 600;
}

.panel-hint {
  font-size: 11px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.tree-body {
  max-height: 560px;
  overflow: auto;
}

.catalogue-filter {
  width: 160px;
}

.app-footer {
  display: flex;
  gap: 14px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.footer-warn {
  color: var(--el-color-warning);
}

@media (max-width: 900px) {
  .workspace {
    grid-template-columns: 1fr;
  }

  .target-select {
    width: 100%;
  }
}
</style>
