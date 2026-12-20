<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { AniimoAtlas, AniimoCreature, AniimoEvolution, AniimoForm } from '@/api/aniimo'
import { QUALITY_META, STAT_DEFS, elementColor, elementSoftBg } from '@/utils/aniimo'
import AniimoTypeChart from '@/components/AniimoTypeChart.vue'

const props = defineProps<{
  creature: AniimoCreature
  atlas: AniimoAtlas
  initialFormKey?: string
}>()
const emit = defineEmits<{ close: []; selectCreature: [id: string] }>()

const activeFormKey = ref(props.initialFormKey ?? props.creature.defaultFormKey)
const showTypeChart = ref(false)
const showAscensions = ref(false)
const showEcology = ref(true)
const expandedEquip = ref<string | null>(null)
const collapsedEco = ref<string[]>([])

function toggleEco(name: string) {
  collapsedEco.value = collapsedEco.value.includes(name)
    ? collapsedEco.value.filter((n) => n !== name)
    : [...collapsedEco.value, name]
}

watch(
  () => props.creature.id,
  () => {
    activeFormKey.value = props.initialFormKey ?? props.creature.defaultFormKey
    showAscensions.value = false
    showEcology.value = true
    expandedEquip.value = null
    collapsedEco.value = []
    document.querySelector('.aniimo-detail-main')?.scrollTo({ top: 0 })
  },
)

const form = computed<AniimoForm>(
  () =>
    props.creature.forms.find((f) => f.key === activeFormKey.value) ??
    props.creature.forms[0]!,
)

const primaryColor = computed(() => elementColor(form.value.elements[0] ?? '火', props.atlas.elements))

/** 六维条形图以全图鉴单项最高值（约 140）为满格，保留和小程序一致的视觉比例。 */
const statScaleMax = computed(() => {
  let max = 120
  for (const c of props.atlas.creatures) {
    for (const f of c.forms) {
      for (const s of Object.values(f.stats)) {
        if (typeof s === 'number' && s > max && s <= 200) max = s
      }
    }
  }
  return max
})

const knownIds = computed(() => new Set(props.atlas.creatures.map((c) => c.id)))
const dexById = computed(() => new Map(props.atlas.creatures.map((c) => [c.id, c.dexNumber])))
function evoLabel(evo: AniimoEvolution): string {
  const dex = dexById.value.get(evo.id)
  return dex ? `NO.${dex} ${evo.name}` : `${evo.id} ${evo.name}`
}

const evoRoots = computed(() => props.creature.evolutions.filter((e) => !e.parentId))
function evoChildren(parentId: string): AniimoEvolution[] {
  return props.creature.evolutions.filter((e) => e.parentId === parentId)
}

const matchupGroups = computed(() => {
  const tm = props.creature.typeMatchup
  return [
    { label: '攻击克制', items: tm.strongAgainst, tone: 'strong' },
    { label: '受击被克', items: tm.vulnerableTo, tone: 'danger' },
    { label: '攻击被抵抗', items: tm.weakAgainst, tone: 'muted' },
    { label: '受击抵抗', items: tm.resistantTo, tone: 'resist' },
  ].filter((g) => g.items.length > 0)
})

function maxQuality(item: { tiers: { quality: number }[] }): number {
  return Math.max(...item.tiers.map((t) => t.quality), 3)
}

