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
  remark?: string | null
  createTime?: string | null
  updateTime?: string | null
  children?: MenuItem[]
}

/** 菜单位置中文名称。 */
export const PLACEMENT_LABELS: Record<MenuPlacement, string> = {
  TOP: '顶部导航',
  ACCOUNT: '账号菜单',
  APPCENTER: '应用中心侧栏',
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
function seed(
  code: string,
  name: string,
  path: string,
  icon: string,
  placement: MenuPlacement,
  sort: number,
  groupName?: string,
  requiresAccount = false,
  permissionCode: string | null = null,
): MenuItem {
  return {
    id: seedId--,
    parentId: 0,
    code,
    name,
    path,
    icon,
    permissionCode,
    placement,
    groupName: groupName ?? null,
    requiresAccount,
    visible: true,
    sort,
    status: 'ENABLED',
  }
}

/** 后端不可达时的兜底项，与 sql/rbac_frontend_menu_seed_postgresql.sql 种子保持一致，保证离线原型可达。 */
export const FALLBACK_MENUS: MenuItem[] = [
  seed('top-home', '个人空间', '/home', 'grid', 'TOP', 10),
  seed('top-appcenter', '应用中心', '/appcenter', 'box', 'TOP', 20),
  seed('account-space', '作品主页', '/space', 'compass', 'ACCOUNT', 20),
  seed('account-appcenter', '应用中心', '/appcenter', 'grid', 'ACCOUNT', 30),
  seed('account-app-access', '应用接入管理', '/appAccess', 'gear', 'ACCOUNT', 40, undefined, true, 'auth:app:query'),
  seed('account-history', '使用记录', '/history', 'clock', 'ACCOUNT', 60),
  seed('account-data', '数据与备份', '/data', 'box', 'ACCOUNT', 70),
  seed('center-apps', '我的应用', '/appcenter', 'grid', 'APPCENTER', 10, '探索与创造'),
  seed('center-discover', '发现灵感', '/appcenter?section=discover', 'compass', 'APPCENTER', 20, '探索与创造'),
  seed('center-gallery', '我的图库', '/gallery', 'pic', 'APPCENTER', 30, '探索与创造', true),
  seed('center-account', '账号与安全', '/appcenter?section=account', 'user', 'APPCENTER', 10, '个人设置'),
  seed('center-preferences', '偏好设置', '/appcenter?section=preferences', 'gear', 'APPCENTER', 20, '个人设置'),
  seed('center-access', '应用接入管理', '/appAccess', 'gear', 'APPCENTER', 10, '系统管理', true, 'auth:app:query'),
  seed('center-system-users', '用户管理', '/systemUsers', 'user', 'APPCENTER', 20, '系统管理', true, 'system:user:query'),
  seed('center-system-roles', '角色管理', '/systemRoles', 'layers', 'APPCENTER', 30, '系统管理', true, 'system:role:query'),
  seed('center-system-permissions', '权限管理', '/systemPermissions', 'shield', 'APPCENTER', 40, '系统管理', true, 'system:permission:query'),
  seed('center-system-menus', '菜单管理', '/systemMenus', 'menu', 'APPCENTER', 50, '系统管理', true, 'system:menu:query'),
  seed('center-system-default-tags', '默认标签管理', '/systemDefaultTags', 'compass', 'APPCENTER', 60, '系统管理', true, 'app:default-tag:query'),
  seed('center-system-gallery', '素材管理', '/systemGallery', 'image', 'APPCENTER', 70, '系统管理', true, 'gallery:asset:query'),
]

/** 将菜单路径拆分为 pathname 与 query，用于激活态匹配。 */
export function normalizeMenuPath(path: string | null | undefined): string {
  if (!path) return ''
  return path.trim()
}

/** 判断菜单项是否匹配当前路由（兼容 /appcenter 与 /appcenter?section=xxx）。 */
export function isMenuRouteActive(
  menuPath: string | null | undefined,
  routePath: string,
  sectionQuery: string | null,
): boolean {
  const normalized = normalizeMenuPath(menuPath)
  if (!normalized) return false
  const [targetPath, queryString = ''] = normalized.split('?')
  if (targetPath !== routePath) return false
  const targetSection = new URLSearchParams(queryString).get('section')
  if (targetPath === '/appcenter') {
    return (targetSection ?? null) === (sectionQuery ?? null)
  }
  return true
}

export const menuApi = {
  /** 当前登录用户的有效菜单树，权限过滤由后端按角色授权完成。 */
  getMyMenuTree: () => request<MenuItem[]>({ path: '/system/menu/getMyMenuTree' }),
}
