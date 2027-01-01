import { htmlAppApi, type HtmlApp, type HtmlAppDetail } from '@/api/htmlApp'

const STORE = 'resources'
type CachedResources = Pick<HtmlAppDetail, 'version' | 'source' | 'assets'>

function openCache() {
  return new Promise<IDBDatabase>((resolve, reject) => {
    const request = indexedDB.open('miledock.html-apps', 1)
    request.onupgradeneeded = () => request.result.createObjectStore(STORE)
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error)
  })
}

function readCached(db: IDBDatabase, key: IDBValidKey) {
  return new Promise<CachedResources | undefined>((resolve, reject) => {
    const transaction = db.transaction(STORE)
    const request = transaction.objectStore(STORE).get(key)
    request.onsuccess = () => resolve(request.result)
    transaction.onabort = () => reject(transaction.error)
  })
}

function saveCached(db: IDBDatabase, key: IDBValidKey, app: HtmlAppDetail) {
  return new Promise<void>((resolve, reject) => {
    const transaction = db.transaction(STORE, 'readwrite')
    const resources = transaction.objectStore(STORE)
    const previous = resources.get(key)
    previous.onsuccess = () => {
      const version = app.version
      if (!version || !/^\d+$/.test(version)) return
      const oldVersion = previous.result?.version as string | undefined
      // 多个标签页的下载可能乱序完成，避免用较旧资源覆盖新版。
      if (oldVersion && /^\d+$/.test(oldVersion) && BigInt(oldVersion) > BigInt(version)) return
      resources.put({ version, source: app.source, assets: app.assets }, key)
    }
    transaction.oncomplete = () => resolve()
    transaction.onabort = () => reject(transaction.error)
  })
}

/** 摘要可能来自桌面快照。命中本机正文时，也必须在线确认应用仍可运行且版本有效。 */
export async function loadHtmlResources(ownerId: number, summary: HtmlApp): Promise<HtmlAppDetail> {
  if (!summary.version) return htmlAppApi.get(summary.appCode)

  const key = [ownerId, summary.appCode]
  let db: IDBDatabase | undefined
  let cached: CachedResources | undefined
  try {
    db = await openCache()
    cached = await readCached(db, key)
  } catch {
    db?.close()
    db = undefined
  }

  try {
    if (cached?.version && typeof cached.source === 'string') {
      const current = await htmlAppApi.summary(summary.appCode)
      if (current.version === cached.version)
        return { ...current, source: cached.source, assets: cached.assets }
    }
    const app = await htmlAppApi.get(summary.appCode)
    if (db) {
      // 缓存不可用或超出浏览器配额时，仍然可以运行已下载的网页。
      await saveCached(db, key, app).catch(() => {})
    }
    return app
  } finally {
    db?.close()
  }
}
