<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import TablePagination from '@/components/TablePagination.vue'
import AppTileIcon from '@/components/AppTileIcon.vue'
import { DEFAULT_PAGE_SIZE } from '@/composables/usePagination'
import AppIconPicker from './AppIconPicker.vue'
import AppDetailWindow from './AppDetailWindow.vue'
import { ApiError } from '@/api/auth'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import { useWallpaper } from '@/stores/wallpaper'
import { useMenu } from '@/stores/menu'
import { isMenuRouteActive, type MenuItem } from '@/api/menu'
import { appCenterApi, readAppAppearance, type AppAppearance, type AppProfile, type CenterApp, type CenterAppStatus } from '@/api/appCenter'
import { loadPanel } from '@/components/loadPanel'
import { useHtmlAppCatalog } from '@/composables/useHtmlApps'

// 进入对应功能后再加载页面，避免首次打开工作台下载整套管理界面。
const AppAccessPage = loadPanel(() => import('@/modules/appaccess/AppAccessPage.vue'))
const UsersPage = loadPanel(() => import('@/modules/system/UsersPage.vue'))
const RolesPage = loadPanel(() => import('@/modules/system/RolesPage.vue'))
const PermissionsPage = loadPanel(() => import('@/modules/system/PermissionsPage.vue'))
const MenusPage = loadPanel(() => import('@/modules/system/MenusPage.vue'))
const DefaultTagsPage = loadPanel(() => import('@/modules/system/DefaultTagsPage.vue'))
const GalleryAssetsPage = loadPanel(() => import('@/modules/system/GalleryAssetsPage.vue'))
const GalleryPage = loadPanel(() => import('@/modules/gallery/GalleryPage.vue'))

// 应用中心各菜单共用一个内容滚动区，侧栏和顶栏始终保留。
const route = useRoute()
const router = useRouter()
const ui = useUi()
const store = useWorkspace()
const wallpaper = useWallpaper()

const apps = ref<CenterApp[]>([])
const loadingApps = ref(false)
const appsError = ref('')
const creatingApp = ref(false)
const createError = ref('')
const actionMenuCode = ref<string | null>(null)
const actionBusyCode = ref<string | null>(null)
let listRequest = 0
let accountScope = 0

// 毛玻璃主题独立于全局界面主题，默认暗色以避免从深色桌面进入时闪白。
type GlassTheme = 'dark' | 'light'
const glassKey = 'miledock.glass-theme'
function loadGlassTheme(): GlassTheme {
  try {
    return localStorage.getItem(glassKey) === 'light' ? 'light' : 'dark'
  } catch {
    return 'dark'
  }
}
const glassTheme = ref<GlassTheme>(loadGlassTheme())
watch(glassTheme, (value) => {
  try {
    localStorage.setItem(glassKey, value)
  } catch {
    /* 存储不可用时仅保留本次会话的偏好。 */
  }
})
function toggleGlassTheme() {
  glassTheme.value = glassTheme.value === 'dark' ? 'light' : 'dark'
}

type Page =
  | 'apps'
  | 'discover'
  | 'account'
  | 'preferences'
  | 'access'
  | 'systemUsers'
  | 'systemRoles'
  | 'systemPermissions'
  | 'systemMenus'
  | 'systemDefaultTags'
  | 'systemGallery'
  | 'gallery'
