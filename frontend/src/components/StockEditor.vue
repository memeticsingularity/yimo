<script setup lang="ts">
import type { MaterialLine } from '@/api/types'

const props = defineProps<{ lines: MaterialLine[]; owned: Record<string, number> }>()
const emit = defineEmits<{ (event: 'update:owned', value: Record<string, number>): void }>()

function setQty(itemId: string, value: number | undefined | null) {
  const next: Record<string, number> = { ...props.owned }
  const qty = Math.max(0, Math.floor(Number(value ?? 0)))
  if (qty <= 0) {
    delete next[itemId]
  } else {
    next[itemId] = qty
  }
  emit('update:owned', next)
}

function clearAll() {
  emit('update:owned', {})
}
</script>

<template>
  <div class="stock-editor">
    <div class="hint">填上你已经有的数量，计划会把它们从材料清单与依赖树里扣掉。</div>
    <div v-if="lines.length === 0" class="hint">当前没有基础材料需要填。</div>
    <div v-for="line in lines" :key="line.itemId" class="row">
      <span class="name">{{ line.icon }} {{ line.name }}</span>
      <span class="need">需要 ×{{ line.qty }}</span>
      <el-input-number
        :model-value="owned[line.itemId] ?? 0"
        :min="0"
        :max="9999"
        size="small"
        controls-position="right"
        @update:model-value="(value: number | undefined) => setQty(line.itemId, value)"
      />
    </div>
    <el-button v-if="Object.keys(owned).length > 0" size="small" text type="primary" @click="clearAll">清空库存</el-button>
  </div>
</template>

<style scoped>
.stock-editor {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 320px;
  max-height: 380px;
  overflow-y: auto;
}

.hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.5;
}

.row {
  display: grid;
  grid-template-columns: 1fr auto auto;
  align-items: center;
  gap: 10px;
}

.name {
  font-size: 13px;
}

.need {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
</style>
