import { START_LOCATION, createRouter, createWebHashHistory } from 'vue-router'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'

/**
 * 路由沿用 V9 原型的 hash 地址，便于与原型逐页对照。
 * desk：个人空间（顶部导航栏自动隐藏）；market：带搜索的列表页；appCenter：应用中心自带导航；personal：个人中心类页面。
 */
// 兼容直接粘贴原型的 #home 等地址，统一转换到 Vue Router 的 #/home 格式。
if (/^#[a-z]+$/.test(location.hash)) history.replaceState(null, '', '#/' + location.hash.slice(1))
const appCenterPage = () => import('@/modules/appcenter/AppCenterPage.vue')
const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: '/home' },
    { path: '/home', component: () => import('@/modules/desktop/DesktopPage.vue'), meta: { desk: true } },
    { path: '/run/tool', name: 'runTool', component: () => import('@/runtime/RunPage.vue'), meta: { runPage: true } },
    { path: '/run/html', name: 'runHtml', component: () => import('@/runtime/RunPage.vue'), meta: { runPage: true, auth: true, requiresSession: true } },
    { path: '/appcenter', component: appCenterPage, meta: { appCenter: true, requiresSession: true } },
    {
      path: '/appcenter/apps/:appCode',
      name: 'appWorkspace',
      component: appCenterPage,
      meta: { appCenter: true, auth: true, requiresSession: true },
    },
    { path: '/appAccess', component: appCenterPage, meta: { appCenter: true, auth: true, requiresSession: true } },
    { path: '/systemUsers', component: appCenterPage, meta: { appCenter: true, auth: true, requiresSession: true } },
    { path: '/systemRoles', component: appCenterPage, meta: { appCenter: true, auth: true, requiresSession: true } },
    { path: '/systemPermissions', component: appCenterPage, meta: { appCenter: true, auth: true, requiresSession: true } },
    { path: '/systemMenus', component: appCenterPage, meta: { appCenter: true, auth: true, requiresSession: true } },
    { path: '/games', component: () => import('@/modules/marketplace/MarketPage.vue'), props: { section: 'games' }, meta: { market: true } },
    { path: '/fav', component: () => import('@/modules/marketplace/MarketPage.vue'), props: { section: 'fav' }, meta: { market: true } },
    { path: '/space', component: () => import('@/modules/profile/SpacePage.vue'), meta: { personal: true } },
    { path: '/visitor', redirect: { path:'/space',query:{view:'visitor'} } },
    { path: '/login', redirect: '/home' },
    { path: '/profile', component: () => import('@/modules/profile/ProfilePage.vue'), meta: { personal: true, auth: true } },
    { path: '/history', component: () => import('@/modules/profile/HistoryPage.vue'), meta: { personal: true } },
    { path: '/data', component: () => import('@/modules/profile/DataPage.vue'), meta: { personal: true } },
    { path: '/:pathMatch(.*)*', redirect: '/home' },
  ],
})

// 应用中心的菜单共用路由，统一检查会话。个人资料仍仅允许账密账号访问。
router.beforeEach(async (to, from) => {
  const store = useWorkspace()
  if (to.redirectedFrom?.path === '/login' && !store.signed) useUi().open('login')

  if (to.meta.requiresSession && from === START_LOCATION) await store.restoreAccount()
  const needsAccount = to.meta.auth && !store.isAccount
  const needsSession = to.meta.requiresSession && !store.signed
  if (!needsAccount && !needsSession) return

  const ui = useUi()
  ui.redirect = to.fullPath
  ui.open('login')
  // 页面内拦截保留当前地址；直接打开受限地址时，先显示桌面作为登录弹窗的背景。
  if (needsSession && from.matched.length) return false
  return '/home'
})

export default router
