import { initialWorkspace } from './mock'
import { createDraft, releaseFields, validTool } from './tools'
import type { AuthMode, DeskTag, Desktop, Tool, Workspace } from './types'
import { defaultDeskTags } from './deskTags'

const key = 'miledock.web.v1'
const sessionKey = 'miledock.web.demo'

/** V9 导出格式沿用 order7，应用内部使用 order。认证状态永远不随备份迁移。 */
export function backup({ order, ...data }: Workspace) {
  return { ...data, format: 'miledock-backup-v9', order7: order }
}

function cleanDesktop(desktop?: Desktop): Desktop {
  const positions: Desktop['positions'] = {}
  const clamp = (n: number) => Math.min(1, Math.max(0, n))
  for (const [id, p] of Object.entries(desktop?.positions ?? {})) {
    if (
      /^\d+$/.test(id) &&
      p &&
      Number.isInteger(p.page) &&
      p.page >= 0 &&
      p.page <= 300 &&
      Number.isFinite(p.x) &&
      Number.isFinite(p.y)
    ) {
      positions[+id] = { page: p.page, x: clamp(p.x), y: clamp(p.y) }
    }
  }
  const board = desktop?.board
  const folders = Array.isArray(board?.folders) ? board.folders.slice(0, 100).filter((folder) =>
    folder && typeof folder.id === 'string' && /^[\w-]{1,64}$/.test(folder.id) &&
    typeof folder.name === 'string' && folder.name.trim() && folder.name.length <= 24) : []
  const folderIds = new Set(folders.map((folder) => folder.id))
  const safeKey = /^(?:tool|tag|html|folder):[\w-]{1,100}$/
  const membership = Object.fromEntries(Object.entries(board?.membership ?? {}).filter(([key, folder]) =>
    safeKey.test(key) && folderIds.has(folder)))
  const anchors = Object.fromEntries(Object.entries(board?.anchors ?? {}).filter(([key, point]) =>
    safeKey.test(key) && point && Number.isInteger(point.column) && point.column >= 1 && point.column <= 24 &&
    Number.isInteger(point.row) && point.row >= 1 && point.row <= 300))
  const removedApps = Array.isArray(desktop?.removedApps)
    ? [...new Set(desktop.removedApps.filter((code): code is string => typeof code === 'string' &&
      /^[\w-]{1,64}$/.test(code)))].slice(0, 500)
    : []
  return {
    positions,
    board: board ? { folders, membership, anchors } : undefined,
    removedApps,
    size: desktop?.size === 'compact' ? 'compact' : 'normal',
    page: Number.isInteger(desktop?.page) ? desktop!.page : 0,
  }
}

/** 已删除工具与已下线的旧版内置工具只保留空位，避免历史记录、桌面坐标与后续工具编号错位。 */
function deletedPlaceholder(id: number): Tool {
  const placeholder = createDraft(
    id,
    {
      name: '已删除',
      desc: '',
      cat: 0,
      icon: 'box',
      version: '0.1.0',
      type: 'html',
    },
    '',
  )
  return { ...placeholder, deleted: true }
}