const menu = useMenu()
// 侧栏由系统菜单配置驱动；跳过无路径的目录项，requiresAccount 项仅账密账号可见，分组按配置顺序保留。
const centerGroups = computed(() => {
  const groups: { label: string | null; items: MenuItem[] }[] = []
  for (const item of menu.list('APPCENTER')) {
    if (!item.path?.trim()) continue
    if (item.requiresAccount && !store.isAccount) continue
    const label = item.groupName
    const group = groups.find((g) => g.label === label)
    if (group) group.items.push(item)
    else groups.push({ label, items: [item] })
  }
  return groups
})
const currentSection = computed(() =>
  typeof route.query.section === 'string' ? route.query.section : null,
)
function isActiveItem(item: MenuItem): boolean {
  return isMenuRouteActive(item.path, route.path, currentSection.value)
}
function goItem(item: MenuItem): void {
  if (item.path) void router.push(item.path)
}
const page = computed<Page>(() => {
  if (route.path === '/appAccess') return 'access'
  if (route.path === '/systemUsers') return 'systemUsers'
  if (route.path === '/systemRoles') return 'systemRoles'
  if (route.path === '/systemPermissions') return 'systemPermissions'
  if (route.path === '/systemMenus') return 'systemMenus'
  if (route.path === '/systemDefaultTags') return 'systemDefaultTags'
  if (route.path === '/systemGallery') return 'systemGallery'
  if (route.path === '/gallery') return 'gallery'
  const section = currentSection.value
  return section === 'discover' || section === 'account' || section === 'preferences'
    ? section
    : 'apps'
})
const scroll = ref<HTMLElement>()
const heading = ref<HTMLElement>()
const query = ref('')
const statusFilter = ref<'ALL' | 'ENABLED' | 'DISABLED'>('ALL')
const sortOptions = ['最近更新', '名称', '创建时间']
const sort = ref(sortOptions[0])
const view = ref<'grid' | 'list'>('grid')
const pageNo = ref(1)
const pageSize = DEFAULT_PAGE_SIZE

const createDialog = ref<HTMLDialogElement>()
const createOpen = ref(false)
const newName = ref('')
const newDesc = ref('')
const defaultAppearance: AppAppearance = { type: 'symbol', icon: 'box', background: '#bcecd5' }
const newAppearance = ref<AppAppearance | null>(defaultAppearance)
// 管理页与列表共用应用缓存，返回时保留列表筛选和分页。
const ownerId = computed(() => store.isAccount ? store.accountId : null)
const workspaceCode = computed(() =>
  route.name === 'appWorkspace' && typeof route.params.appCode === 'string' ? route.params.appCode : '',
)
const workspaceApp = computed(() => apps.value.find((app) => app.appCode === workspaceCode.value))
// 切换账号或离开页面后丢弃尚未返回的应用请求。
async function loadApps() {
  if (ownerId.value === null) return
  const request = ++listRequest
  loadingApps.value = true
  appsError.value = ''
  try {
    const result = await appCenterApi.list()
    if (request === listRequest) apps.value = result
  } catch (cause) {
    if (request === listRequest)
      appsError.value = cause instanceof ApiError ? cause.message : '无法加载应用，请重试'
  } finally {
    if (request === listRequest) loadingApps.value = false
  }
}
watch(ownerId, (owner, _previous, onCleanup) => {
  apps.value = []
  appsError.value = ''
  loadingApps.value = false
  creatingApp.value = false
  createError.value = ''
  newName.value = ''
  newDesc.value = ''
  pageNo.value = 1
  actionMenuCode.value = null
  actionBusyCode.value = null
  createDialog.value?.close()
  if (owner !== null) void loadApps()
  onCleanup(() => {
    listRequest++
    accountScope++
  })
}, { immediate: true, flush: 'sync' })
const settingsTab = ref('profile')
const prefView = ref('卡片视图')
const prefLang = ref('简体中文')

const defaultCrumbs: Record<Page, string> = {
  apps: '我的应用',
  discover: '发现灵感',
  account: '账号与安全',
  preferences: '偏好设置',
  access: '应用接入管理',
  systemUsers: '用户管理',
  systemRoles: '角色管理',
  systemPermissions: '权限管理',
  systemMenus: '菜单管理',
  systemDefaultTags: '默认标签管理',
  systemGallery: '素材管理',
  gallery: '我的图库',
}
const crumb = computed(() => {
  const active = menu.list('APPCENTER').find((item) => isActiveItem(item))
  return active?.name || defaultCrumbs[page.value]
})
const filtered = computed(() => {
  const key = query.value.trim().toLowerCase()
  const list = apps.value.filter(
    (a) =>
      (!key || (a.name + a.appCode + (a.description ?? '')).toLowerCase().includes(key)) &&
      (statusFilter.value === 'ALL' || a.status === statusFilter.value),
  )
  if (sort.value === '名称')
    return list.slice().sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
  if (sort.value === '创建时间')
    return list.sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt))
  return list.sort((a, b) => Date.parse(b.updatedAt) - Date.parse(a.updatedAt))
})
const pages = computed(() => Math.max(1, Math.ceil(filtered.value.length / pageSize)))
const visible = computed(() =>
  filtered.value.slice((pageNo.value - 1) * pageSize, pageNo.value * pageSize),
)
const activeCount = computed(() => apps.value.filter((a) => a.status === 'ENABLED').length)
const sidebarName = computed(() => (store.isAccount ? store.me.name : '访客账号'))
const sidebarHint = computed(() =>
  store.isAccount ? '@' + store.me.handle : '点击登录 / 个人设置',
)

