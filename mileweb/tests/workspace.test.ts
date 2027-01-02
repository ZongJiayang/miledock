import { afterEach, describe, expect, it, vi } from 'vitest'
import { initialWorkspace } from '@/api/mock'
import {
  backup,
  getSessionRenewal,
  getSessionMode,
  getToken,
  hasSession,
  restore,
  setSession,
} from '@/api/storage'
import { createDraft, releaseFields, releaseView, safeURL, validTool } from '@/api/tools'

function createMemoryStorage() {
  const map = new Map<string, string>()
  return {
    getItem: (k: string) => map.get(k) ?? null,
    setItem: (k: string, v: string) => {
      map.set(k, v)
    },
    removeItem: (k: string) => {
      map.delete(k)
    },
    clear: () => map.clear(),
  }
}

describe('个人工作区', () => {
  function picker(id: number) {
    const app = createDraft(
      id,
      {
        name: '选择',
        desc: '测试',
        version: '1.0.0',
        icon: 'box',
        cat: 2,
        type: 'picker',
        items: ['A', 'B'],
      },
      '米乐',
    )
    app.owned = true
    app.status = 'published'
    app.release = releaseFields(app)
    return app
  }

  it('新工作区不含内置应用，备份保留桌面与偏好', () => {
    const data = initialWorkspace()
    expect(data.apps).toEqual([])
    expect(data.order).toEqual([])
    data.apps.push(picker(0))
    data.order.push(0)
    data.desktop.positions[0] = { x: 0.3, y: 0.5, page: 1 }
    const copy = JSON.parse(JSON.stringify(backup(data)))
    expect(restore(copy)).toEqual(data)
  })
  it('网页应用从空间移除后随备份保留，异常编码会被清理', () => {
    const data = initialWorkspace()
    data.desktop.removedApps = ['app-a', 'bad code!', 'app-a']
    const copy = JSON.parse(JSON.stringify(backup(data))) as { desktop: { removedApps: unknown } }
    copy.desktop.removedApps = ['app-a', 'bad code!', 'app-a', 42]
    expect(restore(copy).desktop.removedApps).toEqual(['app-a'])
  })
  it('旧版备份里的内置工具恢复后不再出现，用户工具的编号与布局保持稳定', () => {
    const legacy = backup(initialWorkspace()) as unknown as Record<string, unknown>
    const builtin = (id: number) => ({
      id,
      name: '内置工具',
      desc: '',
      version: '1.0.0',
      icon: 'box',
      cat: 0,
      type: 'builtin',
    })
    const pickerApp = picker(11)
    legacy.apps = [...Array.from({ length: 11 }, (_, id) => builtin(id)), pickerApp]
    legacy.order7 = [0, 11]
    legacy.recent = [0, 11]
    legacy.best = { 2: 5 }
    legacy.me = { ...initialWorkspace().me, show: [11] }
    legacy.tags = []
    legacy.desktop = { positions: {}, page: 0, size: 'normal' }
    const restored = restore(legacy)
    expect(restored.apps.filter((a) => !a.deleted).map((a) => a.name)).toEqual(['选择'])
    expect(restored.apps[0].deleted).toBe(true)
    expect(restored.apps[11].name).toBe('选择')
    expect(restored.order).toEqual([11])
    expect(restored.recent).toEqual([11])
    expect(restored.me.show).toEqual([11])
  })
  it('导入校验拒绝危险链接与已下线的内置类型', () => {
    expect(safeURL('javascript:alert(1)')).toBe('')
    expect(safeURL('data:text/html,example')).toBe('')
    const base = { name: '站点', desc: '', version: '1.0.0', icon: 'box', cat: 0 }
    expect(validTool({ ...base, type: 'url', url: 'https://example.com' })).toBe(true)
    expect(validTool({ ...base, type: 'url', url: 'javascript:alert(1)' })).toBe(false)
    expect(validTool({ ...base, type: 'html', source: '  ' })).toBe(false)
    expect(validTool({ ...base, type: 'builtin' } as never)).toBe(false)
  })
  it('发布快照和导出内容不携带本地偏好且与候选数组隔离', () => {
    const app = createDraft(
      11,
      {
        name: '选择',
        desc: '测试',
        version: '1.0.0',
        icon: 'box',
        cat: 2,
        type: 'picker',
        items: ['A', 'B'],
      },
      '米乐',
    )
    app.release = releaseFields(app)
    app.status = 'published'
    app.items!.push('C')
    app.name = '修改'
    expect(app.release).not.toHaveProperty('fav')
    expect(releaseView(app)).toMatchObject({ name: '选择', items: ['A', 'B'] })
  })
})

describe('登录会话模式', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('账密会话与 token 同生命周期，游客与旧标记不持有 token', () => {
    const local = createMemoryStorage()
    const session = createMemoryStorage()
    vi.stubGlobal('localStorage', local)
    vi.stubGlobal('sessionStorage', session)

    expect(getSessionMode()).toBeNull()
    expect(hasSession()).toBe(false)
    expect(getToken()).toBeNull()

    const renewal = { refreshToken: 'test-refresh', accessExpiresAt: 1000 }
    setSession('account', false, 'tok-session', renewal)
    expect(getSessionRenewal()).toEqual({ ...renewal, remember: false })
    expect(getSessionMode()).toBe('account')
    expect(hasSession()).toBe(true)
    expect(getToken()).toBe('tok-session')
    expect(local.getItem('miledock.web.demo')).toBeNull()
    expect(local.getItem('miledock.web.token')).toBeNull()

    // 勾选保持登录后，模式与 token 一起迁到 localStorage，sessionStorage 中的副本清掉。
    setSession('account', true, 'tok-remember', renewal)
    expect(getSessionRenewal()).toEqual({ ...renewal, remember: true })
    expect(session.getItem('miledock.web.renewal')).toBeNull()
    expect(local.getItem('miledock.web.demo')).toBe('account')
    expect(local.getItem('miledock.web.token')).toBe('tok-remember')
    expect(session.getItem('miledock.web.token')).toBeNull()
    expect(getToken()).toBe('tok-remember')

    setSession('guest', false)
    expect(getSessionRenewal()).toBeNull()
    expect(getSessionMode()).toBe('guest')
    expect(local.getItem('miledock.web.demo')).toBeNull()
    expect(getToken()).toBeNull()

    setSession('account', false, 'tok-again')
    setSession(false)
    expect(getSessionMode()).toBeNull()
    expect(hasSession()).toBe(false)
    expect(getToken()).toBeNull()

    // 旧版只有模式标记、没有 token 的会话不再视为已登录，需重新登录。
    session.setItem('miledock.web.demo', 'yes')
    expect(getSessionMode()).toBeNull()
    session.setItem('miledock.web.token', 'tok-legacy')
    expect(getSessionMode()).toBe('account')
  })
})
