<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import Icon from '@/components/Icon.vue'
import ToolCard from './ToolCard.vue'
import { releaseView } from '@/api/tools'
import type { Tool } from '@/api/types'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

// 小游戏与收藏复用筛选视图，展现保存在本地的工具。
const props = defineProps<{ section: 'games' | 'fav' }>()
const route = useRoute()
const store = useWorkspace()
const ui = useUi()

type Tab = 'all' | 'owned' | 'favorite' | 'new'
const tabs = [
  ['all', 'compass', '全部工具'],
  ['owned', 'box', '已添加'],
  ['favorite', 'heart', '已收藏'],
  ['new', 'edit', '我的发布'],
] as const
const sorts = [
  ['default', '默认排序'],
  ['popular', '本地使用次数'],
  ['new', '最近更新'],
  ['name', '名称排序'],
] as const
const colors = ['#9281fc', '#46bfb3', '#ffad70', '#f27dad', '#76aaff']

const tab = ref<Tab>('all')
const filter = ref(-1)

const all = computed(() =>
  props.section === 'fav'
    ? store.live.filter((a) => a.fav).map(releaseView)
    : store.catalog,
)

// 进入页面时回到全部工具；小游戏默认选中休闲游戏分类。
watch(
  () => route.path,
  () => {
    tab.value = 'all'
    filter.value = props.section === 'games' ? 3 : -1
  },
  { immediate: true },
)

const inTab = (a: Tool, value: Tab) =>
  value === 'all' ||
  (value === 'owned' && a.owned) ||
  (value === 'favorite' && a.fav) ||
  (value === 'new' && a.mine && a.status === 'published')

const rows = computed(() => {
  const key = ui.query.trim().toLowerCase()
  const arr = all.value.filter(
    (a) => store.matches(a, key) && (filter.value < 0 || a.cat === filter.value) && inTab(a, tab.value),
  )
  const stamp = (a: Tool) => a.publishedAt || a.updatedAt || ''
  return [...arr].sort((a, b) => {
    switch (store.marketSort) {
      case 'popular':
        return b.uses - a.uses
      case 'new':
        return stamp(b).localeCompare(stamp(a)) || b.id - a.id
      case 'name':
        return a.name.localeCompare(b.name, 'zh-CN')
      default:
        return 0
    }
  })
})

const tabCounts = computed(() => {
  const count = (value: Tab) => all.value.filter((a) => inTab(a, value)).length
  return { all: all.value.length, owned: count('owned'), favorite: count('favorite'), new: count('new') }
})
const catCounts = computed(() => store.cats.map((_, i) => all.value.filter((a) => a.cat === i).length))

const filtered = computed(() => !!ui.query.trim() || filter.value >= 0 || tab.value !== 'all')
const title = computed(() => {
  if (ui.query.trim()) return '搜索结果'
  if (filter.value >= 0) return store.cats[filter.value]
  if (props.section === 'fav') return '我的收藏'
  return tabs.find(([value]) => value === tab.value)?.[2] ?? '工具集'
})

function chooseTab(value: Tab) {
  tab.value = value
  filter.value = -1
}

function chooseCategory(index: number) {
  tab.value = 'all'
  filter.value = index
}

function clearFilter() {
  ui.query = ''
  tab.value = 'all'
  filter.value = -1
}
</script>

<template>
  <div class="marketShell8">
    <aside class="side8">
      <h3>工具集</h3>
      <div class="snav8">
        <button
          v-for="([value, icon, label], index) in tabs" :key="value"
          :class="{ on: tab === value && filter < 0 }" @click="chooseTab(value)"
        >
          <Icon :name="icon" :size="16" />
          <span class="cut">{{ label }}</span>
          <small>{{ index === 0 ? tabCounts.all : tabCounts[value] }}</small>
        </button>
      </div>
      <div class="line8"></div>
      <h3>工具分类</h3>
      <div class="snav8">
        <button
          v-for="(name, index) in store.cats" :key="name" :class="{ on: filter === index }"
          @click="chooseCategory(index)"
        >
          <span :style="{ background: colors[index % colors.length] }" class="catDot" />
          <span class="cut">{{ name }}</span>
          <small>{{ catCounts[index] }}</small>
        </button>
      </div>
    </aside>
    <section class="marketMain8">
      <div class="head8">
        <div>
          <h2>{{ title }} <span class="count">{{ rows.length }} 个</span></h2>
          <p class="muted">先试用，再添加到自己的桌面。</p>
        </div>
      </div>
      <div class="tools8">
        <div class="row">
          <select v-model="store.marketSort" class="sel8" aria-label="工具排序">
            <option v-for="[value, label] in sorts" :key="value" :value="value">{{ label }}</option>
          </select>
          <button v-if="filtered" class="ghost" @click="clearFilter">清除筛选</button>
        </div>
        <div class="switch">
          <button aria-label="网格" :class="{ on: store.marketView === 'grid' }" @click="store.marketView = 'grid'">
            <Icon name="grid" :size="16" />
          </button>
          <button aria-label="列表" :class="{ on: store.marketView === 'list' }" @click="store.marketView = 'list'">
            <Icon name="list" :size="16" />
          </button>
        </div>
      </div>
      <div class="grid market8" :class="{ list: store.marketView === 'list' }">
        <ToolCard v-for="tool in rows" :key="tool.id" :tool />
      </div>
      <div v-if="!rows.length" class="empty">
        <Icon name="box" :size="36" />
        <h3>没有匹配的工具</h3>
        <p>换个关键词或分类试试。</p>
        <button class="ghost" @click="clearFilter">查看全部</button>
      </div>
      <p class="muted marketNote">收藏和工具使用记录保存在当前浏览器。</p>
    </section>
  </div>
</template>
