import { expect, test, type Page, type Route } from '@playwright/test'
import { stubAuth } from './auth-fixture'
import { PIXEL_PNG } from './gallery-fixture'

interface AdminAsset {
  id: number
  ownerId: number
  ownerName: string
  ownerCode: string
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

interface AdminReference {
  id: number
  assetId: number
  businessType: string
  businessId: string
  businessObjectId: string
  usageNote: string | null
  createTime: string
}

/** 管理端图库接口桩：跨账号素材、账号筛选项、引用查询与删除保护。 */
async function stubGalleryAdmin(page: Page, token: string) {
  const state: AdminAsset[] = [
    {
      id: 1, ownerId: 1, ownerName: '超级管理员', ownerCode: 'md_1',
      name: '春日山湖', originalFileName: 'spring-lake.png', fileType: 'PNG', mimeType: 'image/png',
      fileSize: 2048, width: 1344, height: 756, categoryCodes: ['space'], folderId: 5, folderName: '壁纸',
      sourceAssetId: null, status: 'ACTIVE', referenceCount: 0,
      createTime: '2027-01-02T12:00:00Z', updateTime: '2027-01-02T12:00:00Z',
    },
    {
      id: 2, ownerId: 3, ownerName: '普通用户', ownerCode: 'md_3',
      name: '应用图标', originalFileName: 'app-icon.jpg', fileType: 'JPEG', mimeType: 'image/jpeg',
      fileSize: 10240, width: 512, height: 512, categoryCodes: ['app', 'icon'], folderId: null, folderName: null,
      sourceAssetId: null, status: 'ACTIVE', referenceCount: 1,
      createTime: '2027-01-02T12:05:00Z', updateTime: '2027-01-02T12:05:00Z',
    },
    {
      id: 3, ownerId: 3, ownerName: '普通用户', ownerCode: 'md_3',
      name: '未分类素材', originalFileName: 'misc.webp', fileType: 'WEBP', mimeType: 'image/webp',
      fileSize: 4096, width: 800, height: 600, categoryCodes: [], folderId: null, folderName: null,
      sourceAssetId: null, status: 'ACTIVE', referenceCount: 0,
      createTime: '2027-01-02T12:10:00Z', updateTime: '2027-01-02T12:10:00Z',
    },
  ]
  const references: AdminReference[] = [
    {
      id: 1, assetId: 2, businessType: 'space', businessId: 'wallpaper', businessObjectId: 'home',
      usageNote: '我的空间：首页背景', createTime: '2027-01-02T12:06:00Z',
    },
  ]
  const ok = (route: Route, data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
  const fail = (route: Route, status: number, msg: string) =>
    route.fulfill({ status, json: { code: status, msg, data: null } })

  await page.route('**/adminApi/gallery/asset/**', (route) => {
    const request = route.request()
    expect(request.headers()['miledock-token']).toBe(token)
    const url = new URL(request.url())
    const key = `${request.method()} ${url.pathname.replace(/^.*\/adminApi\/gallery\/asset\//, '')}`

    switch (key) {
      case 'GET page': {
        const keyword = (url.searchParams.get('keyword') ?? '').trim().toLowerCase()
        const ownerId = url.searchParams.get('ownerId')
        const category = url.searchParams.get('category') ?? ''
        const fileType = url.searchParams.get('fileType') ?? ''
        const pageNo = Number(url.searchParams.get('pageNo') ?? 1)
        const pageSize = Number(url.searchParams.get('pageSize') ?? 10)
        let list = state.filter((asset) => {
          if (keyword && !asset.name.toLowerCase().includes(keyword)) return false
          if (ownerId && asset.ownerId !== Number(ownerId)) return false
          if (category && category !== 'all') {
            if (category === 'uncategorized') {
              if (asset.categoryCodes.length) return false
            } else if (!asset.categoryCodes.includes(category)) return false
          }
          if (fileType && asset.fileType !== fileType) return false
          return true
        })
        list = [...list].sort((a, b) => b.id - a.id)
        return ok(route, {
          list: list.slice((pageNo - 1) * pageSize, pageNo * pageSize),
          total: list.length,
        })
      }
      case 'GET owners': {
        const counts = new Map<number, number>()
        for (const asset of state) counts.set(asset.ownerId, (counts.get(asset.ownerId) ?? 0) + 1)
        return ok(route, [...counts.entries()].map(([ownerId, assetCount]) => {
          const sample = state.find((asset) => asset.ownerId === ownerId)!
          return { ownerId, ownerName: sample.ownerName, ownerCode: sample.ownerCode, assetCount }
        }))
      }
      case 'GET references': {
        const assetId = Number(url.searchParams.get('assetId'))
        return ok(route, references.filter((item) => item.assetId === assetId))
      }
      case 'GET content':
      case 'GET thumbnail':
        return route.fulfill({ status: 200, contentType: 'image/png', body: PIXEL_PNG })
      case 'POST delete': {
        const { ids } = request.postDataJSON() as { ids: number[] }
        const blocked = ids.filter((id) => references.some((item) => item.assetId === id))
        if (blocked.length) {
          return fail(route, 409, '素材正在被使用，请先解除引用或替换引用后再删除：《应用图标》我的空间：首页背景')
        }
        for (const id of ids) {
          const index = state.findIndex((asset) => asset.id === id)
          if (index >= 0) state.splice(index, 1)
        }
        return ok(route, true)
      }
      default:
        return fail(route, 404, '未知接口')
    }
  })
  return { state, references }
}

async function loginAt(page: Page, path: string, account: { username: string; password: string }) {
  await page.goto('/#' + path)
  const dialog = page.getByRole('dialog', { name: '登录 MileDock' })
  await dialog.getByLabel('账号', { exact: true }).fill(account.username)
  await dialog.getByLabel('密码', { exact: true }).fill(account.password)
  await dialog.getByRole('button', { name: '账密登录', exact: true }).click()
}

test('系统管理素材管理展示全账号素材并支持筛选、详情引用与删除保护', async ({ page }) => {
  const account = await stubAuth(page)
  const admin = await stubGalleryAdmin(page, account.token)

  await loginAt(page, '/systemGallery', account)
  const table = page.locator('.sys-table--gallery')
  await expect(table).toBeVisible()
  const rows = table.locator('tbody tr')
  await expect(rows).toHaveCount(3)

  // 展示所属账号、空间分类与文件夹
  const lakeRow = table.locator('tbody tr', { hasText: '春日山湖' })
  await expect(lakeRow).toContainText('超级管理员')
  await expect(lakeRow).toContainText('md_1 · #1')
  await expect(lakeRow).toContainText('我的空间')
  await expect(lakeRow).toContainText('壁纸')
  const iconRow = table.locator('tbody tr', { hasText: '应用图标' })
  await expect(iconRow).toContainText('普通用户')
  await expect(iconRow).toContainText('1 处')
  await expect(iconRow).toContainText('应用素材')
  await expect(iconRow).toContainText('自定义图标')
  const miscRow = table.locator('tbody tr', { hasText: '未分类素材' })
  await expect(miscRow).toContainText('未分类')

  // 按账号筛选
  await page.getByLabel('所属账号').selectOption('3')
  await expect(rows).toHaveCount(2)
  await expect(table).not.toContainText('春日山湖')
  await page.getByRole('button', { name: '重置' }).click()
  await expect(rows).toHaveCount(3)

  // 按空间分类筛选
  await page.getByLabel('空间分类').selectOption('app')
  await expect(rows).toHaveCount(1)
  await expect(rows.first()).toContainText('应用图标')
  await page.getByRole('button', { name: '重置' }).click()
  await expect(rows).toHaveCount(3)

  // 关键词搜索
  await page.locator('.bar-filters').getByLabel('搜索图库素材').fill('山湖')
  await page.getByRole('button', { name: '查询' }).click()
  await expect(rows).toHaveCount(1)
  await expect(rows.first()).toContainText('春日山湖')
  await page.getByRole('button', { name: '重置' }).click()
  await expect(rows).toHaveCount(3)

  // 查看详情与使用位置
  await iconRow.getByRole('button', { name: '详情' }).click()
  const detailPanel = page.locator('.sys-panel')
  await expect(detailPanel.locator('.sys-panel-header h2')).toContainText('素材详情')
  await expect(detailPanel).toContainText('普通用户')
  await expect(detailPanel).toContainText('我的空间：首页背景')
  await expect(detailPanel).toContainText('应用素材')
  await detailPanel.getByRole('button', { name: '返回列表' }).click()
  await expect(detailPanel).toBeHidden()

  // 被引用素材禁止删除并展示使用位置
  await iconRow.getByRole('button', { name: '删除' }).click()
  let deletePanel = page.locator('.sys-panel')
  await expect(deletePanel).toContainText('正在被使用，无法直接删除')
  await expect(deletePanel).toContainText('我的空间：首页背景')
  await expect(deletePanel.getByRole('button', { name: '确认删除' })).toHaveCount(0)
  await deletePanel.getByRole('button', { name: '关闭' }).click()
  await expect(deletePanel).toBeHidden()

  // 未引用素材可删除，列表与本地状态同步移除
  await miscRow.getByRole('button', { name: '删除' }).click()
  deletePanel = page.locator('.sys-panel')
  await expect(deletePanel).toContainText('确认删除素材「未分类素材」')
  await deletePanel.getByRole('button', { name: '确认删除' }).click()
  await expect(deletePanel).toBeHidden()
  await expect(rows).toHaveCount(2)
  expect(admin.state.map((asset) => asset.id)).toEqual([1, 2])
})
