import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'
import { appDataImportExample } from '../src/modules/appcenter/data/appDataImportRules'

test('从 AI 连接查看规则并导入数据表和接口草稿', async ({ page }) => {
  await openAppCenter(page)
  await page.route('**/clientApi/appData/table/list?**', (route) => route.fulfill({
    json: {
      code: 0,
      data: [{ tableCode: 'inventory', status: 1, schema: { fields: [] }, indexes: [] }],
    },
  }))
  await page.route('**/clientApi/appData/endpoint/list?**', (route) => route.fulfill({
    json: { code: 0, data: [] },
  }))
  await page.route('**/clientApi/appData/endpoint/state?**', (route) => route.fulfill({
    json: { code: 0, data: { endpointsEnabled: false, publishedCount: 0, draftCount: 0, disabledCount: 0, totalCount: 0, publishedNow: 0 } },
  }))
  const submissions: unknown[] = []
  await page.route('**/clientApi/appData/bundle/import', (route) => {
    submissions.push(route.request().postDataJSON())
    return route.fulfill({
      json: submissions.length === 1
        ? { code: 400, msg: '接口引用的数据表不可用' }
        : { code: 0, data: { tableCodes: ['orders'], endpointCodes: ['saveOrders', 'listOrders'] } },
    })
  })

  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const detail = page.locator('.app-workspace')
  await detail.getByRole('link', { name: 'AI 连接' }).click()
  const panel = detail.getByRole('region', { name: '用 AI 生成数据配置' })
  await panel.getByRole('button', { name: '查看生成规则' }).click()
  await expect(panel.locator('pre.import-rules:not(.frontend-code)')).toContainText('inventory')
  await expect(panel.getByText(/本页不调用任何 AI/)).toBeVisible()
  await expect(panel.getByText(/当前应用已有 1 张表/)).toBeVisible()

  const editor = panel.getByLabel('AI 生成的配置 JSON')
  const submit = panel.getByRole('button', { name: '导入数据表和接口草稿' })
  await expect(submit).toBeDisabled()
  await editor.fill('{ 不是合法 JSON')
  await expect(panel.getByText(/JSON 解析失败/)).toBeVisible()
  await expect(submit).toBeDisabled()
  await panel.getByRole('button', { name: '清空重粘贴' }).click()
  await expect(editor).toHaveValue('')
  await panel.getByRole('button', { name: '填入 JSON 示例看效果' }).click()
  await expect(editor).toHaveValue(JSON.stringify(appDataImportExample, null, 2))
  await expect(panel.getByText(/将新建 1 张数据表、生成 2 个接口草稿/)).toBeVisible()
  await expect(submit).toBeEnabled()

  // 保留大整数的原始字面量，服务端收到的是去掉代码块围栏后的 JSON 原文。
  const config = JSON.stringify(appDataImportExample, null, 2).replace('"min": 1', '"min": 999999999999999999')
  const fenced = ['```json', config, '```'].join('\n')
  await editor.fill(fenced)
  await submit.click()
  await expect(panel.getByRole('alert')).toHaveText('接口引用的数据表不可用')
  await expect(editor).toHaveValue(fenced)
  await submit.click()
  await expect(panel.getByText(/数据表 1 张，接口草稿 2 个/)).toBeVisible()
  await expect(panel.getByRole('link', { name: /去发布接口草稿/ })).toBeVisible()
  expect(submissions).toEqual(Array(2).fill({
    centerCode: 'knowledge-hub', appName: '知识库助手', bundleJson: config,
  }))
})


test('提供给前端页面页签可复制沙箱与本地代码并真实调用', async ({ page }) => {
  await openAppCenter(page)
  await page.route('**/clientApi/appData/table/list?**', (route) => route.fulfill({
    json: { code: 0, data: [{ tableCode: 'orders', status: 1, schema: { fields: [{ name: 'quantity', type: 'INTEGER' }] }, indexes: [] }] },
  }))
  await page.route('**/clientApi/appData/endpoint/state?**', (route) => route.fulfill({
    json: { code: 0, data: { endpointsEnabled: true, publishedCount: 1, draftCount: 0, disabledCount: 0, totalCount: 1, publishedNow: 0 } },
  }))
  await page.route('**/clientApi/appData/endpoint/list?**', (route) => route.fulfill({
    json: { code: 0, data: [{ endpointCode: 'listOrders', name: '订单列表', tableCode: 'orders', op: 'FIND', draftConfig: {}, publishedVersion: 1, status: 'PUBLISHED' }] },
  }))
  const invokes: unknown[] = []
  await page.route('**/clientApi/appData/invoke', (route) => {
    invokes.push(route.request().postDataJSON())
    return route.fulfill({ json: { code: 0, data: { list: [{ id: '1' }], total: 1 } } })
  })
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const detail = page.locator('.app-workspace')
  await detail.getByRole('link', { name: 'AI 连接' }).click()
  const panel = detail.getByRole('region', { name: '用 AI 生成数据配置' })
  await panel.getByRole('tab', { name: /提供给前端页面/ }).click()
  await expect(panel.getByText(/当前有 1 个已发布接口/)).toBeVisible()
  await expect(panel.locator('.frontend-code')).toContainText("window.MileDock.invoke('listOrders'")
  await panel.getByRole('button', { name: '本地开发 HTML' }).click()
  await expect(panel.locator('.frontend-code')).toContainText('/clientApi/appData/invoke')
  await expect(panel.locator('.frontend-code')).toContainText('knowledge-hub')
  await panel.getByRole('button', { name: /调用已发布接口验证/ }).click()
  await expect(panel.getByText(/"total": 1/)).toBeVisible()
  expect(invokes).toEqual([{ appCode: 'knowledge-hub', endpointCode: 'listOrders', data: { page: 1, pageSize: 20 } }])
})

