<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type CSSProperties } from 'vue'
import { useRouter } from 'vue-router'
import { releaseView } from '@/api/tools'
import { readAppAppearance, type AppAppearance } from '@/api/appCenter'
import type { HtmlApp } from '@/api/htmlApp'
import type { DeskTag, Tool } from '@/api/types'
import { useHtmlApps } from '@/composables/useHtmlApps'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import { useWallpaper } from '@/stores/wallpaper'
import Icon from '@/components/Icon.vue'
import AppTileIcon from '@/components/AppTileIcon.vue'
import CachedIcon from '@/components/CachedIcon.vue'
import AccountMenu from '@/layouts/AccountMenu.vue'
import HtmlRunner from '@/runtime/HtmlRunner.vue'
import { openAppTab } from '@/runtime/openAppTab'
import DesktopSearch from './DesktopSearch.vue'
import DesktopWeather from './DesktopWeather.vue'
import AppDialog from '@/components/AppDialog.vue'
import {
  DESKTOP_GRID_COLUMNS,
  createDesktopBoard,
  normalizeDesktopAnchor,
  snapDesktopAnchor,
} from './desktopBoard'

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
const activeFolderId = ref('')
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
// 一键清空二次确认：必须手动输入指定口令后才能执行。
const clearOpen = ref(false)
const clearInput = ref('')
const clearReady = computed(() => clearInput.value.trim() === '确认删除')
// 整理模式下可多选的图标键（标签与工具从桌面移除；自建 HTML 应用仅解除与我的空间的关联）。
const picked = ref<Set<string>>(new Set())
const pickedCount = computed(() => picked.value.size)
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
  return htmlApps.value
    // 从个人空间移除的网页应用仅隐藏桌面入口，仍保留在应用中心「我的应用」。
    .filter((app) => !store.htmlAppRemoved(app.appCode))
    .map((app) => {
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
type BoardItem =
  | { kind: 'html'; key: string; app: HtmlApp; label: string; match: boolean; appearance?: AppAppearance }
  | { kind: 'tool'; key: string; tool: Tool; match: boolean }
  | { kind: 'tag'; key: string; tag: DeskTag; match: boolean }

// 文件夹卡片占 3×2 格，内部按 3 列 × 2 行最多展示 6 个槽位；超过 6 个时第 6 格改为堆叠预览。
const FOLDER_MAX_SLOTS = 6
const FOLDER_STACK_PREVIEW_LIMIT = 5

// 文件夹与桌面快捷应用共处同一居中 CSS Grid（row dense）。
const collections = computed(() => [
  ...board.value.folders.map((folder) => ({ ...folder, kind: 'folder' as const })),
  { id: '', name: '', kind: 'desk' as const },
].map((collection) => {
  const includes = (key: string) => (board.value.membership[key] ?? '') === collection.id
  const pages = visibleHtmlApps.value.filter(({ app }) => includes('html:' + app.appCode))
  const folderTools = visibleTools.value.filter(({ tool }) => includes('tool:' + tool.id))
  const folderTags = visibleTags.value.filter(({ tag }) => includes('tag:' + tag.id))
  const items: BoardItem[] = [
    ...pages.map((item) => ({ kind: 'html' as const, key: 'html:' + item.app.appCode, ...item })),
    ...folderTools.map((item) => ({ kind: 'tool' as const, key: 'tool:' + item.tool.id, ...item })),
    ...folderTags.map((item) => ({ kind: 'tag' as const, key: 'tag:' + item.tag.id, ...item })),
  ]
  const overflow = collection.kind === 'folder' && items.length > FOLDER_MAX_SLOTS
  const visibleItems = overflow ? items.slice(0, FOLDER_STACK_PREVIEW_LIMIT) : items
  const stackItems = overflow ? items.slice(FOLDER_STACK_PREVIEW_LIMIT) : []
  return {
    ...collection,
    pages,
    tools: folderTools,
    tags: folderTags,
    items,
    visibleItems,
    stackItems,
    overflowCount: stackItems.length,
  }
}).filter((collection) => collection.kind === 'folder' || collection.items.length > 0))

const folderCollections = computed(() =>
  collections.value.filter((item) => item.kind === 'folder'),
)
const deskItems = computed<BoardItem[]>(() =>
  collections.value.find((item) => item.kind === 'desk')?.items ?? [],
)
const hasManualAnchors = computed(() => Object.keys(board.value.anchors).length > 0)
// 我的空间当前是否有可清空的内容（图标、标签、文件夹或布局）。
const hasSpaceContent = computed(
  () =>
    store.tags.length > 0 ||
    tools.value.length > 0 ||
    visibleHtmlApps.value.length > 0 ||
    board.value.folders.length > 0 ||
    Object.keys(board.value.membership).length > 0 ||
    Object.keys(board.value.anchors).length > 0 ||
    Object.keys(store.desktop.positions).length > 0,
)

function resetBoardAnchors() {
  menu.value = null
  settingsOpen.value = false
  board.value.anchors = {}
  ui.toast('桌面图标已归位对齐')
}

const activeFolder = computed(() =>
  activeFolderId.value
    ? collections.value.find((item) => item.kind === 'folder' && item.id === activeFolderId.value)
    : undefined,
)

function openFolderDialog(id: string) {
  if (!id) return
  cancelScheduled()
  menu.value = null
  activeFolderId.value = id
}

function closeFolderDialog() {
  activeFolderId.value = ''
}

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
    if (activeFolderId.value === id) activeFolderId.value = ''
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

function menuItemKey() {
  const target = menu.value
  if (!target || target.blank) return ''
  return target.tagId ? 'tag:' + target.tagId : target.appCode
    ? 'html:' + target.appCode : target.id !== undefined ? 'tool:' + target.id : ''
}

const menuItemInFolder = computed(() => {
  const key = menuItemKey()
  return key ? board.value.membership[key] ?? '' : ''
})

function chooseFolder() {
  const key = menuItemKey()
  menu.value = null
  if (key) moveEditor.value = { key, folder: board.value.membership[key] ?? '' }
}

function removeFromFolderViaMenu() {
  const key = menuItemKey()
  menu.value = null
  if (!key) return
  moveToFolder(key, '')
  ui.toast('已移出文件夹')
}

function freeStyle(key: string): CSSProperties {
  const anchor = board.value.anchors[key]
  if (!anchor) return {}
  const columns = gridColumnCount()
  const safe = normalizeDesktopAnchor(anchor, key, columns)
  return {
    '--desktop-column': String(safe.column),
    '--desktop-row': String(safe.row),
  }
}

function gridColumnCount(): number {
  const area = grid.value
  if (!area) return DESKTOP_GRID_COLUMNS
  const tracks = getComputedStyle(area).gridTemplateColumns.trim()
  if (!tracks || tracks === 'none') return DESKTOP_GRID_COLUMNS
  return tracks.split(/\s+/).length || DESKTOP_GRID_COLUMNS
}

function readGridMetrics(area: HTMLElement) {
  const style = getComputedStyle(area)
  const rect = area.getBoundingClientRect()
  const paddingLeft = Number.parseFloat(style.paddingLeft) || 0
  const paddingTop = Number.parseFloat(style.paddingTop) || 0
  const columnGap = Number.parseFloat(style.columnGap) || 0
  const rowGap = Number.parseFloat(style.rowGap) || 0
  const columns = gridColumnCount()
  const cellWidth = (area.clientWidth - paddingLeft - (Number.parseFloat(style.paddingRight) || 0) - columnGap * (columns - 1)) / columns
  const rowHeight = Number.parseFloat(style.gridAutoRows) || 82
  return {
    rect,
    paddingLeft,
    paddingTop,
    columnGap,
    rowGap,
    columns,
    columnPitch: cellWidth + columnGap,
    rowPitch: rowHeight + rowGap,
  }
}

function collectOccupiedAnchors(area: HTMLElement, excludeKey: string) {
  const metrics = readGridMetrics(area)
  const occupied: Record<string, { column: number; row: number }> = {}
  const nodes = area.querySelectorAll<HTMLElement>(':scope > [data-board-key]')
  for (const node of nodes) {
    const itemKey = node.dataset.boardKey
    if (!itemKey || itemKey === excludeKey) continue
    const itemRect = node.getBoundingClientRect()
    const col = Math.round((itemRect.left - metrics.rect.left - metrics.paddingLeft) / metrics.columnPitch) + 1
    const row = Math.round((itemRect.top - metrics.rect.top - metrics.paddingTop + area.scrollTop) / metrics.rowPitch) + 1
    occupied[itemKey] = normalizeDesktopAnchor({ column: col, row }, itemKey, metrics.columns)
  }
  return { occupied, metrics }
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

function onFolderDragOver(event: DragEvent, id: string) {
  if (!dragKey.value || dragKey.value.startsWith('folder:')) return
  event.preventDefault()
  folderTarget.value = id
}

function onFolderDragLeave(event: DragEvent, id: string) {
  const current = event.currentTarget as HTMLElement | null
  if (current?.contains(event.relatedTarget as Node | null)) return
  if (folderTarget.value === id) folderTarget.value = ''
}

function dropInFolder(event: DragEvent, id: string) {
  const key = dragKey.value
  if (!key || key.startsWith('folder:')) return
  event.stopPropagation()
  const alreadyIn = board.value.membership[key] === id
  if (!alreadyIn) {
    moveToFolder(key, id)
    ui.toast('已移入文件夹')
  }
  finishBoardDrag()
}

function dropOnTool(event: DragEvent, id: number) {
  const key = dragKey.value
  if (!key) return
  event.stopPropagation()
  if (key.startsWith('tool:') && !board.value.membership[key] && !board.value.anchors[key]) {
    drop(id)
    finishBoardDrag()
    return
  }
  placeOnBoard(event)
}

function placeOnBoard(event: DragEvent) {
  const key = dragKey.value
  const area = grid.value
  if (!key || !area) return
  const isFolder = key.startsWith('folder:')
  const wasInFolder = !isFolder && Boolean(board.value.membership[key])
  if (!isFolder) moveToFolder(key, '')
  const { occupied, metrics } = collectOccupiedAnchors(area, key)
  const target = {
    column: Math.floor((event.clientX - metrics.rect.left - metrics.paddingLeft + metrics.columnGap / 2) / metrics.columnPitch) + 1,
    row: Math.floor((event.clientY - metrics.rect.top - metrics.paddingTop + area.scrollTop + metrics.rowGap / 2) / metrics.rowPitch) + 1,
  }
  // 严格整格吸附：普通应用按 1×1，文件夹按 3×2，自动避开所有已占位单元。
  board.value.anchors[key] = snapDesktopAnchor(target, key, occupied, metrics.columns)
  if (wasInFolder) ui.toast('已移出文件夹')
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
    target.closest('.desk-icon, .folder-card, .folder-label-row, .settings-panel, .context-menu, .search-wrap, .dock, .desktop-top, .organize, dialog')
  )
    return
  event.preventDefault()
  cancelScheduled()
  menu.value = {
    x: Math.min(event.clientX, window.innerWidth - 175),
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - 280)),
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
/** 从我的空间移除网页应用入口，不删除应用中心中的记录、网页文件与数据。 */
function removeHtmlAppFromSpace(appCode?: string) {
  if (!appCode) return
  const app = htmlApps.value.find((item) => item.appCode === appCode)
  if (!app) return
  cancelScheduled()
  menu.value = null
  const label = app.name || app.fileName
  ui.confirm(
    '从我的空间移除应用？',
    `将移除「${label}」在桌面上的入口；应用中心「我的应用」中的记录、网页文件与数据都会保留。`,
    '移除应用',
    () => {
      store.removeHtmlAppFromSpace(appCode)
      picked.value.delete('html:' + appCode)
      runner.value?.stopApp(appCode)
      ui.toast('已从我的空间移除「' + label + '」')
    },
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
  if (organizing.value) {
    finishOrganize()
    return
  }
  organizing.value = true
  ui.toast('单击图标可多选，点击空白处完成整理')
}
function toggleOrganizeFromMenu() {
  menu.value = null
  toggleOrganize()
}
/** 退出整理模式并清空多选；notify 为 false 时用于 Esc 静默退出。 */
function finishOrganize(notify = true) {
  if (!organizing.value) return
  organizing.value = false
  picked.value.clear()
  if (notify) ui.toast('桌面布局已保存')
}
function pick(key: string) {
  cancelScheduled()
  if (picked.value.has(key)) picked.value.delete(key)
  else picked.value.add(key)
}
/** 整理模式下单击为多选，普通模式打开网页应用；删除统一走二次确认。 */
function openHtmlIcon(appCode: string) {
  if (organizing.value) {
    pick('html:' + appCode)
    return
  }
  void runner.value?.openApp(appCode)
}
function askClearSpace() {
  if (!hasSpaceContent.value) return ui.toast('我的空间已经是空的')
  menu.value = null
  settingsOpen.value = false
  clearInput.value = ''
  clearOpen.value = true
}
function closeClearDialog() {
  clearInput.value = ''
  clearOpen.value = false
}
function confirmClearSpace() {
  if (!clearReady.value) return
  const appCodes = htmlApps.value.map((app) => app.appCode)
  // 先清空本地工具、标签与文件夹布局，再解除网页应用与我的空间的关联。
  store.clearDesk()
  for (const appCode of appCodes) {
    store.removeHtmlAppFromSpace(appCode)
    runner.value?.stopApp(appCode)
  }
  picked.value.clear()
  activeFolderId.value = ''
  finishOrganize(false)
  closeClearDialog()
  ui.toast('我的空间已清空')
}
function removePicked() {
  const keys = [...picked.value]
  if (!keys.length) return
  const toolIds = keys.filter((key) => key.startsWith('tool:')).map((key) => Number(key.slice(5)))
  const tagIds = keys.filter((key) => key.startsWith('tag:')).map((key) => key.slice(4))
  const appCodes = keys.filter((key) => key.startsWith('html:')).map((key) => key.slice(5))
  const total = toolIds.length + tagIds.length + appCodes.length
  if (!total) return
  const hasApps = appCodes.length > 0
  ui.confirm(
    '移除所选图标？',
    hasApps
      ? `将从我的空间移除所选的 ${total} 项图标，其中 ${appCodes.length} 个应用仅移除桌面入口，不会删除应用中心中的记录、网页文件与数据。`
      : `将从桌面移除所选的 ${total} 个图标，收藏、使用记录和书签数据不会删除。`,
    '确认移除',
    () => {
      if (toolIds.length) store.removeManyFromDesk(toolIds)
      for (const id of tagIds) store.removeTag(id)
      // 网页应用仅解除与个人空间的关联，其余图标同步清理文件夹与坐标中的残留记录。
      for (const appCode of appCodes) {
        store.removeHtmlAppFromSpace(appCode)
        picked.value.delete('html:' + appCode)
        runner.value?.stopApp(appCode)
      }
      for (const key of keys) {
        if (key.startsWith('html:')) continue
        delete board.value.membership[key]
        delete board.value.anchors[key]
      }
      picked.value.clear()
      ui.toast('已从我的空间移除 ' + total + ' 个图标')
    },
  )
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
  // 整理模式下点击空白区域直接完成整理。
  if (organizing.value && isBlankDesktopArea(target)) finishOrganize()
}
/** 桌面空白区域：排除图标、文件夹、弹窗、菜单与操作条等交互控件。 */
function isBlankDesktopArea(target: HTMLElement) {
  return !target.closest(
    '.desk-icon, .folder-card, .folder-label-row, .desktop-folder, .settings-panel, .context-menu, .search-wrap, .dock, .desktop-top, .organize-bar, .desk-empty, .html-runner, dialog',
  )
}
function escape(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  settingsOpen.value = false
  menu.value = null
  if (organizing.value && !document.querySelector('dialog[open]') && !activeFolderId.value) {
    finishOrganize(false)
  }
}

function boardItemName(item: BoardItem) {
  return item.kind === 'html' ? item.label : item.kind === 'tool' ? item.tool.name : item.tag.name
}

function launchBoardItem(item: BoardItem) {
  closeFolderDialog()
  if (item.kind === 'html') void runner.value?.openApp(item.app.appCode)
  else if (item.kind === 'tool') openTool(item.tool.id)
  else openTag(item.tag)
}

function removeBoardItemFromFolder(key: string) {
  moveToFolder(key, '')
  ui.toast('已移出文件夹')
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
        <button
          type="button"
          class="desktop-top-settings"
          title="桌面设置"
          aria-label="设置快捷入口"
          aria-controls="settingsPanel"
          :aria-expanded="settingsOpen"
          @click="toggleSettings"
        >
          <Icon name="gear" :size="17" />
        </button>
        <AccountMenu compact />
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
        <!-- 文件夹卡片（3×2 格） -->
        <section
          v-for="collection in folderCollections"
          :key="collection.id"
          class="desktop-folder"
          data-placement="folder"
          :data-board-key="'folder:' + collection.id"
          :aria-label="collection.name"
          :data-drop-target="folderTarget === collection.id"
          :style="freeStyle('folder:' + collection.id)"
          @dragover="onFolderDragOver($event, collection.id)"
          @dragleave="onFolderDragLeave($event, collection.id)"
          @drop.prevent.stop="dropInFolder($event, collection.id)"
        >
          <div
            class="folder-card"
            draggable="true"
            @dragstart.self="startBoardDrag($event, 'folder:' + collection.id)"
            @dragend="finishBoardDrag"
            @click.self="openFolderDialog(collection.id)"
            @dblclick.self="editFolder(collection.id)"
          >
            <div class="folder-header">
              <button
                type="button"
                class="folder-header-btn"
                :aria-label="'打开文件夹 ' + collection.name"
                draggable="true"
                @dragstart.stop="startBoardDrag($event, 'folder:' + collection.id)"
                @dragend="finishBoardDrag"
                @click="openFolderDialog(collection.id)"
                @dblclick.stop="editFolder(collection.id)"
              >
                <Icon name="folder" :size="13" />
                <span>{{ collection.name }}</span>
              </button>
              <button
                v-if="organizing"
                type="button"
                class="folder-edit-btn"
                :aria-label="'编辑文件夹 ' + collection.name"
                @click.stop="editFolder(collection.id)"
              ><Icon name="edit" :size="12" /></button>
            </div>
            <div class="folder-items" @click.self="openFolderDialog(collection.id)">
              <template v-for="item in collection.visibleItems" :key="item.key">
                <div
                  v-if="item.kind === 'html'"
                  class="desk-icon html-icon"
                  :class="{
                    selected: selected === item.app.appCode,
                    picked: organizing && picked.has(item.key),
                    'is-disabled': !item.match,
                  }"
                  role="button"
                  tabindex="0"
                  data-category="self"
                  :data-name="item.app.name"
                  :data-html-code="item.app.appCode"
                  :aria-label="item.label"
                  :aria-disabled="!item.match"
                  :aria-busy="runner?.opening === item.app.appCode"
                  :title="`${item.label} · ${item.app.fileName} · 仅自己可见`"
                  :style="{
                    opacity: item.match ? '1' : '.22',
                    pointerEvents: item.match ? 'auto' : 'none',
                  }"
                  draggable="true"
                  @dragstart.stop="startBoardDrag($event, item.key)"
                  @dragend="finishBoardDrag"
                  @drop.prevent.stop="dropInFolder($event, collection.id)"
                  @click="organizing ? pick(item.key) : openHtmlIcon(item.app.appCode)"
                  @keydown.enter="organizing ? pick(item.key) : openHtmlIcon(item.app.appCode)"
                  @keydown.space.prevent="organizing ? pick(item.key) : openHtmlIcon(item.app.appCode)"
                  @contextmenu="openContext($event, { appCode: item.app.appCode })"
                >
                  <span class="html-tile-wrap">
                    <AppTileIcon class="icon-tile tile-teal" :appearance="item.appearance" fallback="code" :size="20" />
                    <button
                      v-if="organizing"
                      type="button"
                      class="icon-remove"
                      :aria-label="`从我的空间移除 ${item.app.name}`"
                      @click.stop="removeHtmlAppFromSpace(item.app.appCode)"
                      @contextmenu.stop
                    >
                      <Icon name="x" :size="11" />
                    </button>
                  </span>
                  <span class="icon-label">{{ runner?.opening === item.app.appCode ? '打开中…' : item.label }}</span>
                </div>
                <div
                  v-else-if="item.kind === 'tool'"
                  class="desk-icon"
                :class="{
                  selected: selected === item.tool.id || pendingIcon === item.tool.id,
                  dragging: dragged === item.tool.id,
                  'drop-target': dropTarget === item.tool.id,
                  picked: organizing && picked.has(item.key),
                }"
                  role="button"
                  tabindex="0"
                  :data-category="categoryOf(item.tool)"
                  :data-id="item.tool.id"
                  :data-name="item.tool.name"
                  :aria-label="item.tool.name"
                  :title="`${item.tool.name} · 单击打开 / 双击编辑`"
                  :style="{ opacity: item.match ? '1' : '.22', pointerEvents: item.match ? 'auto' : 'none' }"
                  draggable="true"
                  @click="organizing ? pick(item.key) : schedule($event as PointerEvent, item.tool.id, () => openTool(item.tool.id))"
                  @dblclick="organizing ? undefined : editTool(item.tool.id)"
                  @dragstart.stop="dragStart($event, item.tool.id)"
                  @dragend="finishBoardDrag"
                  @dragover.prevent="dropTarget = dragged !== item.tool.id ? item.tool.id : null"
                  @dragleave="dropTarget = null"
                  @drop.prevent.stop="dropInFolder($event, collection.id)"
                  @contextmenu="openContext($event, { id: item.tool.id })"
                  @keydown.enter="openTool(item.tool.id)"
                  @keydown.space.prevent="openTool(item.tool.id)"
                >
                  <span class="icon-tile" :class="tileColors[item.tool.id] ?? 'tile-blue'">
                    <Icon :name="item.tool.icon" :size="20" />
                    <button
                      v-if="organizing"
                      type="button"
                      class="icon-remove"
                      :aria-label="`从桌面移除 ${item.tool.name}`"
                      @click.stop="removeToolIcon(item.tool.id)"
                      @contextmenu.stop
                    >
                      <Icon name="x" :size="11" />
                    </button>
                  </span>
                  <span class="icon-label">{{ item.tool.name }}</span>
                </div>
                <div
                  v-else
                  class="desk-icon tag-icon"
                  :class="{ selected: pendingIcon === item.tag.id, picked: organizing && picked.has(item.key) }"
                  role="button"
                  tabindex="0"
                  data-category="tag"
                  :data-name="item.tag.name"
                  :data-tag-id="item.tag.id"
                  :aria-label="item.tag.name"
                  :title="`${item.tag.name} · 单击打开 / 双击编辑`"
                  :style="{ opacity: item.match ? '1' : '.22', pointerEvents: item.match ? 'auto' : 'none' }"
                  draggable="true"
                  @dragstart.stop="startBoardDrag($event, item.key)"
                  @dragend="finishBoardDrag"
                  @drop.prevent.stop="dropInFolder($event, collection.id)"
                  @click="organizing ? pick(item.key) : schedule($event as PointerEvent, item.tag.id, () => openTag(item.tag))"
                  @dblclick="organizing ? undefined : editTag(item.tag.id)"
                  @contextmenu="openTagContext($event, item.tag.id)"
                  @keydown.enter="openTag(item.tag)"
                  @keydown.space.prevent="openTag(item.tag)"
                >
                  <span
                    class="icon-tile"
                    :style="{ '--tile-surface': item.tag.color, '--tile-ink': tagInk(item.tag.color) }"
                  >
                    <CachedIcon
                      v-if="item.tag.icon && !brokenTags.includes(item.tag.id)"
                      :class="{ 'brand-icon': isBrandIcon(item.tag.icon) }"
                      :src="item.tag.icon"
                      draggable="false"
                      @error="brokenTags.push(item.tag.id)"
                    />
                    <b v-else>{{ item.tag.text || item.tag.name.slice(0, 1).toUpperCase() }}</b>
                    <button
                      v-if="organizing"
                      type="button"
                      class="icon-remove"
                      :aria-label="`从桌面移除 ${item.tag.name}`"
                      @click.stop="removeTagIcon(item.tag.id)"
                      @contextmenu.stop
                    >
                      <Icon name="x" :size="11" />
                    </button>
                  </span>
                  <span class="icon-label">{{ item.tag.name }}</span>
                </div>
              </template>
              <!-- 超过 6 个应用时，第 6 格展示堆叠预览图标，点击展开查看全部。 -->
              <button
                v-if="collection.overflowCount > 0"
                type="button"
                class="desk-icon folder-stack-btn"
                :aria-label="`查看 ${collection.name} 全部 ${collection.items.length} 个应用`"
                :title="`还有 ${collection.overflowCount} 个应用，点击查看全部`"
                @click.stop="openFolderDialog(collection.id)"
              >
                <span class="icon-tile folder-stack-tile" aria-hidden="true">
                  <span
                    v-for="mini in collection.stackItems.slice(0, 4)"
                    :key="mini.key"
                    class="stack-mini-cell"
                    :class="mini.kind === 'tool' ? (tileColors[mini.tool.id] ?? 'tile-blue') : mini.kind === 'html' ? 'tile-teal' : ''"
                    :style="mini.kind === 'tag' ? { '--tile-surface': mini.tag.color, '--tile-ink': tagInk(mini.tag.color) } : undefined"
                  >
                    <AppTileIcon v-if="mini.kind === 'html'" :appearance="mini.appearance" fallback="code" :size="10" />
                    <Icon v-else-if="mini.kind === 'tool'" :name="mini.tool.icon" :size="10" />
                    <CachedIcon
                      v-else-if="mini.tag.icon && !brokenTags.includes(mini.tag.id)"
                      :src="mini.tag.icon"
                      draggable="false"
                    />
                    <b v-else>{{ mini.tag.text || mini.tag.name.slice(0, 1).toUpperCase() }}</b>
                  </span>
                </span>
                <span class="icon-label">+{{ collection.overflowCount }} 项</span>
              </button>
            </div>
          </div>
        </section>

        <!-- 普通 App 图标（1×1 格，与文件夹共处同一栅格按 row dense 紧凑对齐） -->
        <template v-for="item in deskItems" :key="item.key">
          <div
            v-if="item.kind === 'html'"
            class="desk-icon desk-grid-item html-icon"
            :class="{
              selected: selected === item.app.appCode,
              picked: organizing && picked.has(item.key),
              'is-disabled': !item.match,
            }"
            role="button"
            tabindex="0"
            data-placement="free"
            :data-board-key="item.key"
            data-category="self"
            :data-name="item.app.name"
            :data-html-code="item.app.appCode"
            :aria-label="item.label"
            :aria-disabled="!item.match"
            :aria-busy="runner?.opening === item.app.appCode"
            :title="`${item.label} · ${item.app.fileName} · 仅自己可见`"
            :style="{
              ...freeStyle(item.key),
              opacity: item.match ? '1' : '.22',
              pointerEvents: item.match ? 'auto' : 'none',
            }"
            draggable="true"
            @dragstart.stop="startBoardDrag($event, item.key)"
            @dragend="finishBoardDrag"
            @click="organizing ? pick(item.key) : openHtmlIcon(item.app.appCode)"
            @keydown.enter="organizing ? pick(item.key) : openHtmlIcon(item.app.appCode)"
            @keydown.space.prevent="organizing ? pick(item.key) : openHtmlIcon(item.app.appCode)"
            @contextmenu="openContext($event, { appCode: item.app.appCode })"
          >
            <span class="html-tile-wrap">
              <AppTileIcon class="icon-tile tile-teal" :appearance="item.appearance" fallback="code" :size="26" />
              <button
                v-if="organizing"
                type="button"
                class="icon-remove"
                :aria-label="`从我的空间移除 ${item.app.name}`"
                @click.stop="removeHtmlAppFromSpace(item.app.appCode)"
                @contextmenu.stop
              >
                <Icon name="x" :size="11" />
              </button>
            </span>
            <span class="icon-label">{{ runner?.opening === item.app.appCode ? '打开中…' : item.label }}</span>
          </div>
          <div
            v-else-if="item.kind === 'tool'"
            class="desk-icon desk-grid-item"
            :class="{
              selected: selected === item.tool.id || pendingIcon === item.tool.id,
              dragging: dragged === item.tool.id,
              'drop-target': dropTarget === item.tool.id,
              picked: organizing && picked.has(item.key),
            }"
            role="button"
            tabindex="0"
            data-placement="free"
            :data-board-key="item.key"
            :data-category="categoryOf(item.tool)"
            :data-id="item.tool.id"
            :data-name="item.tool.name"
            :aria-label="item.tool.name"
            :title="`${item.tool.name} · 单击打开 / 双击编辑`"
            :style="{ ...freeStyle(item.key), opacity: item.match ? '1' : '.22', pointerEvents: item.match ? 'auto' : 'none' }"
            draggable="true"
            @click="organizing ? pick(item.key) : schedule($event as PointerEvent, item.tool.id, () => openTool(item.tool.id))"
            @dblclick="organizing ? undefined : editTool(item.tool.id)"
            @dragstart.stop="dragStart($event, item.tool.id)"
            @dragend="finishBoardDrag"
            @dragover.prevent="dropTarget = dragged !== item.tool.id ? item.tool.id : null"
            @dragleave="dropTarget = null"
            @drop.prevent.stop="dropOnTool($event, item.tool.id)"
            @contextmenu="openContext($event, { id: item.tool.id })"
            @keydown.enter="openTool(item.tool.id)"
            @keydown.space.prevent="openTool(item.tool.id)"
          >
            <span class="icon-tile" :class="tileColors[item.tool.id] ?? 'tile-blue'">
              <Icon :name="item.tool.icon" :size="26" />
              <button
                v-if="organizing"
                type="button"
                class="icon-remove"
                :aria-label="`从桌面移除 ${item.tool.name}`"
                @click.stop="removeToolIcon(item.tool.id)"
                @contextmenu.stop
              >
                <Icon name="x" :size="11" />
              </button>
            </span>
            <span class="icon-label">{{ item.tool.name }}</span>
          </div>
          <div
            v-else
            class="desk-icon desk-grid-item tag-icon"
            :class="{ selected: pendingIcon === item.tag.id, picked: organizing && picked.has(item.key) }"
            role="button"
            tabindex="0"
            data-placement="free"
            :data-board-key="item.key"
            data-category="tag"
            :data-name="item.tag.name"
            :data-tag-id="item.tag.id"
            :aria-label="item.tag.name"
            :title="`${item.tag.name} · 单击打开 / 双击编辑`"
            :style="{ ...freeStyle(item.key), opacity: item.match ? '1' : '.22', pointerEvents: item.match ? 'auto' : 'none' }"
            draggable="true"
            @dragstart.stop="startBoardDrag($event, item.key)"
            @dragend="finishBoardDrag"
            @click="organizing ? pick(item.key) : schedule($event as PointerEvent, item.tag.id, () => openTag(item.tag))"
            @dblclick="organizing ? undefined : editTag(item.tag.id)"
            @contextmenu="openTagContext($event, item.tag.id)"
            @keydown.enter="openTag(item.tag)"
            @keydown.space.prevent="openTag(item.tag)"
          >
            <span
              class="icon-tile"
              :style="{ '--tile-surface': item.tag.color, '--tile-ink': tagInk(item.tag.color) }"
            >
              <CachedIcon
                v-if="item.tag.icon && !brokenTags.includes(item.tag.id)"
                :class="{ 'brand-icon': isBrandIcon(item.tag.icon) }"
                :src="item.tag.icon"
                draggable="false"
                @error="brokenTags.push(item.tag.id)"
              />
              <b v-else>{{ item.tag.text || item.tag.name.slice(0, 1).toUpperCase() }}</b>
              <button
                v-if="organizing"
                type="button"
                class="icon-remove"
                :aria-label="`从桌面移除 ${item.tag.name}`"
                @click.stop="removeTagIcon(item.tag.id)"
                @contextmenu.stop
              >
                <Icon name="x" :size="11" />
              </button>
            </span>
            <span class="icon-label">{{ item.tag.name }}</span>
          </div>
        </template>
      </div>
      <div v-if="!waitingForIcons && !hasVisibleIcons" class="desk-empty" role="status">
        <span>{{
          keyword
            ? `没有找到「${query.trim()}」对应的图标`
            : hasSpaceContent
              ? '这个分类下还没有图标'
              : '我的空间还没有内容，右键可新增应用，或从应用中心添加应用'
        }}</span>
        <button v-if="keyword" type="button" @click="clearDesktopFilter">显示全部</button>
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
          class="dock-btn dock-add"
          data-tip="新增应用"
          aria-label="新增应用"
          @click="openAddIcon"
        >
          <Icon name="plus" :size="22" />
        </button>
      </div>
    </div>
    <div v-if="organizing" class="organize-bar" role="toolbar" aria-label="整理桌面">
      <span class="organize-bar-hint">单击图标多选，点击空白处完成整理</span>
      <button type="button" :disabled="!pickedCount" @click="removePicked">
        移除所选{{ pickedCount ? '（' + pickedCount + '）' : '' }}
      </button>
      <button type="button" class="primary" @click="finishOrganize()">完成整理</button>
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
        单击打开应用，双击编辑图标；右键图标有更多操作。整理模式下可拖动图标、单击多选删除，点击空白处完成整理。
      </p>
      <button type="button" class="add-icon-btn" @click="openAddIcon">
        <Icon name="plus" :size="14" /> 新增应用
      </button>
      <button type="button" class="panel-secondary-btn" @click="toggleOrganize">
        <Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}
      </button>
      <button v-if="hasManualAnchors" type="button" class="panel-secondary-btn" @click="resetBoardAnchors">
        <Icon name="sync" :size="14" /> 一键归位对齐
      </button>
      <button type="button" class="panel-secondary-btn danger" :disabled="!hasSpaceContent" @click="askClearSpace">
        <Icon name="trash" :size="14" /> 一键清空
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
        <button type="button" @click="editFolder()"><Icon name="folder" :size="14" /> 新建文件夹</button>
        <button type="button" @click="toggleOrganizeFromMenu"><Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}</button>
        <button v-if="hasManualAnchors" type="button" @click="resetBoardAnchors"><Icon name="sync" :size="14" /> 一键归位对齐</button>
        <button type="button" @click="openWallpaperLibrary"><Icon name="pic" :size="14" /> 壁纸库</button>
        <button type="button" @click="openSettingsFromMenu"><Icon name="gear" :size="14" /> 桌面设置</button>
        <button type="button" class="danger" :disabled="!hasSpaceContent" @click="askClearSpace"><Icon name="trash" :size="14" /> 一键清空</button>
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
        <button v-if="menu?.appCode" type="button" class="danger" @click="removeHtmlAppFromSpace(menu.appCode)"><Icon name="trash" :size="14" /> 从我的空间移除</button>
        <button v-if="menu?.id !== undefined" type="button" @click="toggleOrganizeFromMenu"><Icon name="grid" :size="14" /> {{ organizing ? '完成整理' : '整理桌面' }}</button>
      </template>
      <button v-if="menu && !menu.blank && menuItemInFolder" type="button" @click="removeFromFolderViaMenu"><Icon name="undo" :size="14" /> 移出文件夹</button>
      <button v-if="menu && !menu.blank" type="button" @click="chooseFolder"><Icon name="folder" :size="14" /> 移动到文件夹</button>
      <button v-if="!menu?.blank" type="button" @click="openAddIcon"><Icon name="plus" :size="14" /> 新增应用</button>
    </div>
    <AppDialog
      v-if="activeFolder"
      :title="activeFolder.name"
      :close-action="closeFolderDialog"
    >
      <div v-if="activeFolder.items.length" class="folder-modal-grid">
        <div v-for="item in activeFolder.items" :key="item.key" class="folder-modal-item">
          <button
            type="button"
            class="folder-modal-launch"
            :aria-label="boardItemName(item)"
            @click="launchBoardItem(item)"
          >
            <AppTileIcon
              v-if="item.kind === 'html'"
              class="icon-tile tile-teal"
              :appearance="item.appearance"
              fallback="code"
              :size="24"
            />
            <span v-else-if="item.kind === 'tool'" class="icon-tile" :class="tileColors[item.tool.id] ?? 'tile-blue'">
              <Icon :name="item.tool.icon" :size="24" />
            </span>
            <span
              v-else
              class="icon-tile"
              :style="{ '--tile-surface': item.tag.color, '--tile-ink': tagInk(item.tag.color) }"
            >
              <CachedIcon
                v-if="item.tag.icon && !brokenTags.includes(item.tag.id)"
                :class="{ 'brand-icon': isBrandIcon(item.tag.icon) }"
                :src="item.tag.icon"
                draggable="false"
                @error="brokenTags.push(item.tag.id)"
              />
              <b v-else>{{ item.tag.text || item.tag.name.slice(0, 1).toUpperCase() }}</b>
            </span>
            <span class="folder-modal-name">{{ boardItemName(item) }}</span>
          </button>
          <button
            type="button"
            class="folder-modal-eject"
            :aria-label="`将 ${boardItemName(item)} 移出文件夹`"
            title="移出文件夹"
            @click.stop="removeBoardItemFromFolder(item.key)"
          >
            <Icon name="x" :size="11" />
          </button>
        </div>
      </div>
      <p v-else class="folder-modal-empty">文件夹内暂无应用，可直接将桌面应用拖入此文件夹。</p>
      <div class="dialogFoot8">
        <button type="button" class="btn" @click="editFolder(activeFolder.id)">重命名</button>
        <button type="button" class="btn btn-danger" @click="removeFolder(activeFolder.id)">移除文件夹</button>
      </div>
    </AppDialog>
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

    <AppDialog v-if="clearOpen" title="清空我的空间" :close-action="closeClearDialog">
      <p class="clear-tip">
        将清空我的空间中的全部图标、文件夹与布局。应用中心「我的应用」中的记录、网页文件与数据不会删除。
      </p>
      <label class="clear-field">
        <span>危险操作：请输入 <strong class="clear-word">确认删除</strong> 四个字以继续</span>
        <input
          v-model="clearInput"
          class="clear-input"
          placeholder="确认删除"
          autocomplete="off"
          aria-label="输入确认删除以清空我的空间"
          @keydown.enter.prevent
        />
      </label>
      <div class="dialogFoot8">
        <button type="button" class="btn" @click="closeClearDialog">取消</button>
        <button type="button" class="btn btn-danger-solid" :disabled="!clearReady" @click="confirmClearSpace">
          确认清空
        </button>
      </div>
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
