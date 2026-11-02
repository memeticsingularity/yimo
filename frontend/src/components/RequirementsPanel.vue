<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { api } from '@/api/client'
import type { ItemRequirements } from '@/api/types'
import { formatSeconds } from '@/utils/labels'

const props = defineProps<{ itemId: string }>()
const emit = defineEmits<{ (event: 'select', itemId: string): void }>()

const requirements = ref<ItemRequirements | null>(null)
const loading = ref(false)
const errorMessage = ref('')

async function load(id: string) {
  if (!id) {
    requirements.value = null
    return
  }
  loading.value = true
  errorMessage.value = ''
  try {
    requirements.value = await api.requirements(id)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : String(error)
    requirements.value = null
  } finally {
    loading.value = false
  }
}

onMounted(() => load(props.itemId))
watch(() => props.itemId, (id) => load(id))
</script>

<template>
  <div v-loading="loading" class="requirements-panel">
    <el-alert v-if="errorMessage" type="error" :title="errorMessage" show-icon :closable="false" />

    <template v-if="requirements">
      <div class="head">
        <span class="icon">{{ requirements.icon }}</span>
        <strong>{{ requirements.name }}</strong>
        <el-tag v-if="requirements.maxRequiredHomeLevel > 0" size="small" type="warning" effect="dark">
          需房车 {{ requirements.maxRequiredHomeLevel }} 级
        </el-tag>
      </div>

      <div class="kv-grid">
        <div v-if="requirements.station" class="kv">
          <span class="k">设施</span>
          <span class="v">
            <button class="link" type="button" @click="emit('select', requirements.station!.id)">
              {{ requirements.station.icon }} {{ requirements.station.name }}
            </button>
            <el-tag v-if="requirements.station.level" size="small" effect="plain">Lv.{{ requirements.station.level }}</el-tag>
          </span>
        </div>
        <div v-if="requirements.requiredHomeLevel" class="kv">
          <span class="k">家园等级</span>
          <span class="v">房车 Lv.{{ requirements.requiredHomeLevel }}</span>
        </div>
        <div v-if="requirements.unlockedByComponent" class="kv">
          <span class="k">解锁组件</span>
          <span class="v">
            <button class="link" type="button" @click="emit('select', requirements.unlockedByComponent!.id)">
              {{ requirements.unlockedByComponent.name }}
            </button>
            <el-tag size="small" type="success" effect="plain">Lv.{{ requirements.unlockedByComponent.level }}</el-tag>
            <span class="muted">（需房车 {{ requirements.unlockedByComponent.requiredHomeLevel }} 级）</span>
          </span>
        </div>
        <div v-if="requirements.environment" class="kv">
          <span class="k">环境推荐</span>
          <span class="v">❄️ {{ requirements.environment }}</span>
        </div>
        <div v-if="requirements.workloadSeconds" class="kv">
          <span class="k">单次耗时</span>
          <span class="v">{{ formatSeconds(requirements.workloadSeconds) }}</span>
        </div>
        <div v-if="requirements.energy" class="kv">
          <span class="k">提供能量</span>
          <span class="v">⚡ {{ requirements.energy.toLocaleString() }}</span>
        </div>
      </div>

      <div v-if="requirements.levelNeeds.length > 0" class="needs">
        <div class="needs-title">等级需求链</div>
        <div v-for="(need, index) in requirements.levelNeeds" :key="index" class="need-row">
          <span class="need-index">{{ index + 1 }}</span>
          <span class="need-name">{{ need.stationName }}</span>
          <el-tag v-if="need.stationLevel" size="small" effect="plain">{{ need.stationLevel }} 级</el-tag>
          <span class="muted">→ 需房车 {{ need.requiredHomeLevel }} 级</span>
        </div>
      </div>

      <div v-if="requirements.recipe" class="recipe">
        <div class="needs-title">配方</div>
        <div class="recipe-name">{{ requirements.recipe.name }}</div>
        <div class="ingredients">
          <el-tag
            v-for="ing in requirements.recipe.ingredients"
            :key="ing.itemId"
            size="small"
            effect="plain"
            class="ingredient"
          >
            {{ ing.icon }} {{ ing.name }} ×{{ ing.qty }}
          </el-tag>
        </div>
      </div>

      <el-alert
        v-if="requirements.warnings.length > 0"
        type="warning"
        :title="requirements.warnings.join('；')"
        show-icon
        :closable="false"
        class="warn"
      />
    </template>
  </div>
</template>

<style scoped>
.requirements-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 200px;
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 16px;
}

.icon {
  font-size: 22px;
}

.kv-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 8px 16px;
}

.kv {
  display: flex;
  gap: 8px;
  font-size: 13px;
}

.k {
  color: var(--el-text-color-secondary);
  flex: 0 0 auto;
}

.v {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.link {
  border: none;
  background: transparent;
  padding: 0;
  cursor: pointer;
  color: var(--el-color-primary);
  font-size: 13px;
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.needs-title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}

.need-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;
}

.need-index {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--el-color-primary-light-8);
  color: var(--el-color-primary);
  font-size: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 18px;
}

.recipe-name {
  font-size: 13px;
  margin-bottom: 6px;
}

.ingredients {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.warn {
  margin: 0;
}
</style>
