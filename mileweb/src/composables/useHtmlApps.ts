import { computed, ref, toValue, watch, type MaybeRefOrGetter } from 'vue'
import { defineStore, storeToRefs } from 'pinia'
import { ApiError } from '@/api/auth'
import { htmlAppApi, type HtmlApp } from '@/api/htmlApp'
import { getToken } from '@/api/storage'
import { useWorkspace } from '@/stores/workspace'

/** 旧版把应用摘要（含图标）存放在 localStorage，存在容量上限且同步读取较慢。 */
const legacySnapshotKey = (owner: number) => 'miledock.html-app-list.v1.' + owner
const DB_NAME = 'miledock.html-app-snapshots'
const STORE = 'snapshots'

type SnapshotApp = Pick<
  HtmlApp,
  'appCode' | 'centerCode' | 'name' | 'appearanceJson' | 'fileName' | 'size' | 'createTime' | 'version'
>

function validApps(value: unknown): value is HtmlApp[] {
  return Array.isArray(value) && value.every((app) => app &&
    typeof app.appCode === 'string' && typeof app.name === 'string' &&
    typeof app.fileName === 'string' && typeof app.size === 'number' &&
    typeof app.createTime === 'string')
}

function pickSnapshotApps(apps: HtmlApp[]): HtmlApp[] {
  return apps.map(({ appCode, centerCode, name, appearanceJson, fileName, size, createTime, version }) => ({
    appCode, centerCode, name, appearanceJson, fileName, size, createTime, version,
  }))
}

function readLegacySnapshot(owner: number): HtmlApp[] | null {
  try {
    const apps: unknown = JSON.parse(localStorage.getItem(legacySnapshotKey(owner)) ?? 'null')
    if (validApps(apps)) return apps
  } catch {
    // 本地存储不可用或损坏时忽略旧版快照。
  }
  return null
}

function openDatabase(): Promise<IDBDatabase> {
  return new Promise<IDBDatabase>((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB 不可用'))
      return
    }
    const request = indexedDB.open(DB_NAME, 1)
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains(STORE)) request.result.createObjectStore(STORE)
    }
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error ?? new Error('无法打开应用图标缓存'))
    request.onblocked = () => reject(new Error('应用图标缓存被占用'))
  })
}

function readEntry(owner: number): Promise<HtmlApp[] | null> {
  return openDatabase().then((db) => new Promise<HtmlApp[] | null>((resolve, reject) => {
    const transaction = db.transaction(STORE, 'readonly')
    const request = transaction.objectStore(STORE).get(owner)
    request.onsuccess = () => {
      const value = request.result as { apps?: unknown } | undefined
      resolve(validApps(value?.apps) ? value.apps : null)
    }
    request.onerror = () => reject(request.error)
    transaction.oncomplete = () => db.close()
    transaction.onerror = () => db.close()
    transaction.onabort = () => reject(transaction.error ?? new Error('读取应用图标缓存失败'))
  }))
}

function writeEntry(owner: number, apps: HtmlApp[]): Promise<void> {
  return openDatabase().then((db) => new Promise<void>((resolve, reject) => {
    const transaction = db.transaction(STORE, 'readwrite')
    transaction.objectStore(STORE).put({ apps, savedAt: Date.now() }, owner)
    transaction.oncomplete = () => {
      db.close()
      resolve()
    }
    transaction.onerror = () => {
      db.close()
      reject(transaction.error ?? new Error('保存应用图标缓存失败'))
    }
    transaction.onabort = () => {
      db.close()
      reject(transaction.error ?? new Error('保存应用图标缓存失败'))
    }
  }))
}

function deleteEntry(owner: number): Promise<void> {
  return openDatabase().then((db) => new Promise<void>((resolve, reject) => {
    const transaction = db.transaction(STORE, 'readwrite')
    transaction.objectStore(STORE).delete(owner)
    transaction.oncomplete = () => {
      db.close()
      resolve()
    }
    transaction.onerror = () => {
      db.close()
      reject(transaction.error ?? new Error('删除应用图标缓存失败'))
    }
    transaction.onabort = () => {
      db.close()
      reject(transaction.error ?? new Error('删除应用图标缓存失败'))
    }
  }))
}

/** 读取当前账号的应用图标缓存：IndexedDB 优先，并兼容迁移旧版 localStorage 快照。 */
async function readSnapshot(owner: number): Promise<HtmlApp[] | null> {
  try {
    const stored = await readEntry(owner)
    if (stored) return stored
  } catch {
    // IndexedDB 不可用时继续尝试旧版快照或重新同步。
  }
  const legacy = readLegacySnapshot(owner)
  if (legacy) {
    try {
      localStorage.removeItem(legacySnapshotKey(owner))
    } catch {
      // 清理失败不影响本次读取。
    }
    void writeEntry(owner, pickSnapshotApps(legacy)).catch(() => {})
  }
  return legacy
}

