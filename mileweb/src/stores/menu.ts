import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { FALLBACK_MENUS, flattenMenus, menuApi, type MenuItem, type MenuPlacement } from '@/api/menu'

/** 工作台菜单状态：后端下发为空时回退到与种子一致的本地兜底项。 */
export const useMenu = defineStore('menu', () => {
  // null 表示尚未成功拉取，走本地兜底；数组为空表示后端确认无授权菜单。
  const remote = ref<MenuItem[] | null>(null)
  const loaded = ref(false)

  const items = computed<MenuItem[]>(() => remote.value ?? FALLBACK_MENUS)

  /** 按位置取菜单项，不在前端再做权限过滤，授权结果以服务端为准。 */
  function list(placement: MenuPlacement): MenuItem[] {
    return items.value.filter((item) => item.placement === placement)
  }

  let pending: Promise<void> | undefined
  function load(force = false): Promise<void> {
    if (loaded.value && !force) return Promise.resolve()
    pending ??= menuApi
      .getMyMenuTree()
      .then((tree) => {
        remote.value = flattenMenus(tree)
        loaded.value = true
      })
      .catch(() => {
        // 后端不可用时保留本地兜底，保证页面可用且不误判为无菜单。
      })
      .finally(() => {
        pending = undefined
      })
    return pending
  }

  function clear(): void {
    remote.value = null
    loaded.value = false
  }

  return { remote, loaded, items, list, load, clear }
})
