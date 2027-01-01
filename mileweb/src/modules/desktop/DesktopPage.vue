<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { releaseView } from '@/api/tools'
import { readAppAppearance } from '@/api/appCenter'
import type { Tool } from '@/api/types'
import { useHtmlApps } from '@/composables/useHtmlApps'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import Icon from '@/components/Icon.vue'
import AppTileIcon from '@/components/AppTileIcon.vue'
import AccountMenu from '@/layouts/AccountMenu.vue'
import HtmlRunner from '@/runtime/HtmlRunner.vue'
import { openAppTab } from '@/runtime/openAppTab'
import DesktopSearch from './DesktopSearch.vue'

// 个人空间提供桌面搜索、响应式图标网格和 Dock。图标按「我的自建应用 / 标签类应用 / 应用库新增的应用」分类。
const store = useWorkspace()
const ui = useUi()
const router = useRouter()
const { ownerId, htmlApps, loadError, load, appLabel } = useHtmlApps()
const runner = ref<InstanceType<typeof HtmlRunner>>()
const now = ref(new Date())
const query = ref('')
const dragged = ref<number | null>(null)
const dropTarget = ref<number | null>(null)
const organizing = ref(false)
const settingsOpen = ref(false)
const category = ref<'all' | 'self' | 'tag' | 'library'>('all')
const brokenTags = ref<string[]>([])
const menu = ref<{
  x: number
  y: number
  id?: number
  appCode?: string
  tagId?: string
  blank?: boolean
} | null>(null)

const weekdays = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
const clockFormat = new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false })
const time = computed(() => clockFormat.format(now.value))
const date = computed(
  () => `${now.value.getMonth() + 1}月${now.value.getDate()}日 ${weekdays[now.value.getDay()]}`,
)
const greeting = computed(() => {
  const h = now.value.getHours()
  return h < 6
    ? '夜深了，注意休息'
    : h < 11
      ? '早上好，开启新一天'
      : h < 14
        ? '午后好，保持好奇'
        : h < 18
          ? '下午好，继续创造'
          : '美好的夜晚'
})
const wallFilter = computed(() =>
  store.wall === 1
    ? 'hue-rotate(24deg) saturate(.78) brightness(1.08)'
    : store.wall === 2
      ? 'hue-rotate(35deg) brightness(.62) saturate(.9)'
      : 'none',
)

// 桌面工具沿用 store.order 中的顺序，默认与原型一致展示 8 个已发布工具。
const tools = computed(() =>
  store.order
    .map((id) => store.apps[id])
    .filter((a) => a?.owned && !a.deleted && !a.hidden)
    .map(releaseView),
)
const keyword = computed(() => query.value.trim().toLowerCase())
const filtered = computed(() =>
  tools.value.map((tool) => ({
    tool,
    match: !keyword.value || store.matches(tool, keyword.value),
  })),
)
const categories = computed(() => [
  {
    id: 'all' as const,
    label: '全部图标',
    count: htmlApps.value.length + tools.value.length + store.tags.length,
  },
  {
    id: 'self' as const,
    label: '我的自建应用',
    count: htmlApps.value.length + tools.value.filter((t) => t.mine).length,
  },
  { id: 'tag' as const, label: '标签类应用', count: store.tags.length },
  {
    id: 'library' as const,
    label: '应用库新增的应用',
    count: tools.value.filter((t) => !t.mine).length,
  },
])
// 账号网页排在本机工具之前，不参与本机桌面的拖动排序与备份。
const showHtmlApps = computed(() => category.value === 'all' || category.value === 'self')
const visibleHtmlApps = computed(() => {
  if (!showHtmlApps.value) return []
  return htmlApps.value.map((app) => {
    const label = appLabel(app)
    const match =
      !keyword.value ||
      [label, app.fileName].some((text) => text.toLowerCase().includes(keyword.value))
    return { app, label, match, appearance: readAppAppearance(app.appearanceJson) }
  })
})
const visibleTools = computed(() =>
  filtered.value.filter(({ tool }) => {
    if (category.value === 'tag') return false
    return category.value === 'all' || (category.value === 'self') === tool.mine
  }),
)
const visibleTags = computed(() =>
  !keyword.value && (category.value === 'all' || category.value === 'tag') ? store.tags : [],
)
// 右键菜单操作当前工具，搜索则以网格中第一个匹配项为准，异步加载后同步更新。
const selected = computed(() => {
  if (menu.value) return menu.value.appCode ?? menu.value.id
  if (!keyword.value) return
  return (
    visibleHtmlApps.value.find(({ match }) => match)?.app.appCode ??
    visibleTools.value.find(({ match }) => match)?.tool.id
  )
})
function categoryOf(tool: Tool) {
  return tool.mine ? 'self' : 'library'
}
function tagInk(color: string) {
  const hex = color.replace('#', '')
  if (!/^[0-9a-f]{6}$/i.test(hex)) return '#fff'
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
  return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.6 ? '#202d27' : '#fff'
}
function isBrandIcon(icon: string) {
  return icon.endsWith('.svg') || icon.startsWith('data:image/svg+xml')
}

