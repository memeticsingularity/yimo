<script setup lang="ts">
import { computed } from 'vue'
import type { EggMapFilters, EggMapList, EggMapMeta } from '@/api/types'

/**
 * 抢蛋地图的筛选条。
 *
 * 这里只负责展示和抛事件，不直接改父组件状态、也不发请求；
 * 父组件用 v-model 传入 EggMapFilters，筛选变化时 emit 一份新的对象。
 * 这样「筛选条件记到本地配置」的逻辑只需要留在 EggAtlas 里。
 */
const props = defineProps<{
  modelValue: EggMapFilters
  data: EggMapMeta | null
  matchedCount: number
  totalCount: number
  /** 分面计数：选项在其余条件不变时的命中数，0 命中的选项禁用置灰。 */
  facets?: EggMapList['facets']
}>()

const emit = defineEmits<{ 'update:modelValue': [value: EggMapFilters] }>()

const scopeOptions: { value: EggMapFilters['scope']; label: string }[] = [
  { value: 'all', label: 'ALL' },
  { value: 'current', label: '当前' },
  { value: 'historical', label: '历史' },
]
const dungeonOptions: { value: EggMapFilters['dungeon']; label: string }[] = [
  { value: 'all', label: 'ALL' },
  { value: 's1', label: 'S1' },
  { value: 's2', label: 'S2' },
]
const bossOptions: { value: EggMapFilters['boss']; label: string }[] = [
  { value: 'all', label: 'ALL' },
  { value: 'yes', label: '有' },
  { value: 'no', label: '无' },
]

/** 出口方向两级筛选：先选类别（几边能走），再选形态（具体方向/组合）。 */
const exitCatOptions: { value: EggMapFilters['exitCat']; label: string }[] = [
  { value: '', label: '不限' },
  { value: 'single', label: '单通' },
  { value: 'singleBlocked', label: '单禁' },
  { value: 'double', label: '双通' },
  { value: 'quad', label: '四方厅' },
]

const exitFormOptions = computed<{ value: string; label: string }[]>(() => {
  switch (props.modelValue.exitCat) {
    case 'single':
      return [
        { value: 'up', label: '上通' },
        { value: 'right', label: '右通' },
        { value: 'down', label: '下通' },
        { value: 'left', label: '左通' },
      ]
    case 'singleBlocked':
      return [
        { value: 'up', label: '上禁' },
        { value: 'right', label: '右禁' },
        { value: 'down', label: '下禁' },
        { value: 'left', label: '左禁' },
      ]
    case 'double':
      return [
        { value: 'up_down', label: '上下' },
        { value: 'left_right', label: '左右' },
        { value: 'up_left', label: '上左' },
        { value: 'up_right', label: '上右' },
        { value: 'down_left', label: '下左' },
        { value: 'down_right', label: '下右' },
      ]
    default:
      return []
  }
})

type FacetDim = 'scope' | 'gate' | 'difficulty' | 'exitCat' | 'exitForm' | 'dungeon' | 'boss'

/** 零命中且未选中的选项禁用置灰；没有分面数据时一律可用。 */
function optionDisabled(dim: FacetDim, value: string): boolean {
  const count = props.facets?.[dim]?.[value]
  if (count === undefined) {
    return false
  }
  return count === 0 && (props.modelValue[dim] as string) !== value
}

/** 统一更新一个字段：浅拷贝一个新对象，避免子组件直接修改 props。 */
function setFilter<K extends keyof EggMapFilters>(key: K, value: EggMapFilters[K]) {
  emit('update:modelValue', { ...props.modelValue, [key]: value })
}

/** 切换出口类别时同步清空形态：一次 emit 完成，避免依赖副作用监听器（刷新恢复时才不会误清）。 */
function setExitCat(value: EggMapFilters['exitCat']) {
  emit('update:modelValue', { ...props.modelValue, exitCat: value, exitForm: '' })
}
</script>

