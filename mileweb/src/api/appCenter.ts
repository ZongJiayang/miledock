export type AppAppearance =
  | { type: 'symbol'; icon: string; background: string }
  | { type: 'image'; src: string }

/** 应用中心演示数据（对齐原型中的 6 个应用），改动持久化在本机。 */
export interface CenterApp {
  id: number
  name: string
  appCode: string
  description: string
  status: 'ENABLED' | 'DISABLED'
  logo: string
  glyph: string
  appearance?: AppAppearance
  updated: string
  createdAt: string
}

const key = 'miledock.web.centerApps'

const seed: CenterApp[] = [
  {
    id: 1,
    name: '知识库助手',
    appCode: 'knowledge-hub',
    description: '把课堂笔记和资料变成随时能问的 AI 知识伙伴。',
    status: 'ENABLED',
    logo: 'logo-purple',
    glyph: '✧',
    updated: '2 小时前',
    createdAt: '2026-12-20 14:32:18',
  },
  {
    id: 2,
    name: '拾星星球',
    appCode: 'star-planet',
    description: '记录每天的小发现，也能和 AI 一起整理灵感。',
    status: 'ENABLED',
    logo: 'logo-blue',
    glyph: '✦',
    updated: '昨天',
    createdAt: '2026-12-18 09:12:04',
  },
  {
    id: 3,
    name: '个人工具箱',
    appCode: 'my-toolbox',
    description: '把常用的小工具收纳在一起，打造自己的效率空间。',
    status: 'ENABLED',
    logo: 'logo-green',
    glyph: '▣',
    updated: '2 天前',
    createdAt: '2026-12-15 20:05:33',
  },
  {
    id: 4,
    name: '接口调试平台',
    appCode: 'api-playground',
    description: '练习调用 API，看看不同 AI 服务如何工作。',
    status: 'ENABLED',
    logo: 'logo-orange',
    glyph: '⌘',
    updated: '3 天前',
    createdAt: '2026-12-12 11:41:09',
  },
  {
    id: 5,
    name: '自动化实验室',
    appCode: 'automation-lab',
    description: '尝试自动化点子，把重复的小事交给 AI。',
    status: 'ENABLED',
    logo: 'logo-pink',
    glyph: '⌁',
    updated: '5 天前',
    createdAt: '2026-12-09 16:27:51',
  },
  {
    id: 6,
    name: '旧版测试项目',
    appCode: 'legacy-demo',
    description: '存放还在试验中的想法，随时可以重新开始。',
    status: 'DISABLED',
    logo: 'logo-cyan',
    glyph: '◇',
    updated: '12 天前',
    createdAt: '2026-11-28 10:03:26',
  },
]

export function loadCenterApps(): CenterApp[] {
  try {
    const raw = localStorage.getItem(key)
    if (raw) {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed) && parsed.every((a) => a && typeof a.name === 'string' && typeof a.appCode === 'string')) {
        return parsed
      }
    }
  } catch {
    /* 存储不可用时使用原型初始数据。 */
  }
  return seed.map((a) => ({ ...a }))
}

export function saveCenterApps(apps: CenterApp[]) {
  try {
    localStorage.setItem(key, JSON.stringify(apps))
    return true
  } catch {
    return false
  }
}

export function generateAppCode(apps: CenterApp[]) {
  let code: string
  do {
    code = 'app-' + Math.random().toString(36).slice(2, 8) + '-' + Date.now().toString(36).slice(-4)
  } while (apps.some((a) => a.appCode === code))
  return code
}