// 桌面保留各工具的配色，图标与搜索结果共用工具本身的定义。
const tileColors: Record<number, string> = {
  0: 'tile-violet',
  1: 'tile-teal',
  2: 'tile-blue',
  3: 'tile-amber',
  4: 'tile-coral',
  6: 'tile-sky',
  7: 'tile-purple',
  8: 'tile-yellow',
}

// 鼠标保留双击编辑窗口，先显示按下反馈。触屏和辅助技术的激活立即打开。
const pendingIcon = ref<number | string>()
let clickTimer: ReturnType<typeof setTimeout> | undefined
function schedule(event: PointerEvent, icon: number | string, action: () => void) {
  cancelScheduled()
  if (event.pointerType === 'touch' || event.detail === 0) {
    action()
    return
  }
  pendingIcon.value = icon
  clickTimer = setTimeout(() => {
    pendingIcon.value = undefined
    action()
  }, 210)
}
function cancelScheduled() {
  clearTimeout(clickTimer)
  pendingIcon.value = undefined
}
function openTool(id: number) {
  ui.run(id)
}
function editTool(id: number) {
  cancelScheduled()
  ui.open('addIcon', -1, '', id)
}
function openSelected() {
  if (typeof selected.value === 'string') void runner.value?.openApp(selected.value)
  else if (typeof selected.value === 'number') openTool(selected.value)
  menu.value = null
}
function openSelectedTab() {
  const target = selected.value
  menu.value = null
  if (typeof target === 'string') openAppTab({ appCode: target })
  else if (typeof target === 'number') openAppTab({ toolId: target })
}
function pinSelected() {
  if (typeof selected.value !== 'number') return
  const tool = store.apps[selected.value]
  if (tool) tool.pinned = true
  ui.toast('桌面快捷方式已固定')
  menu.value = null
}
function removeToolIcon(id: number) {
  store.removeFromDesk(id)
}
function removeTagIcon(id: string) {
  deleteTag(id)
}
function openContext(event: MouseEvent, target: { id: number } | { appCode: string }) {
  event.preventDefault()
  event.stopPropagation()
  cancelScheduled()
  menu.value = {
    x: Math.min(event.clientX, window.innerWidth - 185),
    y: Math.min(event.clientY, window.innerHeight - 186),
    ...target,
  }
}
function openTagContext(event: MouseEvent, tagId: string) {
  event.preventDefault()
  event.stopPropagation()
  cancelScheduled()
  menu.value = {
    x: Math.min(event.clientX, window.innerWidth - 175),
    y: Math.min(event.clientY, window.innerHeight - 140),
    tagId,
  }
}
/** 空白区域右击拦截浏览器菜单，首项为「新增应用」。 */
function openBlankContext(event: MouseEvent) {
  const target = event.target as HTMLElement
  if (
    target.closest('.desk-icon, .settings-panel, .context-menu, .search-wrap, .dock, .desktop-top, .organize, dialog')
  )
    return
  event.preventDefault()
  cancelScheduled()
  menu.value = {
    x: Math.min(event.clientX, window.innerWidth - 175),
    y: Math.min(event.clientY, window.innerHeight - 160),
    blank: true,
  }
}
function openTag(tag?: { id: string; name: string; url: string }) {
  menu.value = null
  if (!tag) return
  if (!tag.url) return ui.toast('该标签暂未设置网址，可右键或双击图标编辑')
  window.open(tag.url, '_blank', 'noopener,noreferrer')
}
function editTag(tagId?: string) {
  if (!tagId) return
  cancelScheduled()
  menu.value = null
  ui.open('addIcon', -1, tagId)
}
function deleteTag(tagId?: string) {
  if (!tagId) return
  cancelScheduled()
  menu.value = null
  ui.confirm('移除标签图标？', '仅从个人空间移除该图标，不影响浏览器书签。', '移除图标', () =>
    store.removeTag(tagId!),
  )
}
function toggleCategory(id: 'all' | 'self' | 'tag' | 'library') {
  category.value = category.value === id ? 'all' : id
}
function openAddIcon() {
  settingsOpen.value = false
  menu.value = null
  ui.open('addIcon')
}

