import { computed, reactive, ref, toRefs, watch } from 'vue'
import { defineStore } from 'pinia'
import router from '@/router'
import { authApi, ApiError, UNAUTHORIZED, type LoginResult } from '@/api/auth'
import {
  backup,
  getSessionMode,
  getSessionRenewal,
  getToken,
  hasStoredWorkspace,
  loadWorkspace,
  persist,
  restore,
  setSession,
} from '@/api/storage'
import { initialWorkspace } from '@/api/mock'
import { releaseView, typeName } from '@/api/tools'
import {
  defaultTagPublicApi,
  isManagedDefaultTagId,
  mergeDefaultDeskTags,
  type DefaultTag,
} from '@/api/defaultTags'
import { createBoardFromTagGroups, createDesktopBoard } from '@/modules/desktop/desktopBoard'
import { workspaceApi } from '@/api/workspace'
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
  // 回放云端快照期间跳过监听，避免把刚拉取的数据原样推回后端。
  let applyingCloud = false
  watch(data, () => {
    const ok = persist(data)
    if (!ok && saved.value) useUi().toast('本地存储空间不足，更改仅在本次会话有效')
    saved.value = ok
    scheduleCloudSave()
  })

  // ---------- 账号级工作区云保存 ----------
  // 布局、分组与书签只属于登录账号：登录恢复时以云端为准，本地变更防抖后整体覆盖云端。
  let cloudTimer: ReturnType<typeof setTimeout> | undefined

  function scheduleCloudSave() {
    if (!isAccount.value || accountId.value === null || applyingCloud) return
    const token = getToken()
    clearTimeout(cloudTimer)
    // 防抖推送最新整体快照；会话失效或令牌被其他标签页轮换时放弃本次推送。
    cloudTimer = setTimeout(() => {
      if (!isCurrentAccountSession() || getToken() !== token) return
      void workspaceApi.save(JSON.stringify(backup(data))).catch(() => {})
    }, 2000)
  }

  /** 登录身份确认后拉取云端快照：云端有效则整体替换本地，为空或损坏时推送本地现状。 */
  async function pullCloudWorkspace() {
    if (!isCurrentAccountSession()) return
    const snapshot = await workspaceApi.get().catch(() => null)
    if (!isCurrentAccountSession()) return
    let cloud: Workspace | null = null
    if (snapshot?.payload) {
      try {
        cloud = restore(JSON.parse(snapshot.payload))
      } catch {
        // 快照损坏时保留本地数据，并由下方推送覆盖云端。
      }
    }
    if (cloud) {
      applyingCloud = true
      try {
        replace(cloud)
      } finally {
        applyingCloud = false
      }
    }
    persist(data)
    scheduleCloudSave()
  }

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
  /** 批量从桌面移除工具，确认与结果提示由调用方负责。 */
  function removeManyFromDesk(ids: number[]) {
    for (const id of ids) {
      const app = data.apps[id]
      if (!app || app.deleted) continue
      app.owned = app.pinned = app.hidden = false
      data.order = data.order.filter((n) => n !== id)
    }
  }
  /** 一键清空个人空间：移除桌面工具、标签、文件夹与自定义布局，不删除应用中心的数据。 */
  function clearDesk() {
    removeManyFromDesk([...data.order])
    data.order.splice(0, data.order.length)
    data.tags.splice(0, data.tags.length)
    if (data.desktop.board) {
      data.desktop.board.folders = []
      data.desktop.board.membership = {}
      data.desktop.board.anchors = {}
    }
    data.desktop.positions = {}
    data.desktop.page = 0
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
        // 身份确认后先拉取云端布局再放行首屏，桌面在恢复期间保持等待。
        await pullCloudWorkspace()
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
        // 取消未落地的云端推送，避免把当前布局保存到已退出的账号。
        clearTimeout(cloudTimer)
        authMode.value = null
        accountId.value = null
        setSession(false)
        // 退出后回到无登录态，默认标签重新以管理端「已展示」的配置为准。
        void syncDefaultTags()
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
  /** 网页应用是否已从个人空间移除：仅移除桌面入口与文件夹/坐标关联，不删除应用本身。 */
  function htmlAppRemoved(appCode: string) {
    return (data.desktop.removedApps ?? []).includes(appCode)
  }
  function clearHtmlAppBoard(appCode: string) {
    const board = data.desktop.board
    if (!board) return
    delete board.membership['html:' + appCode]
    delete board.anchors['html:' + appCode]
  }
  function removeHtmlAppFromSpace(appCode: string) {
    if (!htmlAppRemoved(appCode)) {
      data.desktop.removedApps = [...(data.desktop.removedApps ?? []), appCode]
    }
    clearHtmlAppBoard(appCode)
  }
  function restoreHtmlAppToSpace(appCode: string) {
    if (!data.desktop.removedApps?.length) return
    data.desktop.removedApps = data.desktop.removedApps.filter((code) => code !== appCode)
  }
  /** 应用在应用中心被删除后同步清理本地的空间关联状态。 */
  function forgetHtmlApp(appCode: string) {
    restoreHtmlAppToSpace(appCode)
    clearHtmlAppBoard(appCode)
  }
  function reset() {
    authMode.value = null
    accountId.value = null
    clearTimeout(cloudTimer)
    void authApi.logout().catch(() => {})
    setSession(false)
    Object.assign(data, initialWorkspace(matchMedia('(prefers-color-scheme: dark)').matches))
    // 重置后本机回到无登录态，按默认标签管理重新初始化桌面标签。
    void syncDefaultTags()
    router.replace('/home')
  }
  function replace(dataToRestore: Workspace) {
    Object.assign(data, dataToRestore)
  }
  function snapshot() {
    return backup(data)
  }

  // ---------- 默认标签管理 ----------
  // 默认标签由系统管理维护：无登录态（未登录、游客）以「已启用且展示」的标签刷新默认图标，
  // 标签分组生成同名文件夹；用户自建的标签保留。拉取失败时保留本机现有内容。
  function sameTagList(a: DeskTag[], b: DeskTag[]) {
    return a.length === b.length && a.every((tag, index) => {
      const other = b[index]
      return tag.id === other.id && tag.name === other.name && tag.url === other.url &&
        tag.text === other.text && tag.color === other.color && tag.icon === other.icon
    })
  }

  /** 同步默认标签对应的文件夹归属：自动生成的画布按分组重建，用户调整过的画布只增量维护。 */
  function applyDefaultTagBoard(list: DefaultTag[], addedIds: string[], removedIds: string[]) {
    const initialBoard = createDesktopBoard()
    const board = data.desktop.board
    if (!board || JSON.stringify(board) === JSON.stringify(initialBoard)) {
      data.desktop.board = createBoardFromTagGroups(
        list.map((tag) => ({ id: tag.id, groupName: tag.groupName })),
      )
      return
    }
    for (const id of removedIds) {
      delete board.membership[`tag:${id}`]
      delete board.anchors[`tag:${id}`]
    }
    if (!addedIds.length) return
    for (const tag of list) {
      const key = `tag:tag-${tag.id}`
      if (!addedIds.includes(key) || board.membership[key]) continue
      const groupName = String(tag.groupName ?? '').trim().slice(0, 24)
      if (!groupName) continue
      let folder = board.folders.find((item) => item.name === groupName)
      if (!folder) {
        if (board.folders.length >= 100) continue
        let next = board.folders.length + 1
        let id = `default-group-${next}`
        while (board.folders.some((item) => item.id === id)) id = `default-group-${++next}`
        folder = { id, name: groupName }
        board.folders.push(folder)
      }
      board.membership[key] = folder.id
    }
  }

  /** 以管理端默认标签替换空间中的默认标签，保留用户自建标签；返回可用列表供分组使用。 */
  function applyDefaultTags(list: DefaultTag[]) {
    const usable = list.filter((tag) => tag.status !== 'DISABLED' && tag.visible !== false)
    const next = mergeDefaultDeskTags(data.tags, usable)
    if (!sameTagList(data.tags, next)) {
      const previousIds = new Set(
        data.tags.filter((tag) => isManagedDefaultTagId(tag.id)).map((tag) => tag.id),
      )
      const nextIds = new Set(next.filter((tag) => isManagedDefaultTagId(tag.id)).map((tag) => tag.id))
      const addedIds = [...nextIds].filter((id) => !previousIds.has(id))
      const removedIds = [...previousIds].filter((id) => !nextIds.has(id))
      data.tags = next
      applyDefaultTagBoard(usable, addedIds, removedIds)
    } else if (!data.desktop.board) {
      applyDefaultTagBoard(usable, [], [])
    }
  }

  let defaultTagSyncing: Promise<void> | null = null

  /** 无登录态下从默认标签管理拉取「已启用且展示」的标签刷新默认图标，重复调用合并为一次请求。 */
  function syncDefaultTags(): Promise<void> {
    if (isAccount.value) return Promise.resolve()
    if (defaultTagSyncing) return defaultTagSyncing
    defaultTagSyncing = defaultTagPublicApi
      .list()
      .then((list) => {
        // 请求期间登录了账号时，账号工作区以云端为准，不能写入默认标签。
        if (!isAccount.value) applyDefaultTags(list)
      })
      .catch(() => {
        // 后端不可用时保留本机现有标签。
      })
      .finally(() => {
        defaultTagSyncing = null
      })
    return defaultTagSyncing
  }

  // 首次登录且本机没有工作区记录时，用默认标签初始化，后续由云端快照覆盖。
  const defaultTagSeed = JSON.stringify(data.tags)
  const defaultBoardSeed = JSON.stringify(data.desktop.board ?? createDesktopBoard())
  async function seedDefaultTagsForAccount() {
    if (hasStoredWorkspace()) return
    const list = await defaultTagPublicApi.list().catch(() => null)
    if (list === null || hasStoredWorkspace() || !isAccount.value) return
    // 拉取期间用户已编辑标签或云端快照已替换时，不覆盖现有数据。
    if (JSON.stringify(data.tags) !== defaultTagSeed) return
    if (JSON.stringify(data.desktop.board ?? createDesktopBoard()) !== defaultBoardSeed) return
    applyDefaultTags(list)
  }
  if (isAccount.value) void seedDefaultTagsForAccount()
  else void syncDefaultTags()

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
    removeManyFromDesk,
    clearDesk,
    addTag,
    updateTag,
    removeTag,
    htmlAppRemoved,
    removeHtmlAppFromSpace,
    restoreHtmlAppToSpace,
    forgetHtmlApp,
    login,
    restoreAccount,
    isCurrentAccountSession,
    loginGuest,
    logout,
    reset,
    snapshot,
    replace,
    syncDefaultTags,
  }
})
