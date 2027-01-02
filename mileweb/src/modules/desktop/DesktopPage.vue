<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type CSSProperties } from 'vue'
import { useRouter } from 'vue-router'
import { releaseView } from '@/api/tools'
import { readAppAppearance } from '@/api/appCenter'
import type { Tool } from '@/api/types'
import { useHtmlApps } from '@/composables/useHtmlApps'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import { useWallpaper } from '@/stores/wallpaper'
import Icon from '@/components/Icon.vue'
import AppTileIcon from '@/components/AppTileIcon.vue'
import AccountMenu from '@/layouts/AccountMenu.vue'
import HtmlRunner from '@/runtime/HtmlRunner.vue'
import { openAppTab } from '@/runtime/openAppTab'
import DesktopSearch from './DesktopSearch.vue'
import DesktopWeather from './DesktopWeather.vue'
import AppDialog from '@/components/AppDialog.vue'
import { createDesktopBoard, snapDesktopAnchor } from './desktopBoard'

// 个人空间提供桌面搜索、响应式图标网格和 Dock。图标按「我的自建应用 / 标签类应用 / 应用库新增的应用」分类。
const store = useWorkspace()
const ui = useUi()
const wallpaper = useWallpaper()
const router = useRouter()
const { ownerId, htmlApps, hasSnapshot, loading, loadError, load, appLabel } = useHtmlApps()
// 导入旧备份或重置桌面时，重新初始化新的画布数据。
watch(() => store.desktop.board, (current) => {
  if (!current) store.desktop.board = createDesktopBoard()
}, { immediate: true, flush: 'sync' })
const board = computed(() => store.desktop.board!)
const grid = ref<HTMLElement>()
const expandedFolder = ref('')
const folderEditor = ref<{ id: string; name: string }>()
const moveEditor = ref<{ key: string; folder: string }>()
const dragKey = ref('')
const folderTarget = ref('')
const runner = ref<InstanceType<typeof HtmlRunner>>()
const now = ref(new Date())
const query = ref('')
const dragged = ref<number | null>(null)
const dropTarget = ref<number | null>(null)
const organizing = ref(false)
const settingsOpen = ref(false)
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
// 等待首次完整布局；之后同步时保留当前图标，直到新列表一次性替换。
const waitingForIcons = computed(() => store.isAccount && (ownerId.value === null
  ? store.restoringAccount
  : !hasSnapshot.value && !loadError.value))
const visibleHtmlApps = computed(() => {
  return htmlApps.value.map((app) => {
    const label = appLabel(app)
    const match =
      !keyword.value ||
      [label, app.fileName].some((text) => text.toLowerCase().includes(keyword.value))
    return { app, label, match, appearance: readAppAppearance(app.appearanceJson) }
  })
})
const visibleTools = computed(() => filtered.value)
// 标签类与工具一致：搜索未命中时淡化而不是直接消失。
const visibleTags = computed(() =>
  store.tags.map((tag) => ({
    tag,
    match:
      !keyword.value ||
      [tag.name, tag.url].some((text) => text.toLowerCase().includes(keyword.value)),
  })),
)
// 保留手动吸附的位置，自动摆放的快捷方式集中在独立分区。
const collections = computed(() => [
  ...board.value.folders.map((folder) => ({ ...folder, kind: 'folder' as const })),
  { id: '', name: '', kind: 'pinned' as const },
  { id: '', name: '', kind: 'free' as const },
].map((collection) => {
  const includes = (key: string) => {
    if ((board.value.membership[key] ?? '') !== collection.id) return false
    return collection.kind === 'folder' ||
      Boolean(board.value.anchors[key]) === (collection.kind === 'pinned')
  }
  return {
    ...collection,
    pages: visibleHtmlApps.value.filter(({ app }) => includes('html:' + app.appCode)),
    tools: visibleTools.value.filter(({ tool }) => includes('tool:' + tool.id)),
    tags: visibleTags.value.filter(({ tag }) => includes('tag:' + tag.id)),
  }
}).filter((collection) => collection.kind === 'folder' ||
  collection.pages.length || collection.tools.length || collection.tags.length))

function editFolder(id = '') {
  menu.value = null
  folderEditor.value = { id, name: board.value.folders.find((item) => item.id === id)?.name ?? '' }
}

