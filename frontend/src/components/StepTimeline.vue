<script setup lang="ts">
import type { CraftStep } from '@/api/types'
import { formatSeconds } from '@/utils/labels'

defineProps<{ steps: CraftStep[] }>()
</script>

<template>
  <el-timeline class="step-timeline">
    <el-timeline-item
      v-for="step in steps"
      :key="step.recipeId"
      :timestamp="`第 ${step.step} 步`"
      placement="top"
      type="primary"
    >
      <div class="step-head">
        <span class="icon">{{ step.outputIcon }}</span>
        <strong>{{ step.outputName }}</strong>
        <el-tag size="small" effect="plain">×{{ step.runs }} 次</el-tag>
        <span class="muted">共产出 {{ step.totalOutput }}</span>
        <el-tag v-if="step.stationName" size="small" type="warning" effect="plain">{{ step.stationName }}</el-tag>
        <span class="muted">耗时 {{ formatSeconds(step.totalSeconds) }}</span>
      </div>
      <div class="step-recipe muted">{{ step.recipeName }}</div>
      <div class="step-ingredients">
        <el-tag
          v-for="ingredient in step.ingredients"
          :key="ingredient.itemId"
          size="small"
          type="info"
          effect="plain"
          class="ingredient"
        >
          {{ ingredient.icon }} {{ ingredient.name }} ×{{ ingredient.qtyTotal }}
        </el-tag>
      </div>
    </el-timeline-item>
  </el-timeline>
</template>

<style scoped>
.step-timeline {
  padding: 4px 4px 0 0;
  max-height: 460px;
  overflow-y: auto;
}

.step-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.icon {
  font-size: 16px;
}

.step-recipe {
  font-size: 12px;
  margin: 2px 0 6px;
}

.step-ingredients {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
