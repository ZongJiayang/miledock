import { ApiError, apiUrl, request } from './auth'
import { getToken } from './storage'

/** 图库素材：原图保存在服务端，前端通过素材 ID 与鉴权接口读取图片内容。 */
export interface GalleryAsset {
  id: number
  name: string
  originalFileName: string
  fileType: 'PNG' | 'JPEG' | 'WEBP' | 'GIF' | 'SVG' | string
  mimeType: string
  fileSize: number
  width: number
  height: number
  categoryCodes: string[]
  folderId: number | null
  sourceAssetId: number | null
  status: 'ACTIVE' | 'DELETED' | string
  referenceCount: number
  createTime: string
  updateTime: string
}

/** 图库文件夹：仅用于素材归类，删除文件夹不删除素材。 */
export interface GalleryFolder {
  id: number
  name: string
  parentId: number
  categoryCode: string | null
  sort: number
  assetCount: number
  createTime?: string
  updateTime?: string
}

/** 素材引用：记录素材被哪类业务的哪个位置在使用。 */
export interface GalleryReference {
  id: number
  assetId: number
  businessType: string
  businessId: string
  businessObjectId: string
  usageNote: string | null
  createTime: string
}

export interface GalleryPage<T> {
  list: T[]
  total: number
}

export interface GalleryAssetQuery {
  keyword?: string
  category?: string
  folderId?: number
  fileType?: string
  sort?: 'newest' | 'oldest' | 'name'
  pageNo?: number
  pageSize?: number
}

export interface GalleryAssetUpdateInput {
  id: number
  name: string
  categoryCodes: string[]
  folderId: number | null
}

export interface GalleryUploadOptions {
  categoryCodes?: string[]
  folderId?: number | null
  /** 裁剪等派生素材的源素材 ID，不修改原图。 */
  sourceAssetId?: number | null
}

export interface GalleryReferenceInput {
  businessType: string
  businessId: string
  businessObjectId: string
}

function compactQuery(query: GalleryAssetQuery): Record<string, string | number> {
  const result: Record<string, string | number> = {}
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === '') continue
    result[key] = value
  }
  return result
}

/** 图库图片读取需要携带登录凭证，统一以 Blob 形式加载并转为临时地址。 */
async function fetchGalleryBlob(
  path: '/gallery/asset/content' | '/gallery/asset/thumbnail',
  id: number,
  extra?: Record<string, string | number>,
): Promise<Blob> {
  const url = apiUrl('clientApi', path, { id, ...extra })
  const token = getToken()
  const response = await fetch(url, {
    headers: { accept: '*/*', ...(token ? { 'miledock-token': token } : {}) },
  })
  if (!response.ok) {
    const payload = (await response.json().catch(() => null)) as { code?: number; msg?: string } | null
    throw new ApiError(
      payload?.code ?? response.status,
      payload?.msg || `读取图片失败（HTTP ${response.status}）`,
      response.status,
    )
  }
  return response.blob()
}

export const galleryApi = {
  list: (query: GalleryAssetQuery = {}) =>
    request<GalleryPage<GalleryAsset>>({ path: '/gallery/asset/list', query: compactQuery(query) }),
  get: (id: number) => request<GalleryAsset>({ path: '/gallery/asset/get', query: { id } }),
  update: (body: GalleryAssetUpdateInput) =>
    request<GalleryAsset>({ method: 'POST', path: '/gallery/asset/update', body }),
  remove: (ids: number[]) =>
    request<boolean>({ method: 'POST', path: '/gallery/asset/delete', body: { ids } }),
  /** 批量上传：thumbnails 与 files 按顺序一一对应，为 null 时发送空占位保持对齐。 */
  upload(files: File[], thumbnails: Array<Blob | null>, options: GalleryUploadOptions = {}) {
    const body = new FormData()
    for (const file of files) body.append('files', file, file.name)
    for (const thumbnail of thumbnails) {
      if (thumbnail) body.append('thumbnails', thumbnail, 'thumbnail')
      else body.append('thumbnails', new Blob([]), 'empty')
    }
    for (const code of options.categoryCodes ?? []) body.append('categoryCodes', code)
    if (options.folderId != null) body.append('folderId', String(options.folderId))
    if (options.sourceAssetId != null) body.append('sourceAssetId', String(options.sourceAssetId))
    return request<GalleryAsset[]>({ method: 'POST', path: '/gallery/asset/upload', body })
  },
  folderList: () => request<GalleryFolder[]>({ path: '/gallery/folder/list' }),
  folderCreate: (body: { name: string; parentId?: number; categoryCode?: string | null; sort?: number }) =>
    request<GalleryFolder>({ method: 'POST', path: '/gallery/folder/create', body }),
  folderUpdate: (body: {
    id: number
    name: string
    parentId?: number
    categoryCode?: string | null
    sort?: number
  }) => request<boolean>({ method: 'POST', path: '/gallery/folder/update', body }),
  folderRemove: (id: number) =>
    request<boolean>({ method: 'POST', path: '/gallery/folder/delete', body: { id } }),
  references: (assetId: number) =>
    request<GalleryReference[]>({ path: '/gallery/reference/listByAsset', query: { assetId } }),
  bindReference: (body: {
    assetId: number
    businessType: string
    businessId: string
    businessObjectId: string
    usageNote?: string
  }) => request<GalleryReference>({ method: 'POST', path: '/gallery/reference/bind', body }),
  unbindReference: (body: GalleryReferenceInput) =>
    request<boolean>({ method: 'POST', path: '/gallery/reference/unbind', body }),
  contentBlob: (id: number) => fetchGalleryBlob('/gallery/asset/content', id),
  thumbnailBlob: (id: number) => fetchGalleryBlob('/gallery/asset/thumbnail', id),
  downloadUrl: async (id: number) => {
    const blob = await fetchGalleryBlob('/gallery/asset/content', id, { download: 'true' })
    return URL.createObjectURL(blob)
  },
}

/** 将使用位置转为可读文案：优先使用业务登记的说明，否则按业务类型与编码拼接。 */
export function describeGalleryReference(reference: GalleryReference): string {
  const note = reference.usageNote?.trim()
  if (note) return note
  return `${reference.businessType} · ${reference.businessId} · ${reference.businessObjectId}`
}