function saveFolder() {
  const editor = folderEditor.value
  if (!editor?.name.trim()) return
  const name = editor.name.trim()
  if (board.value.folders.some((item) => item.name === name && item.id !== editor.id)) {
    return ui.toast('已有同名文件夹')
  }
  const existing = board.value.folders.find((item) => item.id === editor.id)
  if (existing) {
    existing.name = name
  } else {
    if (board.value.folders.length >= 100) return ui.toast('桌面文件夹最多 100 个')
    const id = 'folder-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 8)
    board.value.folders.push({ id, name })
  }
  folderEditor.value = undefined
}

function removeFolder(id: string) {
  const folder = board.value.folders.find((item) => item.id === id)
  if (!folder) return
  folderEditor.value = undefined
  ui.confirm('移除文件夹？', '文件夹中的应用会回到桌面。', '移除文件夹', () => {
    board.value.folders = board.value.folders.filter((item) => item.id !== id)
    for (const [key, folderId] of Object.entries(board.value.membership)) {
      if (folderId === id) delete board.value.membership[key]
    }
    delete board.value.anchors['folder:' + id]
  })
}

function moveToFolder(key: string, folder: string) {
  if (folder) board.value.membership[key] = folder
  else delete board.value.membership[key]
  delete board.value.anchors[key]
}

function chooseFolder() {
  const target = menu.value
  const key = target?.tagId ? 'tag:' + target.tagId : target?.appCode
    ? 'html:' + target.appCode : target?.id !== undefined ? 'tool:' + target.id : ''
  menu.value = null
  if (key) moveEditor.value = { key, folder: board.value.membership[key] ?? '' }
}

function freeStyle(key: string): CSSProperties {
  const anchor = board.value.anchors[key]
  if (!anchor) return {}
  return {
    '--desktop-column': String(anchor.column),
    '--desktop-row': String(anchor.row),
  }
}

function startBoardDrag(event: DragEvent, key: string) {
  dragKey.value = key
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', key)
  }
}

function finishBoardDrag() {
  dragKey.value = ''
  folderTarget.value = ''
  dragEnd()
}

function dropInFolder(event: DragEvent, id: string) {
  if (!dragKey.value || dragKey.value.startsWith('folder:')) return
  event.stopPropagation()
  moveToFolder(dragKey.value, id)
  finishBoardDrag()
}

function dropOnTool(event: DragEvent, id: number) {
  if (!board.value.membership[dragKey.value]) drop(id)
  placeOnBoard(event)
}

function placeOnBoard(event: DragEvent) {
  const key = dragKey.value
  const area = grid.value
  if (!key || !area) return
  const folder = key.startsWith('folder:')
  if (!folder) moveToFolder(key, '')
  // 桌面窄屏自动换行，宽屏编辑时按标注的 24 列网格吸附。
  if (matchMedia('(min-width: 1000px)').matches) {
    const rect = area.getBoundingClientRect()
    const gridStyle = getComputedStyle(area)
    const rowHeight = Number.parseFloat(gridStyle.gridAutoRows) + Number.parseFloat(gridStyle.rowGap)
    const columnGap = Number.parseFloat(gridStyle.columnGap)
    const columnPitch = (area.clientWidth + columnGap) / 24
    const target = {
      column: Math.floor((event.clientX - rect.left + columnGap / 2) / columnPitch) + 1,
      row: Math.floor((event.clientY - rect.top - Number.parseFloat(gridStyle.paddingTop) + area.scrollTop) / rowHeight) + 1,
    }
    board.value.anchors[key] = snapDesktopAnchor(target, key, board.value.anchors)
  }
  finishBoardDrag()
}

function focusQuickSearch() {
  void nextTick(() => document.querySelector<HTMLInputElement>('#q')?.focus())
}

function toggleDesktopSize() {
  store.desktop.size = store.desktop.size === 'compact' ? 'normal' : 'compact'
}

const hasVisibleIcons = computed(
  () =>
    visibleHtmlApps.value.some((item) => item.match) ||
    visibleTools.value.some((item) => item.match) ||
    visibleTags.value.some((item) => item.match),
)
function clearDesktopFilter() {
  query.value = ''
}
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
function openAppDetail(appCode?: string) {
  menu.value = null
  if (appCode) void router.push(`/appcenter/apps/${appCode}`)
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
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - 250)),
    ...target,
  }
}
function openTagContext(event: MouseEvent, tagId: string) {
  event.preventDefault()
  event.stopPropagation()
  cancelScheduled()
  menu.value = {
    x: Math.min(event.clientX, window.innerWidth - 175),
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - 190)),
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
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - 170)),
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
function openAddIcon() {
  settingsOpen.value = false
  menu.value = null
  ui.open('addIcon')
}