async function copyShare() {
  try {
    await navigator.clipboard.writeText(`${props.creature.id} ${props.creature.name}（${form.value.name}）`)
    ElMessage.success('已复制伊莫名称与形态')
  } catch {
    ElMessage.info(`${props.creature.id} ${props.creature.name}`)
  }
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && !showTypeChart.value) emit('close')
}
onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <div class="aniimo-detail-overlay" @click.self="emit('close')">
      <div class="aniimo-detail" role="dialog" aria-modal="true" :aria-label="`${creature.name} 图鉴详情`">
        <header class="aniimo-detail-head">
          <button type="button" class="back-btn" @click="emit('close')">← 返回图鉴</button>
          <div class="head-title">
            <span class="head-kicker">ANIIMO DEX</span>
            <h2>
              NO.{{ creature.dexNumber }} · {{ creature.name }}
              <small v-if="creature.seasonCollection" class="season-tag" :class="creature.seasonCollection.toLowerCase()">
                {{ creature.seasonCollection }} 活动典藏
              </small>
            </h2>
          </div>
          <div class="head-actions">
            <el-button size="small" plain @click="copyShare">复制名称</el-button>
            <el-button size="small" type="primary" plain @click="showTypeChart = true">查看属性克制</el-button>
          </div>
        </header>

        <div class="aniimo-detail-main">
          <div class="detail-grid">
            <!-- 左侧：立绘 + 形态切换 + 简介 + 进化链 -->
            <section class="profile-card">
              <div
                class="art-stage"
                :style="{ background: `radial-gradient(circle at 50% 42%, ${elementSoftBg(primaryColor, atlas.elements)} 0%, transparent 70%), linear-gradient(180deg, #f7fbff 0%, #edf3fb 100%)` }"
              >
                <span class="art-watermark">NO.{{ creature.dexNumber }}</span>
                <img :src="form.image" :alt="`${creature.name} ${form.name}`" class="art-img" />
              </div>

              <div v-if="creature.forms.length > 1" class="form-tabs" role="tablist" aria-label="形态切换">
                <button
                  v-for="f in creature.forms"
                  :key="f.key"
                  type="button"
                  role="tab"
                  :aria-selected="activeFormKey === f.key"
                  class="form-tab"
                  :class="{ active: activeFormKey === f.key, prismana: /虹光/.test(f.name) }"
                  @click="activeFormKey = f.key"
                >
                  {{ f.name }}<i v-if="/虹光/.test(f.name)" class="prismana-dot" title="虹光形态" />
                </button>
              </div>

              <div class="profile-body">
                <div class="dex-line">
                  NO.{{ creature.dexNumber }}
                  <span v-if="creature.seasonCollection" class="season-tag" :class="creature.seasonCollection.toLowerCase()">
                    {{ creature.seasonCollection }} 活动典藏
                  </span>
                  <button
                    v-if="creature.hasPrismana && !/虹光/.test(form.name)"
                    type="button"
                    class="prismana-link"
                    @click="activeFormKey = creature.forms.find((f) => /虹光/.test(f.name))?.key ?? activeFormKey"
                  >🌈 虹光形态</button>
                  <span v-if="form.stage" class="stage-chip">{{ form.stage }}</span>
                  <span class="proto-id">ID {{ creature.id }}</span>
                </div>
                <h1 class="pet-name">{{ creature.name }} <small v-if="form.key !== creature.defaultFormKey">{{ form.name }}</small></h1>

                <div class="badge-row">
                  <span
                    v-for="el in form.elements"
                    :key="el"
                    class="element-pill"
                    :style="{ background: elementColor(el, atlas.elements) }"
                  >
                    <img v-if="atlas.elements.find((e) => e.name === el)?.icon" :src="atlas.elements.find((e) => e.name === el)?.icon!" :alt="el" />
                    {{ el }}
                  </span>
                  <span v-for="role in form.roles" :key="role" class="role-pill">
                    <img v-if="atlas.roles.find((r) => r.name === role)?.icon" :src="atlas.roles.find((r) => r.name === role)?.icon!" :alt="role" />
                    {{ role }}
                  </span>
                </div>

                <button type="button" class="type-link" @click="showTypeChart = true">
                  <span class="type-link-icon">⇄</span> 查看属性克制
                </button>

                <div v-if="matchupGroups.length" class="matchup-mini">
                  <div v-for="g in matchupGroups" :key="g.label" class="matchup-line">
                    <span class="matchup-label">{{ g.label }}</span>
                    <span
                      v-for="el in g.items"
                      :key="el"
                      class="matchup-dot"
                      :style="{ color: elementColor(el, atlas.elements), background: elementSoftBg(el, atlas.elements) }"
                    >{{ el }}</span>
                  </div>
                </div>

                <h3 class="section-title">简介</h3>
                <p class="pet-desc">{{ form.description || creature.description }}</p>

                <template v-if="form.homes.length">
                  <h3 class="section-title">家园技能</h3>
                  <div class="home-skills">
                    <div v-for="h in form.homes" :key="h.id ?? h.key" class="home-skill-card">
                      <div class="home-skill-head">
                        <span class="home-skill-icon" :style="{ background: h.color ?? '#7d8b99' }">
                          <img v-if="h.icon" :src="h.icon" :alt="h.name" />
                          <i v-else>{{ h.name.slice(0, 1) }}</i>
                        </span>
                        <strong>{{ h.name }}</strong>
                        <span class="home-skill-level">{{ h.level }}级</span>
                      </div>
                      <p v-if="h.description" class="home-skill-desc">{{ h.description }}</p>
                    </div>
                  </div>
                </template>

                <template v-if="form.explorationSkills.length || form.traversalSkills?.length">
                  <h3 class="section-title">探索技能</h3>
                  <div v-for="tr in form.traversalSkills" :key="tr.id" class="explore-item">
                    <span class="trav-icon" :style="{ background: tr.color }">
                      <img v-if="tr.icon" :src="tr.icon" :alt="tr.name" />
                    </span>
                    <div class="simple-row">
                      <strong>{{ tr.name }} <em class="trav-lv">Lv.{{ tr.level }}</em></strong>
                      <span>大世界移动能力：{{ tr.name }}等级 {{ tr.level }}，等级越高可探索的区域与移动效率越强。</span>
                    </div>
                  </div>
                  <div v-for="ex in form.explorationSkills" :key="ex.name" class="explore-item">
                    <img v-if="ex.icon" :src="ex.icon" :alt="ex.name" />
                    <div class="simple-row">
                      <strong>{{ ex.name }}</strong>
                      <span>{{ ex.description }}</span>
                    </div>
                  </div>
                </template>

                <template v-if="evoRoots.length">
                  <h3 class="section-title">进化链</h3>
                  <div class="evo-tree">
                    <template v-for="root in evoRoots" :key="root.id">
                      <div class="evo-node-row">
                        <button
                          type="button"
                          class="evo-node"
                          :class="{ current: root.id === creature.id, clickable: knownIds.has(root.id) && root.id !== creature.id }"
                          @click="knownIds.has(root.id) && emit('selectCreature', root.id)"
                        >
                          <span>{{ evoLabel(root) }}</span>
                        </button>
                      </div>
                      <div v-for="child in evoChildren(root.id)" :key="child.id" class="evo-branch">
                        <p v-if="child.condition" class="evo-cond">└ {{ child.condition }}</p>
                        <button
                          type="button"
                          class="evo-node"
                          :class="{ current: child.id === creature.id, clickable: knownIds.has(child.id) && child.id !== creature.id }"
                          @click="knownIds.has(child.id) && emit('selectCreature', child.id)"
                        >
                          <span>{{ evoLabel(child) }}</span>
                        </button>
                        <div v-for="grand in evoChildren(child.id)" :key="grand.id" class="evo-grand">
                          <p v-if="grand.condition" class="evo-cond">└ {{ grand.condition }}</p>
                          <button
                            type="button"
                            class="evo-node"
                            :class="{ current: grand.id === creature.id, clickable: knownIds.has(grand.id) && grand.id !== creature.id }"
                            @click="knownIds.has(grand.id) && emit('selectCreature', grand.id)"
                          >
                            <span>{{ evoLabel(grand) }}</span>
                          </button>
                        </div>
                      </div>
                    </template>
                  </div>
                </template>

                <p v-if="creature.acquisitionText" class="acquisition">获取方式：{{ creature.acquisitionText }}</p>
              </div>
            </section>

            <!-- 右侧：六维属性 / 推荐装备 / 技能 / 特性 / 升星 / 研究 -->
            <div class="detail-right">
              <section class="stats-card">
                <div class="stats-head">
                  <h3>属性值</h3>
                  <span class="stats-total">{{ form.totalStats }}</span>
                </div>
                <div v-if="form.recommendedStats.length" class="rec-stats">
                  推荐主属性：
                  <span v-for="rs in form.recommendedStats" :key="rs" class="rec-stat-chip">{{ rs }}</span>
                </div>
                <div class="stat-bars">
                  <div v-for="s in STAT_DEFS" :key="s.key" class="stat-row">
                    <span class="stat-name">{{ s.label }}</span>
                    <div class="stat-track">
                      <div
                        class="stat-fill"
                        :style="{ width: `${Math.min(100, ((form.stats[s.key] ?? 0) / statScaleMax) * 100)}%` }"
                      />
                    </div>
                    <span class="stat-val">{{ form.stats[s.key] ?? '—' }}</span>
                  </div>
                </div>
              </section>

              <section v-if="form.recommendedEquipment.length" class="equip-section">
                <h3 class="block-heading"><span class="heading-bar" />推荐装备</h3>
                <article v-for="eq in form.recommendedEquipment" :key="eq.slug" class="equip-card">
                  <div class="equip-top">
                    <div class="equip-icon-wrap">
                      <img v-if="eq.icon" :src="eq.icon" :alt="eq.name" />
                    </div>
                    <div class="equip-meta">
                      <h4>{{ eq.name }}</h4>
                      <p>携带物 · 最高{{ QUALITY_META[maxQuality(eq)]?.label ?? '传说' }}</p>
                    </div>
                    <button
                      v-if="eq.perLevel.length || eq.energy.length"
                      type="button"
                      class="equip-more"
                      @click="expandedEquip = expandedEquip === eq.slug ? null : eq.slug"
                    >
                      {{ expandedEquip === eq.slug ? '收起 ↑' : '查看 →' }}
                    </button>
                  </div>
                  <div class="equip-desc">{{ eq.description }}</div>
                  <div v-if="expandedEquip === eq.slug" class="equip-extra">
                    <p v-for="pl in eq.perLevel" :key="pl.key">每级成长：{{ pl.name }} +{{ pl.rate }} / 级</p>
                    <p v-for="en in eq.energy" :key="en.energy">耗能 {{ en.energy }}：{{ en.description }}</p>
                  </div>
                  <div class="equip-tiers">
                    <p class="tiers-caption">各稀有度的伤害加深</p>
                    <div class="tier-grid">
                      <div
                        v-for="tier in eq.tiers"
                        :key="tier.quality"
                        class="tier-box"
                        :style="{
                          color: QUALITY_META[tier.quality]?.color,
                          background: QUALITY_META[tier.quality]?.bg,
                          borderColor: QUALITY_META[tier.quality]?.border,
                        }"
                      >
                        <span class="tier-quality">◆ {{ QUALITY_META[tier.quality]?.label }}</span>
                        <strong class="tier-value">{{ tier.bonuses[0]?.value ?? '—' }}</strong>
                        <span class="tier-cp">CP {{ tier.cp }}</span>
                      </div>
                    </div>
                  </div>
                </article>
              </section>

              <section class="panel-block">
                <h3 class="block-heading"><span class="heading-bar blue" />技能与特性</h3>
                <div v-if="form.skills.length" class="skill-list">
                  <div v-for="sk in form.skills" :key="`${sk.name}-${sk.power}`" class="skill-item">
                    <div class="skill-icon">
                      <img v-if="sk.icon" :src="sk.icon" :alt="sk.name" />
                      <span v-else :style="{ background: elementColor(sk.elements[0] ?? '火', atlas.elements) }">{{ sk.elements[0] ?? '技' }}</span>
                    </div>
                    <div class="skill-info">
                      <div class="skill-title-row">
                        <strong>{{ sk.name }}</strong>
                        <el-tag size="small" :type="sk.category === '固有技能' ? 'info' : 'primary'" effect="plain">{{ sk.category }}</el-tag>
                        <span v-for="el in sk.elements" :key="el" class="skill-el" :style="{ color: elementColor(el, atlas.elements) }">● {{ el }}</span>
                        <span class="skill-types">{{ sk.types.join(' / ') }}</span>
                        <span v-for="tag in sk.tags" :key="tag" class="skill-tag">{{ tag }}</span>
                      </div>
                      <p class="skill-desc">{{ sk.description }}</p>
                      <p v-for="u in sk.unlocks" :key="u" class="skill-unlock">解锁：{{ u }}</p>
                    </div>
                    <div class="skill-nums">
                      <span v-if="sk.power && sk.power !== '0'">威力 <b>{{ sk.power }}</b></span>
                      <span v-if="sk.cooldown !== null">冷却 {{ sk.cooldown }}s</span>
                      <span v-if="sk.consume && sk.consume !== '0'">耗能 {{ sk.consume }}</span>
                      <span v-if="sk.breakPercent !== null">削韧 {{ sk.breakPercent }}%</span>
                    </div>
                  </div>
                </div>

                <div v-if="form.traits.length" class="trait-list">
                  <div v-for="tr in form.traits" :key="tr.name" class="trait-item">
                    <img v-if="tr.icon" :src="tr.icon" :alt="tr.name" />
                    <div>
                      <strong>{{ tr.name }}</strong>
                      <p>{{ tr.description }}</p>
                    </div>
                  </div>
                </div>
              </section>

              <section v-if="form.habitats.length || creature.habitats.length || form.spawnRules || form.acquisitionEvent || form.elementLevels" class="panel-block">
                <h3 class="block-heading"><span class="heading-bar green" />分布区域</h3>
                <div class="habitat-tags">
                  <el-tag v-for="h in (form.habitats.length ? form.habitats : creature.habitats)" :key="h" effect="plain" round>
                    📍 {{ h }}
                  </el-tag>
                </div>
                <div v-if="form.elementLevels" class="spawn-info">
                  <strong>元素亲和：</strong>
                  <span v-for="(lv, el) in form.elementLevels" :key="el" :style="{ color: elementColor(String(el), atlas.elements) }">
                    {{ el }} Lv.{{ lv }}
                  </span>
                </div>
                <div v-if="form.spawnRules" class="spawn-info">
                  <p v-if="form.spawnRules.appearanceCondition"><strong>出现条件：</strong>{{ form.spawnRules.appearanceCondition }}</p>
                  <p v-if="form.spawnRules.refreshRule"><strong>刷新规则：</strong>{{ form.spawnRules.refreshRule }}</p>
                </div>
                <div v-if="form.acquisitionEvent" class="event-info">
                  🎉 {{ form.acquisitionEvent.title }}（{{ form.acquisitionEvent.startLabel }} ~ {{ form.acquisitionEvent.endDate }}）
                </div>
                <p v-if="form.acquisitionText" class="acquisition">获取方式：{{ form.acquisitionText }}</p>
              </section>

              <section v-if="form.ascensions.length" class="panel-block">
                <div class="collapsible-head" @click="showAscensions = !showAscensions">
                  <h3 class="block-heading"><span class="heading-bar purple" />共鸣升星（{{ form.ascensions.length }} 阶）</h3>
                  <span>{{ showAscensions ? '收起 ↑' : '展开 ↓' }}</span>
                </div>
                <div v-if="showAscensions" class="ascension-list">
                  <div v-for="asc in form.ascensions" :key="asc.tier" class="asc-row">
                    <span class="asc-tier">{{ asc.tier }} 阶</span>
                    <span class="asc-level">Lv.{{ asc.level }}</span>
                    <span class="asc-bonus">{{ asc.bonus }}</span>
                    <span class="asc-mats">{{ asc.materials.map((m) => `${m.name}×${m.amount}`).join('、') }}</span>
                  </div>
                </div>
              </section>

              <section v-if="form.research" class="panel-block">
                <h3 class="block-heading"><span class="heading-bar orange" />研究手册与生态</h3>
                <div v-if="form.research.catchChance" class="research-meta">
                  <el-tag size="small" effect="plain">捕捉成功率 {{ form.research.catchChance }}</el-tag>
                  <el-tag v-if="form.research.sleep" size="small" effect="plain">作息 {{ form.research.sleep }}</el-tag>
                  <el-tag v-if="form.research.gender" size="small" effect="plain">{{ form.research.gender }}</el-tag>
                  <el-tag v-for="n in form.research.nature" :key="n.name" size="small" type="info" effect="plain">
                    性格 {{ n.name }} {{ n.chance }}
                  </el-tag>
                </div>
                <div v-for="task in form.research.research" :key="task.name" class="research-task">
                  <strong>{{ task.name }}</strong>
                  <span class="research-milestones">{{ task.milestones.join(' · ') }}</span>
                  <p>{{ task.bonus }}（{{ task.tiers }}）</p>
                </div>
              </section>

              <section v-if="creature.ecologyObservations.length" class="panel-block">
                <div class="collapsible-head" @click="showEcology = !showEcology">
                  <h3 class="block-heading"><span class="heading-bar teal" />生态观察（{{ creature.ecologyObservations.length }}）</h3>
                  <span class="eco-chevron">{{ showEcology ? '⌃' : '⌄' }}</span>
                </div>
                <div v-if="showEcology" class="eco-list">
                  <div v-for="obs in creature.ecologyObservations" :key="obs.name" class="eco-item">
                    <h4>{{ obs.name }}</h4>
                    <p class="eco-clue">{{ obs.clue }}</p>
                    <p class="eco-trigger"><span>触发方式</span> {{ obs.action }}</p>
                    <button type="button" class="eco-toggle" @click="toggleEco(obs.name)">
                      {{ collapsedEco.includes(obs.name) ? '展开观察描述' : '收起观察描述' }}
                    </button>
                    <p v-if="!collapsedEco.includes(obs.name)" class="eco-desc">{{ obs.description }}</p>
                  </div>
                </div>
              </section>
            </div>
          </div>
        </div>
      </div>
    </div>
    <AniimoTypeChart v-model="showTypeChart" :atlas="atlas" :focus-element="form.elements[0]" />
  </Teleport>
