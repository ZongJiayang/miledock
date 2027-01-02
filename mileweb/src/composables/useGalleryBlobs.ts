import { galleryApi } from '@/api/gallery'

type Variant = 'thumb' | 'full'

/** 同一素材的图片内容按素材 ID 缓存为 Blob 地址，翻页与切换页面时避免重复下载。 */
const cache = new Map<string, Promise<string>>()
const MAX_ENTRIES = 240

function evictOldest() {
  while (cache.size > MAX_ENTRIES) {
    const first = cache.keys().next().value
    if (first === undefined) break
    const pending = cache.get(first)
    cache.delete(first)
    void pending?.then((url) => URL.revokeObjectURL(url)).catch(() => {})
  }
}

export function galleryBlobUrl(assetId: number, variant: Variant = 'thumb'): Promise<string> {
  const key = `${assetId}:${variant}`
  const cached = cache.get(key)
  if (cached) {
    // 重新插入以维持简单的最近使用顺序。
    cache.delete(key)
    cache.set(key, cached)
    return cached
  }
  const request = (variant === 'thumb' ? galleryApi.thumbnailBlob(assetId) : galleryApi.contentBlob(assetId))
    .then((blob) => URL.createObjectURL(blob))
  cache.set(key, request)
  request.catch(() => {
    if (cache.get(key) === request) cache.delete(key)
  })
  evictOldest()
  return request
}

/** 素材被替换或删除后清理对应缓存地址。 */
export function invalidateGalleryBlob(assetId: number) {
  for (const variant of ['thumb', 'full'] as const) {
    const key = `${assetId}:${variant}`
    const pending = cache.get(key)
    cache.delete(key)
    void pending?.then((url) => URL.revokeObjectURL(url)).catch(() => {})
  }
}

export function clearGalleryBlobCache() {
  for (const pending of cache.values()) {
    void pending.then((url) => URL.revokeObjectURL(url)).catch(() => {})
  }
  cache.clear()
}
