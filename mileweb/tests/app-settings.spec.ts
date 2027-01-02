import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('应用设置维护基本信息、发布、启停与删除', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  const apps = await openAppCenter(page)
  const app = apps.find((item) => item.appCode === 'knowledge-hub')!

  await page.route('**/clientApi/appCenter/publish', (route) => {
    const { published } = route.request().postDataJSON() as { published: boolean }
    Object.assign(app, { published, publishedAt: published ? '2027-01-02T12:00:00Z' : null })
    return route.fulfill({ json: { code: 0, data: app } })
  })
  await page.route('**/clientApi/appCenter/updateStatus', (route) => {
    const { status } = route.request().postDataJSON() as { status: 'ENABLED' | 'DISABLED' }
    Object.assign(app, { status })
    return route.fulfill({ json: { code: 0, data: app } })
  })
  await page.route('**/clientApi/appCenter/delete', (route) => {
    const index = apps.findIndex((item) => item.appCode === 'knowledge-hub')
    if (index >= 0) apps.splice(index, 1)
    return route.fulfill({ json: { code: 0, data: null } })
  })
  for (const resource of ['table', 'endpoint']) {
    await page.route('**/clientApi/appData/' + resource + '/list?**', (route) =>
      route.fulfill({ json: { code: 0, data: [] } }),
    )
  }

  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const dialog = page.locator('dialog.app-detail-window[open]')
  await expect(dialog).toHaveCount(1)
  await dialog.getByRole('link', { name: '应用设置' }).click()

  const publishCard = dialog.getByRole('region', { name: '发布与状态' })
  await expect(publishCard.getByRole('button', { name: '发布应用' })).toBeVisible()
  await publishCard.getByRole('button', { name: '发布应用' }).click()
  await expect(publishCard.getByRole('button', { name: '取消发布' })).toBeVisible()
  await expect(publishCard).toContainText('已发布')

  await publishCard.getByRole('button', { name: '停用应用' }).click()
  await page.getByRole('button', { name: '确认停用' }).click()
  await expect(publishCard.getByRole('button', { name: '启用应用' })).toBeVisible()
  await expect(publishCard).toContainText('已停用')
  await publishCard.getByRole('button', { name: '启用应用' }).click()
  await expect(publishCard.getByRole('button', { name: '停用应用' })).toBeVisible()

  const dangerCard = dialog.getByRole('region', { name: '危险操作' })
  await dangerCard.getByRole('button', { name: '删除应用' }).click()
  await page.getByRole('button', { name: '确认删除' }).click()
  await expect(dialog).toHaveCount(0)
  await expect(page).toHaveURL(/#\/appcenter$/)
  await expect(page.locator('#appGrid').getByRole('link', { name: '知识库助手' })).toHaveCount(0)
})
