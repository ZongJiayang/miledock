import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

const first = {
  appCode: 'private-desktop', version: '123', name: '桌面笔记', fileName: 'notes.html',
  size: 512, createTime: '2026-12-01T12:00:00Z',
}

test('首次等齐应用再显示桌面，返回与刷新使用快照，手动同步才替换列表', async ({ page }) => {
  await openAppCenter(page)
  let finish!: () => void
  const initial = new Promise<void>((resolve) => { finish = resolve })
  let requests = 0
  let mode: 'initial' | 'fail' | 'updated' = 'initial'
  await page.route('**/clientApi/htmlApp/list', async (route) => {
    requests++
    if (mode === 'initial') await initial
    if (mode === 'fail') return route.fulfill({ status: 500, json: { code: 500, msg: '同步失败' } })
    const app = mode === 'updated' ? { ...first, name: '改名后的笔记' } : first
    return route.fulfill({ json: { code: 0, data: [app] } })
  })

  const grid = page.locator('#desktopGrid')
  const app = grid.getByRole('button', { name: first.name })
  try {
    await page.locator('.brand-home').click()
    await expect(page.getByText('正在准备桌面应用…')).toBeVisible()
    await expect(grid).toHaveCount(0)
  } finally {
    finish()
  }

  await expect(app).toBeVisible()
  const positions = await grid.locator('.desk-icon').evaluateAll((icons) =>
    icons.map((icon) => ({ name: icon.getAttribute('data-name'), x: icon.getBoundingClientRect().x })),
  )
  mode = 'fail'
  await page.locator('.dock').getByRole('button', { name: '我的应用' }).click()
  await page.locator('.brand-home').click()
  await expect(app).toBeVisible()
  await page.reload()
  await expect(app).toBeVisible()
  expect(requests).toBe(1)

  const sync = page.getByRole('button', { name: '同步应用' })
  await sync.click()
  await expect(page.getByText('同步失败', { exact: true })).toBeVisible()
  await expect(app).toBeVisible()
  expect(requests).toBe(2)
  expect(await grid.locator('.desk-icon').evaluateAll((icons) =>
    icons.map((icon) => ({ name: icon.getAttribute('data-name'), x: icon.getBoundingClientRect().x })),
  )).toEqual(positions)

  mode = 'updated'
  await sync.click()
  await expect(grid.getByRole('button', { name: '改名后的笔记' })).toBeVisible()
  await page.reload()
  await expect(grid.getByRole('button', { name: '改名后的笔记' })).toBeVisible()
  expect(requests).toBe(3)

  // 快照只能在账号确认后显示，新账号会请求自己的列表。
  mode = 'fail'
  await page.route('**/clientApi/auth/getUserInfo', (route) =>
    route.fulfill({ json: { code: 0, data: { accountId: 909 } } }),
  )
  await page.reload()
  await expect(page.getByText('应用同步失败，点击重试')).toBeVisible()
  await expect(grid.locator('[data-html-code]')).toHaveCount(0)
  expect(requests).toBe(4)
})

test('有本机缓存的私有应用停用后仍须经过运行权限校验', async ({ page }) => {
  await openAppCenter(page)
  let listRequests = 0
  await page.route('**/clientApi/htmlApp/list', (route) => {
    listRequests++
    return route.fulfill({ json: { code: 0, data: [first] } })
  })
  await page.route('**/clientApi/htmlApp/get?**', (route) =>
    route.fulfill({ json: { code: 0, data: { ...first, source: '<p>仅自己可见</p>' } } }),
  )
  await page.route('**/clientApi/htmlApp/summary?**', (route) =>
    route.fulfill({ status: 404, json: { code: 404, msg: '应用已停用' } }),
  )
  await page.locator('.brand-home').click()
  const shortcut = page.getByRole('button', { name: first.name })
  await shortcut.click()
  await expect(page.frameLocator('iframe').getByText('仅自己可见')).toBeVisible()
  await page.reload()
  await shortcut.click()
  await expect(page.getByText('应用已停用', { exact: true })).toBeVisible()
  await expect(page.locator('iframe')).toHaveCount(0)
  expect(listRequests).toBe(1)
})

test('离开工作台后上传完成，桌面直接合并更新', async ({ page }) => {
  await openAppCenter(page)
  let listRequests = 0
  await page.route('**/clientApi/htmlApp/list', (route) => {
    listRequests++
    return route.fulfill({ json: { code: 0, data: [] } })
  })
  let finish!: () => void
  const pending = new Promise<void>((resolve) => { finish = resolve })
  await page.route('**/clientApi/htmlApp/upload', async (route) => {
    await pending
    await route.fulfill({ json: { code: 0, data: { ...first, centerCode: 'knowledge-hub' } } })
  })
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const upload = page.getByLabel('选择应用 HTML 文件')
  const started = page.waitForRequest('**/clientApi/htmlApp/upload')
  try {
    await upload.setInputFiles({
      name: 'notes.html', mimeType: 'text/html', buffer: Buffer.from('<p>桌面笔记</p>'),
    })
    await started
    await page.getByRole('button', { name: '关闭应用详情' }).click()
    await page.locator('.brand-home').click()
    await expect(page.locator('#desktopGrid')).toBeVisible()
  } finally {
    finish()
  }
  await expect(page.locator('#desktopGrid').getByRole('button', { name: first.name })).toBeVisible()
  expect(listRequests).toBe(1)
})
