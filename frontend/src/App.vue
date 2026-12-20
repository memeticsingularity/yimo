<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { ApiError, api } from '@/api/client'
import type { GraphPayload, ItemSummary, Meta, PlanResult } from '@/api/types'
import CraftTree from '@/components/CraftTree.vue'
import EggAtlas from '@/components/EggAtlas.vue'
import GraphView from '@/components/GraphView.vue'
import MaterialTable from '@/components/MaterialTable.vue'
import StationPanel from '@/components/StationPanel.vue'
import StepTimeline from '@/components/StepTimeline.vue'
import StockEditor from '@/components/StockEditor.vue'
import RequirementsPanel from '@/components/RequirementsPanel.vue'
import { categoryLabel, formatSeconds, sourceLabel, sourceTagType } from '@/utils/labels'

type ModuleKey = 'craft' | 'egg'

const activeModule = ref<ModuleKey>('craft')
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

const moduleLogo = computed(() => (activeModule.value === 'egg' ? '🥚' : '🕯️'))
const moduleTitle = computed(() => (activeModule.value === 'egg' ? '伊莫 · 抢蛋大作战' : '伊莫 · 产物依赖图鉴'))
const moduleSubtitle = computed(() =>
  activeModule.value === 'egg'
    ? '先认地图，再找蛋和金宝箱'
    : '输入一个产物，只保留与它相关的配方、材料与合成顺序',
)

function applyHash() {
  activeModule.value = window.location.hash === '#egg' ? 'egg' : 'craft'
  document.title = activeModule.value === 'egg' ? '伊莫 · 抢蛋大作战' : '伊莫 · 产物依赖图鉴'
}

function switchModule(module: ModuleKey) {
  const target = module === 'egg' ? '#egg' : '#craft'
  activeModule.value = module
  if (window.location.hash !== target) {
    window.location.hash = target
  } else {
    applyHash()
  }
}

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
  <div class="app-shell">
    <header class="app-header">
      <div class="brand">
        <span class="logo">{{ moduleLogo }}</span>
        <div>
          <h1>{{ moduleTitle }}</h1>
          <p class="subtitle">{{ moduleSubtitle }}</p>
        </div>
      </div>
      <div class="header-actions">
        <el-tag v-if="activeModule === 'craft' && meta" size="small" type="info" effect="plain">
          {{ meta.version }} · {{ meta.itemCount }} 物品 / {{ meta.recipeCount }} 配方
        </el-tag>
        <el-button v-if="activeModule === 'craft'" size="small" :icon="Refresh" @click="reloadData">
          重载数据
        </el-button>
        <el-switch v-model="dark" active-text="深色" />
      </div>
    </header>

    <nav class="module-nav" aria-label="站点模块">
      <button
        type="button"
        class="module-tab"
        :class="{ 'module-tab-active': activeModule === 'craft' }"
        :aria-pressed="activeModule === 'craft'"
        @click="switchModule('craft')"
      >
        🧪 产物依赖图鉴
      </button>
      <button
        type="button"
        class="module-tab"
        :class="{ 'module-tab-active': activeModule === 'egg' }"
        :aria-pressed="activeModule === 'egg'"
        @click="switchModule('egg')"
      >
        🥚 抢蛋大作战
      </button>
    </nav>

    <template v-if="activeModule === 'craft'">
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

    <EggAtlas v-else />
  </div>
</template>

<style scoped>
.app-shell {
  max-width: 1400px;
  margin: 0 auto;
  padding: 20px 24px 40px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.app-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.brand {
  display: flex;
  gap: 12px;
  align-items: center;
}

.logo {
  font-size: 30px;
}

h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: 0.3px;
}

.subtitle {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.module-nav {
  display: flex;
  gap: 8px;
  padding: 5px;
  align-self: flex-start;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 12px;
  background: var(--el-fill-color-lighter);
}

.module-tab {
  padding: 8px 16px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--el-text-color-regular);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    box-shadow 0.15s ease;
}

.module-tab:hover {
  background: var(--el-fill-color);
}

.module-tab-active {
  background: var(--el-bg-color);
  color: var(--el-color-primary);
  box-shadow: 0 2px 8px rgba(20, 40, 60, 0.1);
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