</template>

<style scoped>
.aniimo-detail-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: rgba(18, 30, 45, 0.38);
  backdrop-filter: blur(3px);
  display: flex;
  padding: 14px;
}
.aniimo-detail {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  border-radius: 16px;
  overflow: hidden;
  background: #f2f5fb;
  color: #1d2b3a;
  box-shadow: 0 24px 60px rgba(10, 25, 45, 0.25);
}
:global(html.dark) .aniimo-detail {
  background: #161c24;
  color: var(--el-text-color-primary);
}
.aniimo-detail-head {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 22px;
  background: rgba(255, 255, 255, 0.92);
  border-bottom: 1px solid #dde6f2;
}
:global(html.dark) .aniimo-detail-head {
  background: #1d2530;
  border-color: #2b3542;
}
.back-btn {
  border: 0;
  background: transparent;
  color: #4a6078;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  padding: 6px 8px;
  border-radius: 8px;
}
.back-btn:hover { background: #e9eff8; color: #1f4e79; }
.head-title { flex: 1; min-width: 0; }
.head-kicker { font-size: 10px; font-weight: 800; letter-spacing: 0.18em; color: #8ba0b8; }
.head-title h2 { margin: 1px 0 0; font-size: 18px; font-weight: 800; }
.head-actions { display: flex; gap: 8px; }

.aniimo-detail-main {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 20px;
}
.detail-grid {
  max-width: 1180px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: 390px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.profile-card {
  background: #ffffff;
  border: 1px solid #e1e9f3;
  border-radius: 22px;
  overflow: hidden;
  position: sticky;
  top: 0;
}
:global(html.dark) .profile-card { background: #1f2732; border-color: #2c3644; }
.art-stage {
  position: relative;
  height: 310px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-bottom: 1px solid #edf2f8;
}
.art-watermark {
  position: absolute;
  top: 16px;
  right: 18px;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.1em;
  color: #a7b8cb;
}
.art-img {
  width: 92%;
  height: 92%;
  object-fit: contain;
  filter: drop-shadow(0 10px 16px rgba(30, 50, 80, 0.12));
}
.form-tabs {
  display: flex;
  gap: 4px;
  padding: 8px;
  margin: 0 14px;
  transform: translateY(-16px);
  border-radius: 14px;
  background: #eef2f8;
  box-shadow: 0 4px 12px rgba(30, 50, 80, 0.06);
}
.form-tab {
  flex: 1;
  padding: 10px 6px;
  line-height: 1.35;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #5d6f82;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}
.form-tab.active {
  background: #183b4d;
  color: #ffffff;
  box-shadow: 0 3px 8px rgba(24, 59, 77, 0.25);
}
.profile-body { padding: 0 22px 22px; }
.dex-line { font-size: 14px; font-weight: 800; letter-spacing: 0.06em; color: #3c4f63; display: flex; align-items: center; gap: 8px; }
.stage-chip { font-size: 11px; font-weight: 600; padding: 2px 7px; border-radius: 6px; background: #eef3f9; color: #647b91; }
.pet-name { margin: 6px 0 12px; font-size: 28px; font-weight: 800; color: #172533; }
.pet-name small { font-size: 14px; font-weight: 600; color: #6b7f93; margin-left: 4px; }
:global(html.dark) .pet-name { color: #f0f5fa; }

.badge-row { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.element-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 13px;
  border-radius: 999px;
  color: #ffffff;
  font-size: 13px;
  font-weight: 700;
}
.element-pill img { width: 14px; height: 14px; }
.role-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 12px;
  border-radius: 999px;
  background: #eef2f7;
  color: #4a5d70;
  font-size: 13px;
  font-weight: 600;
}
.role-pill img { width: 15px; height: 15px; opacity: 0.85; }

.type-link {
  margin-top: 16px;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 11px;
  border: 1px solid #dbe4f0;
  border-radius: 12px;
  background: #ffffff;
  color: #23384c;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}
:global(html.dark) .type-link { background: #26303c; border-color: #364252; color: #dbe5f0; }
.type-link:hover { border-color: #9db8d4; background: #f7faff; }
.type-link-icon { font-size: 18px; color: #4c7599; }

.matchup-mini { margin-top: 12px; display: flex; flex-direction: column; gap: 6px; }
.matchup-line { display: flex; align-items: center; flex-wrap: wrap; gap: 5px; font-size: 12px; }
.matchup-label { min-width: 76px; color: #6d7f91; }
.matchup-dot { padding: 1px 7px; border-radius: 6px; font-weight: 700; }

.section-title {
  margin: 20px 0 8px;
  font-size: 16px;
  font-weight: 800;
  color: #1c2c3c;
}
:global(html.dark) .section-title { color: #e5edf5; }
.pet-desc { margin: 0; font-size: 14px; line-height: 1.85; color: #3f5061; text-align: justify; }
:global(html.dark) .pet-desc { color: #b7c3d0; }

.home-skills { display: flex; flex-direction: column; gap: 8px; }
.home-skill-card {
  padding: 11px 13px;
  border-radius: 12px;
  background: #f3f7fb;
}
:global(html.dark) .home-skill-card { background: #26303c; }
.home-skill-head { display: flex; align-items: center; gap: 9px; }
.home-skill-icon {
  width: 30px;
  height: 30px;
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
}
.home-skill-icon img {
  width: 18px;
  height: 18px;
  object-fit: contain;
  filter: brightness(0) invert(1);
}
.home-skill-icon i { color: #ffffff; font-size: 13px; font-style: normal; font-weight: 800; }
.home-skill-head strong { flex: 1; font-size: 14px; font-weight: 800; color: #1e2e3e; }
:global(html.dark) .home-skill-head strong { color: #e6eef6; }
.home-skill-level { font-size: 13px; font-weight: 700; color: #6b7e91; }
.home-skill-desc { margin: 7px 0 0; font-size: 12px; line-height: 1.7; color: #526475; }
:global(html.dark) .home-skill-desc { color: #aebdcc; }
.simple-row { display: flex; flex-direction: column; gap: 2px; font-size: 13px; color: #4f6070; }
.explore-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 10px;
  background: #f5f8fc;
  margin-bottom: 6px;
}
:global(html.dark) .explore-item { background: #26303c; }
.explore-item img { width: 34px; height: 34px; border-radius: 8px; flex: 0 0 auto; }
.trav-icon {
  width: 34px;
  height: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  flex: 0 0 auto;
}
.trav-icon img { width: 20px; height: 20px; object-fit: contain; filter: brightness(0) invert(1); }
.trav-lv { margin-left: 4px; font-size: 11px; font-style: normal; font-weight: 800; color: #4b84c4; }
.season-tag {
  font-size: 10px;
  font-weight: 800;
  padding: 1px 6px;
  border-radius: 5px;
  vertical-align: middle;
}
.season-tag.s1 { background: #fff1dc; color: #a96b16; }
.season-tag.s2 { background: #e3f4ff; color: #2574a9; }
.prismana-link {
  padding: 1px 7px;
  border: 0;
  border-radius: 5px;
  background: linear-gradient(90deg, #f3e8ff, #e0f2fe);
  color: #7c4dbb;
  font-size: 11px;
  font-weight: 700;
  cursor: pointer;
}
.prismana-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  margin-left: 4px;
  border-radius: 50%;
  background: linear-gradient(135deg, #c084fc, #38bdf8);
  vertical-align: middle;
}
.proto-id { margin-left: auto; font-size: 11px; font-weight: 500; letter-spacing: 0; color: #9aa8b7; }
.rec-stats { display: flex; align-items: center; gap: 6px; margin: -4px 0 14px; font-size: 12px; color: #aab4c0; }
.rec-stat-chip { padding: 1px 8px; border-radius: 6px; background: #3a4150; color: #f0d48a; font-weight: 700; }
.skill-tag { padding: 0 6px; border-radius: 5px; background: #fdf0e4; color: #b96b2a; font-size: 11px; font-weight: 600; }
.skill-unlock { margin: 4px 0 0; font-size: 11px; color: #7a8b9c; }
.spawn-info { margin-top: 10px; padding: 10px 12px; border-radius: 10px; background: #f4f9f6; font-size: 13px; line-height: 1.7; color: #3f5b4d; }
:global(html.dark) .spawn-info { background: #22302b; color: #b9d2c6; }
.spawn-info p { margin: 0; }
.event-info { margin-top: 10px; padding: 9px 12px; border-radius: 10px; background: #fff8e8; color: #8f6a1f; font-size: 12px; font-weight: 600; }
:global(html.dark) .event-info { background: #2e291d; color: #e2bd6b; }
.eco-chevron { font-size: 18px; line-height: 1; }

.evo-tree { display: flex; flex-direction: column; gap: 6px; font-size: 13px; }
.evo-node {
  display: inline-block;
  padding: 5px 10px;
  border: 1px solid #d8e2ee;
  border-radius: 8px;
  background: #f7f9fc;
  color: #33475b;
  font-size: 12px;
  cursor: default;
}
.evo-node.clickable { cursor: pointer; }
.evo-node.clickable:hover { border-color: #6c9bc5; background: #eef6ff; }
.evo-node.current { background: #183b4d; border-color: #183b4d; color: #ffffff; font-weight: 700; }
.evo-branch { padding-left: 12px; border-left: 1px dashed #c8d5e3; margin-left: 8px; }
.evo-grand { padding-left: 12px; border-left: 1px dashed #c8d5e3; margin-left: 8px; margin-top: 5px; }
.evo-cond { margin: 4px 0; font-size: 11px; line-height: 1.5; color: #778a9d; }
.acquisition { margin: 14px 0 0; font-size: 12px; line-height: 1.7; color: #6a7d90; }

.detail-right { display: flex; flex-direction: column; gap: 16px; min-width: 0; }

.stats-card {
  background: #24282f;
  color: #ffffff;
  border-radius: 18px;
  padding: 20px 24px;
  box-shadow: 0 6px 18px rgba(20, 25, 35, 0.12);
}
.stats-head { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 16px; }
.stats-head h3 { margin: 0; font-size: 18px; font-weight: 800; color: #e9c46a; }
.stats-total { font-size: 20px; font-weight: 800; color: #e9c46a; font-variant-numeric: tabular-nums; }
.stat-bars { display: flex; flex-direction: column; gap: 11px; }
.stat-row { display: grid; grid-template-columns: 46px 1fr 36px; align-items: center; gap: 14px; }
.stat-name { font-size: 13px; font-weight: 600; color: #f2f4f7; }
.stat-track { height: 7px; border-radius: 999px; background: #3a3f48; overflow: hidden; }
.stat-fill { height: 100%; border-radius: 999px; background: #f5f7fa; transition: width 0.25s ease; }
.stat-val { font-size: 13px; font-weight: 700; text-align: right; font-variant-numeric: tabular-nums; }

.block-heading {
  display: flex;
  align-items: center;
  gap: 9px;
  margin: 0 0 12px;
  font-size: 18px;
  font-weight: 800;
}
.heading-bar { width: 5px; height: 20px; border-radius: 4px; background: #e2655f; display: inline-block; }
.heading-bar.blue { background: #4d8fd1; }
.heading-bar.green { background: #4ea97c; }
.heading-bar.purple { background: #9673c9; }
.heading-bar.orange { background: #d9933c; }
.heading-bar.teal { background: #3fa7a3; }

.equip-section .block-heading { color: #2c3b4b; }
.equip-card {
  background: #fffdf7;
  border: 1px solid #efe2c4;
  border-radius: 18px;
  padding: 18px 20px;
}
:global(html.dark) .equip-card { background: #24261f; border-color: #464230; }
.equip-top { display: flex; align-items: center; gap: 14px; }
.equip-icon-wrap {
  width: 66px;
  height: 66px;
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 14px;
  background: #fdf4df;
  border: 1px solid #f0dfb8;
}
.equip-icon-wrap img { width: 56px; height: 56px; object-fit: contain; }
.equip-meta { flex: 1; min-width: 0; }
.equip-meta h4 { margin: 0 0 5px; font-size: 18px; font-weight: 800; }
.equip-meta p { margin: 0; font-size: 13px; font-weight: 700; color: #b89135; }
.equip-more {
  border: 1px solid #e4d8bf;
  background: #ffffff;
  color: #7b679b;
  font-weight: 700;
  font-size: 13px;
  padding: 7px 13px;
  border-radius: 10px;
  cursor: pointer;
}
.equip-desc {
  margin-top: 14px;
  padding: 14px 16px;
  border: 1px solid #e6dcc6;
  border-radius: 12px;
  background: #ffffff;
  font-size: 14px;
  line-height: 1.7;
  font-weight: 600;
  color: #2c3036;
}
:global(html.dark) .equip-desc { background: #2d2f26; border-color: #484536; color: #e6e8ec; }
.equip-extra { margin-top: 10px; font-size: 12px; color: #6c5d3f; }
.equip-extra p { margin: 4px 0; }
.equip-tiers { margin-top: 14px; }
.tiers-caption { margin: 0 0 8px; font-size: 12px; font-weight: 600; color: #a39a8c; }
.tier-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.tier-box {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 12px 14px;
  border: 1px solid;
  border-radius: 12px;
}
.tier-quality { font-size: 13px; font-weight: 700; }
.tier-value { font-size: 24px; font-weight: 800; line-height: 1.15; }
.tier-cp { font-size: 12px; font-weight: 700; opacity: 0.75; }

.panel-block {
  background: #ffffff;
  border: 1px solid #e3eaf3;
  border-radius: 18px;
  padding: 18px 22px;
}
:global(html.dark) .panel-block { background: #1f2732; border-color: #2c3644; }

.skill-list { display: flex; flex-direction: column; gap: 10px; }
.skill-item {
  display: grid;
  grid-template-columns: 52px minmax(0, 1fr) auto;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 12px;
  background: #f7f9fc;
}
:global(html.dark) .skill-item { background: #26303c; }
.skill-icon {
  width: 52px;
  height: 52px;
  border-radius: 12px;
  overflow: hidden;
  background: #e6edf6;
  display: flex;
  align-items: center;
  justify-content: center;
}
.skill-icon img { width: 100%; height: 100%; object-fit: cover; }
.skill-icon span { width: 100%; height: 100%; display: flex; align-items: center; justify-content: center; color: #fff; font-weight: 800; }
.skill-title-row { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; font-size: 13px; }
.skill-title-row strong { font-size: 15px; }
.skill-el { font-size: 11px; font-weight: 700; }
.skill-types { font-size: 11px; color: #8493a3; }
.skill-desc { margin: 5px 0 0; font-size: 13px; line-height: 1.65; color: #4c5c6d; }
:global(html.dark) .skill-desc { color: #b3c0cd; }
.skill-nums { display: flex; flex-direction: column; gap: 3px; align-items: flex-end; font-size: 11px; color: #7c8b9b; white-space: nowrap; }
.skill-nums b { color: #d2604f; font-size: 13px; }

.trait-list { margin-top: 14px; padding-top: 12px; border-top: 1px dashed #dde5ef; display: flex; flex-direction: column; gap: 10px; }
.trait-item { display: flex; gap: 10px; align-items: flex-start; }
.trait-item img { width: 34px; height: 34px; border-radius: 8px; flex: 0 0 auto; }
.trait-item strong { font-size: 14px; }
.trait-item p { margin: 3px 0 0; font-size: 13px; line-height: 1.6; color: #566778; }

.habitat-tags { display: flex; flex-wrap: wrap; gap: 8px; }
.collapsible-head { display: flex; justify-content: space-between; align-items: center; cursor: pointer; font-size: 13px; color: #7b8a9b; }
.collapsible-head .block-heading { margin-bottom: 0; }
.ascension-list { margin-top: 12px; display: flex; flex-direction: column; gap: 8px; }
.asc-row {
  display: grid;
  grid-template-columns: 42px 58px 1fr;
  gap: 6px 10px;
  padding: 9px 12px;
  border-radius: 10px;
  background: #f7f6fb;
  font-size: 12px;
}
:global(html.dark) .asc-row { background: #272634; }
.asc-tier { font-weight: 800; color: #7959a8; }
.asc-level { color: #7b8794; }
.asc-bonus { font-weight: 700; color: #3d4f61; }
:global(html.dark) .asc-bonus { color: #cfd8e2; }
.asc-mats { grid-column: 3; color: #7b6b8c; line-height: 1.5; }

.research-meta { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 10px; }
.research-task { padding: 9px 12px; border-radius: 10px; background: #faf8f4; margin-bottom: 7px; font-size: 13px; }
:global(html.dark) .research-task { background: #292923; }
.research-task strong { margin-right: 10px; }
.research-milestones { font-size: 12px; color: #a37832; font-weight: 700; }
.research-task p { margin: 4px 0 0; font-size: 12px; color: #6e7a87; }

.eco-list { margin-top: 12px; display: flex; flex-direction: column; gap: 12px; }
.eco-item { padding: 16px 18px; border-radius: 14px; background: #f4f8fb; }
:global(html.dark) .eco-item { background: #232e39; }
.eco-item h4 { margin: 0 0 6px; font-size: 16px; font-weight: 800; color: #1c2b3a; }
:global(html.dark) .eco-item h4 { color: #edf3f9; }
.eco-item .eco-clue { margin: 0 0 12px; font-size: 13px; color: #5d6e7e; }
.eco-trigger { display: flex; gap: 12px; margin: 0; font-size: 13px; color: #33475a; }
.eco-trigger span { flex: 0 0 auto; font-weight: 700; color: #1f3040; }
:global(html.dark) .eco-trigger, :global(html.dark) .eco-trigger span { color: #cbd6e1; }
.eco-toggle {
  margin: 10px 0 0;
  padding: 0;
  border: 0;
  background: transparent;
  color: #4b8b89;
  font-size: 12px;
  cursor: pointer;
}
.eco-toggle:hover { text-decoration: underline; }
.eco-item .eco-desc {
  margin: 12px 0 0;
  padding-top: 12px;
  border-top: 1px solid #dde5ee;
  font-size: 13px;
  line-height: 1.8;
  color: #4a5b6b;
}
:global(html.dark) .eco-item .eco-desc { border-color: #344251; color: #b7c5d2; }

@media (max-width: 960px) {
  .detail-grid { grid-template-columns: 1fr; }
  .profile-card { position: static; }
  .art-stage { height: 260px; }
}
@media (max-width: 640px) {
  .aniimo-detail-overlay { padding: 0; }
  .aniimo-detail { border-radius: 0; }
  .aniimo-detail-head { flex-wrap: wrap; padding: 10px 14px; gap: 8px; }
  .aniimo-detail-main { padding: 12px; }
  .tier-grid { grid-template-columns: 1fr; }
  .skill-item { grid-template-columns: 44px 1fr; }
  .skill-nums { grid-column: 2; flex-direction: row; gap: 12px; align-items: center; }
  .eco-list { grid-template-columns: 1fr; }
}
</style>
