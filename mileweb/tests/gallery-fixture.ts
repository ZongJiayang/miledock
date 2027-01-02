import { expect, type Page, type Route } from '@playwright/test'
import type { GalleryAsset, GalleryFolder, GalleryReference } from '../src/api/gallery'

/** 1×1 透明 PNG，用于替代图库原图与缩略图内容。 */
export const PIXEL_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aD1sAAAAASUVORK5CYII=',
  'base64',
)

export interface GalleryState {
  assets: GalleryAsset[]
  folders: GalleryFolder[]
  references: GalleryReference[]
  uploads: string[]
  nextId: number
}

export function makeAsset(partial: Partial<GalleryAsset> & { id: number; name: string }): GalleryAsset {
  return {
    originalFileName: `${partial.name}.png`,
    fileType: 'PNG',
    mimeType: 'image/png',
    fileSize: 2048,
    width: 800,
    height: 600,
    categoryCodes: [],
    folderId: null,
    sourceAssetId: null,
    status: 'ACTIVE',
    referenceCount: 0,
    createTime: '2026-01-05T08:00:00Z',
    updateTime: '2026-01-05T08:00:00Z',
    ...partial,
  }
}

export function makeReference(
  partial: Partial<GalleryReference> & {
    assetId: number
    businessType: string
    businessId: string
    businessObjectId: string
  },
  id: number,
): GalleryReference {
  return {
    id,
    usageNote: null,
    createTime: '2026-01-06T08:00:00Z',
    ...partial,
  }
}

