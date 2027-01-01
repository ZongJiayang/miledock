import { request } from './auth'

/** 应用中心卡片和网页入口共用的图标配置。 */
export type AppAppearance =
  | { type: 'symbol'; icon: string; background: string }
  | { type: 'image'; src: string }

/** 应用概览可编辑的资料。省略图标表示沿用数据库里的现有配置。 */
export interface AppProfile {
  name: string
  description: string
  appearance?: AppAppearance
}

/** 当前账号的应用摘要，应用编码用于关联网页和后端服务。 */
export interface CenterApp {
  appCode: string
  name: string
  description: string | null
  status: 'ENABLED' | 'DISABLED'
  appearanceJson?: string | null
  createdAt: string
  updatedAt: string
}

/** 旧应用没有图标时由调用方展示默认图标。 */
export function readAppAppearance(value?: string | null): AppAppearance | undefined {
  if (!value) return
  try {
    const appearance = JSON.parse(value)
    if (
      (appearance?.type === 'symbol' &&
        typeof appearance.icon === 'string' && typeof appearance.background === 'string') ||
      (appearance?.type === 'image' && typeof appearance.src === 'string')
    ) return appearance
  } catch {
    // 图标损坏时仍可查看和运行应用。
  }
}

export const appCenterApi = {
  list: () => request<CenterApp[]>({ path: '/appCenter/list' }),
  create: (body: { name: string; description: string; appearance: AppAppearance }) =>
    request<CenterApp>({ path: '/appCenter/create', method: 'POST', body }),
  update: (appCode: string, profile: AppProfile) =>
    request<CenterApp>({ path: '/appCenter/update', method: 'POST', body: { appCode, ...profile } }),
}