watch([query, statusFilter, sort], () => (pageNo.value = 1))
watch(pages, (count) => { pageNo.value = Math.min(pageNo.value, count) })

// 卡片更多操作菜单：点击页面其他位置或按 Esc 关闭。
function closeActionMenu() {
  actionMenuCode.value = null
}
function onDocumentPointerDown(event: PointerEvent) {
  if (!actionMenuCode.value) return
  if ((event.target as HTMLElement | null)?.closest('.card-actions')) return
  closeActionMenu()
}
function onDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') closeActionMenu()
}
onMounted(() => {
  document.addEventListener('pointerdown', onDocumentPointerDown)
  document.addEventListener('keydown', onDocumentKeydown)
})
onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocumentPointerDown)
  document.removeEventListener('keydown', onDocumentKeydown)
})
function toggleActionMenu(appCode: string) {
  if (actionBusyCode.value) return
  actionMenuCode.value = actionMenuCode.value === appCode ? null : appCode
}
function replaceAppCard(updated: CenterApp) {
  apps.value = apps.value.map((item) => item.appCode === updated.appCode ? updated : item)
}
// 启停与删除会改变可运行应用列表，同步刷新桌面共享的应用摘要缓存。
function syncHtmlCatalog() {
  void useHtmlAppCatalog().load(true)
}
async function applyStatus(app: CenterApp, status: CenterAppStatus) {
  if (actionBusyCode.value) return
  actionBusyCode.value = app.appCode
  closeActionMenu()
  try {
    const updated = await appCenterApi.updateStatus(app.appCode, status)
    replaceAppCard(updated)
    syncHtmlCatalog()
    ui.toast(status === 'ENABLED' ? `已启用应用「${updated.name}」` : `已停用应用「${updated.name}」`)
  } catch (cause) {
    ui.toast(cause instanceof ApiError ? cause.message : '操作失败，请稍后重试')
  } finally {
    actionBusyCode.value = null
  }
}
function toggleStatus(app: CenterApp) {
  if (app.status === 'ENABLED') {
    ui.confirm(
      '停用应用？',
      `停用「${app.name}」后，应用不会出现在「我的空间」，网页上传与后端数据接口也会暂停；可随时重新启用。`,
      '确认停用',
      () => { void applyStatus(app, 'DISABLED') },
    )
    return
  }
  void applyStatus(app, 'ENABLED')
}
async function togglePublish(app: CenterApp) {
  if (actionBusyCode.value) return
  const next = !app.published
  actionBusyCode.value = app.appCode
  closeActionMenu()
  try {
    const updated = await appCenterApi.publish(app.appCode, next)
    replaceAppCard(updated)
    ui.toast(next ? `已发布应用「${updated.name}」` : `已取消发布应用「${updated.name}」`)
  } catch (cause) {
    ui.toast(cause instanceof ApiError ? cause.message : '操作失败，请稍后重试')
  } finally {
    actionBusyCode.value = null
  }
}
async function deleteApp(app: CenterApp) {
  if (actionBusyCode.value) return
  actionBusyCode.value = app.appCode
  closeActionMenu()
  try {
    await appCenterApi.remove(app.appCode)
    apps.value = apps.value.filter((item) => item.appCode !== app.appCode)
    useHtmlAppCatalog().forget(app.appCode)
    store.forgetHtmlApp(app.appCode)
    if (workspaceCode.value === app.appCode) closeWorkspace()
    ui.toast(`已删除应用「${app.name}」`)
  } catch (cause) {
    ui.toast(cause instanceof ApiError ? cause.message : '删除失败，请稍后重试')
  } finally {
    actionBusyCode.value = null
  }
}
function removeApp(app: CenterApp) {
  ui.confirm(
    '删除应用？',
    `将删除「${app.name}」的应用记录、网页文件与关联数据，删除后无法恢复，也无法从「我的空间」打开。`,
    '确认删除',
    () => { void deleteApp(app) },
  )
}

