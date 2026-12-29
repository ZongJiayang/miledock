<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import AppAccessPage from '@/modules/appaccess/AppAccessPage.vue'
import UsersPage from '@/modules/system/UsersPage.vue'
import RolesPage from '@/modules/system/RolesPage.vue'
import PermissionsPage from '@/modules/system/PermissionsPage.vue'
import MenusPage from '@/modules/system/MenusPage.vue'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import { useMenu } from '@/stores/menu'
import { isMenuRouteActive, type MenuItem } from '@/api/menu'
import { generateAppCode, loadCenterApps, saveCenterApps, type CenterApp } from '@/api/appCenter'

// 应用中心各菜单共用一个内容滚动区，侧栏和顶栏始终保留。
const route = useRoute()
const router = useRouter()
const ui = useUi()
const store = useWorkspace()

const apps = ref<CenterApp[]>(loadCenterApps())
watch(apps, (value) => saveCenterApps(value), { deep: true })

// 应用中心沿用个人桌面的壁纸与壁纸色调，从桌面切入时保持同一视觉底色。
const wallFilter = computed(() =>
  store.wall === 1
    ? 'hue-rotate(24deg) saturate(.78) brightness(1.08)'
    : store.wall === 2
      ? 'hue-rotate(35deg) brightness(.62) saturate(.9)'
      : 'none',
)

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
  const section = currentSection.value
  return section === 'discover' || section === 'account' || section === 'preferences'
    ? section
    : 'apps'
})
const scroll = ref<HTMLElement>()
const heading = ref<HTMLElement>()
const query = ref('')
const statusFilter = ref<'ALL' | 'ENABLED' | 'DISABLED'>('ALL')
const sortOptions = ['最近打开', '名称', '创建时间']
const sort = ref(sortOptions[0])
const view = ref<'grid' | 'list'>('grid')
const pageNo = ref(1)
const pageSize = 6

