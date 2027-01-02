import { computed, ref, watch, type ComputedRef, type Ref } from 'vue'

/** 全站统一的分页大小，表格、卡片与列表保持相同的每页条数。 */
export const DEFAULT_PAGE_SIZE = 10

/** 根据总数与每页条数计算总页数，至少保留 1 页。 */
export function pageCount(total: number, pageSize = DEFAULT_PAGE_SIZE): number {
  return Math.max(1, Math.ceil(Math.max(0, total) / pageSize))
}

/**
 * 客户端分页状态：总数变化导致当前页越界时自动回落到最后一页。
 * 服务端分页页面只需复用 DEFAULT_PAGE_SIZE 与 TablePagination 组件。
 */
export function usePagination(total: Ref<number> | (() => number), pageSize = DEFAULT_PAGE_SIZE) {
  const page = ref(1)
  const pages: ComputedRef<number> = computed(() =>
    pageCount(typeof total === 'function' ? total() : total.value, pageSize),
  )
  watch(pages, (value) => {
    if (page.value > value) page.value = value
  })
  return { page, pages, pageSize }
}
