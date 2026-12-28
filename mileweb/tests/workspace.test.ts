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
  it('备份保留桌面、便签和偏好，兼容原型的数字收藏标记', () => {
    const data = initialWorkspace()
    data.apps[8].note = '备忘'
    data.desktop.positions[0] = { x: 0.3, y: 0.5, page: 1 }
    data.marketSort = 'name'
    const copy = JSON.parse(JSON.stringify(backup(data)))
    copy.apps[0].fav = 1
    expect(restore(copy)).toEqual(data)
  })
  it('导入时不允许更换内置工具类型或执行危险链接', () => {
    const file = backup(initialWorkspace())
    file.apps[0].release!.type = 'url'
    file.apps[0].release!.url = 'https://example.com'
    expect(() => restore(file)).toThrow()
    expect(safeURL('javascript:alert(1)')).toBe('')
    expect(safeURL('data:text/html,example')).toBe('')
    expect(validTool({ ...file.apps[0], type: 'html', source: '  ' })).toBe(false)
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
