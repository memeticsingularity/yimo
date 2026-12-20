<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { AniimoAtlas } from '@/api/aniimo'
import { elementColor, elementSoftBg } from '@/utils/aniimo'

const props = defineProps<{
  modelValue: boolean
  atlas: AniimoAtlas
  focusElement?: string | null
}>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const selected = ref<string>(props.focusElement ?? props.atlas.typeChart.elements[0] ?? '火')
watch(
  () => [props.modelValue, props.focusElement],
  () => {
    if (props.modelValue) {
      selected.value = props.focusElement || props.atlas.typeChart.elements[0] || '火'
    }
  },
)

const summary = computed(() => {
  const row = props.atlas.typeChart.matrix[selected.value] ?? {}
  const strong = Object.entries(row).filter(([, v]) => v > 1).map(([k, v]) => ({ el: k, mult: v }))
  const weak = Object.entries(row).filter(([, v]) => v < 1).map(([k, v]) => ({ el: k, mult: v }))
  return { strong, weak }
})

function elIcon(name: string): string | null {
  return props.atlas.elements.find((e) => e.name === name)?.icon ?? null
}

function cellStyle(mult: number) {
  if (mult > 1) return { background: 'rgba(226, 97, 97, 0.18)', color: '#c43d3d', fontWeight: 700 }
  if (mult < 1) return { background: 'rgba(82, 157, 231, 0.14)', color: '#3a7ab5', fontWeight: 600 }
  return { background: 'var(--el-fill-color-lighter)', color: 'var(--el-text-color-secondary)' }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="伊莫属性克制表"
    width="760px"
    class="type-chart-dialog"
    append-to-body
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="tc-picker">
      <span class="tc-picker-label">选择攻击属性：</span>
      <button
        v-for="name in atlas.typeChart.elements"
        :key="name"
        type="button"
        class="tc-el-btn"
        :class="{ active: selected === name }"
        :style="{ '--el-c': elementColor(name, atlas.elements), '--el-bg': elementSoftBg(name, atlas.elements) }"
        @click="selected = name"
      >
        <img v-if="elIcon(name)" :src="elIcon(name)!" :alt="name" />
        {{ name }}
      </button>
    </div>

    <div class="tc-summary">
      <div class="tc-summary-row">
        <span class="tc-summary-tag strong">克制（×1.6）</span>
        <span v-if="!summary.strong.length" class="tc-none">无</span>
        <el-tag v-for="s in summary.strong" :key="s.el" size="small" type="danger" effect="light">
          {{ s.el }} ×{{ s.mult }}
        </el-tag>
      </div>
      <div class="tc-summary-row">
        <span class="tc-summary-tag weak">被抵抗（×0.625）</span>
        <span v-if="!summary.weak.length" class="tc-none">无</span>
        <el-tag v-for="s in summary.weak" :key="s.el" size="small" type="info" effect="light">
          {{ s.el }} ×{{ s.mult }}
        </el-tag>
      </div>
    </div>

    <div class="tc-table-wrap">
      <table class="tc-table">
        <thead>
          <tr>
            <th class="tc-corner">攻 ↓ / 守 →</th>
            <th
              v-for="el in atlas.typeChart.elements"
              :key="el"
              :class="{ colActive: selected === el }"
            >
              <span :style="{ color: elementColor(el, atlas.elements) }">{{ el }}</span>
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="atk in atlas.typeChart.elements" :key="atk" :class="{ rowActive: selected === atk }">
            <th class="tc-row-head" @click="selected = atk">
              <span :style="{ color: elementColor(atk, atlas.elements) }">{{ atk }}</span>
            </th>
            <td
              v-for="def in atlas.typeChart.elements"
              :key="def"
              class="tc-cell"
              :class="{ diagonal: atk === def }"
              :style="cellStyle(atlas.typeChart.matrix[atk]?.[def] ?? 1)"
            >
              {{ (atlas.typeChart.matrix[atk]?.[def] ?? 1).toFixed(3).replace(/0+$/, '').replace(/\.$/, '') }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p class="tc-note">行 = 使用的技能属性，列 = 目标伊莫属性；对角线为同属性抵抗（0.625×），数据核对于客户端 {{ atlas.source.clientConfigVersion }}。</p>
  </el-dialog>
</template>

<style scoped>
.tc-picker {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}
.tc-picker-label {
  font-size: 13px;
  color: var(--el-text-color-regular);
}
.tc-el-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 11px;
  border: 1px solid transparent;
  border-radius: 999px;
  background: var(--el-fill-color-light);
  color: var(--el-text-color-regular);
  font-size: 13px;
  cursor: pointer;
}
.tc-el-btn img {
  width: 17px;
  height: 17px;
  padding: 2px;
  box-sizing: border-box;
  border-radius: 50%;
  background: var(--el-c);
}
.tc-el-btn.active {
  border-color: var(--el-c);
  background-color: color-mix(in srgb, var(--el-c) 14%, transparent);
  color: var(--el-c);
  font-weight: 700;
}
.tc-summary {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px 14px;
  border-radius: 10px;
  background: var(--el-fill-color-lighter);
  margin-bottom: 14px;
}
.tc-summary-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  font-size: 13px;
}
.tc-summary-tag {
  min-width: 132px;
  font-weight: 700;
}
.tc-summary-tag.strong { color: #c43d3d; }
.tc-summary-tag.weak { color: #3a7ab5; }
.tc-none { color: var(--el-text-color-placeholder); }
.tc-table-wrap {
  overflow-x: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
}
.tc-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.tc-table th,
.tc-table td {
  padding: 7px 4px;
  text-align: center;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.tc-corner {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
}
.tc-row-head {
  cursor: pointer;
  background: var(--el-fill-color-lighter);
  font-size: 13px;
}
.tc-row-head:hover { background: var(--el-fill-color); }
.tc-cell.diagonal { box-shadow: inset 0 0 0 1px var(--el-border-color); }
.rowActive .tc-row-head { background: var(--el-color-primary-light-8); }
.colActive { background: var(--el-color-primary-light-8); }
.tc-note {
  margin: 10px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
</style>
