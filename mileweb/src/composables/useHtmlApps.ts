import { computed, ref, watch } from 'vue'
import { ApiError } from '@/api/auth'
import { htmlAppApi, type HtmlApp } from '@/api/htmlApp'
import { useWorkspace } from '@/stores/workspace'

/** 私有应用只在当前页面保留摘要，不写入跨账号共享的本机工作区。 */
export function useHtmlApps(enabled = true) {
  const store = useWorkspace()
  const ownerId = computed(() => (enabled && store.isAccount ? store.accountId : null))
  const htmlApps = ref<HtmlApp[]>([])
  const loading = ref(false)
  const loadError = ref('')
  let requestId = 0

  async function load() {
    if (ownerId.value === null) return
    const id = ++requestId
    loading.value = true
    loadError.value = ''
    try {
      const apps = await htmlAppApi.list()
      if (id === requestId) htmlApps.value = apps
    } catch (cause) {
      if (id === requestId)
        loadError.value = cause instanceof ApiError ? cause.message : '无法加载 HTML 应用'
    } finally {
      if (id === requestId) loading.value = false
    }
  }

  watch(
    ownerId,
    (owner, _, onCleanup) => {
      htmlApps.value = []
      loadError.value = ''
      loading.value = false
      if (owner !== null) void load()
      // 离开页面或切换账号后丢弃原请求的结果。
      onCleanup(() => requestId++)
    },
    { immediate: true },
  )

  const duplicateNames = computed(() => {
    const seen = new Set<string>()
    const duplicates = new Set<string>()
    for (const app of htmlApps.value) {
      if (seen.has(app.name)) duplicates.add(app.name)
      seen.add(app.name)
    }
    return duplicates
  })
  function appLabel(app: HtmlApp, label = app.name) {
    return duplicateNames.value.has(app.name) ? `${label} #${app.appCode.slice(0, 6)}` : label
  }

  return { ownerId, htmlApps, loading, loadError, load, appLabel }
}
