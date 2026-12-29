import { request } from './auth'
import type { MenuItem, MenuPlacement } from './menu'

/** 通用启停状态，与后端 CommonStatusEnum 保持一致。 */
export type CommonStatus = 'ENABLED' | 'DISABLED'

/** 通用分页返回结构。 */
export interface PageResult<T> {
  list: T[]
  total: number
}

/** 权限编码字面格式，与后端 PermissionCode.FORMAT 一致。 */
export const PERMISSION_CODE_PATTERN = /^[a-z][a-z0-9-]*:[a-z][a-z0-9-]*:[a-z][a-z0-9-]*$/

/** 内置角色编码，后端禁止修改编码、停用或删除。 */
export const BUILTIN_ROLE_CODES = ['super_admin', 'admin', 'user'] as const

/** 系统用户。 */
export interface SystemUser {
  id: number
  accountId: number
  code: string
  name: string
  avatar: string | null
  status: CommonStatus
  remark: string | null
  createTime: string | null
  updateTime: string | null
}

/** 系统角色。 */
export interface SystemRole {
  id: number
  code: string
  name: string
  status: CommonStatus
  remark: string | null
  createTime: string | null
  updateTime: string | null
}

/** 系统权限。 */
export interface SystemPermission {
  id: number
  code: string
  name: string
  status: CommonStatus
  remark: string | null
  createTime: string | null
  updateTime: string | null
}

/** 用户有效角色与权限。 */
export interface UserPermissionInfo {
  userId: number
  roleCodes: string[]
  permissionCodes: string[]
}

/** 分页查询条件。 */
export interface RbacPageQuery {
  pageNo: number
  pageSize: number
  code?: string
  name?: string
  status?: CommonStatus | ''
}

/** 新增菜单请求体。 */
export interface MenuCreateInput {
  parentId: number
  code: string
  name: string
  path?: string | null
  icon?: string | null
  permissionCode?: string | null
  placement: MenuPlacement
  groupName?: string | null
  requiresAccount: boolean
  visible: boolean
  sort: number
  remark?: string | null
}

/** 编辑菜单请求体。 */
export interface MenuUpdateInput extends MenuCreateInput {
  id: number
}

/** 过滤空字符串查询条件，避免向后端传无意义的空参数。 */
function buildPageQuery(input: RbacPageQuery): Record<string, string | number> {
  const query: Record<string, string | number> = {
    pageNo: input.pageNo,
    pageSize: input.pageSize,
  }
  const code = input.code?.trim()
  const name = input.name?.trim()
  if (code) query.code = code
  if (name) query.name = name
  if (input.status) query.status = input.status
  return query
}

const adminScope = 'adminApi'

/** 当前登录用户权限查询（用户端接口）。 */
export const clientPermissionApi = {
  getPermissionInfo: () =>
    request<UserPermissionInfo>({ path: '/system/permission/getPermissionInfo' }),
}

/** 系统用户管理接口。 */
export const systemUserApi = {
  page: (query: RbacPageQuery) =>
    request<PageResult<SystemUser>>({
      scope: adminScope,
      path: '/system/user/page',
      query: buildPageQuery(query),
    }),
  get: (id: number) =>
    request<SystemUser>({ scope: adminScope, path: '/system/user/get', query: { id } }),
  create: (body: {
    accountId: number
    code: string
    name: string
    avatar?: string | null
    remark?: string | null
  }) => request<number>({ scope: adminScope, path: '/system/user/create', method: 'POST', body }),
  update: (body: { id: number; name: string; avatar?: string | null; remark?: string | null }) =>
    request<boolean>({ scope: adminScope, path: '/system/user/update', method: 'POST', body }),
  delete: (id: number) =>
    request<boolean>({ scope: adminScope, path: '/system/user/delete', method: 'POST', body: { id } }),
  updateStatus: (id: number, status: CommonStatus) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/user/updateStatus',
      method: 'POST',
      body: { id, status },
    }),
}

/** 系统角色管理接口。 */
export const systemRoleApi = {
  page: (query: RbacPageQuery) =>
    request<PageResult<SystemRole>>({
      scope: adminScope,
      path: '/system/role/page',
      query: buildPageQuery(query),
    }),
  get: (id: number) =>
    request<SystemRole>({ scope: adminScope, path: '/system/role/get', query: { id } }),
  simpleList: () =>
    request<SystemRole[]>({ scope: adminScope, path: '/system/role/simpleList' }),
  create: (body: { code: string; name: string; remark?: string | null }) =>
    request<number>({ scope: adminScope, path: '/system/role/create', method: 'POST', body }),
  update: (body: { id: number; code: string; name: string; remark?: string | null }) =>
    request<boolean>({ scope: adminScope, path: '/system/role/update', method: 'POST', body }),
  delete: (id: number) =>
    request<boolean>({ scope: adminScope, path: '/system/role/delete', method: 'POST', body: { id } }),
  updateStatus: (id: number, status: CommonStatus) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/role/updateStatus',
      method: 'POST',
      body: { id, status },
    }),
}

