import { expect, test, type Page } from '@playwright/test'
import type { MenuItem } from '../src/api/menu'
import type { SystemPermission, SystemRole, SystemUser } from '../src/api/system'
import { stubAuth } from './auth-fixture'

async function loginAt(page: Page, path: string, account: { username: string; password: string }) {
  await page.goto('/#' + path)
  const dialog = page.getByRole('dialog', { name: '登录 MileDock' })
  await dialog.getByLabel('账号', { exact: true }).fill(account.username)
  await dialog.getByLabel('密码', { exact: true }).fill(account.password)
  await dialog.getByRole('button', { name: '账密登录', exact: true }).click()
}

function seedMenu(
  id: number,
  code: string,
  name: string,
  path: string,
  icon: string,
  placement: MenuItem['placement'],
  sort: number,
  groupName: string | null = null,
  requiresAccount = false,
  permissionCode: string | null = null,
): MenuItem {
  return {
    id,
    parentId: 0,
    code,
    name,
    path,
    icon,
    permissionCode,
    placement,
    groupName,
    requiresAccount,
    visible: true,
    sort,
    status: 'ENABLED',
    children: [],
  }
}

function cloneMenus(): MenuItem[] {
  return [
    seedMenu(1, 'top-home', '个人空间', '/home', 'grid', 'TOP', 10),
    seedMenu(2, 'top-appcenter', '应用中心', '/appcenter', 'box', 'TOP', 20),
    seedMenu(3, 'center-apps', '我的应用', '/appcenter', 'grid', 'APPCENTER', 10, '探索与创造'),
    seedMenu(4, 'center-discover', '发现灵感', '/appcenter?section=discover', 'compass', 'APPCENTER', 20, '探索与创造'),
    seedMenu(5, 'center-account', '账号与安全', '/appcenter?section=account', 'user', 'APPCENTER', 10, '个人设置'),
    seedMenu(6, 'center-preferences', '偏好设置', '/appcenter?section=preferences', 'gear', 'APPCENTER', 20, '个人设置'),
    seedMenu(7, 'center-access', '应用接入管理', '/appAccess', 'gear', 'APPCENTER', 10, '系统管理', true, 'auth:app:query'),
    seedMenu(8, 'center-system-users', '用户管理', '/systemUsers', 'user', 'APPCENTER', 20, '系统管理', true, 'system:user:query'),
    seedMenu(9, 'center-system-roles', '角色管理', '/systemRoles', 'layers', 'APPCENTER', 30, '系统管理', true, 'system:role:query'),
    seedMenu(10, 'center-system-permissions', '权限管理', '/systemPermissions', 'shield', 'APPCENTER', 40, '系统管理', true, 'system:permission:query'),
    seedMenu(11, 'center-system-menus', '菜单管理', '/systemMenus', 'menu', 'APPCENTER', 50, '系统管理', true, 'system:menu:query'),
  ]
}

