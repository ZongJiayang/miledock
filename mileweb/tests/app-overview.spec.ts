import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('概览展示做到哪一步与新手指南，工作台使用毛玻璃', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await openAppCenter(page)
  await page.route('**/clientApi/appData/table/list?**', (route) => route.fulfill({
    json: { code: 0, data: [
      { tableCode: 'orders', name: '订单', schemaVersion: 2, status: 1, schema: { tableCode: 'orders', fields: [{ name: 'quantity', type: 'INTEGER' }] }, indexes: [], testCount: 2, prodCount: 0, updateTime: '2026-12-31T10:00:00Z' },
      { tableCode: 'legacy', name: '旧表', schemaVersion: 1, status: 0, schema: { tableCode: 'legacy', fields: [] }, indexes: [], testCount: 0, prodCount: 0, updateTime: '2026-12-31T10:00:00Z' },
    ] },
  }))
  await page.route('**/clientApi/appData/endpoint/list?**', (route) => route.fulfill({
    json: { code: 0, data: [
      { endpointCode: 'saveOrders', name: '保存订单', tableCode: 'orders', op: 'INSERT_MANY', draftConfig: {}, publishedVersion: 1, status: 'PUBLISHED', updateTime: '2026-12-31T10:00:00Z' },
      { endpointCode: 'listOrders', name: '查询订单', tableCode: 'orders', op: 'FIND', draftConfig: {}, publishedVersion: null, status: 'DRAFT', updateTime: '2026-12-31T10:00:00Z' },
    ] },
  }))
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const workspace = page.locator('.app-workspace')
  const refs = workspace.getByRole('region', { name: '做到哪一步了' })
  await expect(refs).toBeVisible()
  await expect(refs.getByText('订单', { exact: true })).toBeVisible()
  await expect(refs.getByText(/1 张表在用/)).toBeVisible()
  await expect(refs.getByText('保存订单', { exact: true })).toBeVisible()
  await expect(refs.getByText(/1 个已经能用 · 1 个还没开通/)).toBeVisible()
  await expect(refs.getByText('尚未上传页面')).toBeVisible()
  await expect(workspace.getByText(/已启用，可正常运行/)).toBeVisible()
  await expect(refs.getByRole('link', { name: /去准备小本子/ })).toBeVisible()
  // 新手引导是左侧导航第一项，独立成页后不再占用概览页面。
  const navLinks = workspace.getByRole('navigation', { name: '应用功能' }).getByRole('link')
  await expect(navLinks.first()).toHaveText(/新手引导/)
  await expect(workspace.getByRole('region', { name: '新手操作指南' })).toHaveCount(0)
  await navLinks.first().click()
  const guide = workspace.getByRole('region', { name: '新手操作指南' })
  await expect(guide).toBeVisible()
  await expect(guide.getByText('从零做一个能用的小应用')).toBeVisible()
  await expect(guide.getByRole('heading', { name: /先想清楚你要记什么/ })).toBeVisible()
  await expect(guide.getByRole('heading', { name: /准备你的小本子/ })).toBeVisible()
  await expect(guide.getByRole('heading', { name: /安排传话窗口/ })).toBeVisible()
  await expect(guide.getByRole('heading', { name: /从头到尾试一遍/ })).toBeVisible()
  await expect(guide.getByRole('link', { name: /去看页面怎么和窗口接上/ })).toBeVisible()
  // 默认纯色仍经毛玻璃层渲染，工作台卡片保留背景模糊。
  await expect(page.locator('.app-center-page .glass-wallpaper')).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect(workspace).toHaveCSS('background-color', 'rgba(0, 0, 0, 0)')
  await expect.poll(() => workspace.locator('.detail-card').first().evaluate((el) => getComputedStyle(el).backdropFilter)).toBe('blur(12px)')
  await page.screenshot({ path: 'test-results/overview-glass.png' })
})
