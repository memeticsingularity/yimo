<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError, api } from '@/api/client'
import type { EggMapData } from '@/api/types'
import { categoryIconUrl } from '@/utils/egg'

/**
 * 「抢蛋大作战」说明页：hero、进局提示、点位图例、用法步骤和地图入口。
 * 真正的筛选与结果在 EggAtlas（地图页），这里只负责解释玩法。
 */
const emit = defineEmits<{ navigate: [module: 'egg-map'] }>()

const data = ref<EggMapData | null>(null)
const loading = ref(true)
const errorMessage = ref('')

const LEGEND_NOTES: Record<string, string> = {
  正门: '当前视角的门，缩略图中央的发光门标就是它',
  副门: '另一扇门，可按它相对正门的方位筛选',
  蛋巢: '候选巢位，单局可能出现',
  钥匙房: '蓝 / 紫 / 金钥匙房，可能出蛋巢',
  宝箱: '绿 / 蓝 / 紫 / 金品质，默认只显示金；边框白色=地面、橙色=楼上',
  限时挑战: '候选挑战位置，以本局为准',
  传送入口: '入口与出口分布在不同区域',
  传送出口: '也是限时挑战候选位置',
  首领: '有首领的地图在卡片右上角标「首领」',
}

function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return error instanceof Error ? error.message : String(error)
}

onMounted(async () => {
  try {
    data.value = await api.eggMaps()
  } catch (error) {
    errorMessage.value = describeError(error)
  } finally {
    loading.value = false
  }
})

const currentLabel = computed(
  () => data.value?.difficultyOptions.filter((item) => item.value).map((item) => item.label) ?? [],
)
const legend = computed(() =>
  (data.value?.categories ?? []).map((category) => ({
    ...category,
    note: LEGEND_NOTES[category.name] ?? '',
  })),
)
const totalPoints = computed(() =>
  data.value
    ? [...data.value.current, ...data.value.historical].reduce(
        (sum, map) => sum + (map.pointCount ?? map.points.length),
        0,
      )
  : null,
)
const s2Count = computed(() => data.value?.current.filter((map) => map.tide).length ?? null)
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

    <div class="egg-guide-grid">
      <section class="egg-guide-panel">
        <p class="egg-guide-kicker">图例</p>
        <h3>地图上都有什么</h3>
        <ul class="egg-legend">
          <li v-for="item in legend" :key="item.name">
            <img :src="categoryIconUrl(item.name)" alt="" aria-hidden="true" draggable="false" />
            <div>
              <strong>{{ item.name }}</strong>
              <span>{{ item.note }}</span>
            </div>
          </li>
        </ul>
        <p v-if="loading" class="egg-guide-hint">正在加载图例……</p>
        <p v-else-if="errorMessage" class="egg-guide-hint">数据加载失败：{{ errorMessage }}</p>
      </section>

      <section class="egg-guide-panel">
        <p class="egg-guide-kicker">用法</p>
        <h3>怎么用地图</h3>
        <ol class="egg-steps">
          <li>进入「抢蛋大作战 · 地图」，筛选条先用 <b>ALL / 当前 / 历史</b> 选范围。</li>
          <li>确认游戏里看到的是正门还是副门，在「初始位置」选择。</li>
          <li>再按难度、另一扇门的相对方位筛选；缩略图中央的门标就是当前视角。</li>
          <li>
            点卡片打开全屏大图：默认只显示金品质宝箱，可切换品质、楼层和点位图层，也能查看旧版点位并标记完成。
          </li>
        </ol>
        <button type="button" class="egg-cta" @click="emit('navigate', 'egg-map')">打开抢蛋地图 →</button>
        <p class="egg-guide-stats">
          当前轮换 {{ data?.current.length ?? '—' }} 张 · 历史 {{ data?.historical.length ?? '—' }} 张 · 共
          {{ totalPoints ?? '—' }} 个点位
        </p>
        <p class="egg-guide-note">
          失落地宫：S1 没有名字；S2 赛季新增的地图叫「晶矿洞」，就是带潮汐标记的
          {{ s2Count ?? '—' }} 张图（筛选条里用 S2 表示）。
        </p>
      </section>
    </div>

    <p v-if="data" class="egg-source">
      数据源：{{ data.source }} · 抽取日期 {{ data.extractedAt }}
    </p>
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
  background: linear-gradient(120deg, #123b47 0%, #1a4d59 58%, #164550 100%);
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

.egg-guide-grid {
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  gap: 16px;
  margin-top: 16px;
}

.egg-guide-panel {
  padding: 18px 20px 20px;
  border: 1px solid var(--egg-line);
  border-radius: 16px;
  background: #ffffff;
  box-shadow: 0 6px 18px rgba(20, 55, 64, 0.06);
}

.egg-guide-kicker {
  margin: 0 0 3px;
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.16em;
  color: #b08a2f;
}

.egg-guide-panel h3 {
  margin: 0;
  font-size: 20px;
  font-weight: 800;
  color: #143a45;
}

.egg-legend {
  margin: 14px 0 0;
  padding: 0;
  list-style: none;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 16px;
}

.egg-legend li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
}

.egg-legend img {
  flex: 0 0 auto;
  width: 26px;
  height: 26px;
  object-fit: contain;
}

.egg-legend strong {
  display: block;
  font-size: 14px;
  color: #173f4b;
}

.egg-legend span {
  display: block;
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.5;
  color: #5d7a82;
}

.egg-steps {
  margin: 14px 0 18px;
  padding-left: 20px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 14px;
  line-height: 1.65;
  color: #31535d;
}

.egg-steps b {
  color: #173f4b;
}

.egg-cta {
  padding: 11px 18px;
  border: 0;
  border-radius: 12px;
  background: var(--egg-gold);
  color: var(--egg-gold-ink);
  font-size: 15px;
  font-weight: 800;
  cursor: pointer;
  box-shadow: 0 8px 18px rgba(180, 143, 46, 0.25);
}

.egg-cta:hover {
  filter: brightness(1.04);
}

.egg-guide-stats,
.egg-guide-hint,
.egg-guide-note {
  margin: 10px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: #5d7a82;
}

.egg-source {
  margin: 18px 4px 0;
  font-size: 12px;
  line-height: 1.6;
  color: rgba(23, 63, 75, 0.6);
}

@media (max-width: 900px) {
  .egg-guide-grid {
    grid-template-columns: 1fr;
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

  .egg-legend {
    grid-template-columns: 1fr;
  }
}
</style>
