<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import type { EChartsCoreOption } from 'echarts/core'
import { GraphChart } from 'echarts/charts'
import { LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import type { GraphPayload } from '@/api/types'
import { categoryLabel } from '@/utils/labels'

echarts.use([GraphChart, TooltipComponent, LegendComponent, CanvasRenderer])

const props = withDefaults(
  defineProps<{ payload: GraphPayload | null; loading?: boolean; height?: number }>(),
  { loading: false, height: 420 },
)
const emit = defineEmits<{ (event: 'select', itemId: string): void }>()

const container = ref<HTMLDivElement | null>(null)
let chart: ReturnType<typeof echarts.init> | null = null
let observer: ResizeObserver | null = null

const palette = ['#5b8def', '#67c23a', '#f2a65a', '#9b6bff', '#e05c5c', '#3fb8af', '#c9a227', '#8a8f99']

function buildOption(payload: GraphPayload): EChartsCoreOption {
  const categories = Array.from(new Set(payload.nodes.map((node) => node.category)))
  const colors = new Map(categories.map((category, index) => [category, palette[index % palette.length]]))

  const degree = new Map<string, number>()
  for (const edge of payload.edges) {
    degree.set(edge.from, (degree.get(edge.from) ?? 0) + 1)
    degree.set(edge.to, (degree.get(edge.to) ?? 0) + 1)
  }

  return {
    tooltip: {
      formatter: (params: { dataType?: string; data?: { name?: string; value?: number } }) => {
        if (params.dataType === 'edge') {
          return '配方需求'
        }
        const name = params.data?.name ?? ''
        return params.data?.value != null ? `${name}<br/>层级 ${params.data.value}` : name
      },
    },
    legend: [
      {
        data: categories.map((category) => categoryLabel(category)),
        bottom: 0,
        textStyle: { fontSize: 11 },
      },
    ],
    series: [
      {
        type: 'graph',
        layout: 'force',
        roam: true,
        draggable: true,
        symbol: 'circle',
        edgeSymbol: ['none', 'arrow'],
        edgeSymbolSize: 6,
        categories: categories.map((category) => ({ name: categoryLabel(category) })),
        force: { repulsion: 260, edgeLength: 90, gravity: 0.08 },
        label: {
          show: true,
          position: 'right',
          fontSize: 11,
          formatter: (params: { data?: { name?: string } }) => params.data?.name ?? '',
        },
        lineStyle: { color: 'source', curveness: 0.08, opacity: 0.5, width: 1 },
        emphasis: { focus: 'adjacency', lineStyle: { width: 2 } },
        data: payload.nodes.map((node) => ({
          id: node.id,
          name: node.name,
          value: node.tier,
          category: categories.indexOf(node.category),
          symbolSize: 16 + Math.min(degree.get(node.id) ?? 0, 8) * 3,
          itemStyle: { color: colors.get(node.category) },
        })),
        links: payload.edges.map((edge) => ({
          source: edge.from,
          target: edge.to,
          value: edge.qty,
        })),
      },
    ],
  }
}

function render() {
  if (!chart || !props.payload) {
    return
  }
  chart.setOption(buildOption(props.payload), true)
}

onMounted(() => {
  if (!container.value) {
    return
  }
  chart = echarts.init(container.value)
  chart.on('click', (params: unknown) => {
    const event = params as { dataType?: string; data?: { id?: string } }
    if (event.dataType === 'node' && event.data?.id) {
      emit('select', event.data.id)
    }
  })
  observer = new ResizeObserver(() => chart?.resize())
  observer.observe(container.value)
  render()
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
  chart?.dispose()
  chart = null
})

watch(() => props.payload, render)
</script>

<template>
  <div class="graph-view" :style="{ height: `${height}px` }">
    <div ref="container" class="canvas" />
    <div v-if="loading" class="overlay">关系图加载中…</div>
    <div v-else-if="!payload || payload.nodes.length === 0" class="overlay">没有可展示的关系</div>
    <div v-else-if="payload.truncated" class="badge">节点过多，已截断</div>
  </div>
</template>

<style scoped>
.graph-view {
  position: relative;
  width: 100%;
}

.canvas {
  width: 100%;
  height: 100%;
}

.overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  background: color-mix(in srgb, var(--el-bg-color) 60%, transparent);
}

.badge {
  position: absolute;
  right: 8px;
  top: 8px;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 10px;
  background: var(--el-fill-color);
  color: var(--el-text-color-secondary);
}
</style>
