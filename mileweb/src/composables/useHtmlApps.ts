import { computed, ref, toValue, watch, type MaybeRefOrGetter } from 'vue'
import { defineStore, storeToRefs } from 'pinia'
import { ApiError } from '@/api/auth'
import { htmlAppApi, type HtmlApp } from '@/api/htmlApp'
import { getToken } from '@/api/storage'
import { useWorkspace } from '@/stores/workspace'

const snapshotKey = (owner: number) => 'miledock.html-app-list.v1.' + owner

function readSnapshot(owner: number): HtmlApp[] | null {
  try {
    const apps: unknown = JSON.parse(localStorage.getItem(snapshotKey(owner)) ?? 'null')
    if (Array.isArray(apps) && apps.every((app) => app &&
      typeof app.appCode === 'string' && typeof app.name === 'string' &&
      typeof app.fileName === 'string' && typeof app.size === 'number' &&
      typeof app.createTime === 'string')) return apps
  } catch {
    // 本地存储不可用或损坏时，从服务端重新读取。
  }
  return null
}

// 桌面和工作台共享已验证账号的应用摘要。正文和运行权限仍由运行入口处理。
export const useHtmlAppCatalog = defineStore('htmlAppCatalog', () => {
  const workspace = useWorkspace()
  const ownerId = computed(() => workspace.isAccount ? workspace.accountId : null)
  const htmlApps = ref<HtmlApp[]>([])
  const hasSnapshot = ref(false)
  const loading = ref(false)
  const loadError = ref('')
  let pending: Promise<boolean> | undefined
  let requestId = 0

  function saveSnapshot(owner: number, apps: HtmlApp[]) {
    htmlApps.value = apps
    hasSnapshot.value = true
    try {
      localStorage.setItem(snapshotKey(owner), JSON.stringify(apps.map(({
        appCode, centerCode, name, appearanceJson, fileName, size, createTime, version,
      }) => ({ appCode, centerCode, name, appearanceJson, fileName, size, createTime, version }))))
    } catch {
      // 存储超额时，本标签页仍保留已加载的完整列表。
    }
  }

  watch(ownerId, (owner, previous) => {
    requestId++
    pending = undefined
    loading.value = false
    loadError.value = ''
    if (previous != null) {
      try {
        localStorage.removeItem(snapshotKey(previous))
      } catch {
        // 切换账号时仍清除当前标签页的内存列表。
      }
    }
    const snapshot = owner === null ? null : readSnapshot(owner)
    htmlApps.value = snapshot ?? []
    hasSnapshot.value = snapshot !== null
  }, { immediate: true, flush: 'sync' })

  function load(replacePending = false): Promise<boolean> {
    const owner = ownerId.value
    if (owner === null) return Promise.resolve(false)
    if (!workspace.isCurrentAccountSession()) {
      return Promise.resolve(workspace.restoreAccount()).then(() =>
        workspace.isCurrentAccountSession() ? load(replacePending) : false)
    }
    if (pending && !replacePending) return pending
    const id = ++requestId
    const token = getToken()
    loading.value = true
    loadError.value = ''
    pending = htmlAppApi.list().then((apps) => {
      if (id !== requestId || owner !== ownerId.value || token !== getToken()) return false
      saveSnapshot(owner, apps)
      return true
    }).catch((cause) => {
      if (id === requestId && owner === ownerId.value && token === getToken()) {
        loadError.value = cause instanceof ApiError ? cause.message : '无法加载 HTML 应用'
      }
      return false
    }).finally(() => {
      if (id === requestId) {
        pending = undefined
        loading.value = false
      }
    })
    return pending
  }

  function recordUpload(uploaded: HtmlApp) {
    const owner = ownerId.value
    if (owner === null || !workspace.isCurrentAccountSession()) return
    if (!hasSnapshot.value) {
      void load(true)
      return
    }
    // 替换文件时更新原有位置，避免把其他图标推开。
    const existing = htmlApps.value.some((item) => item.appCode === uploaded.appCode)
    saveSnapshot(owner, existing
      ? htmlApps.value.map((item) => item.appCode === uploaded.appCode ? uploaded : item)
      : [uploaded, ...htmlApps.value])
    // 上传前发出的同步请求可能返回旧列表，重新读取以保留其他应用的并发变更。
    if (pending) void load(true)
  }

  function refreshAfterProfileChange() {
    if (hasSnapshot.value || pending) void load(true)
  }

  return { ownerId, htmlApps, hasSnapshot, loading, loadError, load, recordUpload, refreshAfterProfileChange }
})

/** 只有显示网页应用的页面才会触发首次请求，返回页面时直接使用共享列表。 */
export function useHtmlApps(enabled = true, loadOnEntry: MaybeRefOrGetter<boolean> = true) {
  const catalog = useHtmlAppCatalog()
  const { ownerId, htmlApps, hasSnapshot, loading, loadError } = storeToRefs(catalog)
  const activeOwner = computed(() => enabled ? ownerId.value : null)
  watch(
    [activeOwner, () => toValue(loadOnEntry)],
    ([owner, shouldLoad]) => {
      if (owner !== null && shouldLoad && !hasSnapshot.value && !loadError.value) void catalog.load()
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
    return duplicateNames.value.has(app.name) ? label + ' #' + app.appCode.slice(0, 6) : label
  }

  return {
    ownerId: activeOwner, htmlApps, hasSnapshot, loading, loadError,
    load: () => catalog.load(), recordUpload: catalog.recordUpload, appLabel,
  }
}