function dragStart(event: DragEvent, id: number) {
  dragged.value = id
  if (event.dataTransfer) event.dataTransfer.effectAllowed = 'move'
}
function dragEnd() {
  dragged.value = null
  dropTarget.value = null
}
function drop(targetId: number) {
  dropTarget.value = null
  const fromId = dragged.value
  if (fromId === null || fromId === targetId) return
  const from = store.order.indexOf(fromId)
  const to = store.order.indexOf(targetId)
  if (from < 0 || to < 0) return
  const next = store.order.slice()
  const [item] = next.splice(from, 1)
  next.splice(next.indexOf(targetId) + (from < to ? 1 : 0), 0, item)
  store.order.splice(0, store.order.length, ...next)
  ui.toast('桌面布局已调整')
}

function toggleSettings() {
  settingsOpen.value = !settingsOpen.value
}
function openSettingsFromMenu() {
  menu.value = null
  settingsOpen.value = true
}
function setWall(wall: number) {
  store.wall = wall
  ui.toast('壁纸已切换')
}
function toggleOrganize() {
  organizing.value = !organizing.value
  ui.toast(organizing.value ? '可以拖动图标调整位置' : '桌面布局已保存')
}
function toggleOrganizeFromMenu() {
  menu.value = null
  toggleOrganize()
}
function openAppCenter(section?: 'discover') {
  settingsOpen.value = false
  menu.value = null
  void router.push({ path: '/appcenter', query: section ? { section } : {} })
}
function outside(event: Event) {
  const target = event.target as HTMLElement
  if (!target.closest('.settings-panel') && !target.closest('[data-tip="桌面设置"]'))
    settingsOpen.value = false
  if (!target.closest('.context-menu')) menu.value = null
}
function escape(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  settingsOpen.value = false
  menu.value = null
}

let timer: number
onMounted(() => {
  // 桌面只显示到分钟，秒级校时不触发无意义的渲染。
  timer = window.setInterval(() => {
    const current = new Date()
    if (Math.floor(current.getTime() / 60_000) !== Math.floor(now.value.getTime() / 60_000)) {
      now.value = current
    }
  }, 1000)
  document.addEventListener('click', outside)
  document.addEventListener('keydown', escape)
})
onBeforeUnmount(() => {
  clearTimeout(clickTimer)
  clearInterval(timer)
  document.removeEventListener('click', outside)
  document.removeEventListener('keydown', escape)
})
</script>

