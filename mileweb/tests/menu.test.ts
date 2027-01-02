import { describe, expect, it } from 'vitest'
import { FALLBACK_MENUS, flattenMenus, isMenuRouteActive, type MenuItem } from '@/api/menu'
import { PERMISSION_CODE_PATTERN, isBuiltinRole } from '@/api/system'

function makeNode(partial: Partial<MenuItem> & { id: number; code: string; name: string }): MenuItem {
  return {
    parentId: 0,
    path: '/test',
    icon: 'box',
    permissionCode: null,
    placement: 'APPCENTER',
    groupName: null,
    requiresAccount: false,
    visible: true,
    sort: 10,
    status: 'ENABLED',
    ...partial,
  }
}

describe('menu helpers', () => {
  it('flattens nested menu trees in depth-first order', () => {
    const tree: MenuItem[] = [
      makeNode({
        id: 1,
        code: 'dir-system',
        name: '系统管理',
        path: null,
        children: [
          makeNode({ id: 2, parentId: 1, code: 'users', name: '用户管理', path: '/systemUsers' }),
          makeNode({ id: 3, parentId: 1, code: 'roles', name: '角色管理', path: '/systemRoles' }),
        ],
      }),
      makeNode({ id: 4, code: 'apps', name: '我的应用', path: '/appcenter' }),
    ]
    expect(flattenMenus(tree).map((item) => item.code)).toEqual([
      'dir-system',
      'users',
      'roles',
      'apps',
    ])
  })

  it('matches appcenter sections and direct routes accurately', () => {
    expect(isMenuRouteActive('/appcenter', '/appcenter', null)).toBe(true)
    expect(isMenuRouteActive('/appcenter', '/appcenter', 'discover')).toBe(false)
    expect(isMenuRouteActive('/appcenter?section=discover', '/appcenter', 'discover')).toBe(true)
    expect(isMenuRouteActive('/systemUsers', '/systemUsers', null)).toBe(true)
    expect(isMenuRouteActive('/systemRoles', '/systemUsers', null)).toBe(false)
    expect(isMenuRouteActive(null, '/systemUsers', null)).toBe(false)
  })

  it('includes all 19 menus in fallback seeds with system management group', () => {
    expect(FALLBACK_MENUS).toHaveLength(19)
    const systemMenus = FALLBACK_MENUS.filter((item) => item.groupName === '系统管理')
    expect(systemMenus.map((item) => item.path)).toEqual([
      '/appAccess',
      '/systemUsers',
      '/systemRoles',
      '/systemPermissions',
      '/systemMenus',
      '/systemDefaultTags',
      '/systemGallery',
    ])
    expect(systemMenus.every((item) => item.requiresAccount)).toBe(true)
  })

  it('validates permission code format and builtin roles', () => {
    expect(PERMISSION_CODE_PATTERN.test('system:menu:query')).toBe(true)
    expect(PERMISSION_CODE_PATTERN.test('system:menu:update-status')).toBe(true)
    expect(PERMISSION_CODE_PATTERN.test('system:*:*')).toBe(false)
    expect(PERMISSION_CODE_PATTERN.test('System:Menu:Query')).toBe(false)
    expect(isBuiltinRole('super_admin')).toBe(true)
    expect(isBuiltinRole('admin')).toBe(true)
    expect(isBuiltinRole('user')).toBe(true)
    expect(isBuiltinRole('custom_role')).toBe(false)
  })
})
