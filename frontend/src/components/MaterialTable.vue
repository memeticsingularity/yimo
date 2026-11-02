<script setup lang="ts">
import type { MaterialLine } from '@/api/types'
import { categoryLabel, sourceLabel, sourceTagType } from '@/utils/labels'

defineProps<{ lines: MaterialLine[] }>()
const emit = defineEmits<{ (event: 'select', itemId: string): void }>()
</script>

<template>
  <el-table :data="lines" size="small" stripe empty-text="全部材料都已备齐" max-height="420">
    <el-table-column label="材料" min-width="180">
      <template #default="{ row }">
        <span class="cell-name">
          <span class="icon">{{ row.icon }}</span>
          <button class="link" type="button" @click="emit('select', row.itemId)">{{ row.name }}</button>
        </span>
      </template>
    </el-table-column>
    <el-table-column label="数量" width="90" align="right">
      <template #default="{ row }">
        <span class="qty">×{{ row.qty }}</span>
      </template>
    </el-table-column>
    <el-table-column label="获取方式" width="110">
      <template #default="{ row }">
        <el-tag size="small" effect="plain" :type="sourceTagType(row.source)">{{ sourceLabel(row.source) }}</el-tag>
      </template>
    </el-table-column>
    <el-table-column label="分类" width="90">
      <template #default="{ row }">
        <span class="muted">{{ categoryLabel(row.category) }}</span>
      </template>
    </el-table-column>
    <el-table-column label="标签" min-width="140">
      <template #default="{ row }">
        <el-tag v-for="tag in row.tags" :key="tag" size="small" type="info" effect="plain" class="tag">{{ tag }}</el-tag>
      </template>
    </el-table-column>
  </el-table>
</template>

<style scoped>
.cell-name {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.icon {
  font-size: 15px;
}

.link {
  border: none;
  background: transparent;
  padding: 0;
  cursor: pointer;
  color: var(--el-text-color-primary);
  font-size: 13px;
}

.link:hover {
  color: var(--el-color-primary);
}

.qty {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.muted {
  color: var(--el-text-color-secondary);
}

.tag {
  margin-right: 4px;
}
</style>