<template>
  <div class="desktop" id="desktop" :class="{ organizing }" @contextmenu="openBlankContext">
    <div class="wallpaper" id="wallpaper" :style="{ filter: wallFilter }">
      <img src="@/assets/desktop-alpine-lake.jpg" alt="" aria-hidden="true" />
    </div>

    <div class="desktop-top">
      <div class="top-left">
        <span class="top-brand"><Icon name="layers" :size="15" />MileDock</span
        ><span>我的空间</span>
      </div>
      <div class="top-right">
        <span id="greeting">{{ greeting }}</span>
        <span class="top-pill"><Icon name="grid" :size="13" />个人桌面</span>
        <AccountMenu compact />
      </div>
    </div>

    <section class="center-stage">
      <div class="clock" id="clock">{{ time }}</div>
      <div class="date" id="date">{{ date }}</div>
      <DesktopSearch v-model="query" :tools="tools" @launch-first="openSelected" />
      <button
        v-if="showHtmlApps && loadError"
        type="button"
        class="html-load-error"
        :title="loadError"
        @click="load"
      >
        HTML 应用加载失败，点击重试
      </button>
      <div class="desktop-grid" id="desktopGrid">
        <button
          v-for="{ app, label, match, appearance } in visibleHtmlApps"
          :key="`html:${app.appCode}`"
          type="button"
          class="desk-icon html-icon"
          :class="{ selected: selected === app.appCode }"
          data-category="self"
          :data-name="app.name"
          :data-html-code="app.appCode"
          :aria-label="label"
          :aria-busy="runner?.opening === app.appCode"
          :title="`${label} · ${app.fileName} · 仅自己可见`"
          :disabled="!match"
          @click="runner?.openApp(app.appCode)"
          @contextmenu="openContext($event, { appCode: app.appCode })"
        >
          <AppTileIcon class="icon-tile tile-teal" :appearance="appearance" fallback="code" :size="26" />
          <span class="icon-label">{{ runner?.opening === app.appCode ? '打开中…' : label }}</span>
        </button>
        <div
          v-for="{ tool, match } in visibleTools"
          :key="tool.id"
          class="desk-icon"
          :class="{
            selected: selected === tool.id || pendingIcon === tool.id,
            dragging: dragged === tool.id,
            'drop-target': dropTarget === tool.id,
          }"
          role="button"
          tabindex="0"
          :data-category="categoryOf(tool)"
          :data-id="tool.id"
          :data-name="tool.name"
          :aria-label="tool.name"
          :title="`${tool.name} · 单击打开 / 双击编辑`"
          :style="{ opacity: match ? '1' : '.22', pointerEvents: match ? 'auto' : 'none' }"
          draggable="true"
          @click="schedule($event as PointerEvent, tool.id, () => openTool(tool.id))"
          @dblclick="editTool(tool.id)"
          @dragstart="dragStart($event, tool.id)"
          @dragend="dragEnd"
          @dragover.prevent="dropTarget = dragged !== tool.id ? tool.id : null"
          @dragleave="dropTarget = null"
          @drop.prevent="drop(tool.id)"
          @contextmenu="openContext($event, { id: tool.id })"
          @keydown.enter="openTool(tool.id)"
          @keydown.space.prevent="openTool(tool.id)"
        >
          <span class="icon-tile" :class="tileColors[tool.id] ?? 'tile-blue'">
            <Icon :name="tool.icon" :size="26" />
            <button
              v-if="organizing"
              type="button"
              class="icon-remove"
              :aria-label="`从桌面移除 ${tool.name}`"
              @click.stop="removeToolIcon(tool.id)"
              @contextmenu.stop
            >
              <Icon name="x" :size="11" />
            </button>
          </span>
          <span class="icon-label">{{ tool.name }}</span>
        </div>
        <!-- 标签类应用与工具共用网格，可创建、编辑与删除，单击打开网址、双击编辑。 -->
        <div
          v-for="tag in visibleTags"
          :key="tag.id"
          class="desk-icon tag-icon"
          :class="{ selected: pendingIcon === tag.id }"
          role="button"
          tabindex="0"
          data-category="tag"
          :data-name="tag.name"
          :data-tag-id="tag.id"
          :aria-label="tag.name"
          :title="`${tag.name} · 单击打开 / 双击编辑`"
          @click="schedule($event as PointerEvent, tag.id, () => openTag(tag))"
          @dblclick="editTag(tag.id)"
          @contextmenu="openTagContext($event, tag.id)"
          @keydown.enter="openTag(tag)"
          @keydown.space.prevent="openTag(tag)"
        >
          <span
            class="icon-tile"
            :style="{ '--tile-surface': tag.color, '--tile-ink': tagInk(tag.color) }"
          >
            <img
              v-if="tag.icon && !brokenTags.includes(tag.id)"
              :class="{ 'brand-icon': isBrandIcon(tag.icon) }"
              :src="tag.icon"
              alt=""
              draggable="false"
              @error="brokenTags.push(tag.id)"
            />
            <b v-else>{{ tag.text || tag.name.slice(0, 1).toUpperCase() }}</b>
            <button
              v-if="organizing"
              type="button"
              class="icon-remove"
              :aria-label="`从桌面移除 ${tag.name}`"
              @click.stop="removeTagIcon(tag.id)"
              @contextmenu.stop
            >
              <Icon name="x" :size="11" />
            </button>
          </span>
          <span class="icon-label">{{ tag.name }}</span>
        </div>
      </div>
    </section>

    <div class="desk-bottom">
      <div class="dock">
        <button
          type="button"
          class="dock-btn"
          data-tip="我的应用"
          aria-label="我的应用"
          @click="openAppCenter()"
        >
          <Icon name="grid" :size="20" />
        </button>
        <button
          type="button"
          class="dock-btn"
          data-tip="发现灵感"
          aria-label="发现灵感"
          @click="openAppCenter('discover')"
        >
          <Icon name="compass" :size="20" />
        </button>
        <span class="dock-sep"></span>
        <button
          type="button"
          class="dock-btn"
          data-tip="桌面设置"
          aria-label="桌面设置"
          aria-controls="settingsPanel"
          :aria-expanded="settingsOpen"
          @click="toggleSettings"
        >
          <Icon name="gear" :size="20" />
        </button>
        <button
          type="button"
          class="dock-btn"
          data-tip="帮助中心"
          aria-label="帮助中心"
          @click="ui.toast('帮助中心即将开放')"
        >
          <Icon name="help" :size="20" />
        </button>
      </div>
    </div>
    <button
      type="button"
      class="organize"
      id="organizeBtn"
      :aria-pressed="organizing"
      @click="toggleOrganize"
    >
      {{ organizing ? '完成整理' : '整理桌面' }}
    </button>

    <div class="settings-panel" id="settingsPanel" :class="{ show: settingsOpen }">
      <h3>桌面偏好</h3>
      <div class="setting-row"><span>桌面图标</span><span>大号 · 网格</span></div>
      <div class="setting-row"><span>壁纸主题</span></div>
      <div class="wallpaper-options">
        <button
          type="button"
          class="wallpaper-choice"
          :class="{ active: store.wall === 0 }"
          data-wall="sunset"
          title="暮色山湖"
          aria-label="暮色山湖"
          @click="setWall(0)"
        />
        <button
          type="button"
          class="wallpaper-choice"
          :class="{ active: store.wall === 1 }"
          data-wall="dawn"
          title="清晨薄雾"
          aria-label="清晨薄雾"
          @click="setWall(1)"
        />
        <button
          type="button"
          class="wallpaper-choice"
          :class="{ active: store.wall === 2 }"
          data-wall="night"
          title="深蓝夜色"
          aria-label="深蓝夜色"
          @click="setWall(2)"
        />
      </div>
      <div class="setting-row"><span>单击打开应用</span><span>已启用</span></div>
      <div class="setting-row"><span>桌面图标分类</span></div>
      <div class="category-chips" role="group" aria-label="桌面图标分类">
        <button
          v-for="cat in categories.slice(1)"
          :key="cat.id"
          type="button"
          :aria-pressed="category === cat.id"
          @click="toggleCategory(cat.id)"
        >
          <span>{{ cat.label }}</span><b>{{ cat.count }}</b>
        </button>
      </div>
      <button type="button" class="add-icon-btn" @click="openAddIcon">
        <Icon name="plus" :size="14" /> 新增应用
      </button>
    </div>

    <div
      class="context-menu"
      id="contextMenu"
      :class="{ show: !!menu }"
      :style="menu ? { left: menu.x + 'px', top: menu.y + 'px' } : undefined"
    >
      <template v-if="menu?.blank">
        <button type="button" @click="openAddIcon">新增应用</button>
        <button type="button" @click="toggleOrganizeFromMenu">整理桌面</button>
        <button type="button" @click="openSettingsFromMenu">桌面设置</button>
      </template>
      <template v-else-if="menu?.tagId">
        <button
          type="button"
          @click="openTag(store.tags.find((t) => t.id === menu?.tagId))"
        >
          打开链接
        </button>
        <button type="button" @click="editTag(menu.tagId)">编辑图标</button>
        <button type="button" @click="deleteTag(menu.tagId)">移除图标</button>
      </template>
      <template v-else>
        <button type="button" @click="openSelected">打开</button>
        <button type="button" @click="openSelectedTab">在新标签页打开</button>
        <template v-if="menu?.id !== undefined">
          <button type="button" @click="pinSelected">固定到桌面</button>
          <button type="button" @click="toggleOrganizeFromMenu">整理方式</button>
        </template>
      </template>
      <button v-if="!menu?.blank" type="button" @click="openAddIcon">新增应用</button>
    </div>
    <HtmlRunner
      v-if="ownerId !== null"
      :key="ownerId"
      ref="runner"
      :owner-id="ownerId"
      :apps="htmlApps"
      :app-label="appLabel"
      back-label="返回空间"
      @error="ui.toast"
    />
  </div>
</template>
