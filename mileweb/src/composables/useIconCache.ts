/**
 * 远程图标本地缓存：书签、默认标签的图标可能引用外部 favicon 地址，
 * 每次切换页面重新请求较慢。首次加载后把图片内容转成 Data URL 存入 IndexedDB，
 * 后续页面直接读取缓存；只有图标地址发生变化时才会按新地址重新加载。
 */
const DB_NAME = 'miledock-icon-cache'
const STORE = 'icons'
const MAX_ICON_BYTES = 512 * 1024

/** 当前会话内已解析的图标：地址 -> 本地 Data URL（下载失败时为原地址）。 */
const memory = new Map<string, string>()
/** 正在下载或写入缓存的地址，避免同一图标并发重复请求。 */
const pending = new Map<string, Promise<void>>()
let databasePromise: Promise<IDBDatabase> | undefined

export function isRemoteIcon(src: string | null | undefined): src is string {
  return !!src && /^https?:\/\//i.test(src)
}

/** 同步读取内存缓存；未命中返回 undefined。 */
export function peekCachedIcon(url: string): string | undefined {
  return memory.get(url)
}

function openDatabase(): Promise<IDBDatabase> {
  if (!databasePromise) {
    databasePromise = new Promise<IDBDatabase>((resolve, reject) => {
      if (typeof indexedDB === 'undefined') {
        reject(new Error('IndexedDB 不可用'))
        return
      }
      const request = indexedDB.open(DB_NAME, 1)
      request.onupgradeneeded = () => {
        if (!request.result.objectStoreNames.contains(STORE)) request.result.createObjectStore(STORE)
      }
      request.onsuccess = () => {
        const db = request.result
        db.onversionchange = () => {
          db.close()
          databasePromise = undefined
        }
        resolve(db)
      }
      request.onerror = () => reject(request.error ?? new Error('无法打开图标缓存'))
      request.onblocked = () => reject(new Error('图标缓存被占用'))
    }).catch((error) => {
      databasePromise = undefined
      throw error
    })
  }
  return databasePromise
}

function readEntry(db: IDBDatabase, url: string): Promise<string | undefined> {
  return new Promise((resolve, reject) => {
    const transaction = db.transaction(STORE, 'readonly')
    const request = transaction.objectStore(STORE).get(url)
    request.onsuccess = () => {
      const value = request.result as { dataUrl?: unknown } | undefined
      resolve(typeof value?.dataUrl === 'string' ? value.dataUrl : undefined)
    }
    request.onerror = () => reject(request.error)
    transaction.onabort = () => reject(transaction.error)
  })
}

function writeEntry(db: IDBDatabase, url: string, dataUrl: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const transaction = db.transaction(STORE, 'readwrite')
    transaction.objectStore(STORE).put({ dataUrl, savedAt: Date.now() }, url)
    transaction.oncomplete = () => resolve()
    transaction.onerror = () => reject(transaction.error)
    transaction.onabort = () => reject(transaction.error)
  })
}

function blobToDataUrl(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => {
      if (typeof reader.result === 'string') resolve(reader.result)
      else reject(new Error('图标读取失败'))
    }
    reader.onerror = () => reject(reader.error ?? new Error('图标读取失败'))
    reader.readAsDataURL(blob)
  })
}

/** 读取持久化缓存：先查内存，再查 IndexedDB；都没有时返回 undefined。 */
export async function readCachedIcon(url: string): Promise<string | undefined> {
  const known = memory.get(url)
  if (known !== undefined) return known
  try {
    const db = await openDatabase()
    const cached = await readEntry(db, url)
    if (cached) {
      // 缓存中只有成功下载的图标，写入内存后当前会话直接复用。
      memory.set(url, cached)
      return cached
    }
  } catch {
    // 本地缓存不可用时退回页面直接加载原地址。
  }
  return undefined
}

async function downloadIcon(url: string): Promise<string> {
  // 跨域站点未开放 CORS 时请求会失败，由调用方退回直接加载原地址。
  const response = await fetch(url, { mode: 'cors', credentials: 'omit' })
  if (!response.ok) throw new Error('图标请求失败')
  const blob = await response.blob()
  if (blob.size > MAX_ICON_BYTES) throw new Error('图标体积过大')
  if (blob.type && !blob.type.startsWith('image/')) throw new Error('返回内容不是图片')
  return blobToDataUrl(blob)
}

/**
 * 后台下载图标并写入缓存，供后续进入页面时直接读取。
 * 失败时记录原地址作为会话内的最终结果，避免切换页面时反复重试慢请求。
 */
export function warmIconCache(url: string): void {
  if (!isRemoteIcon(url) || memory.has(url) || pending.has(url)) return
  const task = downloadIcon(url)
    .then(async (dataUrl) => {
      memory.set(url, dataUrl)
      try {
        const db = await openDatabase()
        await writeEntry(db, url, dataUrl)
      } catch {
        // IndexedDB 配额不足或不可用时，本会话内仍保留内存缓存。
      }
    })
    .catch(() => {
      memory.set(url, url)
    })
    .finally(() => {
      pending.delete(url)
    })
  pending.set(url, task)
}
