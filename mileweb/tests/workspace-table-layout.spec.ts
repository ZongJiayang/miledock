import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('应用详情在顶部对齐，长字段只在数据表内滚动', async ({ page }) => {
  await page.setViewportSize({ width: 1680, height: 910 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openAppCenter(page)
  const table = {
    tableCode: 'orders',
    name: '订单',
    status: 1,
    schemaVersion: 1,
    testCount: 0,
    prodCount: 0,
    indexes: [],
    schema: {
      tableCode: 'orders',
      fields: [{ name: 'note', type: 'STRING', defaultValue: 'A'.repeat(400) }],
    },
  }
  await page.route('**/clientApi/appData/table/**', (route) =>
    route.fulfill({
      json: {
        code: 0,
        data: new URL(route.request().url()).pathname.endsWith('/list') ? [table] : table,
      },
    }),
  )
  await page.route('**/clientApi/appData/endpoint/list?**', (route) =>
    route.fulfill({
      json: { code: 0, data: [] },
    }),
  )
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const workspace = page.locator('.app-workspace')
  await expect(workspace.getByRole('heading', { name: '应用信息' })).toBeVisible()
  const main = workspace.getByRole('main')
  expect(
    await main.evaluate((element) => {
      const header = element.closest('.app-workspace')!.querySelector('.workspace-header')!
      return element.getBoundingClientRect().top - header.getBoundingClientRect().bottom
    }),
  ).toBeLessThanOrEqual(2)

  await workspace.getByRole('link', { name: '数据表', exact: true }).click()
  const tableViewport = workspace.locator('.field-table-wrap')
  await expect(tableViewport.getByText('"' + 'A'.repeat(400) + '"')).toBeVisible()
  await page.setViewportSize({ width: 390, height: 660 })
  await expect.poll(() => main.evaluate((element) => element.scrollWidth - element.clientWidth)).toBe(0)
  expect(await tableViewport.evaluate((element) => element.scrollWidth > element.clientWidth)).toBe(true)
})
