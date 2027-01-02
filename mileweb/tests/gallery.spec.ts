import { expect, test, type Page } from '@playwright/test'
import { stubAuth } from './auth-fixture'
import { stubAppCenter } from './appcenter-fixture'
import { makeAsset, makeReference, stubGallery } from './gallery-fixture'

async function loginAt(page: Page, path: string, account: { username: string; password: string }) {
  await page.goto('/#' + path)
  const dialog = page.getByRole('dialog', { name: '登录 MileDock' })
  await dialog.getByLabel('账号', { exact: true }).fill(account.username)
  await dialog.getByLabel('密码', { exact: true }).fill(account.password)
  await dialog.getByRole('button', { name: '账密登录', exact: true }).click()
}

test('图库管理页支持筛选、文件夹、重命名、移动分类及刷新后保留', async ({ page }) => {
  // 使用足够宽的视口，保证打开详情面板后素材卡片不会因变窄而换行，从而单独验证高度不跳动
  await page.setViewportSize({ width: 1440, height: 900 })
  const account = await stubAuth(page)
  const gallery = await stubGallery(page, account.token)
  gallery.assets.push(
    makeAsset({ id: 1, name: '春日山湖', categoryCodes: ['space'] }),
    makeAsset({ id: 2, name: '应用图标', categoryCodes: ['app', 'icon'], fileType: 'JPEG', mimeType: 'image/jpeg' }),
    makeAsset({ id: 3, name: '未分类素材', categoryCodes: [] }),
  )

  await loginAt(page, '/gallery', account)
  await expect(page.locator('.gallery-page')).toBeVisible()
  const cards = page.locator('.gallery-card')
  await expect(cards).toHaveCount(3)

  // 搜索按名称筛选
  const search = page.locator('.gallery-toolbar').getByLabel('搜索图库素材')
  await search.fill('山湖')
  await expect(cards).toHaveCount(1)
  await expect(cards.first()).toHaveAttribute('data-name', '春日山湖')
  await search.fill('')
  await expect(cards).toHaveCount(3)

  // 左侧按分类筛选
  const nav = page.getByRole('navigation', { name: '图库分类' })
  await nav.getByRole('button', { name: '我的空间' }).click()
  await expect(cards).toHaveCount(1)
  await expect(cards.first()).toHaveAttribute('data-name', '春日山湖')
  await nav.getByRole('button', { name: '全部素材' }).click()
  await expect(cards).toHaveCount(3)

  // 新建文件夹
  await page.locator('.gallery-head-actions').getByRole('button', { name: '新建文件夹' }).click()
  let dialog = page.getByRole('dialog', { name: '新建文件夹' })
  await dialog.getByLabel('文件夹名称').fill('壁纸')
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(dialog).toBeHidden()
  const folderRow = nav.locator('.gallery-folder-row', { hasText: '壁纸' })
  await expect(folderRow).toBeVisible()

  // 打开详情：预览与信息；左右两栏高度不因详情出现而跳动
  const detail = page.locator('.gallery-detail')
  const catsBox = await nav.boundingBox()
  const mainBox = await page.locator('.gallery-main').boundingBox()
  const cardBox = await page.locator('.gallery-card[data-name="春日山湖"]').boundingBox()
  await page.locator('.gallery-card[data-name="春日山湖"] .gallery-card-open').click()
  await expect(detail).toBeVisible()
  await expect(detail.locator('.detail-name')).toHaveText('春日山湖')
  await expect(detail).toContainText('PNG')
  await expect(detail).toContainText('暂未被引用')
  const catsBoxAfter = await nav.boundingBox()
  const mainBoxAfter = await page.locator('.gallery-main').boundingBox()
  const detailBox = await detail.boundingBox()
  const cardBoxAfter = await page.locator('.gallery-card[data-name="春日山湖"]').boundingBox()
  expect(catsBoxAfter?.height).toBeCloseTo(catsBox?.height ?? -1, 0)
  // 卡片尺寸固定：打开详情后主区变窄只影响列数，卡片尺寸与主区高度均不跳动
  expect(cardBoxAfter?.width).toBeCloseTo(cardBox?.width ?? -1, 0)
  expect(cardBoxAfter?.height).toBeCloseTo(cardBox?.height ?? -1, 0)
  expect(mainBoxAfter?.height).toBeCloseTo(mainBox?.height ?? -1, 0)
  // 主区按自身内容高度展示，不被右侧详情面板拉伸（详情面板明显高于主区内容）
  expect(mainBoxAfter?.height ?? Infinity).toBeLessThan((detailBox?.height ?? 0) - 100)

  // 重命名
  await detail.getByRole('button', { name: '修改名称' }).click()
  dialog = page.getByRole('dialog', { name: '修改素材名称' })
  await dialog.getByLabel('素材名称').fill('春日湖景')
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(dialog).toBeHidden()
  await expect(detail.locator('.detail-name')).toHaveText('春日湖景')
  await expect(page.locator('.gallery-card[data-name="春日湖景"]')).toBeVisible()

  // 移动分类与文件夹
  await detail.getByRole('button', { name: '移动分类' }).click()
  dialog = page.getByRole('dialog', { name: '移动分类与文件夹' })
  await dialog.getByRole('checkbox', { name: '安静书' }).check()
  await dialog.getByLabel('所在文件夹').selectOption({ label: '壁纸' })
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(dialog).toBeHidden()
  await expect(detail.locator('.detail-tags')).toContainText('我的空间')
  await expect(detail.locator('.detail-tags')).toContainText('安静书')
  await expect(detail).toContainText('壁纸')

  // 刷新后数据仍然存在
  await page.reload()
  await expect(page.locator('.gallery-page')).toBeVisible()
  await expect(page.locator('.gallery-card[data-name="春日湖景"]')).toBeVisible()
  await expect(page.locator('.gallery-folder-row', { hasText: '壁纸' })).toBeVisible()
})

