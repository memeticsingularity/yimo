<script setup lang="ts">
import type { StationUsage, TreeNode } from '@/api/types'
import CraftTree from '@/components/CraftTree.vue'

defineProps<{ stations: StationUsage[]; requirements: TreeNode[] }>()
const emit = defineEmits<{ (event: 'select', itemId: string): void }>()
</script>

<template>
  <el-empty v-if="stations.length === 0" description="这条链路不需要工作站" :image-size="70" />
  <template v-else>
    <div class="station-list">
      <div v-for="station in stations" :key="station.id" class="station">
        <span class="icon">{{ station.icon }}</span>
        <div class="station-main">
          <div class="station-name">
            <button class="link" type="button" @click="emit('select', station.id)">{{ station.name }}</button>
            <el-tag size="small" effect="plain" type="warning">用到 {{ station.recipeCount }} 条配方</el-tag>
          </div>
          <div v-if="station.unlock" class="muted">解锁：{{ station.unlock }}</div>
        </div>
      </div>
    </div>

    <div v-if="requirements.length > 0" class="requirements">
      <div class="title">工作站本身的建造需求</div>
      <CraftTree
        v-for="requirement in requirements"
        :key="requirement.itemId"
        :node="requirement"
        :depth="0"
        @select="(itemId) => emit('select', itemId)"
      />
    </div>
  </template>
</template>

<style scoped>
.station-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.station {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.icon {
  font-size: 20px;
  line-height: 1.2;
}

.station-name {
  display: flex;
  align-items: center;
  gap: 8px;
}

.link {
  border: none;
  background: transparent;
  padding: 0;
  font-size: 13px;
  color: var(--el-text-color-primary);
  cursor: pointer;
}

.link:hover {
  color: var(--el-color-primary);
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.requirements {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--el-border-color);
}

.title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}
</style>