/** 用有状态的接口桩代替图库后端，覆盖列表筛选、上传、文件夹、引用与删除保护。 */
export async function stubGallery(page: Page, token: string) {
  const state: GalleryState = {
    assets: [],
    folders: [],
    references: [],
    uploads: [],
    nextId: 100,
  }
  const ok = (route: Route, data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
  const fail = (route: Route, status: number, msg: string) =>
    route.fulfill({ status, json: { code: status, msg, data: null } })
  const referenceCount = (assetId: number) => state.references.filter((item) => item.assetId === assetId).length
  const withCount = (asset: GalleryAsset): GalleryAsset => ({ ...asset, referenceCount: referenceCount(asset.id) })

  await page.route('**/clientApi/gallery/**', (route) => {
    const request = route.request()
    expect(request.headers()['miledock-token']).toBe(token)
    const url = new URL(request.url())
    const path = url.pathname.replace(/^.*\/clientApi\/gallery\//, '')
    const key = `${request.method()} ${path}`

    switch (key) {
      case 'GET asset/list': {
        const keyword = (url.searchParams.get('keyword') ?? '').trim().toLowerCase()
        const category = url.searchParams.get('category') ?? 'all'
        const folderId = url.searchParams.get('folderId')
        const fileType = url.searchParams.get('fileType') ?? ''
        const sort = url.searchParams.get('sort') ?? 'newest'
        const pageNo = Number(url.searchParams.get('pageNo') ?? 1)
        const pageSize = Number(url.searchParams.get('pageSize') ?? 20)
        let list = state.assets.filter((asset) => {
          if (keyword && !asset.name.toLowerCase().includes(keyword)) return false
          if (category && category !== 'all') {
            if (category === 'uncategorized') {
              if (asset.categoryCodes.length) return false
            } else if (!asset.categoryCodes.includes(category)) {
              return false
            }
          }
          if (folderId && asset.folderId !== Number(folderId)) return false
          if (fileType && asset.fileType !== fileType) return false
          return true
        })
        if (sort === 'oldest') list = [...list].sort((a, b) => a.id - b.id)
        else if (sort === 'name') list = [...list].sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
        else list = [...list].sort((a, b) => b.id - a.id)
        const total = list.length
        const items = list.slice((pageNo - 1) * pageSize, pageNo * pageSize).map(withCount)
        return ok(route, { list: items, total })
      }

      case 'GET asset/get': {
        const id = Number(url.searchParams.get('id'))
        const asset = state.assets.find((item) => item.id === id)
        return asset ? ok(route, withCount(asset)) : fail(route, 404, '素材不存在或已被删除')
      }

      case 'GET asset/content':
      case 'GET asset/thumbnail':
        return route.fulfill({ status: 200, contentType: 'image/png', body: PIXEL_PNG })

      case 'POST asset/upload': {
        const buffer = request.postDataBuffer()
        const text = buffer ? buffer.toString('latin1') : ''
        const categoryCodes = [...text.matchAll(/name="categoryCodes"\r\n\r\n([^\r\n]+)/g)]
          .map((item) => item[1])
        const folderField = text.match(/name="folderId"\r\n\r\n([^\r\n]+)/)?.[1]
        const sourceField = text.match(/name="sourceAssetId"\r\n\r\n([^\r\n]+)/)?.[1]
        const names = [...text.matchAll(/filename="([^"]+)"/g)]
          .map((item) => item[1])
          .filter((name) => name !== 'thumbnail' && name !== 'empty')
        const created = names.map((fileName) => {
          const asset = makeAsset({
            id: state.nextId++,
            name: fileName.replace(/\.[^.]+$/, '') || '未命名素材',
            originalFileName: fileName,
            categoryCodes: [...new Set(categoryCodes)],
            folderId: folderField ? Number(folderField) : null,
            sourceAssetId: sourceField ? Number(sourceField) : null,
          })
          state.assets.push(asset)
          state.uploads.push(fileName)
          return withCount(asset)
        })
        return ok(route, created)
      }

      case 'POST asset/update': {
        const body = request.postDataJSON() as {
          id: number
          name: string
          categoryCodes: string[]
          folderId: number | null
        }
        const asset = state.assets.find((item) => item.id === body.id)
        if (!asset) return fail(route, 404, '素材不存在或已被删除')
        asset.name = body.name
        asset.categoryCodes = body.categoryCodes
        asset.folderId = body.folderId
        asset.updateTime = '2026-01-07T08:00:00Z'
        return ok(route, withCount(asset))
      }

      case 'POST asset/delete': {
        const body = request.postDataJSON() as { ids: number[] }
        const blocked = state.assets.filter(
          (asset) => body.ids.includes(asset.id) && referenceCount(asset.id) > 0,
        )
        if (blocked.length) {
          const names = blocked.map((asset) => `《${asset.name}》`).join('、')
          return fail(route, 409, `素材正在被使用，请先解除引用或替换引用后再删除：${names}`)
        }
        state.assets = state.assets.filter((asset) => !body.ids.includes(asset.id))
        state.references = state.references.filter((item) => !body.ids.includes(item.assetId))
        return ok(route, true)
      }

      case 'GET folder/list': {
        const items = state.folders
          .map((folder) => ({
            ...folder,
            assetCount: state.assets.filter((asset) => asset.folderId === folder.id).length,
          }))
          .sort((a, b) => a.sort - b.sort || a.id - b.id)
        return ok(route, items)
      }

      case 'POST folder/create': {
        const body = request.postDataJSON() as {
          name: string
          parentId?: number
          categoryCode?: string | null
          sort?: number
        }
        const parentId = body.parentId ?? 0
        const duplicate = state.folders.some(
          (folder) => folder.parentId === parentId && folder.name.toLowerCase() === body.name.toLowerCase(),
        )
        if (duplicate) return fail(route, 409, '同目录下已存在同名文件夹')
        const folder: GalleryFolder = {
          id: state.nextId++,
          name: body.name,
          parentId,
          categoryCode: body.categoryCode ?? null,
          sort: body.sort ?? 0,
          assetCount: 0,
          createTime: '2026-01-08T08:00:00Z',
          updateTime: '2026-01-08T08:00:00Z',
        }
        state.folders.push(folder)
        return ok(route, folder)
      }

      case 'POST folder/update': {
        const body = request.postDataJSON() as {
          id: number
          name: string
          parentId?: number
          categoryCode?: string | null
          sort?: number
        }
        const folder = state.folders.find((item) => item.id === body.id)
        if (!folder) return fail(route, 404, '文件夹不存在')
        folder.name = body.name
        folder.parentId = body.parentId ?? folder.parentId
        folder.categoryCode = body.categoryCode ?? null
        folder.sort = body.sort ?? folder.sort
        return ok(route, true)
      }

      case 'POST folder/delete': {
        const body = request.postDataJSON() as { id: number }
        for (const asset of state.assets) {
          if (asset.folderId === body.id) asset.folderId = null
        }
        state.folders = state.folders.filter((folder) => folder.id !== body.id)
        return ok(route, true)
      }

      case 'GET reference/listByAsset': {
        const assetId = Number(url.searchParams.get('assetId'))
        return ok(route, state.references.filter((item) => item.assetId === assetId))
      }

      case 'POST reference/bind': {
        const body = request.postDataJSON() as {
          assetId: number
          businessType: string
          businessId: string
          businessObjectId: string
          usageNote?: string
        }
        const existing = state.references.find(
          (item) =>
            item.businessType === body.businessType &&
            item.businessId === body.businessId &&
            item.businessObjectId === body.businessObjectId,
        )
        if (existing) {
          existing.assetId = body.assetId
          existing.usageNote = body.usageNote ?? null
          return ok(route, existing)
        }
        const reference = makeReference(
          {
            assetId: body.assetId,
            businessType: body.businessType,
            businessId: body.businessId,
            businessObjectId: body.businessObjectId,
            usageNote: body.usageNote ?? null,
          },
          state.nextId++,
        )
        state.references.push(reference)
        return ok(route, reference)
      }

      case 'POST reference/unbind': {
        const body = request.postDataJSON() as {
          businessType: string
          businessId: string
          businessObjectId: string
        }
        state.references = state.references.filter(
          (item) =>
            !(
              item.businessType === body.businessType &&
              item.businessId === body.businessId &&
              item.businessObjectId === body.businessObjectId
            ),
        )
        return ok(route, true)
      }

      default:
        return fail(route, 404, `未模拟的图库接口：${key}`)
    }
  })

  return state
}