test('被引用素材禁止删除并列出具体使用位置，未引用素材可以删除', async ({ page }) => {
  const account = await stubAuth(page)
  const gallery = await stubGallery(page, account.token)
  gallery.assets.push(
    makeAsset({ id: 11, name: '被引用素材', categoryCodes: ['space'] }),
    makeAsset({ id: 12, name: '可删除素材', categoryCodes: ['space'] }),
  )
  gallery.references.push(
    makeReference(
      {
        assetId: 11,
        businessType: 'space',
        businessId: 'wallpaper',
        businessObjectId: 'home',
        usageNote: '我的空间：壁纸',
      },
      1,
    ),
  )

  await loginAt(page, '/gallery', account)
  await expect(page.locator('.gallery-page')).toBeVisible()
  await expect(page.locator('.gallery-card')).toHaveCount(2)
  // 卡片展示引用数量标记
  await expect(page.locator('.gallery-card[data-id="11"] .gallery-ref-badge')).toContainText('1')

  const detail = page.locator('.gallery-detail')
  await page.locator('.gallery-card[data-name="被引用素材"] .gallery-card-open').click()
  await expect(detail).toContainText('我的空间：壁纸')

  await detail.getByRole('button', { name: '删除素材' }).click()
  const blocked = page.getByRole('dialog', { name: '素材正在被使用，无法删除' })
  await expect(blocked).toBeVisible()
  const positions = blocked.getByRole('list', { name: '素材使用位置' })
  await expect(positions.locator('li')).toHaveCount(1)
  await expect(positions).toContainText('被引用素材')
  await expect(positions).toContainText('我的空间：壁纸')
  await blocked.getByRole('button', { name: '我知道了' }).click()
  await expect(blocked).toBeHidden()
  // 被引用素材仍保留在列表中
  await expect(page.locator('.gallery-card')).toHaveCount(2)

  // 未被引用的素材可以正常删除
  await page.locator('.gallery-card[data-name="可删除素材"] .gallery-card-open').click()
  await expect(detail.locator('.detail-name')).toHaveText('可删除素材')
  await detail.getByRole('button', { name: '删除素材' }).click()
  const confirm = page.getByRole('dialog', { name: '删除素材？' })
  await confirm.getByRole('button', { name: '确认删除' }).click()
  await expect(confirm).toBeHidden()
  await expect(page.locator('.gallery-card')).toHaveCount(1)
  await expect(page.locator('.gallery-card[data-name="可删除素材"]')).toHaveCount(0)

  await page.reload()
  await expect(page.locator('.gallery-card')).toHaveCount(1)
  await expect(page.locator('.gallery-card[data-name="被引用素材"]')).toBeVisible()
  expect(gallery.assets.map((asset) => asset.id)).toEqual([11])
})