/** 系统权限与授权分配接口。 */
export const systemPermissionApi = {
  page: (query: RbacPageQuery) =>
    request<PageResult<SystemPermission>>({
      scope: adminScope,
      path: '/system/permission/page',
      query: buildPageQuery(query),
    }),
  /** 按后端 pageSize<=100 上限循环拉取全部权限，用于角色授权弹窗。 */
  listAll: async (): Promise<SystemPermission[]> => {
    const pageSize = 100
    const all: SystemPermission[] = []
    let pageNo = 1
    let total = 0
    do {
      const result = await systemPermissionApi.page({ pageNo, pageSize })
      all.push(...result.list)
      total = result.total
      if (!result.list.length) break
      pageNo++
    } while (all.length < total && pageNo <= 20)
    return all
  },
  get: (id: number) =>
    request<SystemPermission>({ scope: adminScope, path: '/system/permission/get', query: { id } }),
  create: (body: { code: string; name: string; remark?: string | null }) =>
    request<number>({ scope: adminScope, path: '/system/permission/create', method: 'POST', body }),
  update: (body: { id: number; code: string; name: string; remark?: string | null }) =>
    request<boolean>({ scope: adminScope, path: '/system/permission/update', method: 'POST', body }),
  delete: (id: number) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/permission/delete',
      method: 'POST',
      body: { id },
    }),
  updateStatus: (id: number, status: CommonStatus) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/permission/updateStatus',
      method: 'POST',
      body: { id, status },
    }),
  listUserRoles: (userId: number) =>
    request<number[]>({
      scope: adminScope,
      path: '/system/permission/listUserRoles',
      query: { userId },
    }),
  assignUserRole: (userId: number, roleIds: number[]) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/permission/assignUserRole',
      method: 'POST',
      body: { userId, roleIds },
    }),
  listRolePermissions: (roleId: number) =>
    request<number[]>({
      scope: adminScope,
      path: '/system/permission/listRolePermissions',
      query: { roleId },
    }),
  assignRolePermission: (roleId: number, permissionIds: number[]) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/permission/assignRolePermission',
      method: 'POST',
      body: { roleId, permissionIds },
    }),
  getUserPermissions: (userId: number) =>
    request<UserPermissionInfo>({
      scope: adminScope,
      path: '/system/permission/getUserPermissions',
      query: { userId },
    }),
}

/** 系统菜单配置管理接口。 */
export const systemMenuApi = {
  tree: () => request<MenuItem[]>({ scope: adminScope, path: '/system/menu/tree' }),
  get: (id: number) =>
    request<MenuItem>({ scope: adminScope, path: '/system/menu/get', query: { id } }),
  create: (body: MenuCreateInput) =>
    request<number>({ scope: adminScope, path: '/system/menu/create', method: 'POST', body }),
  update: (body: MenuUpdateInput) =>
    request<boolean>({ scope: adminScope, path: '/system/menu/update', method: 'POST', body }),
  delete: (id: number) =>
    request<boolean>({ scope: adminScope, path: '/system/menu/delete', method: 'POST', body: { id } }),
  updateStatus: (id: number, status: CommonStatus) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/menu/updateStatus',
      method: 'POST',
      body: { id, status },
    }),
  listRoleMenus: (roleId: number) =>
    request<number[]>({ scope: adminScope, path: '/system/menu/listRoleMenus', query: { roleId } }),
  assignRoleMenu: (roleId: number, menuIds: number[]) =>
    request<boolean>({
      scope: adminScope,
      path: '/system/menu/assignRoleMenu',
      method: 'POST',
      body: { roleId, menuIds },
    }),
  getUserMenuTree: (userId: number) =>
    request<MenuItem[]>({
      scope: adminScope,
      path: '/system/menu/getUserMenuTree',
      query: { userId },
    }),
}

/** 判断是否为内置角色。 */
export function isBuiltinRole(code: string): boolean {
  return (BUILTIN_ROLE_CODES as readonly string[]).includes(code)
}