// 路由记录菜单位置，支持从桌面直达，也支持浏览器前进和后退。
watch([page, workspaceCode], async (_current, [, previousCode]) => {
  if (workspaceCode.value) return
  await nextTick()
  if (scroll.value) scroll.value.scrollTop = 0
  // 从详情返回时恢复到打开该应用的链接，便于连续使用键盘浏览。
  const appLink = previousCode
    ? scroll.value?.querySelector<HTMLElement>('[data-code="' + CSS.escape(previousCode) + '"] .app-open')
    : null
  const target = appLink ?? heading.value ?? scroll.value?.querySelector('h1')
  target?.focus({ preventScroll: true })
})

const appDate = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
function formatAppDate(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : appDate.format(date)
}
function go(next: Page) {
  const routeMap: Partial<Record<Page, string>> = {
    access: '/appAccess',
    systemUsers: '/systemUsers',
    systemRoles: '/systemRoles',
    systemPermissions: '/systemPermissions',
    systemMenus: '/systemMenus',
    systemDefaultTags: '/systemDefaultTags',
    systemGallery: '/systemGallery',
  }
  const direct = routeMap[next]
  void router.push(direct ?? { path: '/appcenter', query: next === 'apps' ? {} : { section: next } })
}
// 关闭详情弹窗回到我的应用列表，列表筛选与分页状态保持不变。
function closeWorkspace() {
  void router.push('/appcenter')
}
function backHome() {
  void router.push('/home')
}
function openLogin() {
  ui.open('login')
}
function askCreate() {
  // 未登录时按原型直接打开登录窗口，登录后即可继续创建。
  if (!store.isAccount) return openLogin()
  createError.value = ''
  newAppearance.value = defaultAppearance
  createOpen.value = true
  createDialog.value?.showModal()
}
async function confirmCreate() {
  const name = newName.value.trim()
  if (!name) {
    createError.value = '请填写应用名称'
    return
  }
  if (ownerId.value === null || !newAppearance.value || creatingApp.value) return
  const scope = accountScope
  creatingApp.value = true
  createError.value = ''
  try {
    const app = await appCenterApi.create({
      name,
      description: newDesc.value.trim(),
      appearance: newAppearance.value,
    })
    if (scope !== accountScope) return
    // 刷新作废之前发出的列表请求，避免其覆盖刚创建的应用。
    apps.value = [app, ...apps.value.filter((item) => item.appCode !== app.appCode)]
    pageNo.value = 1
    newName.value = ''
    newDesc.value = ''
    createDialog.value?.close()
    ui.toast('应用已创建')
    void loadApps()
  } catch (cause) {
    if (scope === accountScope)
      createError.value = cause instanceof ApiError ? cause.message : '创建应用失败，请重试'
  } finally {
    if (scope === accountScope) creatingApp.value = false
  }
}
// 保存返回的资料直接更新列表，避免返回列表前再等一次拉取。
async function saveAppProfile(appCode: string, profile: AppProfile) {
  const scope = accountScope
  if (ownerId.value === null) throw new Error('请先登录后再保存')
  const saved = await appCenterApi.update(appCode, profile)
  if (scope !== accountScope) return
  apps.value = apps.value.map((item) => item.appCode === saved.appCode ? saved : item)
  useHtmlAppCatalog().refreshAfterProfileChange()
  if (loadingApps.value) void loadApps()
}
function switchSettingsTab(tab: string) {
  settingsTab.value = tab
}
</script>