test('壁纸从图库选择后登记使用引用并在素材详情中展示', async ({ page }) => {
  const account = await stubAuth(page)
  const gallery = await stubGallery(page, account.token)
  gallery.assets.push(
    makeAsset({ id: 21, name: '山湖壁纸', categoryCodes: ['space'], width: 1920, height: 1080 }),
    makeAsset({ id: 22, name: '应用配图', categoryCodes: ['app'] }),
  )

  await loginAt(page, '/gallery', account)
  await expect(page.locator('.gallery-page')).toBeVisible()

  await page.goto('/#/home')
  await page.getByRole('button', { name: '设置快捷入口' }).click()
  await page.getByRole('button', { name: '壁纸库' }).click()
  const library = page.getByRole('dialog', { name: '壁纸库' })
  await expect(library).toBeVisible()

  await library.getByRole('button', { name: '我的图库' }).click()
  await library.getByRole('button', { name: '从我的图库选择' }).click()
  const picker = page.getByRole('dialog', { name: '素材选择器' })
  await expect(picker).toBeVisible()
  // 选择器默认只展示「我的空间」分类下的素材
  await expect(picker.locator('.picker-card')).toHaveCount(1)
  await picker.getByRole('button', { name: '选择 山湖壁纸' }).click()
  await picker.getByRole('button', { name: '确认选择' }).click()
  await expect(picker).toBeHidden()

  await expect(library.locator('.preview-caption strong')).toHaveText('山湖壁纸')
  await library.getByRole('button', { name: '应用壁纸' }).click()
  await expect(library).toBeHidden()
  await expect(page.locator('#wallpaper img')).toHaveAttribute('src', /^blob:/)
  await expect
    .poll(() =>
      gallery.references.some(
        (item) =>
          item.assetId === 21 &&
          item.businessType === 'space' &&
          item.businessId === 'wallpaper' &&
          item.businessObjectId === 'home',
      ),
    )
    .toBe(true)

  // 回到图库详情可以看到刚刚登记的使用位置
  await page.goto('/#/gallery?asset=21')
  const detail = page.locator('.gallery-detail')
  await expect(detail).toBeVisible()
  await expect(detail.locator('.detail-name')).toHaveText('山湖壁纸')
  await expect(detail).toContainText('我的空间：壁纸')
})

test('应用图标可从图库选择，裁剪后归档派生素材并登记引用', async ({ page }) => {
  const account = await stubAuth(page)
  const gallery = await stubGallery(page, account.token)
  gallery.assets.push(
    makeAsset({ id: 31, name: '星标图标', categoryCodes: ['app', 'icon'] }),
    makeAsset({ id: 32, name: '故事插图', categoryCodes: ['storybook'] }),
  )
  await stubAppCenter(page, account.token)
  await page.route('**/clientApi/htmlApp/list', (route) =>
    route.fulfill({ json: { code: 0, msg: '', data: [] } }),
  )
  for (const resource of ['table', 'endpoint']) {
    await page.route('**/clientApi/appData/' + resource + '/list?**', (route) =>
      route.fulfill({ json: { code: 0, msg: '', data: [] } }),
    )
  }

  await loginAt(page, '/appcenter', account)
  await expect(page.locator('#appGrid')).toBeVisible()
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const profile = page.getByRole('region', { name: '应用信息' })
  await profile.getByRole('button', { name: '编辑信息' }).click()
  await profile.getByRole('button', { name: '上传图片' }).click()
  await profile.getByRole('button', { name: '从图库选择' }).click()

  const picker = page.getByRole('dialog', { name: '素材选择器' })
  await expect(picker).toBeVisible()
  await expect(picker.locator('.picker-card')).toHaveCount(1)
  await picker.getByRole('button', { name: '选择 星标图标' }).click()
  await picker.getByRole('button', { name: '确认选择' }).click()
  await expect(picker).toBeHidden()

  // 图标以 128×128 PNG data URL 写入应用外观
  await expect(profile.locator('.icon-preview img')).toHaveAttribute('src', /^data:image\/png;base64,/)
  // 派生图标素材归档到「自定义图标」分类并记录来源素材与使用位置
  await expect.poll(() => gallery.uploads.length).toBe(1)
  const archived = gallery.assets.find((asset) => asset.sourceAssetId === 31)
  expect(archived).toBeTruthy()
  expect(archived?.categoryCodes).toContain('icon')
  await expect
    .poll(() =>
      gallery.references.some(
        (item) =>
          item.assetId === archived?.id &&
          item.businessType === 'app' &&
          item.businessId === 'knowledge-hub' &&
          item.businessObjectId === 'icon',
      ),
    )
    .toBe(true)
})