function restoreTool(raw: Tool, id: number, cats: string[]): Tool {
  if (!raw || raw.id !== id) throw Error('备份中的工具编号不连续')
  // 删除的自制工具不恢复源码；旧版备份中的内置工具已全部下线，直接按空位丢弃。
  if (raw.deleted || (raw as { type?: string }).type === 'builtin') return deletedPlaceholder(id)
  if (
    !validTool(raw) ||
    !cats[raw.cat] ||
    (raw.release && (!validTool(raw.release) || !cats[raw.release.cat]))
  ) {
    throw Error('备份包含无效工具或发布版本')
  }
  const a = createDraft(id, raw, String(raw.author || '米乐'))
  a.hidden = !!raw.hidden
  a.owned = !!raw.owned
  a.fav = !!raw.fav
  a.pinned = !!raw.pinned
  if (raw.disabled) a.disabled = true
  a.group = String(raw.group ?? a.group)
  a.uses = Number.isSafeInteger(raw.uses) && raw.uses > 0 ? raw.uses : 0
  a.lastUsed = Number.isFinite(raw.lastUsed) ? raw.lastUsed : 0
  a.status = raw.status === 'published' ? 'published' : 'draft'
  if (raw.release || a.status === 'published') a.release = releaseFields(raw.release ?? raw)
  a.dirty = a.status === 'published' && !!raw.dirty
  a.createdAt = String(raw.createdAt || a.createdAt)
  a.updatedAt = String(raw.updatedAt || a.createdAt)
  if (raw.publishedAt) a.publishedAt = String(raw.publishedAt)
  if (Array.isArray(raw.history))
    a.history = raw.history
      .slice(-20)
      .filter(Boolean)
      .map((v) => ({
        version: String(v.version),
        date: String(v.date),
        note: String(v.note || ''),
      }))
  return a
}

/** 标签图标既可由默认网站种子生成，也可由用户创建；异常字段做截断处理避免撑爆本地存储。 */
function cleanTags(raw: unknown): DeskTag[] {
  if (!Array.isArray(raw)) return defaultDeskTags()
  const str = (v: unknown, max: number) => (typeof v === 'string' ? v.slice(0, max) : '')
  return raw
    .slice(0, 100)
    .filter((t) => t && typeof t.name === 'string')
    .map((t, index) => ({
      id: str(t.id, 48) || `tag-restored-${index}`,
      name: str(t.name, 40),
      url: str(t.url, 500),
      text: str(t.text, 4),
      color: str(t.color, 32),
      icon: str(t.icon, 120000),
    }))
}

/** 完整验证后再交付新状态，任何一项无效都不能覆盖正在使用的数据。 */
export function restore(input: unknown): Workspace {
  const d = input as ReturnType<typeof backup>
  if (
    !d ||
    !['miledock-backup-v8', 'miledock-backup-v9'].includes(d.format) ||
    !Array.isArray(d.apps) ||
    d.apps.length > 300 ||
    !Array.isArray(d.cats) ||
    d.cats.length < 4 ||
    d.cats.length > 100 ||
    !d.cats.every((c) => typeof c === 'string' && c.length <= 24) ||
    !Array.isArray(d.groups) ||
    d.groups.length > 100 ||
    !d.groups.every(
      (g) =>
        g &&
        typeof g.id === 'string' &&
        /^[a-zA-Z0-9_-]+$/.test(g.id) &&
        typeof g.name === 'string',
    ) ||
    typeof d.me?.name !== 'string'
  )
    throw Error('不是有效的 V8 / V9 备份')
  const apps = d.apps.map((a, id) => restoreTool(a, id, d.cats))
  const ids = (value: unknown): number[] =>
    Array.isArray(value)
      ? [
          ...new Set<number>(
            value.filter((i) => Number.isInteger(i) && apps[i] && !apps[i].deleted),
          ),
        ]
      : []
  const me = d.me
  const owned = apps.filter((a) => a.owned).map((a) => a.id)
  return {
    apps,
    cats: d.cats.slice(),
    groups: d.groups.map(({ id, name }) => ({ id, name })),
    me: {
      name: me.name.slice(0, 16) || '米乐',
      handle: String(me.handle || 'mile').slice(0, 20),
      bio: String(me.bio || '').slice(0, 100),
      tone: [0, 1, 2, 3, 4].includes(me.tone) ? me.tone : 0,
      picture:
        typeof me.picture === 'string' && me.picture.startsWith('data:image/jpeg;base64,')
          ? me.picture
          : '',
      show: ids(me.show).filter((i) => apps[i].mine && apps[i].status === 'published'),
    },
    recent: ids(d.recent).slice(0, 30),
    order: [...new Set([...ids(d.order7).filter((i) => apps[i].owned), ...owned])],
    wall: [0, 1, 2].includes(d.wall) ? d.wall : 0,
    theme: d.theme === 'dark' ? 'dark' : 'light',
    tags: cleanTags(d.tags),
    desktop: cleanDesktop(d.desktop),
  }
}