<template>
  <div class="app-center-page" :data-glass="glassTheme" aria-label="应用中心">
    <div class="glass-wallpaper" aria-hidden="true" :style="{ backgroundColor: wallpaper.view.color }">
      <img v-if="wallpaper.view.src" :src="wallpaper.view.src" :style="{ filter: wallpaper.view.filter }" alt="" />
    </div>
    <div class="glass-scrim" aria-hidden="true"></div>
    <div class="center-shell">
      <aside class="sidebar">
        <button type="button" class="brand-home" title="返回个人桌面" @click="backHome">
          <span class="brand-mark">M</span>
          <span class="brand-copy">
            <span class="brand-name">MileDock</span>
            <span class="brand-sub">返回个人桌面</span>
          </span>
          <Icon class="brand-home-arrow" name="arrowLeft" :size="16" />
        </button>
        <div class="workspace">
          <div class="workspace-avatar"><Icon name="box" :size="17" /></div>
          <div class="workspace-info"><strong>个人工作区</strong><span>我的创作空间</span></div>
        </div>
        <nav class="center-nav" aria-label="应用中心菜单">
          <div v-for="group in centerGroups" :key="group.label ?? '__none'" class="nav-group">
            <div v-if="group.label" class="nav-label">{{ group.label }}</div>
            <button
              v-for="item in group.items"
              :key="item.code"
              type="button"
              class="nav-item"
              :aria-label="item.name"
              :aria-current="isActiveItem(item) ? 'page' : undefined"
              :title="item.name"
              @click="goItem(item)"
            >
              <Icon :name="item.icon ?? 'box'" :size="17" />
              <span class="nav-text">{{ item.name }}</span>
              <span v-if="item.code === 'center-apps' && ownerId !== null && !appsError && !loadingApps" class="nav-count">{{ apps.length }}</span>
            </button>
          </div>
        </nav>
        <div class="sidebar-bottom">
          <div class="help-card">
            <strong>不知道从哪开始？</strong>
            <p>从一个小点子开始，试着做出你的第一个 AI 小应用。</p>
            <button type="button" class="help-link" @click="go('discover')">看看新手灵感</button>
          </div>
          <button
            type="button"
            class="profile-trigger"
            aria-label="个人账号"
            @click="go('account')"
          >
            <span class="profile-avatar">{{
              store.isAccount ? sidebarName.slice(0, 1).toUpperCase() : '访'
            }}</span>
            <span class="profile-meta"
              ><strong>{{ sidebarName }}</strong
              ><span>{{ sidebarHint }}</span></span
            >
            <Icon class="profile-arrow" name="chevronRight" :size="16" />
          </button>
        </div>
      </aside>

      <div class="center-main">
        <header class="topbar">
          <div class="crumb">
            应用中心&nbsp; / &nbsp;<h1 ref="heading" tabindex="-1">{{ crumb }}</h1>
          </div>
          <div class="top-actions">
            <button
              type="button"
              id="glassThemeBtn"
              class="top-action-btn theme-toggle"
              :data-glass-theme="glassTheme"
              :aria-label="glassTheme === 'dark' ? '切换到浅色毛玻璃' : '切换到暗色毛玻璃'"
              :title="glassTheme === 'dark' ? '切换到浅色毛玻璃' : '切换到暗色毛玻璃'"
              @click="toggleGlassTheme"
            >
              <Icon :name="glassTheme === 'dark' ? 'sun' : 'moon'" :size="15" />
              <span>{{ glassTheme === 'dark' ? '浅色玻璃' : '暗色玻璃' }}</span>
            </button>
            <button type="button" class="top-action-btn" @click="ui.toast('帮助中心即将开放')">
              帮助中心
            </button>
            <button
              v-if="!store.isAccount"
              type="button"
              class="top-login"
              id="topLoginBtn"
              @click="openLogin"
            >
              登录
            </button>
            <button v-else type="button" class="top-user" @click="go('account')">
              <span class="profile-avatar">{{ store.me.name.slice(0, 1).toUpperCase() }}</span>
              <span>{{ store.me.name }}</span><Icon name="chevronRight" :size="14" />
            </button>
          </div>
        </header>

        <main ref="scroll" class="center-scroll">
          <div class="center-content">
            <template v-if="page === 'apps'">
              <div class="bar-row">
                <div class="bar-filters">
                  <label class="center-search">
                    <Icon name="search" :size="15" />
                    <input
                      id="searchInput"
                      v-model="query"
                      type="search"
                      aria-label="搜索我的应用"
                      placeholder="找找你的应用…"
                    />
                  </label>
                  <select
                    v-model="statusFilter"
                    class="filter"
                    id="statusFilter"
                    aria-label="按状态筛选"
                  >
                    <option value="ALL">全部状态</option>
                    <option value="ENABLED">已启用</option>
                    <option value="DISABLED">已停用</option>
                  </select>
                  <select id="sortBtn" v-model="sort" class="filter" aria-label="排序方式">
                    <option v-for="option in sortOptions" :key="option">{{ option }}</option>
                  </select>
                </div>
                <div class="bar-actions">
                  <div class="view-toggle">
                    <button
                      type="button"
                      :aria-pressed="view === 'grid'"
                      aria-label="卡片视图"
                      title="卡片视图"
                      @click="view = 'grid'"
                    >
                      <Icon name="grid" :size="16" />
                    </button>
                    <button
                      type="button"
                      :aria-pressed="view === 'list'"
                      aria-label="列表视图"
                      title="列表视图"
                      @click="view = 'list'"
                    >
                      <Icon name="list" :size="16" />
                    </button>
                  </div>
                  <button type="button" class="btn btn-primary" id="createBtn" @click="askCreate">
                    <Icon name="plus" :size="15" /> 创建应用
                  </button>
                </div>
              </div>
              <section v-if="ownerId !== null && !appsError && !loadingApps" class="center-stats">
                <div class="stat">
                  <div class="stat-icon"><Icon name="grid" :size="19" /></div>
                  <div>
                    <div class="stat-label">我的应用</div>
                    <div class="stat-value" id="totalCount">
                      {{ apps.length }}<span class="stat-note">个应用</span>
                    </div>
                  </div>
                </div>
                <div class="stat">
                  <div class="stat-icon"><Icon name="activity" :size="19" /></div>
                  <div>
                    <div class="stat-label">已启用</div>
                    <div class="stat-value" id="activeCount">
                      {{ activeCount }}<span class="stat-note">个应用</span>
                    </div>
                  </div>
                </div>
              </section>

              <section v-if="!store.isAccount" class="empty">
                <strong>登录后查看我的应用</strong>
                <button type="button" class="btn" @click="openLogin">登录</button>
              </section>
              <section v-else-if="loadingApps || ownerId === null" class="empty" role="status">正在加载应用…</section>
              <section v-else-if="appsError" class="empty">
                <p role="alert">{{ appsError }}</p>
                <button type="button" class="btn" @click="loadApps">重新加载</button>
              </section>
              <section v-else class="apps-panel" aria-label="我的应用">
                <div class="app-grid" :class="{ 'as-list': view === 'list' }" id="appGrid">
                  <article
                    v-for="app in visible"
                    :key="app.appCode"
                    class="app-card"
                    :class="view === 'list' ? 'list-card' : ''"
                    :data-name="app.name"
                    :data-code="app.appCode"
                    :data-status="app.status"
                  >
                    <div class="app-card-top">
                      <AppTileIcon class="app-logo" :appearance="readAppAppearance(app.appearanceJson)" :size="21" />
                      <div class="app-main">
                        <h3>
                          <RouterLink class="app-open" :to="{ name: 'appWorkspace', params: { appCode: app.appCode } }">
                            <span>{{ app.name }}</span>
                          </RouterLink>
                        </h3>
                        <div class="app-code">{{ app.appCode }}</div>
                      </div>
                      <div class="card-actions" @click.stop>
                        <button
                          type="button"
                          class="more"
                          :aria-label="`${app.name} 更多操作`"
                          :aria-expanded="actionMenuCode === app.appCode"
                          :disabled="actionBusyCode === app.appCode"
                          @click.stop="toggleActionMenu(app.appCode)"
                        >
                          <Icon name="more" :size="16" />
                        </button>
                        <div v-if="actionMenuCode === app.appCode" class="card-menu" role="menu">
                          <button
                            type="button"
                            role="menuitem"
                            :disabled="actionBusyCode === app.appCode"
                            @click="togglePublish(app)"
                          >
                            {{ app.published ? '取消发布' : '发布应用' }}
                          </button>
                          <button
                            type="button"
                            role="menuitem"
                            :disabled="actionBusyCode === app.appCode"
                            @click="toggleStatus(app)"
                          >
                            {{ app.status === 'ENABLED' ? '停用应用' : '启用应用' }}
                          </button>
                          <button
                            type="button"
                            role="menuitem"
                            class="danger"
                            :disabled="actionBusyCode === app.appCode"
                            @click="removeApp(app)"
                          >
                            删除应用
                          </button>
                        </div>
                      </div>
                    </div>
                    <div class="app-desc">{{ app.description }}</div>
                    <div class="app-meta">
                      <div class="app-badges">
                        <span class="status" :class="app.status === 'ENABLED' ? 'on' : 'off'">{{
                          app.status === 'ENABLED' ? '已启用' : '已停用'
                        }}</span>
                        <span class="publish-badge" :class="{ on: app.published }">{{
                          app.published ? '已发布' : '未发布'
                        }}</span>
                      </div>
                      <div class="app-meta-right">
                        <span><Icon name="clock" :size="13" />{{ formatAppDate(app.updatedAt) }}</span>
                      </div>
                    </div>
                  </article>
                  <div v-if="!apps.length" class="empty" id="emptyState">
                    <strong>暂无应用</strong>点击「创建应用」开始。
                  </div>
                  <div v-else-if="!visible.length" class="empty" id="emptyState">
                    <strong>没有找到匹配的应用</strong>试试更换关键词或筛选条件。
                  </div>
                </div>
                <div class="app-footer">
                  <span id="resultCount">共 {{ filtered.length }} 个应用</span>
                  <TablePagination
                    v-model:page="pageNo"
                    :total="filtered.length"
                    :page-size="pageSize"
                    label="应用列表分页"
                  />
                </div>
              </section>
            </template>

            <AppAccessPage v-else-if="page === 'access'" />
            <UsersPage v-else-if="page === 'systemUsers'" />
            <RolesPage v-else-if="page === 'systemRoles'" />
            <PermissionsPage v-else-if="page === 'systemPermissions'" />
            <MenusPage v-else-if="page === 'systemMenus'" />
            <DefaultTagsPage v-else-if="page === 'systemDefaultTags'" />
            <GalleryAssetsPage v-else-if="page === 'systemGallery'" />
            <GalleryPage v-else-if="page === 'gallery'" />

            <div v-else-if="page === 'discover'">
              <section class="settings-panel-card">
                <h2>灵感正在生长</h2>
                <p class="sub">这里将逐步收录应用模板、创作案例与入门指南。</p>
                <div class="detail-grid">
                  <div class="detail-card">
                    <h3>学习助手</h3>
                    <p>把资料整理成可以随时提问的知识伙伴。</p>
                    <button type="button" class="btn" @click="ui.toast('模板中心即将开放')">
                      了解模板
                    </button>
                  </div>
                  <div class="detail-card">
                    <h3>个人效率工具</h3>
                    <p>把日常重复的小任务变成自己的小工具。</p>
                    <button type="button" class="btn" @click="ui.toast('模板中心即将开放')">
                      了解模板
                    </button>
                  </div>
                </div>
              </section>
            </div>

            <div v-else-if="page === 'account'">
              <div class="settings-layout">
                <nav class="settings-nav">
                  <button
                    type="button"
                    :aria-pressed="settingsTab === 'profile'"
                    @click="switchSettingsTab('profile')"
                  >
                    个人资料
                  </button>
                  <button
                    type="button"
                    :aria-pressed="settingsTab === 'security'"
                    @click="switchSettingsTab('security')"
                  >
                    登录与安全
                  </button>
                  <button
                    type="button"
                    :aria-pressed="settingsTab === 'sessions'"
                    @click="switchSettingsTab('sessions')"
                  >
                    登录设备
                  </button>
                </nav>
                <section class="settings-panel-card">
                  <template v-if="settingsTab === 'profile'">
                    <h2>个人资料</h2>
                    <p class="sub">
                      {{
                        store.isAccount
                          ? '已连接 MileDock 统一账号。'
                          : '当前为访客状态，登录后可管理统一账号。'
                      }}
                    </p>
                    <div class="member-row">
                      <span class="member-avatar">{{
                        store.isAccount ? sidebarName.slice(0, 1).toUpperCase() : '访'
                      }}</span>
                      <div class="member-info">
                        <b>{{ sidebarName }}</b><span>{{ sidebarHint }}</span>
                      </div>
                      <span class="role">{{ store.isAccount ? '已登录' : '访客' }}</span>
                    </div>
                    <button
                      v-if="!store.isAccount"
                      type="button"
                      class="btn btn-primary"
                      @click="openLogin"
                    >
                      登录
                    </button>
                    <button v-else type="button" class="btn" @click="store.logout()">
                      退出登录
                    </button>
                  </template>
                  <template v-else-if="settingsTab === 'security'">
                    <h2>登录与安全</h2>
                    <p class="sub">
                      {{
                        store.isAccount
                          ? '统一账号已启用密码认证。'
                          : '登录后可以查看账号安全状态。'
                      }}
                    </p>
                    <button
                      v-if="!store.isAccount"
                      type="button"
                      class="btn btn-primary"
                      @click="openLogin"
                    >
                      去登录
                    </button>
                  </template>
                  <template v-else>
                    <h2>登录设备</h2>
                    <p class="sub">
                      {{
                        store.isAccount ? '当前设备在本次会话中保持认证。' : '暂无登录设备记录。'
                      }}
                    </p>
                  </template>
                </section>
              </div>
            </div>

            <div v-else>
              <section class="settings-panel-card">
                <h2>界面偏好</h2>
                <p class="sub">这些设置仅影响当前原型体验。</p>
                <label class="toggle-line">
                  <div>
                    <b>桌面启动提示</b>
                    <div class="hint-text">进入个人桌面时显示欢迎提示</div>
                  </div>
                  <input class="toggle" type="checkbox" checked />
                </label>
                <label class="toggle-line">
                  <div>
                    <b>应用操作确认</b>
                    <div class="hint-text">删除、停用等操作前进行二次确认</div>
                  </div>
                  <input class="toggle" type="checkbox" checked />
                </label>
                <label class="toggle-line">
                  <div>
                    <b>自动保存编辑内容</b>
                    <div class="hint-text">编辑应用信息时自动保存草稿</div>
                  </div>
                  <input class="toggle" type="checkbox" checked />
                </label>
                <div class="setting-form-row">
                  <label for="prefView">默认应用视图</label
                  ><select id="prefView" v-model="prefView" class="setting-input">
                    <option>卡片视图</option>
                    <option>列表视图</option>
                  </select>
                </div>
                <div class="setting-form-row">
                  <label for="prefLang">语言</label
                  ><select id="prefLang" v-model="prefLang" class="setting-input">
                    <option>简体中文</option>
                    <option>English</option>
                  </select>
                </div>
                <div class="settings-actions">
                  <button type="button" class="btn btn-primary" @click="ui.toast('偏好设置已保存')">
                    保存设置
                  </button>
                </div>
              </section>
            </div>
          </div>
        </main>
      </div>
    </div>

    <AppDetailWindow
      v-if="workspaceCode"
      :key="workspaceCode"
      :app="workspaceApp"
      :loading="loadingApps || (store.isAccount && ownerId === null)"
      :error="appsError"
      :theme="glassTheme"
      :save-profile="saveAppProfile"
      :operating="actionBusyCode === workspaceCode"
      :toggle-status="toggleStatus"
      :toggle-publish="togglePublish"
      :remove-app="removeApp"
      @close="closeWorkspace"
      @reload="loadApps"
    />

    <dialog
      id="createModal"
      ref="createDialog"
      class="center-modal"
      aria-labelledby="createTitle"
      @click.self="!creatingApp && createDialog?.close()"
      @cancel="creatingApp && $event.preventDefault()"
      @close="createOpen = false"
    >
      <form @submit.prevent="confirmCreate">
        <div class="modal-head">
          <h2 id="createTitle">创建应用</h2>
          <button type="button" class="close ui-icon-button" aria-label="关闭" :disabled="creatingApp" @click="createDialog?.close()">
            <Icon name="x" :size="18" />
          </button>
        </div>
        <div class="modal-body">
          <div class="field">
            <label for="appName">应用名称 <span class="required">*</span></label>
            <input
              id="appName"
              v-model="newName"
              placeholder="例如：我的学习搭子"
              maxlength="64"
              required
              autofocus
            />
            <div class="hint">给你的新应用起一个喜欢的名字。</div>
          </div>
          <AppIconPicker v-if="createOpen" v-model="newAppearance" />
          <div class="field">
            <label for="appDesc">应用描述</label>
            <textarea
              id="appDesc"
              v-model="newDesc"
              rows="4"
              placeholder="它可以帮你做什么？写下一点想法吧（选填）"
              maxlength="512"
            ></textarea>
          </div>
        </div>
        <p v-if="createError" class="modal-body" role="alert">{{ createError }}</p>
        <div class="modal-actions">
          <button type="button" class="btn" id="cancelCreate" :disabled="creatingApp" @click="createDialog?.close()">
            取消
          </button>
          <button type="submit" class="btn btn-primary" id="confirmCreate" :disabled="creatingApp || !newAppearance || ownerId === null">
            {{ creatingApp ? '创建中…' : '创建应用' }}
          </button>
        </div>
      </form>
    </dialog>
  </div>
</template>
