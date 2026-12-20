<script setup lang="ts">
import { computed } from 'vue'
import type { EggMap } from '@/api/types'
import {
  assetUrl,
  categoryIconUrl,
  difficultyBadge,
  directionArrow,
  gatePreviewStyle,
  mapImageUrl,
  type GateSide,
} from '@/utils/egg'

/**
 * 抢蛋地图结果卡片。
 *
 * 缩略图会按「初始位置」选中的门取景，门标固定在卡片中央；
 * 右上角有首领标识，右下角优先显示「上次查看」，其次历史状态、最后是门距；
 * 首领图左下角按当前视角门显示开局方向箭头与简短走法。
 */
const props = defineProps<{
  map: EggMap
  gate: GateSide
  lastViewed: string
}>()

const emit = defineEmits<{ open: [map: EggMap] }>()

const hasBoss = computed(() => props.map.points.some((point) => point.category === '首领'))
const bossRoute = computed(() => props.map.bossRoutes?.[props.gate])
const previewStyle = computed(() => gatePreviewStyle(props.map, props.gate))
const gateIcon = computed(() =>
  assetUrl(props.gate === 'main' ? 'egg/icons/main-gate.webp' : 'egg/icons/sub-gate.webp'),
)
const status = computed(() => {
  if (props.map.id === props.lastViewed) {
    return '上次查看'
  }
  if (props.map.status === 'out') {
    return '已退出轮换'
  }
  if (props.map.status === 'unlisted') {
    return '轮换待核对'
  }
  if (props.map.doorDistance) {
    return `${props.map.tide ? '潮汐 · ' : ''}门距 ${props.map.doorDistance} 米`
  }
  return ''
})
</script>

<template>
  <button
    type="button"
    class="egg-card"
    :aria-label="`地图${Number(map.id)}，${map.code}，${difficultyBadge(map)}${hasBoss ? '，有首领' : ''}，查看交互大图`"
    @click="emit('open', map)"
  >
    <span class="egg-card-art">
      <img
        class="egg-card-img"
        :src="mapImageUrl(map.image)"
        :alt="`地图 ${map.code} 缩略图`"
        :style="previewStyle"
        draggable="false"
      />
      <img class="egg-card-gate" :src="gateIcon" alt="" aria-hidden="true" />
    </span>
    <span class="egg-card-label">{{ map.code }} · {{ difficultyBadge(map) }}</span>
    <span v-if="hasBoss" class="egg-card-boss" title="本图有首领">
      <img :src="categoryIconUrl('首领')" alt="" aria-hidden="true" draggable="false" />
      首领
    </span>
    <span
      v-if="bossRoute"
      class="egg-card-route"
      :class="{ 'egg-card-route-near': bossRoute.closer }"
      :title="bossRoute.tip"
    >
      <span class="egg-card-route-arrow" aria-hidden="true">{{ directionArrow(bossRoute.entryDir) }}</span>
      <span>{{ bossRoute.shortTip }}</span>
      <span v-if="bossRoute.closer" class="egg-card-route-near-tag">近</span>
    </span>
    <span v-if="status" class="egg-card-chip">{{ status }}</span>
  </button>
</template>

<style scoped>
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

.egg-card-route {
  position: absolute;
  left: 10px;
  bottom: 10px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: calc(100% - 130px);
  padding: 5px 9px;
  border-radius: 8px;
  border: 1px solid rgba(255, 122, 110, 0.42);
  background: rgba(28, 8, 10, 0.84);
  color: #ffd4cf;
  font-size: 12px;
  font-weight: 700;
  line-height: 1.3;
  white-space: nowrap;
  backdrop-filter: blur(3px);
}

.egg-card-route-near {
  border-color: rgba(255, 150, 110, 0.72);
  background: rgba(62, 22, 18, 0.88);
}

.egg-card-route-arrow {
  font-size: 15px;
  font-weight: 900;
  line-height: 1;
}

.egg-card-route-near-tag {
  margin-left: 2px;
  padding: 0 4px;
  border-radius: 4px;
  background: rgba(255, 214, 170, 0.22);
  color: #ffe3c2;
  font-size: 10px;
  font-weight: 800;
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
</style>