export function loadWorkspace(): Workspace {
  try {
    const json = localStorage.getItem(key)
    if (json) return restore(JSON.parse(json))
  } catch {
    /* 存储不可用时仍可使用内存中的演示数据。 */
  }
  return initialWorkspace(matchMedia('(prefers-color-scheme: dark)').matches)
}

/** 本机是否已保存过工作区：仅首次使用时才用服务端默认标签初始化桌面。 */
export function hasStoredWorkspace(): boolean {
  try {
    return localStorage.getItem(key) !== null
  } catch {
    return false
  }
}

export function persist(data: Workspace): boolean {
  try {
    localStorage.setItem(key, JSON.stringify(backup(data)))
    return true
  } catch {
    return false
  }
}

// 会话记录登录模式与后端 token，两者同生命周期：保持登录写 localStorage，否则只写 sessionStorage。
// 退出时保留本地工作区。
const tokenKey = 'miledock.web.token'
const renewalKey = 'miledock.web.renewal'

interface SessionRenewal {
  /** 后端返回的单次刷新令牌。 */
  refreshToken: string
  /** 访问令牌预计到期的 Unix 毫秒时间戳。 */
  accessExpiresAt: number
}

/** 读取与当前访问令牌同一存储空间的续签信息，兼容旧版本的单令牌会话。 */
export function getSessionRenewal(): (SessionRenewal & { remember: boolean }) | null {
  try {
    const remember = localStorage.getItem(tokenKey) !== null
    const raw = (remember ? localStorage : sessionStorage).getItem(renewalKey)
    if (!raw) return null
    const data = JSON.parse(raw) as SessionRenewal | null
    if (
      !data ||
      typeof data.refreshToken !== 'string' ||
      !data.refreshToken ||
      !Number.isFinite(data.accessExpiresAt)
    )
      return null
    return { ...data, remember }
  } catch {
    return null
  }
}

function parseSession(raw: string | null): AuthMode | null {
  if (raw === 'account' || raw === 'yes') return 'account'
  if (raw === 'guest') return 'guest'
  return null
}

export function getToken(): string | null {
  try {
    return localStorage.getItem(tokenKey) ?? sessionStorage.getItem(tokenKey)
  } catch {
    return null
  }
}

export function getSessionMode(): AuthMode | null {
  try {
    const mode =
      parseSession(localStorage.getItem(sessionKey)) ??
      parseSession(sessionStorage.getItem(sessionKey))
    // 账密登录必须持有后端 token；旧版仅记录模式的标记不再视为已登录，需要重新登录。
    return mode === 'account' && !getToken() ? null : mode
  } catch {
    return null
  }
}

export function hasSession() {
  return getSessionMode() !== null
}

/** 账密登录需同时传入后端 token；退出或游客模式会清掉已有 token。 */
export function setSession(
  mode: boolean | AuthMode,
  remember = false,
  token?: string,
  renewal?: SessionRenewal,
) {
  const value: AuthMode | null = mode === true ? 'account' : mode === false ? null : mode
  try {
    if (value) sessionStorage.setItem(sessionKey, value)
    else sessionStorage.removeItem(sessionKey)
    if (value && remember) localStorage.setItem(sessionKey, value)
    else localStorage.removeItem(sessionKey)
    const saved = value === 'account' ? token || getToken() : null
    localStorage.removeItem(tokenKey)
    sessionStorage.removeItem(tokenKey)
    localStorage.removeItem(renewalKey)
    sessionStorage.removeItem(renewalKey)
    if (saved) {
      const storage = remember ? localStorage : sessionStorage
      storage.setItem(tokenKey, saved)
      if (renewal) storage.setItem(renewalKey, JSON.stringify(renewal))
    }
    return true
  } catch {
    return false
  }
}
