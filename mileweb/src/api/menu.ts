import { request } from './auth'

/** 菜单展示位置：顶部导航、账号菜单、应用中心侧栏。 */
export type MenuPlacement = 'TOP' | 'ACCOUNT' | 'APPCENTER'

/** 后端 sys_menu 对应的菜单配置，后端按角色授权下发当前用户可见项。 */
export interface MenuItem {
  id: number
  parentId: number
  code: string
  name: string
  path: string | null
  icon: string | null
  permissionCode: string | null
  placement: MenuPlacement
  groupName: string | null
  requiresAccount: boolean
  visible: boolean
  sort: number
  status: string
  children?: MenuItem[]
}

/** 树形菜单按深度优先拍平，供三处导航统一按 placement 取项。 */
export function flattenMenus(tree: MenuItem[] | null | undefined): MenuItem[] {
  if (!tree?.length) return []
  const result: MenuItem[] = []
  const visit = (items: MenuItem[]): void => {
    for (const item of items) {
      result.push(item)
      if (item.children?.length) visit(item.children)
    }
  }
  visit(tree)
  return result
}

let seedId = -1
function seed(code: string, name: string, path: string, icon: string, placement: MenuPlacement, sort: number, groupName?: string, requiresAccount = false): MenuItem {
  return {
    id: seedId--, parentId: 0, code, name, path, icon, permissionCode: null,
    placement, groupName: groupName ?? null, requiresAccount, visible: true, sort, status: 'ENABLED',
  }
}

/** 后端不可达时的兜底项，与 sql/sys_menu_postgresql.sql 种子保持一致，保证离线原型可达。 */
export const FALLBACK_MENUS: MenuItem[] = [
  seed('top-home', '个人空间', '/home', 'grid', 'TOP', 10),
  seed('top-appcenter', '应用中心', '/appcenter', 'box', 'TOP', 20),
  seed('account-profile', '个人信息', '/profile', 'edit', 'ACCOUNT', 10, undefined, true),
  seed('account-space', '作品主页', '/space', 'compass', 'ACCOUNT', 20),
  seed('account-appcenter', '应用中心', '/appcenter', 'grid', 'ACCOUNT', 30),
  seed('account-app-access', '应用接入管理', '/appAccess', 'gear', 'ACCOUNT', 40, undefined, true),
  seed('account-fav', '我的收藏', '/fav', 'heart', 'ACCOUNT', 50),
  seed('account-history', '使用记录', '/history', 'clock', 'ACCOUNT', 60),
  seed('account-data', '数据与备份', '/data', 'box', 'ACCOUNT', 70),
  seed('center-apps', '我的应用', '/appcenter', 'grid', 'APPCENTER', 10, '探索与创造'),
  seed('center-discover', '发现灵感', '/appcenter?section=discover', 'compass', 'APPCENTER', 20, '探索与创造'),
  seed('center-account', '账号与安全', '/appcenter?section=account', 'user', 'APPCENTER', 10, '个人设置'),
  seed('center-preferences', '偏好设置', '/appcenter?section=preferences', 'gear', 'APPCENTER', 20, '个人设置'),
  seed('center-access', '应用接入管理', '/appAccess', 'gear', 'APPCENTER', 30, undefined, true),
]

export const menuApi = {
  /** 当前登录用户的有效菜单树，权限过滤由后端按角色授权完成。 */
  getMyMenuTree: () => request<MenuItem[]>({ path: '/system/menu/getMyMenuTree' }),
}