<template>
  <section class="egg-filters" aria-label="抢蛋地图筛选">
    <div class="egg-filter-group">
      <button
        v-for="option in scopeOptions"
        :key="option.value"
        type="button"
        class="egg-filter-chip egg-scope-chip"
        :class="{ 'egg-filter-chip-active': modelValue.scope === option.value }"
        :aria-pressed="modelValue.scope === option.value"
        :disabled="optionDisabled('scope', option.value)"
        @click="setFilter('scope', option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <div class="egg-filter-group">
      <span class="egg-filter-label">失落地宫</span>
      <button
        v-for="option in dungeonOptions"
        :key="option.value"
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.dungeon === option.value }"
        :aria-pressed="modelValue.dungeon === option.value"
        :title="option.value === 's2' ? 'S2：晶矿洞（潮汐图）' : undefined"
        :disabled="optionDisabled('dungeon', option.value)"
        @click="setFilter('dungeon', option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <div class="egg-filter-group">
      <span class="egg-filter-label">初始位置</span>
      <button
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.gate === 'main' }"
        :aria-pressed="modelValue.gate === 'main'"
        :disabled="optionDisabled('gate', 'main')"
        @click="setFilter('gate', 'main')"
      >
        正门
      </button>
      <button
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.gate === 'sub' }"
        :aria-pressed="modelValue.gate === 'sub'"
        :disabled="optionDisabled('gate', 'sub')"
        @click="setFilter('gate', 'sub')"
      >
        副门
      </button>
    </div>

    <div class="egg-filter-group">
      <span class="egg-filter-label">出口方向</span>
      <button
        v-for="option in exitCatOptions"
        :key="option.value || 'all'"
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.exitCat === option.value }"
        :aria-pressed="modelValue.exitCat === option.value"
        :disabled="optionDisabled('exitCat', option.value)"
        @click="setExitCat(option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <div v-if="exitFormOptions.length > 0" class="egg-filter-group">
      <span class="egg-filter-label">形态</span>
      <button
        v-for="option in exitFormOptions"
        :key="option.value"
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.exitForm === option.value }"
        :aria-pressed="modelValue.exitForm === option.value"
        :disabled="optionDisabled('exitForm', option.value)"
        @click="setFilter('exitForm', option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <div class="egg-filter-group">
      <span class="egg-filter-label">难度</span>
      <button
        v-for="option in data?.difficultyOptions ?? []"
        :key="option.value || 'all'"
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.difficulty === option.value }"
        :aria-pressed="modelValue.difficulty === option.value"
        :disabled="optionDisabled('difficulty', option.value)"
        @click="setFilter('difficulty', option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <div class="egg-filter-group">
      <span class="egg-filter-label">首领</span>
      <button
        v-for="option in bossOptions"
        :key="option.value"
        type="button"
        class="egg-filter-chip"
        :class="{ 'egg-filter-chip-active': modelValue.boss === option.value }"
        :aria-pressed="modelValue.boss === option.value"
        :disabled="optionDisabled('boss', option.value)"
        @click="setFilter('boss', option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <span class="egg-filter-count">{{ matchedCount }} / {{ totalCount }}</span>
  </section>
</template>

<style scoped>
.egg-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px 10px;
  padding: 8px 12px;
  border-radius: 14px;
  background: linear-gradient(160deg, #17424f 0%, #143b47 100%);
  box-shadow: 0 8px 20px rgba(16, 43, 51, 0.16);
}

.egg-filter-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.egg-filter-label {
  margin-right: 2px;
  font-size: 12px;
  font-weight: 600;
  color: rgba(228, 241, 238, 0.72);
  white-space: nowrap;
}

.egg-filter-chip {
  min-height: 30px;
  padding: 0 8px;
  border-radius: 8px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.05);
  color: #d7e7e4;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.egg-filter-chip:hover {
  background: rgba(255, 255, 255, 0.1);
}

.egg-filter-chip:disabled {
  opacity: 0.32;
  cursor: not-allowed;
}

.egg-filter-chip:disabled:hover {
  background: rgba(255, 255, 255, 0.05);
}

.egg-filter-chip-active {
  background: var(--egg-gold);
  border-color: transparent;
  color: var(--egg-gold-ink);
}

.egg-scope-chip {
  font-weight: 700;
  letter-spacing: 0.02em;
}

.egg-filter-count {
  margin-left: auto;
  padding: 0 4px;
  font-size: 12px;
  font-weight: 700;
  color: rgba(228, 241, 238, 0.72);
  white-space: nowrap;
}

@media (max-width: 640px) {
  .egg-filters {
    padding: 10px;
  }
}
</style>