// 桌面和工作台共享已验证账号的应用摘要。正文和运行权限仍由运行入口处理。
export const useHtmlAppCatalog = defineStore('htmlAppCatalog', () => {
  const workspace = useWorkspace()
  const ownerId = computed(() => workspace.isAccount ? workspace.accountId : null)
  const htmlApps = ref<HtmlApp[]>([])
  const hasSnapshot = ref(false)
  // 正在读取本地图标缓存：期间不触发网络列表请求，避免缓存命中后再次覆盖。
  const hydrating = ref(false)
  const loading = ref(false)
  const loadError = ref('')
  let pending: Promise<boolean> | undefined
  let requestId = 0
  let hydrateId = 0
  // 串行写入缓存，避免并发上传/同步导致旧列表覆盖新列表。
  let writeQueue: Promise<void> = Promise.resolve()

  function saveSnapshot(owner: number, apps: HtmlApp[]) {
    htmlApps.value = apps
    hasSnapshot.value = true
    const payload = pickSnapshotApps(apps)
    writeQueue = writeQueue
      .then(() => writeEntry(owner, payload))
      .catch(() => {
        // 存储不可用或配额不足时，本标签页仍保留已加载的完整列表。
      })
    try {
      localStorage.removeItem(legacySnapshotKey(owner))
    } catch {
      // 旧版缓存清理失败不影响使用。
    }
  }

  async function hydrate(owner: number) {
    const id = ++hydrateId
    const startedRequest = requestId
    hydrating.value = true
    const snapshot = await readSnapshot(owner)
    // 读取期间切换账号时直接放弃本次结果（新账号的读取会重新维护 hydrating）。
    if (id !== hydrateId || owner !== ownerId.value) return
    // 读取期间已发起新的同步请求时丢弃旧缓存，避免覆盖最新列表。
    if (startedRequest === requestId && snapshot) {
      htmlApps.value = snapshot
      hasSnapshot.value = true
    }
    hydrating.value = false
  }

  watch(ownerId, (owner, previous) => {
    requestId++
    hydrateId++
    pending = undefined
    loading.value = false
    loadError.value = ''
    hydrating.value = false
    if (previous != null) {
      try {
        localStorage.removeItem(legacySnapshotKey(previous))
      } catch {
        // 切换账号时仍清除当前标签页的内存列表。
      }
      // 与写入缓存串行执行，避免切换账号后队列中的旧写入把快照写回。
      writeQueue = writeQueue.then(() => deleteEntry(previous)).catch(() => {})
    }
    htmlApps.value = []
    hasSnapshot.value = false
    if (owner !== null) void hydrate(owner)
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

  /** 应用已删除或停用后同步本地摘要，避免桌面继续展示不可运行的应用。 */
  function forget(appCode: string) {
    const owner = ownerId.value
    if (owner === null || !workspace.isCurrentAccountSession() || !hasSnapshot.value) return
    if (!htmlApps.value.some((item) => item.appCode === appCode)) return
    saveSnapshot(owner, htmlApps.value.filter((item) => item.appCode !== appCode))
    // 请求期间发出的列表请求可能带回旧数据，重新读取以确认结果。
    if (pending) void load(true)
  }

  function refreshAfterProfileChange() {
    if (hasSnapshot.value || pending) void load(true)
  }

  return {
    ownerId, htmlApps, hasSnapshot, hydrating, loading, loadError, load,
    recordUpload, forget, refreshAfterProfileChange,
  }
})

/** 只有显示网页应用的页面才会触发首次请求，返回页面时直接使用共享列表。 */
export function useHtmlApps(enabled = true, loadOnEntry: MaybeRefOrGetter<boolean> = true) {
  const catalog = useHtmlAppCatalog()
  const { ownerId, htmlApps, hasSnapshot, hydrating, loading, loadError } = storeToRefs(catalog)
  const activeOwner = computed(() => enabled ? ownerId.value : null)
  watch(
    [activeOwner, () => toValue(loadOnEntry), hydrating],
    ([owner, shouldLoad, hydratingNow]) => {
      if (owner !== null && shouldLoad && !hydratingNow && !hasSnapshot.value && !loadError.value) {
        void catalog.load()
      }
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
    load: () => catalog.load(), recordUpload: catalog.recordUpload, forget: catalog.forget,
    appLabel,
  }
}
