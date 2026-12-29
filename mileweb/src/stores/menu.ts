import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { FALLBACK_MENUS, flattenMenus, menuApi, type MenuItem, type MenuPlacement } from '@/api/menu'
import { clientPermissionApi } from '@/api/system'

/** 工作台菜单与当前用户 RBAC 权限状态：后端下发为空时回退到与种子一致的本地兜底项。 */
export const useMenu = defineStore('menu', () => {
  // null 表示尚未成功拉取，走本地兜底；数组为空表示后端确认无授权菜单。
  const remote = ref<MenuItem[] | null>(null)
  const loaded = ref(false)
  const roleCodes = ref<string[]>([])
  const permissionCodes = ref<string[]>([])
  const permissionsLoaded = ref(false)

  const items = computed<MenuItem[]>(() => remote.value ?? FALLBACK_MENUS)
  const isSuperAdmin = computed(() => roleCodes.value.includes('super_admin'))

  /** 按位置取菜单项；授权结果以服务端下发的角色菜单为准。 */
  function list(placement: MenuPlacement): MenuItem[] {
    return items.value.filter((item) => item.placement === placement)
  }

  /** 判断当前登录用户是否拥有指定角色编码。 */
  function hasRole(code: string): boolean {
    if (!permissionsLoaded.value) return false
    return roleCodes.value.includes(code)
  }

  /** 判断当前登录用户是否拥有指定权限编码。 */
  function hasPermission(code: string): boolean {
    if (!permissionsLoaded.value) return true
    return permissionCodes.value.includes(code)
  }

  /**
   * 写操作按钮权限判定：
   * - 未成功拉取权限信息时放行（交由后端兜底校验，兼容离线/旧接口测试桩）。
   * - 已拉取时严格校验所需权限码及超级管理员角色要求。
   */
  function canWrite(permissionCode: string, requireSuperAdmin = false): boolean {
    if (!permissionsLoaded.value) return true
    if (requireSuperAdmin && !isSuperAdmin.value) return false
    return permissionCodes.value.includes(permissionCode)
  }

  let pending: Promise<void> | undefined
  function load(force = false): Promise<void> {
    if (loaded.value && !force) return Promise.resolve()
    pending ??= Promise.allSettled([
      menuApi.getMyMenuTree(),
      clientPermissionApi.getPermissionInfo(),
    ])
      .then(([menuResult, permResult]) => {
        if (menuResult.status === 'fulfilled') {
          remote.value = flattenMenus(menuResult.value)
          loaded.value = true
        }
        if (permResult.status === 'fulfilled') {
          roleCodes.value = permResult.value.roleCodes ?? []
          permissionCodes.value = permResult.value.permissionCodes ?? []
          permissionsLoaded.value = true
        }
      })
      .finally(() => {
        pending = undefined
      })
    return pending
  }

  function clear(): void {
    remote.value = null
    loaded.value = false
    roleCodes.value = []
    permissionCodes.value = []
    permissionsLoaded.value = false
  }

  return {
    remote,
    loaded,
    roleCodes,
    permissionCodes,
    permissionsLoaded,
    isSuperAdmin,
    items,
    list,
    hasRole,
    hasPermission,
    canWrite,
    load,
    clear,
  }
})
