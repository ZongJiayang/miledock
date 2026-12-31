import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('接口草稿提示标识格式并按关联表生成新增模板', async ({ page }) => {
  await openAppCenter(page)
  const fields = [{ name: 'quantity', type: 'INTEGER', required: true }]
  await page.route('**/clientApi/appFunction/list?**', (route) =>
    route.fulfill({ json: { code: 0, data: [] } }),
  )
  await page.route('**/clientApi/appData/**', (route) => {
    const path = new URL(route.request().url()).pathname
    const data = path.endsWith('/table/list')
      ? [{
          tableCode: 'orders',
          name: '订单',
          schemaVersion: 1,
          status: 1,
          schema: { tableCode: 'orders', fields },
          indexes: [],
        }]
      : []
    return route.fulfill({ json: { code: 0, data } })
  })
  const submissions: unknown[] = []
  await page.route('**/clientApi/appData/endpoint/save', (route) => {
    const body = route.request().postDataJSON()
    submissions.push(body)
    return route.fulfill({
      json: {
        code: 0,
        data: { ...body, draftConfig: body.config, publishedVersion: null, status: 'DRAFT' },
      },
    })
  })

  await page.locator('#appGrid').getByRole('button', { name: '知识库助手' }).click()
  const detail = page.getByRole('dialog', { name: '知识库助手' })
  await detail.getByRole('button', { name: '后端服务' }).click()
  await detail.getByRole('tab', { name: '接口配置', exact: true }).click()
  const panel = detail.getByRole('region', { name: '接口配置' })
  const code = panel.getByRole('textbox', { name: '接口标识' })
  const name = panel.getByRole('textbox', { name: '接口名称' })
  const save = panel.getByRole('button', { name: '保存草稿' })

  await name.fill('保存订单')
  await code.fill('save_orders')
  await save.click()
  await expect(panel.getByRole('alert')).toContainText('接口标识须以小写英文字母开头')
  await code.fill('saveOrders')
  await name.fill('   ')
  await save.click()
  await expect(panel.getByRole('alert')).toContainText('请输入接口名称')
  expect(submissions).toEqual([])

  await name.fill('保存订单')
  await expect(panel.getByRole('checkbox', { name: /quantity/ })).toBeChecked()
  await save.click()
  await expect(panel.getByText('草稿已保存')).toBeVisible()
  expect(submissions).toEqual([{
    centerCode: 'knowledge-hub',
    appName: '知识库助手',
    endpointCode: 'saveOrders',
    name: '保存订单',
    tableCode: 'orders',
    op: 'INSERT_MANY',
    config: { inputField: 'rows', maxRows: 50, allowFields: ['quantity'], defaults: {}, computed: {} },
  }])
})
