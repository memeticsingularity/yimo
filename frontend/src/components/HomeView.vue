<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError, api } from '@/api/client'
import type { AniimoAtlas } from '@/api/aniimo'
import type { EggMapData, Meta } from '@/api/types'

/** 首页：拉一次 meta + 伊莫图鉴 + 抢蛋数据，展示站点统计和各模块入口卡片。 */
const emit = defineEmits<{ navigate: [module: 'aniimo' | 'craft' | 'egg' | 'egg-map'] }>()

const meta = ref<Meta | null>(null)
const aniimo = ref<AniimoAtlas | null>(null)
const egg = ref<EggMapData | null>(null)
const loading = ref(true)
const errorMessage = ref('')

function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return error instanceof Error ? error.message : String(error)
}

onMounted(async () => {
  try {
    const [metaInfo, aniimoInfo, eggInfo] = await Promise.all([api.meta(), api.aniimo(), api.eggMaps()])
    meta.value = metaInfo
    aniimo.value = aniimoInfo
    egg.value = eggInfo
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
})

const eggMapCount = computed(() =>
  egg.value ? egg.value.current.length + egg.value.historical.length : null,
)
const eggPointCount = computed(() =>
  egg.value
    ? [...egg.value.current, ...egg.value.historical].reduce(
        (sum, map) => sum + (map.pointCount ?? map.points.length),
        0,
      )
    : null,
)

const stats = computed(() => [
  { label: '伊莫', value: aniimo.value?.stats.speciesCount ?? '—' },
  { label: '物品', value: meta.value?.itemCount ?? '—' },
  { label: '配方', value: meta.value?.recipeCount ?? '—' },
  { label: '工作站', value: meta.value?.stationCount ?? '—' },
  { label: '地图', value: eggMapCount.value ?? '—' },
  { label: '点位', value: eggPointCount.value ?? '—' },
])
</script>

<template>
  <div class="home-page">
    <section class="home-hero">
      <p class="home-kicker">Aniimo Wiki</p>
      <h1>伊莫 资料库</h1>
      <p class="home-subtitle">《伊莫》家园产物与抢蛋地图的本地资料库 · 数据来自本地 /api</p>
      <div class="home-stats">
        <div v-for="stat in stats" :key="stat.label" class="home-stat">
          <span class="home-stat-value">{{ stat.value }}</span>
          <span class="home-stat-label">{{ stat.label }}</span>
        </div>
      </div>
      <p v-if="loading" class="home-loading">正在加载数据……</p>
      <p v-else-if="errorMessage" class="home-error">数据加载失败：{{ errorMessage }}</p>
    </section>

    <section class="home-cards">
      <button type="button" class="home-card featured" @click="emit('navigate', 'aniimo')">
        <div class="home-card-head">
          <span class="home-card-icon" aria-hidden="true">🐾</span>
          <span class="home-card-kicker">ANIIMO DEX</span>
        </div>
        <h2>伊莫图鉴</h2>
        <p>多形态立绘、六维属性、技能特性、进化链与推荐装备，内置 9×9 属性克制表。</p>
        <p class="home-card-meta">
          {{ aniimo?.stats.speciesCount ?? '—' }} 只伊莫 · {{ aniimo?.stats.formCount ?? '—' }} 个形态 ·
          {{ aniimo?.stats.equipmentCount ?? '—' }} 件推荐装备
        </p>
        <span class="home-card-link">进入 →</span>
      </button>

      <button type="button" class="home-card" @click="emit('navigate', 'craft')">
        <div class="home-card-head">
          <span class="home-card-icon" aria-hidden="true">🧪</span>
          <span class="home-card-kicker">CRAFTING</span>
        </div>
        <h2>产物依赖图鉴</h2>
        <p>输入一个产物，只保留与它相关的配方、材料与合成顺序。</p>
        <p class="home-card-meta">
          {{ meta?.itemCount ?? '—' }} 物品 · {{ meta?.recipeCount ?? '—' }} 配方 ·
          {{ meta?.stationCount ?? '—' }} 工作站
        </p>
        <span class="home-card-link">进入 →</span>
      </button>

      <button type="button" class="home-card" @click="emit('navigate', 'egg')">
        <div class="home-card-head">
          <span class="home-card-icon" aria-hidden="true">🥚</span>
          <span class="home-card-kicker">EGG ATLAS</span>
        </div>
        <h2>抢蛋大作战</h2>
        <p>先认地图，再找蛋和金宝箱。按门、难度与相对方位筛选，查看点位与首领。</p>
        <p class="home-card-meta">
          {{ egg?.current.length ?? '—' }} 张当前轮换 · {{ egg?.historical.length ?? '—' }} 张历史 ·
          {{ eggPointCount ?? '—' }} 个点位
        </p>
        <span class="home-card-link">进入 →</span>
      </button>

      <button type="button" class="home-card" @click="emit('navigate', 'egg-map')">
        <div class="home-card-head">
          <span class="home-card-icon" aria-hidden="true">🗺️</span>
          <span class="home-card-kicker">MAP ATLAS</span>
        </div>
        <h2>抢蛋大作战 · 地图</h2>
        <p>不解释，直接查。只保留筛选与结果，点卡片看全屏大图和点位。</p>
        <p class="home-card-meta">
          {{ egg?.current.length ?? '—' }} 张当前轮换 · {{ egg?.historical.length ?? '—' }} 张历史
        </p>
        <span class="home-card-link">进入 →</span>
      </button>

      <div class="home-card home-card-info">
        <div class="home-card-head">
          <span class="home-card-icon" aria-hidden="true">🗂️</span>
          <span class="home-card-kicker">DATA SOURCE</span>
        </div>
        <h2>数据源</h2>
        <p>伊莫图鉴与抢蛋地图由 MuMu 模拟器内的千岛「伊莫图鉴」小程序导出，立绘、头像与图标均已本地化；合成数据来自本地维护的 JSON。</p>
        <p class="home-card-meta">仅用于个人研究与学习，资源版权归原厂商。</p>
      </div>
    </section>

    <p v-if="meta" class="home-source">
      当前数据版本 {{ meta.version }} · 最近更新 {{ meta.updatedAt ?? '—' }} ·
      {{ meta.dataSources.length }} 个数据文件
    </p>
  </div>
</template>

<style scoped>
.home-page {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.home-hero {
  padding: 26px 20px 6px;
  text-align: center;
}

.home-kicker {
  margin: 0 0 8px;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.2em;
  color: #b08a2f;
  text-transform: uppercase;
}

.home-hero h1 {
  margin: 0;
  font-size: clamp(30px, 4vw, 40px);
  font-weight: 800;
  letter-spacing: 0.04em;
  color: var(--el-text-color-primary);
}

.home-subtitle {
  max-width: 720px;
  margin: 10px auto 0;
  font-size: 14px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.home-stats {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 14px 36px;
  margin-top: 26px;
}

.home-stat {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
}

.home-stat-value {
  font-size: 27px;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
  color: #b08a2f;
}

.home-stat-label {
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.home-loading,
.home-error {
  margin: 14px 0 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.home-error {
  color: #d64545;
}

.home-cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 16px;
}

.home-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 20px 22px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 14px;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  font: inherit;
  text-align: left;
  box-shadow: 0 6px 18px rgba(20, 40, 60, 0.05);
  cursor: pointer;
  transition:
    transform 0.16s ease,
    border-color 0.16s ease,
    box-shadow 0.16s ease;
}

button.home-card:hover {
  transform: translateY(-2px);
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 12px 28px rgba(20, 40, 60, 0.1);
}

.home-card-info {
  cursor: default;
}

.home-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.home-card-icon {
  font-size: 22px;
}

.home-card-kicker {
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.14em;
  color: var(--el-text-color-secondary);
}

.home-card h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 800;
}

.home-card p {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}

.home-card .home-card-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.home-card-link {
  margin-top: auto;
  padding-top: 8px;
  font-size: 14px;
  font-weight: 700;
  color: #b08a2f;
}

.home-source {
  margin: 0;
  text-align: center;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

@media (max-width: 900px) {
  .home-cards {
    grid-template-columns: 1fr;
  }
}
</style>
