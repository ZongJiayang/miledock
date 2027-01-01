import { computed, reactive, ref, toRefs, watch } from 'vue'
import { defineStore } from 'pinia'
import router from '@/router'
import { authApi, ApiError, UNAUTHORIZED, type LoginResult } from '@/api/auth'
import {
  backup,
  getSessionMode,
  getSessionRenewal,
  getToken,
  loadWorkspace,
  persist,
  setSession,
} from '@/api/storage'
import { initialWorkspace } from '@/api/mock'
import { releaseView, typeName } from '@/api/tools'
import type { AuthMode, DeskTag, Tool, Workspace } from '@/api/types'
import { useUi } from './ui'

/** 业务状态由四个页面共享，只有本地适配器负责访问浏览器存储。 */
export const useWorkspace = defineStore('workspace', () => {
  const data = reactive(loadWorkspace())
  const authMode = ref<AuthMode | null>(getSessionMode())
  // 账密登录后的后端账号编号；游客与未登录为 null。
  const accountId = ref<number | null>(null)
  // 初次恢复身份期间，桌面等待私有图标摘要，避免先显示一份不完整的布局。
  const restoringAccount = ref(authMode.value === 'account')
  const signed = computed(() => authMode.value !== null)
  const isAccount = computed(() => authMode.value === 'account')
  const isGuest = computed(() => authMode.value === 'guest')
  const saved = ref(true)
  const live = computed(() => data.apps.filter((a) => !a.deleted))
  const works = computed(() => live.value.filter((a) => a.mine))
  // 工具集只收录已发布的作品，并始终展示发布快照而非编辑中的内容。
  const catalog = computed(() =>
    live.value.filter((a) => !a.mine || a.status === 'published').map(releaseView),
  )
  // 同一个事件中对工具、顺序和坐标的修改合并为一次写入。
  watch(data, () => {
    const ok = persist(data)
    if (!ok && saved.value) useUi().toast('本地存储空间不足，更改仅在本次会话有效')
    saved.value = ok
  })

  function authorOf(a: Tool) {
    return a.mine ? data.me.name : a.author
  }
  function matches(a: Tool, key: string) {
    return (
      !key ||
      [a.name, a.desc, data.cats[a.cat], authorOf(a), typeName(a)]
        .join(' ')
        .toLowerCase()
        .includes(key.toLowerCase())
    )
  }
  function favorite(id: number) {
    const app = data.apps[id]
    app.fav = !app.fav
    useUi().toast((app.fav ? '已收藏 · ' : '已取消收藏 · ') + releaseView(app).name)
  }
  function addToDesk(id: number) {
    const app = data.apps[id]
    if (!app || app.deleted) return
    app.owned = true
    app.hidden = false
    data.order = [id, ...data.order.filter((n) => n !== id)]
    const ui = useUi()
    ui.toast('已加入个人空间 · ' + releaseView(app).name, '去桌面', () => {
      ui.close()
      data.desktop.page = data.desktop.positions[id]?.page ?? 0
      router.push('/home')
    })
  }
  function removeFromDesk(id: number) {
    const app = data.apps[id]
    const ui = useUi()
    ui.confirm(
      '从桌面移除？',
      '「' + releaseView(app).name + '」将从桌面移除，收藏、使用记录和创作不会删除。',
      '确认移除',
      () => {
        const previous = {
          owned: app.owned,
          hidden: app.hidden,
          pinned: app.pinned,
        }
        const index = data.order.indexOf(id)
        app.owned = app.pinned = app.hidden = false
        data.order = data.order.filter((i) => i !== id)
        ui.toast('已移除工具', '撤销', () => {
          if (app.deleted || app.owned) return
          Object.assign(app, previous)
          data.order.splice(Math.max(0, index), 0, id)
        })
      },
    )
  }
  /** 保存同一会话的访问令牌和刷新令牌，续签后沿用用户原来的保存范围。 */
  function saveLogin(session: LoginResult, remember: boolean) {
    return setSession('account', remember, session.token, {
      refreshToken: session.refreshToken,
      accessExpiresAt: Date.now() + session.expiresIn * 1000,
    })
  }

  /** 按密码策略登录，登录成功后保存会话，由登录入口在跳转完成后恢复账号身份。 */
  async function login(username: string, password: string, remember: boolean) {
    const session = await authApi.login(username, password)
    authMode.value = 'account'
    const ok = saveLogin(session, remember)
    useUi().toast(ok ? '欢迎回来，' + data.me.name : '浏览器存储不可用，登录仅本次有效')
  }

  let accountRestoration: Promise<void> | undefined
  let confirmedToken: string | null = null

  // 其他标签页能替换共享令牌，私有缓存写入前需确认令牌仍属于已校验账号。
  function isCurrentAccountSession() {
    return isAccount.value && accountId.value !== null && confirmedToken !== null && getToken() === confirmedToken
  }
  const renewBeforeMs = 60_000

  /** 首屏和路由守卫共用同一次校验，避免并发消耗同一刷新令牌。 */
  function restoreAccount() {
    if (!isAccount.value) return
    if (!accountRestoration) {
      restoringAccount.value = true
      accountRestoration = validateAccount().finally(() => {
        restoringAccount.value = false
        accountRestoration = undefined
      })
    }
    return accountRestoration
  }

  /** 后端续签同时校验当前访问令牌，保留仍有效的会话并在临近到期时主动轮换。 */
  async function validateAccount() {
    const initialToken = getToken()
    const renewal = getSessionRenewal()
    if (renewal && renewal.accessExpiresAt - Date.now() <= renewBeforeMs) {
      try {
        const session = await authApi.refresh(renewal.refreshToken)
        if (isAccount.value && getToken() === initialToken) saveLogin(session, renewal.remember)
      } catch {
        // 续签被拒绝或网络异常时，由身份查询判断旧令牌能否继续使用。
      }
    }

    if (!isAccount.value) return
    const checkedToken = getToken()
    try {
      const user = await authApi.userInfo()
      if (isAccount.value && getToken() === checkedToken) {
        confirmedToken = checkedToken
        accountId.value = user.accountId
      }
    } catch (error) {
      // 请求期间退出或在其他标签页续签时，旧请求不能清理新会话。
      if (!isAccount.value || getToken() !== checkedToken) return
      if (!(error instanceof ApiError) || ![error.code, error.status].includes(UNAUTHORIZED)) return
      authMode.value = null
      accountId.value = null
      setSession(false)
    }
  }
  function loginGuest() {
    authMode.value = 'guest'
    const ok = setSession('guest', false)
    useUi().toast(ok ? '已以游客身份登录' : '浏览器存储不可用，游客会话仅本次有效')
  }
  function logout() {
    const ui = useUi()
    const guest = isGuest.value
    ui.confirm(
      guest ? '退出游客模式？' : '退出登录？',
      '退出后仍保留本机的工具与资料。',
      guest ? '退出游客模式' : '退出登录',
      () => {
        const mode = authMode.value
        // 先通知后端作废 token 再清本地：请求头从本地存储读取 token，顺序反了会变成匿名登出。
        if (mode === 'account') void authApi.logout().catch(() => {})
        authMode.value = null
        accountId.value = null
        setSession(false)
        if (router.currentRoute.value.path === '/profile') router.push('/home')
        ui.toast(guest ? '已退出游客模式' : '已退出登录')
      },
    )
  }
  /** 标签类应用：新建、编辑或移除桌面自定义图标，持久化随工作区一起完成。 */
  function addTag(input: Omit<DeskTag, 'id'>) {
    const id = 'tag-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 6)
    data.tags.push({ id, ...input })
    return id
  }
  function updateTag(id: string, input: Partial<DeskTag>) {
    const tag = data.tags.find((t) => t.id === id)
    if (tag) Object.assign(tag, input)
  }
  function removeTag(id: string) {
    const index = data.tags.findIndex((t) => t.id === id)
    if (index >= 0) data.tags.splice(index, 1)
  }
  function reset() {
    authMode.value = null
    accountId.value = null
    void authApi.logout().catch(() => {})
    setSession(false)
    Object.assign(data, initialWorkspace(matchMedia('(prefers-color-scheme: dark)').matches))
    router.replace('/home')
  }
  function replace(dataToRestore: Workspace) {
    Object.assign(data, dataToRestore)
  }
  function snapshot() {
    return backup(data)
  }

  return {
    ...toRefs(data),
    authMode,
    accountId,
    restoringAccount,
    signed,
    isAccount,
    isGuest,
    saved,
    live,
    works,
    catalog,
    authorOf,
    matches,
    favorite,
    addToDesk,
    removeFromDesk,
    addTag,
    updateTag,
    removeTag,
    login,
    restoreAccount,
    isCurrentAccountSession,
    loginGuest,
    logout,
    reset,
    snapshot,
    replace,
  }
})
