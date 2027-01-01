import { computed, ref, toValue, watch, type MaybeRefOrGetter } from 'vue'
import { ApiError } from '@/api/auth'
import { htmlAppApi, type HtmlApp } from '@/api/htmlApp'
import { getToken } from '@/api/storage'
import { useWorkspace } from '@/stores/workspace'

const pendingLists = new Map<number, { token: string | null; request: Promise<HtmlApp[]> }>()

/** 同一账号和令牌只共享进行中的请求，已经返回的私有列表仍由各页面持有。 */
function requestList(ownerId: number) {
  const token = getToken()
  const pending = pendingLists.get(ownerId)
  if (pending?.token === token) return pending.request

  const request = htmlAppApi.list().finally(() => {
    if (pendingLists.get(ownerId)?.request === request) pendingLists.delete(ownerId)
  })
  pendingLists.set(ownerId, { token, request })
  return request
}

/** 进入需要网页文件的功能区时再读取账号的文件摘要。 */
export function useHtmlApps(enabled = true, loadOnEntry: MaybeRefOrGetter<boolean> = true) {
  const store = useWorkspace()
  const ownerId = computed(() => (enabled && store.isAccount ? store.accountId : null))
  const htmlApps = ref<HtmlApp[]>([])
  const loading = ref(false)
  const loadError = ref('')
  let requestId = 0
  let loaded = false

  async function load() {
    const owner = ownerId.value
    if (owner === null) return
    const id = ++requestId
    loading.value = true
    loadError.value = ''
    try {
      const apps = await requestList(owner)
      if (id === requestId && ownerId.value === owner) {
        htmlApps.value = apps
        loaded = true
      }
    } catch (cause) {
      if (id === requestId)
        loadError.value = cause instanceof ApiError ? cause.message : '无法加载 HTML 应用'
    } finally {
      if (id === requestId) loading.value = false
    }
  }

  watch(
    ownerId,
    (_owner, _, onCleanup) => {
      htmlApps.value = []
      loadError.value = ''
      loading.value = false
      loaded = false
      // 离开页面或切换账号后丢弃原请求的结果。
      onCleanup(() => requestId++)
    },
    { immediate: true },
  )
  watch(
    [ownerId, () => toValue(loadOnEntry)],
    ([owner, shouldLoad]) => {
      if (owner !== null && shouldLoad && !loaded && !loading.value) void load()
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