const createDialog = ref<HTMLDialogElement>()
const detailDrawer = ref<HTMLDialogElement>()
const newName = ref('')
const newDesc = ref('')
const detail = ref<CenterApp | null>(null)
const detailTab = ref('overview')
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
}
const crumb = computed(() => {
  const active = menu.list('APPCENTER').find((item) => isActiveItem(item))
  return active?.name || defaultCrumbs[page.value]
})
const filtered = computed(() => {
  const key = query.value.trim().toLowerCase()
  const list = apps.value.filter(
    (a) =>
      (!key || (a.name + a.appCode + a.description).toLowerCase().includes(key)) &&
      (statusFilter.value === 'ALL' || a.status === statusFilter.value),
  )
  if (sort.value === '名称')
    return list.slice().sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
  if (sort.value === '创建时间')
    return list.slice().sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  return list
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

// 路由记录菜单位置，支持从桌面直达，也支持浏览器前进和后退。
watch(page, async () => {
  closeDetail()
  await nextTick()
  if (scroll.value) scroll.value.scrollTop = 0
  const title = heading.value ?? scroll.value?.querySelector('h1')
  title?.focus({ preventScroll: true })
})

const appIcons: Record<string, string> = {
  '✧': 'sparkles',
  '✦': 'star',
  '▣': 'box',
  '⌘': 'code',
  '⌁': 'activity',
  '◇': 'layers',
}
function appIcon(app: CenterApp) {
  // 兼容本机已保存的应用标识，展示统一使用线性图标。
  return appIcons[app.glyph] ?? 'box'
}
function go(next: Page) {
  const routeMap: Partial<Record<Page, string>> = {
    access: '/appAccess',
    systemUsers: '/systemUsers',
    systemRoles: '/systemRoles',
    systemPermissions: '/systemPermissions',
    systemMenus: '/systemMenus',
  }
  const direct = routeMap[next]
  void router.push(direct ?? { path: '/appcenter', query: next === 'apps' ? {} : { section: next } })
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
  createDialog.value?.showModal()
}
function confirmCreate() {
  const name = newName.value.trim()
  if (!name) return ui.toast('请填写应用名称')
  const palette = [
    'logo-purple',
    'logo-blue',
    'logo-green',
    'logo-orange',
    'logo-pink',
    'logo-cyan',
  ]
  const glyphs = ['✧', '✦', '▣', '⌘', '⌁', '◇']
  const nextId = Math.max(0, ...apps.value.map((a) => a.id)) + 1
  apps.value.unshift({
    id: nextId,
    name,
    appCode: generateAppCode(apps.value),
    description: newDesc.value.trim() || '一个刚刚开始的小作品。',
    status: 'ENABLED',
    logo: palette[nextId % palette.length],
    glyph: glyphs[nextId % glyphs.length],
    updated: '刚刚',
    createdAt: new Date().toLocaleString('sv-SE'),
  })
  newName.value = ''
  newDesc.value = ''
  createDialog.value?.close()
  go('apps')
  ui.toast('应用已创建')
}
async function openDetail(app: CenterApp) {
  detail.value = app
  detailTab.value = 'overview'
  await nextTick()
  detailDrawer.value?.showModal()
}
function closeDetail() {
  detailDrawer.value?.close()
  detail.value = null
}
function switchTab(tab: string) {
  detailTab.value = tab
  const content = detailDrawer.value?.querySelector('#drawerContent')
  if (content) content.scrollTop = 0
}
function switchSettingsTab(tab: string) {
  settingsTab.value = tab
}
</script>

<template>
  <div class="app-center-page" :data-glass="glassTheme" aria-label="应用中心">
    <div class="glass-wallpaper" aria-hidden="true">
      <img src="@/assets/desktop-alpine-lake.jpg" alt="" :style="{ filter: wallFilter }" />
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
              <span v-if="item.code === 'center-apps'" class="nav-count">{{ apps.length }}</span>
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
            应用中心&nbsp; / &nbsp;<b>{{ crumb }}</b>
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
              <div class="page-head">
                <div>
                  <h1 ref="heading" tabindex="-1">把灵感，变成自己的小应用。</h1>
                  <p>学习、创作、实验，想做什么就从这里开始。</p>
                </div>
                <button type="button" class="btn btn-primary" id="createBtn" @click="askCreate">
                  <Icon name="plus" :size="17" /> 创建应用
                </button>
              </div>
              <section class="center-stats">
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
                    <div class="stat-label">正在使用</div>
                    <div class="stat-value" id="activeCount">
                      {{ activeCount }}<span class="stat-note">个正常运行</span>
                    </div>
                  </div>
                </div>
                <div class="stat">
                  <div class="stat-icon"><Icon name="sparkles" :size="19" /></div>
                  <div>
                    <div class="stat-label">我的创作</div>
                    <div class="stat-value">12<span class="stat-note">次灵感实现</span></div>
                  </div>
                </div>
                <div class="stat">
                  <div class="stat-icon"><Icon name="chart" :size="19" /></div>
                  <div>
                    <div class="stat-label">本月 AI 使用</div>
                    <div class="stat-value">8,642<span class="stat-note">次调用</span></div>
                  </div>
                </div>
              </section>

              <section class="apps-panel">
                <div class="panel-head">
                  <div>
                    <h2 class="panel-title">我的应用</h2>
                    <div class="panel-sub">每个应用，都是一个可以继续长大的小作品。</div>
                  </div>
                  <select id="sortBtn" v-model="sort" class="filter" aria-label="排序方式">
                    <option v-for="option in sortOptions" :key="option">{{ option }}</option>
                  </select>
                </div>
                <div class="toolbar">
                  <label class="center-search">
                    <Icon name="search" :size="16" />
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
                    <option value="ENABLED">运行中</option>
                    <option value="DISABLED">已停用</option>
                  </select>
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
                </div>
                <div class="app-grid" :class="{ 'as-list': view === 'list' }" id="appGrid">
                  <article
                    v-for="app in visible"
                    :key="app.id"
                    class="app-card"
                    :class="view === 'list' ? 'list-card' : ''"
                    :data-name="app.name"
                    :data-code="app.appCode"
                    :data-status="app.status"
                  >
                    <div class="app-card-top">
                      <div class="app-logo" :class="app.logo">
                        <Icon :name="appIcon(app)" :size="21" />
                      </div>
                      <div class="app-main">
                        <h3>
                          <button class="app-open" type="button" @click="openDetail(app)">
                            <span>{{ app.name }}</span>
                          </button>
                        </h3>
                        <div class="app-code">{{ app.appCode }}</div>
                      </div>
                      <button
                        type="button"
                        class="more"
                        aria-label="更多操作"
                        @click.stop="ui.toast('更多操作即将开放')"
                      >
                        <Icon name="more" :size="16" />
                      </button>
                    </div>
                    <div class="app-desc">{{ app.description }}</div>
                    <div class="app-meta">
                      <span class="status" :class="app.status === 'ENABLED' ? 'on' : 'off'">{{
                        app.status === 'ENABLED' ? '运行中' : '已停用'
                      }}</span>
                      <div class="app-meta-right">
                        <span><Icon name="clock" :size="13" />{{ app.updated }}</span>
                      </div>
                    </div>
                  </article>
                  <div v-if="!visible.length" class="empty" id="emptyState">
                    <strong>没有找到匹配的应用</strong>试试更换关键词或筛选条件。
                  </div>
                </div>
                <div class="app-footer">
                  <span id="resultCount">共 {{ filtered.length }} 个应用</span>
                  <div class="pagination">
                    <button
                      type="button"
                      aria-label="上一页"
                      :disabled="pageNo <= 1"
                      @click="pageNo--"
                    >
                      <Icon name="chevronLeft" :size="16" />
                    </button>
                    <span aria-current="page">{{ pageNo }} / {{ pages }}</span>
                    <button
                      type="button"
                      aria-label="下一页"
                      :disabled="pageNo >= pages"
                      @click="pageNo++"
                    >
                      <Icon name="chevronRight" :size="16" />
                    </button>
                  </div>
                </div>
              </section>
            </template>

            <AppAccessPage v-else-if="page === 'access'" />

            <UsersPage v-else-if="page === 'systemUsers'" />
            <RolesPage v-else-if="page === 'systemRoles'" />
            <PermissionsPage v-else-if="page === 'systemPermissions'" />
            <MenusPage v-else-if="page === 'systemMenus'" />

            <div v-else-if="page === 'discover'">
              <div class="page-head">
                <h1 ref="heading" tabindex="-1">发现灵感</h1>
                <p>从一些小而有趣的方向开始，找到下一个想做的应用。</p>
              </div>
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
              <div class="page-head">
                <h1 ref="heading" tabindex="-1">账号与安全</h1>
                <p>管理你的个人资料、登录方式与账号安全。</p>
              </div>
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
              <div class="page-head">
                <h1 ref="heading" tabindex="-1">偏好设置</h1>
                <p>调整 MileDock 的使用体验，让工作区更符合你的习惯。</p>
              </div>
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

    <dialog
      id="createModal"
      ref="createDialog"
      class="center-modal"
      aria-labelledby="createTitle"
      @click.self="createDialog?.close()"
    >
      <form @submit.prevent="confirmCreate">
        <div class="modal-head">
          <h2 id="createTitle">创建应用</h2>
          <button type="button" class="close" aria-label="关闭" @click="createDialog?.close()">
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
          <div class="field">
            <label for="appDesc">应用描述</label>
            <textarea
              id="appDesc"
              v-model="newDesc"
              placeholder="它可以帮你做什么？写下一点想法吧（选填）"
              maxlength="512"
            ></textarea>
          </div>
        </div>
        <div class="modal-actions">
          <button type="button" class="btn" id="cancelCreate" @click="createDialog?.close()">
            取消
          </button>
          <button type="submit" class="btn btn-primary" id="confirmCreate">创建应用</button>
        </div>
      </form>
    </dialog>

    <dialog
      id="detailDrawer"
      ref="detailDrawer"
      class="center-drawer"
      aria-labelledby="detailName"
      @click.self="closeDetail"
      @close="detail = null"
    >
      <template v-if="detail">
        <div class="drawer-top">
          <button type="button" class="drawer-back" @click="closeDetail">
            <Icon name="arrowLeft" :size="16" />返回我的应用
          </button>
          <div class="drawer-app">
            <div class="app-logo" id="detailLogo" :class="detail.logo">
              <Icon :name="appIcon(detail)" :size="23" />
            </div>
            <div class="drawer-heading">
              <h2 id="detailName">{{ detail.name }}</h2>
              <p id="detailCode">{{ detail.appCode }} · 我的应用</p>
            </div>
            <span class="status" :class="detail.status === 'ENABLED' ? 'on' : 'off'">{{
              detail.status === 'ENABLED' ? '运行中' : '已停用'
            }}</span>
            <button
              type="button"
              class="btn"
              aria-label="更多操作"
              @click="ui.toast('更多操作即将开放')"
            >
              <Icon name="more" :size="17" />
            </button>
          </div>
          <div class="drawer-tabs">
            <button
              v-for="tab in [
                ['overview', '概览'],
                ['resources', '资料与文件'],
                ['access', 'AI 连接'],
                ['settings', '设置'],
              ]"
              :key="tab[0]"
              type="button"
              :aria-pressed="detailTab === tab[0]"
              @click="switchTab(tab[0])"
            >
              {{ tab[1] }}
            </button>
          </div>
        </div>
        <div class="drawer-content" id="drawerContent">
          <template v-if="detailTab === 'overview'">
            <div class="detail-grid">
              <div class="detail-card">
                <h3>应用信息</h3>
                <div class="kv">
                  <span>应用名称</span><b id="infoName">{{ detail.name }}</b>
                </div>
                <div class="kv">
                  <span>应用编码</span><b id="infoCode">{{ detail.appCode }}</b>
                </div>
                <div class="kv">
                  <span>创建时间</span><b>{{ detail.createdAt }}</b>
                </div>
                <div class="kv">
                  <span>应用描述</span><b id="infoDesc">{{ detail.description }}</b>
                </div>
                <div class="detail-actions">
                  <button type="button" class="btn" @click="ui.toast('编辑功能即将开放')">
                    编辑应用信息</button
                  ><button type="button" class="btn" @click="ui.toast('暂无活动记录')">
                    查看活动记录
                  </button>
                </div>
              </div>
              <div class="detail-card">
                <h3>应用小数据</h3>
                <div class="mini-stats">
                  <div class="mini-stat"><span>文件资源</span><b>28</b></div>
                  <div class="mini-stat"><span>API 调用</span><b>1,286</b></div>
                </div>
                <p class="storage-label">存储空间使用</p>
                <div class="storage-bar"><div class="storage-fill"></div></div>
                <div class="storage-meta"><span>180 MB 已使用</span><span>1 GB</span></div>
              </div>
            </div>
            <div class="detail-card quick-entry">
              <h3>快速入口</h3>
              <div class="quick-grid">
                <button type="button" class="btn" @click="switchTab('resources')">
                  <Icon name="plus" :size="16" /> 添加资料
                </button>
                <button type="button" class="btn" @click="switchTab('resources')">
                  <Icon name="layers" :size="16" /> 资料与文件
                </button>
                <button type="button" class="btn" @click="switchTab('access')">
                  <Icon name="code" :size="16" /> AI 连接
                </button>
                <button type="button" class="btn" @click="switchTab('settings')">
                  <Icon name="gear" :size="16" /> 应用设置
                </button>
              </div>
            </div>
          </template>
          <div v-else class="detail-card">
            <h3>
              {{
                detailTab === 'resources'
                  ? '资料与文件'
                  : detailTab === 'access'
                    ? 'AI 连接'
                    : '应用设置'
              }}
            </h3>
            <p class="sub">
              这里将展示{{ detail.name }}的{{
                detailTab === 'resources'
                  ? '文件资源'
                  : detailTab === 'access'
                    ? '接入配置'
                    : '运行设置'
              }}。
            </p>
          </div>
        </div>
      </template>
    </dialog>
  </div>
</template>
