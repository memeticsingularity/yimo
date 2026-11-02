<script setup lang="ts">
import { computed, ref } from 'vue'
import type { TreeNode } from '@/api/types'

const props = withDefaults(defineProps<{ node: TreeNode; depth?: number }>(), { depth: 0 })
const emit = defineEmits<{ (event: 'select', itemId: string): void }>()

// 默认展开两层，再深的留给用户点开，避免一屏塞满
const expanded = ref(props.depth < 2)
const children = computed<TreeNode[]>(() => props.node.children ?? [])
const canExpand = computed(() => children.value.length > 0)
const fullyOwned = computed(() => props.node.qty === 0 && props.node.ownedUsed > 0)
</script>

<template>
  <div class="tree-node">
    <div class="node-row">
      <span class="gutter" :style="{ width: `${depth * 16}px` }" />
      <button
        v-if="canExpand"
        class="caret"
        type="button"
        :aria-label="expanded ? '收起' : '展开'"
        @click.stop="expanded = !expanded"
      >
        {{ expanded ? '▾' : '▸' }}
      </button>
      <span v-else class="caret caret-empty">·</span>

      <span class="icon">{{ node.icon }}</span>
      <button class="name" type="button" :title="node.englishName ?? node.name" @click="emit('select', node.itemId)">
        {{ node.name }}
      </button>

      <el-tag v-if="node.raw" size="small" type="info" effect="plain">基础</el-tag>
      <el-tag v-else-if="node.craftRuns > 0" size="small" effect="plain">×{{ node.craftRuns }} 次</el-tag>
      <el-tag v-if="node.stationName" size="small" type="warning" effect="plain">{{ node.stationName }}</el-tag>
      <el-tag v-if="node.truncated" size="small" type="danger" effect="plain">深度截断</el-tag>
      <el-tag v-if="node.cycle" size="small" type="danger" effect="plain">环路</el-tag>

      <span class="spacer" />
      <span class="qty" :class="{ 'qty-owned': fullyOwned }">×{{ node.qty }}</span>
      <span v-if="node.ownedUsed > 0" class="meta owned">已有抵 ×{{ node.ownedUsed }}</span>
      <span v-if="node.surplus > 0" class="meta surplus">溢出 +{{ node.surplus }}</span>
    </div>

    <div v-if="expanded && canExpand" class="children">
      <CraftTree
        v-for="(child, index) in children"
        :key="`${index}-${child.itemId}-${child.recipeId ?? ''}`"
        :node="child"
        :depth="depth + 1"
        @select="(itemId) => emit('select', itemId)"
      />
    </div>
  </div>
</template>

<style scoped>
.tree-node {
  font-size: 13px;
}

.node-row {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 3px 4px;
  border-radius: 6px;
}

.node-row:hover {
  background: var(--el-fill-color-light);
}

.gutter {
  flex: 0 0 auto;
}

.caret {
  width: 16px;
  flex: 0 0 16px;
  border: none;
  background: transparent;
  color: var(--el-text-color-secondary);
  cursor: pointer;
  padding: 0;
  font-size: 11px;
  line-height: 1;
}

.caret-empty {
  cursor: default;
}

.icon {
  flex: 0 0 auto;
}

.name {
  border: none;
  background: transparent;
  padding: 0;
  color: var(--el-text-color-primary);
  font-size: 13px;
  cursor: pointer;
  border-bottom: 1px dashed transparent;
}

.name:hover {
  color: var(--el-color-primary);
  border-bottom-color: var(--el-color-primary);
}

.spacer {
  flex: 1 1 auto;
}

.qty {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  color: var(--el-color-primary);
}

.qty-owned {
  color: var(--el-text-color-secondary);
}

.meta {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.surplus {
  color: var(--el-color-warning);
}

.children {
  margin-left: 20px;
  border-left: 1px dashed var(--el-border-color);
}
</style>