function dragStart(event: DragEvent, id: number) {
  dragged.value = id
  startBoardDrag(event, 'tool:' + id)
}
function dragEnd() {
  dragged.value = null
  dropTarget.value = null
}
function drop(targetId: number) {
  const key = dragKey.value
  if (key && !key.startsWith('tool:')) return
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
function openWallpaperLibrary() {
  menu.value = null
  settingsOpen.value = false
  ui.open('wallpaper')
}
function toggleOrganize() {
  organizing.value = !organizing.value
  ui.toast(organizing.value ? '可以拖动图标调整位置' : '桌面布局已保存')
}
function toggleOrganizeFromMenu() {
  menu.value = null
  toggleOrganize()
}
async function syncApps() {
  if (ownerId.value === null || loading.value) return
  if (await load()) ui.toast('应用已同步')
  else if (loadError.value) ui.toast(loadError.value)
}
function openAppCenter(section?: 'discover') {
  settingsOpen.value = false
  menu.value = null
  void router.push({ path: '/appcenter', query: section ? { section } : {} })
}
function outside(event: Event) {
  const target = event.target as HTMLElement
  if (!target.closest('.settings-panel') && !target.closest('[data-tip="桌面设置"], .desktop-top-settings'))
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
  <div class="desktop" id="desktop" :class="{ organizing, compact: store.desktop.size === 'compact' }" @contextmenu="openBlankContext">
    <div
      id="wallpaper"
      class="wallpaper"
      :class="{ 'wallpaper-shaded': wallpaper.choice.kind === 'preset' }"
      :style="{ backgroundColor: wallpaper.view.color }"
      aria-hidden="true"
    >
      <img v-if="wallpaper.view.src" :src="wallpaper.view.src" :style="{ filter: wallpaper.view.filter }" alt="" />
    </div>

    <header class="desktop-top">
      <div class="top-left">
        <span class="top-brand"><Icon name="layers" :size="15" />MileDock</span>
        <span>我的空间</span>
      </div>
      <div class="top-right">
        <div class="desktop-status-actions" role="group" aria-label="空间快捷操作">
          <button type="button" title="发现灵感" aria-label="发现灵感" @click="openAppCenter('discover')">
            <Icon name="compass" :size="15" />
          </button>
          <button type="button" title="壁纸库" aria-label="更换背景" @click="openWallpaperLibrary">
            <Icon name="pic" :size="15" />
          </button>
          <button type="button" title="新建文件夹" aria-label="新建文件夹" @click="editFolder()">
            <Icon name="folder" :size="15" />
          </button>
        </div>
        <AccountMenu compact />
        <button type="button" class="desktop-top-settings" title="桌面设置" aria-label="设置快捷入口" @click="toggleSettings">
          <Icon name="gear" :size="16" />
        </button>
        <button type="button" class="organize" id="organizeBtn" :aria-pressed="organizing" @click="toggleOrganize">
          <Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}
        </button>
      </div>
    </header>

    <section class="center-stage">
      <div class="clock" id="clock">{{ time }}</div>
      <div class="date" id="date">
        {{ date }} <span aria-hidden="true">·</span>
        <DesktopWeather />
        <span id="greeting" class="desktop-greeting">{{ greeting }}</span>
      </div>
      <DesktopSearch v-model="query" :tools="tools" @launch-first="openSelected" />
      <button
        v-if="!hasSnapshot && loadError"
        type="button"
        class="html-load-error"
        :title="loadError"
        @click="syncApps"
      >
        应用同步失败，点击重试
      </button>
      <p v-if="waitingForIcons" class="desktop-loading" role="status">正在准备桌面应用…</p>
      <div v-else ref="grid" class="desktop-grid" id="desktopGrid" @dragover.prevent @drop.prevent="placeOnBoard">
        <component
          :is="collection.id ? 'section' : 'div'"
          v-for="collection in collections"
          :key="collection.id || collection.kind"
          :class="collection.id ? 'desktop-folder' : 'desktop-free-tiles'"
          :data-placement="collection.kind"
          :aria-label="collection.id ? collection.name : collection.kind === 'free' ? '桌面快捷方式' : undefined"
          :data-expanded="!!keyword || expandedFolder === collection.id"
          :data-drop-target="!!collection.id && folderTarget === collection.id"
          :style="collection.id ? freeStyle('folder:' + collection.id) : undefined"
          @dragover="collection.id && (folderTarget = collection.id)"
          @drop="collection.id && dropInFolder($event, collection.id)"
        >
          <div v-if="collection.id" class="folder-header">
            <button
              type="button"
              :aria-label="'展开文件夹 ' + collection.name"
              :aria-expanded="expandedFolder === collection.id"
              :draggable="organizing"
              @click="expandedFolder = expandedFolder === collection.id ? '' : collection.id"
              @dragstart.stop="startBoardDrag($event, 'folder:' + collection.id)"
              @dragend="finishBoardDrag"
              @dblclick.stop="editFolder(collection.id)"
            ><Icon name="folder" :size="14" /> <span>{{ collection.name }}</span></button>
            <button
              v-if="organizing"
              type="button"
              :aria-label="'编辑文件夹 ' + collection.name"
              @click="editFolder(collection.id)"
            ><Icon name="edit" :size="14" /></button>
          </div>
          <div class="folder-items">
            <button
              v-for="{ app, label, match, appearance } in collection.pages"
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
              :style="collection.id ? undefined : freeStyle('html:' + app.appCode)"
              :draggable="organizing"
              @dragstart.stop="startBoardDrag($event, 'html:' + app.appCode)"
              @dragend="finishBoardDrag"
              @click="runner?.openApp(app.appCode)"
              @contextmenu="openContext($event, { appCode: app.appCode })"
            >
              <AppTileIcon class="icon-tile tile-teal" :appearance="appearance" fallback="code" :size="26" />
              <span class="icon-label">{{ runner?.opening === app.appCode ? '打开中…' : label }}</span>
            </button>
            <div
              v-for="{ tool, match } in collection.tools"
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
              :style="{ ...(collection.id ? {} : freeStyle('tool:' + tool.id)), opacity: match ? '1' : '.22', pointerEvents: match ? 'auto' : 'none' }"
              :draggable="organizing"
              @click="schedule($event as PointerEvent, tool.id, () => openTool(tool.id))"
              @dblclick="editTool(tool.id)"
              @dragstart.stop="dragStart($event, tool.id)"
              @dragend="finishBoardDrag"
              @dragover.prevent="dropTarget = dragged !== tool.id ? tool.id : null"
              @dragleave="dropTarget = null"
              @drop.prevent.stop="collection.id ? dropInFolder($event, collection.id) : dropOnTool($event, tool.id)"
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
              v-for="{ tag, match } in collection.tags"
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
              :style="{ ...(collection.id ? {} : freeStyle('tag:' + tag.id)), opacity: match ? '1' : '.22', pointerEvents: match ? 'auto' : 'none' }"
              :draggable="organizing"
              @dragstart.stop="startBoardDrag($event, 'tag:' + tag.id)"
              @dragend="finishBoardDrag"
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
        </component>
      </div>
      <div v-if="!waitingForIcons && !hasVisibleIcons" class="desk-empty" role="status">
        <span>{{ keyword ? `没有找到「${query.trim()}」对应的图标` : '这个分类下还没有图标' }}</span>
        <button type="button" @click="clearDesktopFilter">显示全部</button>
      </div>
    </section>

    <div class="desk-bottom">
      <div class="dock">
        <button
          type="button"
          class="dock-btn"
          data-tip="应用中心"
          aria-label="我的应用"
          @click="openAppCenter()"
        >
          <Icon name="grid" :size="22" />
        </button>
        <button type="button" class="dock-btn" data-tip="快捷启动" aria-label="快捷启动" @click="focusQuickSearch">
          <Icon name="clock" :size="22" />
        </button>
        <button
          type="button" class="dock-btn" data-tip="视图切换" aria-label="视图切换" :aria-pressed="store.desktop.size === 'compact'"
          @click="toggleDesktopSize"
        ><Icon name="copy" :size="22" /></button>
        <button
          v-if="ownerId !== null"
          type="button" class="dock-btn" data-tip="同步应用" aria-label="同步应用"
          :aria-busy="loading" :disabled="loading" @click="syncApps"
        ><Icon name="sync" :size="22" /></button>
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
          <Icon name="gear" :size="22" />
        </button>
        <button
          type="button"
          class="dock-btn dock-add"
          data-tip="新增应用"
          aria-label="新增应用"
          @click="openAddIcon"
        >
          <Icon name="plus" :size="22" />
        </button>
      </div>
    </div>
    <div class="settings-panel" id="settingsPanel" :class="{ show: settingsOpen }">
      <h3>桌面偏好</h3>
      <button type="button" class="panel-secondary-btn mobile-discover" @click="openAppCenter('discover')"><Icon name="compass" :size="15" /> 发现灵感</button>
      <button type="button" class="panel-secondary-btn" @click="editFolder()"><Icon name="folder" :size="15" /> 新建文件夹</button>
      <div class="setting-row"><span>桌面图标</span><span>大号 · 网格</span></div>
      <button type="button" class="panel-secondary-btn" @click="openWallpaperLibrary">
        <Icon name="pic" :size="15" /> 壁纸库
      </button>
      <p class="settings-hint">
        单击打开应用，双击编辑图标；右键图标有更多操作。整理模式下可拖动图标与点右上角角标移除。
      </p>
      <button type="button" class="add-icon-btn" @click="openAddIcon">
        <Icon name="plus" :size="14" /> 新增应用
      </button>
      <button type="button" class="panel-secondary-btn" @click="toggleOrganize">
        <Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}
      </button>
    </div>

    <div
      class="context-menu"
      id="contextMenu"
      :class="{ show: !!menu }"
      :style="menu ? { left: menu.x + 'px', top: menu.y + 'px' } : undefined"
    >
      <template v-if="menu?.blank">
        <button type="button" @click="openAddIcon"><Icon name="plus" :size="14" /> 新增应用</button>
        <button type="button" @click="toggleOrganizeFromMenu"><Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}</button>
        <button type="button" @click="openWallpaperLibrary"><Icon name="pic" :size="14" /> 壁纸库</button>
        <button type="button" @click="openSettingsFromMenu"><Icon name="gear" :size="14" /> 桌面设置</button>
      </template>
      <template v-else-if="menu?.tagId">
        <button
          type="button"
          @click="openTag(store.tags.find((t) => t.id === menu?.tagId))"
        >
          <Icon name="external" :size="14" /> 打开链接
        </button>
        <button type="button" @click="editTag(menu.tagId)"><Icon name="edit" :size="14" /> 编辑图标</button>
        <button type="button" @click="deleteTag(menu.tagId)"><Icon name="trash" :size="14" /> 移除图标</button>
      </template>
      <template v-else>
        <button type="button" @click="openSelected"><Icon name="external" :size="14" /> 打开</button>
        <button type="button" @click="openSelectedTab"><Icon name="share" :size="14" /> 在新标签页打开</button>
        <button v-if="menu?.id !== undefined" type="button" @click="editTool(menu.id)"><Icon name="edit" :size="14" /> 编辑图标</button>
        <button v-if="menu?.appCode" type="button" @click="openAppDetail(menu.appCode)"><Icon name="layers" :size="14" /> 查看应用详情</button>
        <button v-if="menu?.id !== undefined" type="button" @click="toggleOrganizeFromMenu"><Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}</button>
      </template>
      <button v-if="menu && !menu.blank && organizing" type="button" @click="chooseFolder"><Icon name="folder" :size="14" /> 移动到文件夹</button>
      <button v-if="!menu?.blank" type="button" @click="openAddIcon"><Icon name="plus" :size="14" /> 新增应用</button>
    </div>
    <AppDialog
      v-if="folderEditor"
      :title="folderEditor.id ? '编辑桌面文件夹' : '新建桌面文件夹'"
      :close-action="() => { folderEditor = undefined }"
    >
      <form @submit.prevent="saveFolder">
        <label>文件夹名称<input v-model="folderEditor.name" required maxlength="24" /></label>
        <div class="dialogFoot8">
          <button v-if="folderEditor.id" type="button" class="btn btn-danger" @click="removeFolder(folderEditor.id)">移除文件夹</button>
          <button type="submit" class="btn btn-primary" :disabled="!folderEditor.name.trim()">保存</button>
        </div>
      </form>
    </AppDialog>
    <AppDialog v-if="moveEditor" title="移动到文件夹" :close-action="() => { moveEditor = undefined }">
      <form @submit.prevent="moveToFolder(moveEditor.key, moveEditor.folder); moveEditor = undefined">
        <label>文件夹<select v-model="moveEditor.folder">
          <option value="">桌面</option>
          <option v-for="folder in board.folders" :key="folder.id" :value="folder.id">{{ folder.name }}</option>
        </select></label>
        <div class="dialogFoot8"><button type="submit" class="btn btn-primary">移动</button></div>
      </form>
    </AppDialog>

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
