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
  const submissions: unknown[] = []
  await page.route('**/clientApi/appData/bundle/import', (route) => {
    submissions.push(route.request().postDataJSON())
    return route.fulfill({
      json: submissions.length === 1
        ? { code: 400, msg: '接口引用的数据表不可用' }
        : { code: 0, data: { tableCodes: ['orders'], endpointCodes: ['saveOrders', 'listOrders'] } },
    })
  })

  await page.locator('#appGrid').getByRole('button', { name: '知识库助手' }).click()
  const detail = page.getByRole('dialog', { name: '知识库助手' })
  await detail.locator('.drawer-tabs').getByRole('button', { name: 'AI 连接' }).click()
  const panel = detail.getByRole('region', { name: '用 AI 生成数据配置' })
  await panel.getByText('查看生成规则').click()
  await expect(panel.locator('pre')).toContainText('inventory')

  const editor = panel.getByLabel('AI 生成的配置 JSON')
  const submit = panel.getByRole('button', { name: '导入数据表和接口草稿' })
  await panel.getByRole('button', { name: '填入 JSON 示例' }).click()
  await expect(editor).toHaveValue(JSON.stringify(appDataImportExample, null, 2))

  // 保留大整数的原始字面量，服务端收到的是去掉代码块围栏后的 JSON 原文。
  const config = JSON.stringify(appDataImportExample, null, 2).replace('"min": 1', '"min": 999999999999999999')
  const fenced = ['```json', config, '```'].join('\n')
  await editor.fill(fenced)
  await submit.click()
  await expect(panel.getByRole('alert')).toHaveText('接口引用的数据表不可用')
  await expect(editor).toHaveValue(fenced)
  await submit.click()
  await expect(panel.getByRole('status')).toContainText('数据表 1 张，接口草稿 2 个')
  expect(submissions).toEqual(Array(2).fill({
    centerCode: 'knowledge-hub', appName: '知识库助手', bundleJson: config,
  }))
})
