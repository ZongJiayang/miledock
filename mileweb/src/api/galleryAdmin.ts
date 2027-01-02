import { ApiError, apiUrl, request } from './auth'
import type { GalleryPage, GalleryReference } from './gallery'
import { getToken } from './storage'

/** 系统管理素材：展示所属账号与文件夹，可跨账号检索与删除。 */
export interface AdminGalleryAsset {
  id: number
  ownerId: number
  ownerName: string | null
  ownerCode: string | null
  name: string
  originalFileName: string
  fileType: string
  mimeType: string
  fileSize: number
  width: number
  height: number
  categoryCodes: string[]
  folderId: number | null
  folderName: string | null
  sourceAssetId: number | null
  status: string
  referenceCount: number
  createTime: string
  updateTime: string
}

/** 拥有素材的平台账号，用作素材管理页的账号筛选项。 */
export interface AdminGalleryOwner {
  ownerId: number
  ownerName: string | null
  ownerCode: string | null
  assetCount: number
}

export interface AdminGalleryQuery {
  keyword?: string
  ownerId?: number
  category?: string
  fileType?: string
  sort?: 'newest' | 'oldest' | 'name'
  pageNo?: number
  pageSize?: number
}

function compactQuery(query: AdminGalleryQuery): Record<string, string | number> {
  const result: Record<string, string | number> = {}
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === '') continue
    result[key] = value
  }
  return result
}

/** 管理端图片读取需要登录凭证与素材查询权限，统一以 Blob 形式加载。 */
async function fetchAdminBlob(
  path: '/gallery/asset/content' | '/gallery/asset/thumbnail',
  id: number,
  extra?: Record<string, string | number>,
): Promise<Blob> {
  const url = apiUrl('adminApi', path, { id, ...extra })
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

export const galleryAdminApi = {
  page: (query: AdminGalleryQuery = {}) =>
    request<GalleryPage<AdminGalleryAsset>>({
      scope: 'adminApi',
      path: '/gallery/asset/page',
      query: compactQuery(query),
    }),
  owners: () => request<AdminGalleryOwner[]>({ scope: 'adminApi', path: '/gallery/asset/owners' }),
  references: (assetId: number) =>
    request<GalleryReference[]>({ scope: 'adminApi', path: '/gallery/asset/references', query: { assetId } }),
  remove: (ids: number[]) =>
    request<boolean>({ scope: 'adminApi', method: 'POST', path: '/gallery/asset/delete', body: { ids } }),
  contentBlob: (id: number) => fetchAdminBlob('/gallery/asset/content', id),
  thumbnailBlob: (id: number) => fetchAdminBlob('/gallery/asset/thumbnail', id),
  downloadUrl: async (id: number) =>
    URL.createObjectURL(await fetchAdminBlob('/gallery/asset/content', id, { download: 'true' })),
}