test('提供给前端页面可一键复制与导出已发布接口文档', async ({ page }) => {
  await openAppCenter(page)
  await page.context().grantPermissions(['clipboard-read', 'clipboard-write'], { origin: new URL(page.url()).origin })
  await page.route('**/clientApi/appData/table/list?**', (route) => route.fulfill({
    json: {
      code: 0,
      data: [{
        tableCode: 'orders', name: '订单', status: 1,
        schema: {
          fields: [
            { name: 'quantity', type: 'INTEGER', label: '数量', required: true, min: 1 },
            { name: 'note', type: 'STRING', label: '备注', maxLength: 200 },
          ],
          indexes: [{ code: 'byQuantity', field: 'quantity', type: 'NUMBER' }],
        },
        indexes: [{ code: 'byQuantity', field: 'quantity', type: 'NUMBER' }],
      }],
    },
  }))
  await page.route('**/clientApi/appData/endpoint/state?**', (route) => route.fulfill({
    json: { code: 0, data: { endpointsEnabled: true, publishedCount: 1, draftCount: 1, disabledCount: 0, totalCount: 2, publishedNow: 0 } },
  }))
  await page.route('**/clientApi/appData/endpoint/list?**', (route) => route.fulfill({
    json: {
      code: 0,
      data: [
        {
          endpointCode: 'listOrders', name: '订单列表', tableCode: 'orders', op: 'FIND',
          draftConfig: { select: ['note'], filters: [], defaultPageSize: 5, maxPageSize: 100, sort: 'ID_ASC' },
          publishedVersion: 1, status: 'PUBLISHED',
        },
        {
          endpointCode: 'saveDraft', name: '未发布草稿', tableCode: 'orders', op: 'INSERT_MANY',
          draftConfig: {}, publishedVersion: null, status: 'DRAFT',
        },
      ],
    },
  }))
  // 文档应使用已发布快照（select 含 quantity、过滤 quantityGte），不能误用当前草稿。
  await page.route('**/clientApi/appData/endpoint/versions?**', (route) => route.fulfill({
    json: {
      code: 0,
      data: [{
        version: 1, schemaVersion: 1,
        config: {
          op: 'FIND', tableId: 9,
          config: {
            select: ['quantity', 'note'],
            filters: [{ param: 'quantityGte', index: 'byQuantity', operator: 'GTE', required: false }],
            defaultPageSize: 20, maxPageSize: 100, sort: 'ID_DESC',
          },
        },
        publishBy: 1, publishTime: '2026-12-31T10:00:00Z',
      }],
    },
  }))
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const detail = page.locator('.app-workspace')
  await detail.getByRole('link', { name: 'AI 连接' }).click()
  const panel = detail.getByRole('region', { name: '用 AI 生成数据配置' })
  await panel.getByRole('tab', { name: /提供给前端页面/ }).click()
  await expect(panel.getByText(/当前有 1 个已发布接口/)).toBeVisible()

  await panel.getByRole('button', { name: '复制接口文档' }).click()
  await expect(panel.getByText(/接口文档已复制，共 1 个已发布接口/)).toBeVisible()
  await expect(panel.locator('.doc-preview-text')).toContainText('# 知识库助手 接口文档')
  await expect(panel.locator('.doc-preview-text')).toContainText('`quantityGte`')
  await expect(panel.locator('.doc-preview-text')).toContainText('未包含的接口')

  const clipboard = await page.evaluate(() => navigator.clipboard.readText())
  expect(clipboard).toContain('# 知识库助手 接口文档')
  expect(clipboard).toContain("window.MileDock.invoke('listOrders'")
  expect(clipboard).toContain('quantityGte')
  expect(clipboard).toContain('saveDraft')
  expect(clipboard).not.toContain('saveDraft`）· 批量新增')

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    panel.getByRole('button', { name: '导出文档' }).click(),
  ])
  expect(download.suggestedFilename()).toContain('接口文档.md')
  const stream = await download.createReadStream()
  const chunks: Buffer[] = []
  for await (const chunk of stream) chunks.push(chunk as Buffer)
  const exported = Buffer.concat(chunks).toString('utf-8')
  expect(exported).toContain('# 知识库助手 接口文档')
  expect(exported).toContain('quantityGte')
  await expect(panel.getByText(/接口文档已导出为/)).toBeVisible()
})
