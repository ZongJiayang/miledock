import { galleryApi } from '@/api/gallery'
import { galleryAdminApi } from '@/api/galleryAdmin'

type Variant = 'thumb' | 'full'
/** client 读取当前账号的素材，admin 供系统管理「素材管理」跨账号读取。 */
export type GalleryBlobScope = 'client' | 'admin'

/** 同一素材的图片内容按素材 ID 缓存为 Blob 地址，翻页与切换页面时避免重复下载。 */
const cache = new Map<string, Promise<string>>()
const MAX_ENTRIES = 240

function cacheKey(assetId: number, variant: Variant, scope: GalleryBlobScope): string {
  return `${scope}:${assetId}:${variant}`
}

function loadBlob(assetId: number, variant: Variant, scope: GalleryBlobScope): Promise<Blob> {
  if (scope === 'admin') {
    return variant === 'thumb' ? galleryAdminApi.thumbnailBlob(assetId) : galleryAdminApi.contentBlob(assetId)
  }
  return variant === 'thumb' ? galleryApi.thumbnailBlob(assetId) : galleryApi.contentBlob(assetId)
}

function evictOldest() {
  while (cache.size > MAX_ENTRIES) {
    const first = cache.keys().next().value
    if (first === undefined) break
    const pending = cache.get(first)
    cache.delete(first)
    void pending?.then((url) => URL.revokeObjectURL(url)).catch(() => {})
  }
}

export function galleryBlobUrl(
  assetId: number,
  variant: Variant = 'thumb',
  scope: GalleryBlobScope = 'client',
): Promise<string> {
  const key = cacheKey(assetId, variant, scope)
  const cached = cache.get(key)
  if (cached) {
    // 重新插入以维持简单的最近使用顺序。
    cache.delete(key)
    cache.set(key, cached)
    return cached
  }
  const request = loadBlob(assetId, variant, scope).then((blob) => URL.createObjectURL(blob))
  cache.set(key, request)
  request.catch(() => {
    if (cache.get(key) === request) cache.delete(key)
  })
  evictOldest()
  return request
}

/** 素材被替换或删除后清理对应缓存地址。 */
export function invalidateGalleryBlob(assetId: number) {
  for (const scope of ['client', 'admin'] as const) {
    for (const variant of ['thumb', 'full'] as const) {
      const key = cacheKey(assetId, variant, scope)
      const pending = cache.get(key)
      cache.delete(key)
      void pending?.then((url) => URL.revokeObjectURL(url)).catch(() => {})
    }
  }
}

export function clearGalleryBlobCache() {
  for (const pending of cache.values()) {
    void pending.then((url) => URL.revokeObjectURL(url)).catch(() => {})
  }
  cache.clear()
}