test('超级管理员可动态渲染并维护菜单、角色、权限与用户', async ({ page }) => {
  const account = await stubAuth(page)
  const menus: MenuItem[] = cloneMenus()
  const parent = menus.find((item) => item.code === 'center-system-users')!
  parent.children = [
    { ...seedMenu(12, 'center-system-user-history', '成员变更历史', '/history', 'clock', 'APPCENTER', 10), parentId: parent.id },
  ]
  const roles: SystemRole[] = [
    { id: 1, code: 'super_admin', name: '超级管理员', status: 'ENABLED', remark: null, createTime: null, updateTime: null },
    { id: 2, code: 'editor', name: '内容编辑', status: 'ENABLED', remark: '自定义角色', createTime: null, updateTime: null },
  ]
  const permissions: SystemPermission[] = [
    { id: 1, code: 'system:user:query', name: '查询系统用户', status: 'ENABLED', remark: null, createTime: null, updateTime: null },
    { id: 2, code: 'system:menu:query', name: '查询系统菜单', status: 'ENABLED', remark: null, createTime: null, updateTime: null },
  ]
  const users: SystemUser[] = [
    { id: 1, accountId: 1, code: 'admin', name: '超级管理员', avatar: null, status: 'ENABLED', remark: null, createTime: null, updateTime: null },
  ]
  const roleMenus = new Map<number, number[]>([
    [1, menus.map((m) => m.id)],
    [2, menus.filter((m) => !m.requiresAccount).map((m) => m.id)],
  ])
  const userRoles = new Map<number, number[]>([[1, [1]]])
  const rolePerms = new Map<number, number[]>([[1, [1, 2]], [2, [2]]])

  await page.route('**/clientApi/system/menu/getMyMenuTree', (route) => {
    const allowed = new Set(roleMenus.get(1) ?? [])
    const data = menus.filter((m) => allowed.has(m.id) && m.status === 'ENABLED' && m.visible)
    return route.fulfill({ json: { code: 0, msg: '', data } })
  })
  await page.route('**/clientApi/system/permission/getPermissionInfo', (route) =>
    route.fulfill({
      json: {
        code: 0,
        msg: '',
        data: {
          userId: 1,
          roleCodes: ['super_admin'],
          permissionCodes: [
            'system:user:query', 'system:user:create', 'system:user:update', 'system:user:delete', 'system:user:update-status',
            'system:role:query', 'system:role:create', 'system:role:update', 'system:role:delete', 'system:role:update-status',
            'system:permission:query', 'system:permission:create', 'system:permission:update', 'system:permission:delete', 'system:permission:update-status',
            'system:permission:assign-user-role', 'system:permission:assign-role-permission',
            'system:menu:query', 'system:menu:create', 'system:menu:update', 'system:menu:delete', 'system:menu:update-status',
            'auth:app:query',
          ],
        },
      },
    }),
  )

  await page.route('**/adminApi/system/**', async (route) => {
    const request = route.request()
    expect(request.headers()['miledock-token']).toBe(account.token)
    const url = new URL(request.url())
    const ok = (data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
    const path = url.pathname.replace('/adminApi/system', '')
    const body = request.method() === 'POST' ? (request.postDataJSON() as Record<string, unknown>) : {}

    if (path === '/menu/tree') return ok(menus)
    if (path === '/menu/get') return ok(menus.find((m) => m.id === Number(url.searchParams.get('id'))) ?? null)
    if (path === '/menu/getUserMenuTree') return ok(menus.filter((m) => (roleMenus.get(1) ?? []).includes(m.id)))
    if (path === '/menu/update') {
      const target = menus.find((m) => m.id === body.id)
      if (target) Object.assign(target, body)
      return ok(true)
    }
    if (path === '/menu/listRoleMenus') {
      return ok(roleMenus.get(Number(url.searchParams.get('roleId'))) ?? [])
    }
    if (path === '/menu/assignRoleMenu') {
      roleMenus.set(Number(body.roleId), (body.menuIds as number[]) ?? [])
      return ok(true)
    }
    if (path === '/role/page') return ok({ list: roles, total: roles.length })
    if (path === '/role/simpleList') return ok(roles)
    if (path === '/permission/page') return ok({ list: permissions, total: permissions.length })
    if (path === '/permission/listRolePermissions') {
      return ok(rolePerms.get(Number(url.searchParams.get('roleId'))) ?? [])
    }
    if (path === '/permission/assignRolePermission') {
      rolePerms.set(Number(body.roleId), (body.permissionIds as number[]) ?? [])
      return ok(true)
    }
    if (path === '/permission/listUserRoles') {
      return ok(userRoles.get(Number(url.searchParams.get('userId'))) ?? [])
    }
    if (path === '/permission/assignUserRole') {
      userRoles.set(Number(body.userId), (body.roleIds as number[]) ?? [])
      return ok(true)
    }
    if (path === '/permission/getUserPermissions') {
      return ok({ userId: 1, roleCodes: ['super_admin'], permissionCodes: ['system:user:query', 'system:menu:query'] })
    }
    if (path === '/user/page') return ok({ list: users, total: users.length })
    if (path === '/user/get') return ok(users.find((u) => u.id === Number(url.searchParams.get('id'))) ?? null)
    if (path === '/role/get') return ok(roles.find((r) => r.id === Number(url.searchParams.get('id'))) ?? null)
    if (path === '/permission/get') return ok(permissions.find((p) => p.id === Number(url.searchParams.get('id'))) ?? null)
    throw new Error('未预期的系统管理请求: ' + path)
  })

  await loginAt(page, '/systemMenus', account)
  const nav = page.getByRole('navigation', { name: '应用中心菜单' })
  await expect(nav.getByText('系统管理')).toBeVisible()
  await expect(nav.getByRole('button', { name: '用户管理' })).toBeVisible()
  await expect(nav.getByRole('button', { name: '角色管理' })).toBeVisible()
  await expect(nav.getByRole('button', { name: '权限管理' })).toBeVisible()
  await expect(nav.getByRole('button', { name: '菜单管理' })).toHaveAttribute('aria-current', 'page')

  // 菜单树按位置、分组及真实父子关系展开；搜索子项时保留其路径。
  const tree = page.getByRole('region', { name: '全站菜单树' })
  const group = tree.getByRole('button', { name: '折叠系统管理' })
  await expect(group).toHaveAttribute('aria-expanded', 'true')
  await group.click()
  await expect(tree.getByText('成员变更历史', { exact: true })).toBeHidden()
  await tree.getByRole('button', { name: '展开系统管理' }).click()
  await tree.getByRole('button', { name: '折叠用户管理' }).click()
  await expect(tree.getByText('成员变更历史', { exact: true })).toBeHidden()
  await page.getByRole('searchbox', { name: '搜索菜单' }).fill('成员变更历史')
  await expect(tree.getByText('成员变更历史', { exact: true })).toBeVisible()
  await expect(tree.getByText('用户管理', { exact: true })).toBeVisible()
  await page.getByRole('button', { name: '重置' }).click()

  // 在页面内编辑菜单，保存后应用中心侧栏即时刷新。
  const userRow = tree.locator('.sys-menu-row').filter({ hasText: 'center-system-users' })
  await userRow.getByRole('button', { name: '编辑' }).click()
  const editor = page.getByRole('region', { name: '编辑菜单' })
  await editor.getByLabel('菜单名称').fill('成员管理')
  await editor.getByRole('button', { name: '保存', exact: true }).click()
  await expect(nav.getByRole('button', { name: '成员管理' })).toBeVisible()

  // 菜单与权限分配在页面内保存并返回角色列表。
  await nav.getByRole('button', { name: '角色管理' }).click()
  const roleRow = page.getByRole('row', { name: /内容编辑/ })
  await roleRow.getByRole('button', { name: '分配菜单' }).click()
  const menuPanel = page.getByRole('region', { name: '分配菜单 · 内容编辑' })
  await menuPanel.getByRole('checkbox', { name: /成员管理/ }).check()
  await menuPanel.getByRole('button', { name: '保存菜单分配' }).click()
  await expect(menuPanel).toBeHidden()
  expect(roleMenus.get(2)).toContain(8)

  await roleRow.getByRole('button', { name: '分配权限' }).click()
  const permissionPanel = page.getByRole('region', { name: '分配权限 · 内容编辑' })
  await permissionPanel.getByRole('checkbox', { name: /查询系统用户/ }).check()
  await permissionPanel.getByRole('button', { name: '保存权限分配' }).click()
  await expect(permissionPanel).toBeHidden()
  expect(rolePerms.get(2)).toContain(1)

  await nav.getByRole('button', { name: '权限管理' }).click()
  await expect(page.getByText('system:user:query')).toBeVisible()

  await nav.getByRole('button', { name: '成员管理' }).click()
  const assignButton = page.getByRole('button', { name: '分配角色' })
  await assignButton.click()
  const rolePanel = page.getByRole('region', { name: '分配角色 · 超级管理员' })
  await expect(page.getByRole('dialog')).toHaveCount(0)
  const editorRole = rolePanel.getByRole('checkbox', { name: /内容编辑/ })
  await editorRole.check()
  // 窄屏下复选框固定宽度，角色名称仍可横向阅读。
  await page.setViewportSize({ width: 390, height: 844 })
  const checkbox = await editorRole.boundingBox()
  const label = await rolePanel.locator('.sys-check-title').filter({ hasText: '内容编辑' }).boundingBox()
  expect(checkbox?.width).toBe(16)
  expect(label?.width).toBeGreaterThan(50)
  await rolePanel.getByRole('button', { name: '保存角色分配' }).click()
  await expect(rolePanel).toBeHidden()
  expect(userRoles.get(1)).toContain(2)
  await expect(assignButton).toBeFocused()

  await page.getByRole('button', { name: '有效权限' }).click()
  await expect(page.getByRole('region', { name: /有效权限/ })).toBeVisible()
})

test('普通用户角色动态渲染菜单时隐藏系统管理入口', async ({ page }) => {
  const account = await stubAuth(page)
  const publicMenus = cloneMenus().filter((m) => !m.requiresAccount)
  await page.route('**/clientApi/system/menu/getMyMenuTree', (route) =>
    route.fulfill({ json: { code: 0, msg: '', data: publicMenus } }),
  )
  await page.route('**/clientApi/system/permission/getPermissionInfo', (route) =>
    route.fulfill({
      json: { code: 0, msg: '', data: { userId: 7, roleCodes: ['user'], permissionCodes: [] } },
    }),
  )

  await loginAt(page, '/appcenter', account)
  const nav = page.getByRole('navigation', { name: '应用中心菜单' })
  await expect(nav.getByRole('button', { name: '我的应用' })).toBeVisible()
  await expect(nav.getByText('系统管理')).toHaveCount(0)
  await expect(nav.getByRole('button', { name: '菜单管理' })).toHaveCount(0)
  await expect(nav.getByRole('button', { name: '用户管理' })).toHaveCount(0)
})
