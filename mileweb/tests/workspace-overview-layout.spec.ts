import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('应用概览宽屏并排，窄屏优先显示网页文件与运行入口', async ({ page }) => {
  await page.setViewportSize({ width: 1600, height: 1000 })
  await openAppCenter(page)
  const fileName = 'customer-workspace-' + 'overview'.repeat(16) + '.html'
  await page.route('**/clientApi/htmlApp/list', (route) => route.fulfill({
    json: {
      code: 0,
      data: [{
        appCode: 'private-web-1', centerCode: 'knowledge-hub', name: '知识库助手',
        fileName, size: 2048, createTime: '2026-12-01T12:00:00Z',
      }],
    },
  }))
  for (const resource of ['table', 'endpoint']) {
    await page.route('**/clientApi/appData/' + resource + '/list?**', (route) =>
      route.fulfill({ json: { code: 0, data: [] } }),
    )
  }
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const overview = page.locator('.workspace-overview')
  const files = overview.locator('.html-file-card')
  const info = overview.locator('.overview-app-info')
  const run = files.getByRole('button', { name: '运行', exact: true })
  await expect(files.getByText(fileName, { exact: true })).toBeVisible()
  await expect(run).toHaveClass(/btn-primary/)
  await expect(files.getByRole('button').first()).toHaveText('运行')
  await expect(info.getByRole('heading', { name: '应用信息' })).toBeVisible()

  // 以卡片的位置检测实际排布，长文件名也不能撑开窄屏。
  const desktopFile = (await files.boundingBox())!
  const desktopInfo = (await info.boundingBox())!
  expect(desktopFile.y).toBe(desktopInfo.y)
  expect(desktopFile.x + desktopFile.width).toBeLessThan(desktopInfo.x)

  const resources = overview.getByRole('region', { name: '做到哪一步了' })
  const rows = resources.getByRole('listitem')
  await expect(rows).toHaveCount(3)
  expect((await rows.nth(0).boundingBox())!.y).toBe((await rows.nth(2).boundingBox())!.y)
  await expect(rows.nth(2).getByText(fileName)).toHaveCSS('-webkit-line-clamp', '2')

  await page.setViewportSize({ width: 390, height: 844 })
  const phoneFile = (await files.boundingBox())!
  const phoneInfo = (await info.boundingBox())!
  expect(phoneFile.x).toBe(phoneInfo.x)
  expect(phoneFile.y + phoneFile.height).toBeLessThan(phoneInfo.y)
  expect((await rows.nth(2).boundingBox())!.y).toBeGreaterThan((await rows.nth(0).boundingBox())!.y)
  await expect.poll(() => files.evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(true)
})
