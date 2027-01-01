import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('接口草稿提示标识格式并按关联表生成新增模板', async ({ page }) => {
  await openAppCenter(page)
  const fields = [{ name: 'quantity', type: 'INTEGER', required: true }]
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

  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const detail = page.locator('.app-workspace')
  await detail.getByRole('link', { name: '接口配置', exact: true }).click()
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

test('接口目录按表分组且可搜索，切换配置与调试保留草稿', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await openAppCenter(page)
  const tables = [
    { tableCode: 'orders', name: '订单', schema: { fields: [{ name: 'quantity', type: 'INTEGER' }] }, indexes: [] },
    { tableCode: 'customers', name: '客户', schema: { fields: [{ name: 'quantity', type: 'INTEGER' }] }, indexes: [] },
  ]
  const endpoints = tables.flatMap(({ tableCode, name }) =>
    Array.from({ length: 9 }, (_, index) => ({
      tableCode, endpointCode: tableCode + index, name: name + '查询 ' + (index + 1),
      op: 'FIND', draftConfig: { select: ['quantity'], defaultPageSize: 20 },
      publishedVersion: index === 0 ? 1 : null, status: index === 0 ? 'PUBLISHED' : 'DRAFT',
    })),
  )
  await page.route('**/clientApi/appData/**', (route) => {
    const url = new URL(route.request().url())
    const data = url.pathname.endsWith('/table/list') ? tables
      : url.pathname.endsWith('/endpoint/list') ? endpoints
      : url.pathname.endsWith('/endpoint/get') ? endpoints.find((entry) => entry.endpointCode === url.searchParams.get('endpointCode'))
      : []
    return route.fulfill({ json: { code: 0, data } })
  })
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const workspace = page.locator('.app-workspace')
  await workspace.getByRole('link', { name: '接口配置' }).click()
  const catalog = workspace.getByRole('complementary', { name: '接口目录' })
  const panel = workspace.getByRole('region', { name: '接口配置' })
  await expect(catalog.getByRole('heading', { name: '订单', exact: true })).toBeVisible()
  await expect(catalog.getByRole('heading', { name: '客户', exact: true })).toBeVisible()
  expect(await catalog.locator('.catalog-list').evaluate((element) => element.scrollHeight > element.clientHeight)).toBe(true)

  const search = catalog.getByRole('searchbox', { name: '搜索接口' })
  await search.fill('customers8')
  await expect(catalog.locator('.endpoint-link')).toHaveCount(1)
  await catalog.getByRole('button', { name: /客户查询 9/ }).click()
  await expect(panel.getByRole('heading', { name: '客户查询 9' })).toBeVisible()
  await panel.getByRole('textbox', { name: '接口名称' }).fill('客户查询草稿')
  await panel.getByRole('button', { name: '接口调试' }).click()
  await expect(panel.getByRole('button', { name: '测试运行' })).toBeDisabled()
  await panel.getByRole('button', { name: '草稿配置' }).click()
  await expect(panel.getByRole('textbox', { name: '接口名称' })).toHaveValue('客户查询草稿')

  page.once('dialog', (dialog) => dialog.dismiss())
  await workspace.getByRole('link', { name: '数据表', exact: true }).click()
  await expect(page).toHaveURL(/section=endpoints$/)
  await expect(panel.getByRole('textbox', { name: '接口名称' })).toHaveValue('客户查询草稿')

  await page.setViewportSize({ width: 390, height: 700 })
  expect(await workspace.locator('main').evaluate((element) => element.scrollWidth - element.clientWidth)).toBe(0)
})


test('接口总开关可暂停与一键启用', async ({ page }) => {
  await openAppCenter(page)
  const tables = [{ tableCode: 'orders', name: '订单', schema: { fields: [{ name: 'quantity', type: 'INTEGER' }] }, indexes: [] }]
  const endpoints = [
    { tableCode: 'orders', endpointCode: 'listOrders', name: '订单列表', op: 'FIND', draftConfig: { select: ['quantity'] }, publishedVersion: 1, status: 'PUBLISHED' },
    { tableCode: 'orders', endpointCode: 'saveOrders', name: '保存订单', op: 'INSERT_MANY', draftConfig: {}, publishedVersion: null, status: 'DRAFT' },
  ]
  let enabled = false
  let enableAllCalls = 0
  let toggleCalls: unknown[] = []
  await page.route('**/clientApi/appData/endpoint/state?**', (route) => route.fulfill({
    json: { code: 0, data: { endpointsEnabled: enabled, publishedCount: 1, draftCount: 1, disabledCount: 0, totalCount: 2, publishedNow: 0 } },
  }))
  await page.route('**/clientApi/appData/endpoint/toggleAll', (route) => {
    toggleCalls.push(route.request().postDataJSON())
    enabled = true
    return route.fulfill({ json: { code: 0, data: { endpointsEnabled: true, publishedCount: 1, draftCount: 1, disabledCount: 0, totalCount: 2, publishedNow: 0 } } })
  })
  await page.route('**/clientApi/appData/endpoint/enableAll', (route) => {
    enableAllCalls++
    enabled = true
    return route.fulfill({ json: { code: 0, data: { endpointsEnabled: true, publishedCount: 2, draftCount: 0, disabledCount: 0, totalCount: 2, publishedNow: 1 } } })
  })
  await page.route('**/clientApi/appData/**', (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname
    if (path.endsWith('/endpoint/toggleAll')) { toggleCalls.push(route.request().postDataJSON()); enabled = true; return route.fulfill({ json: { code: 0, data: { endpointsEnabled: true, publishedCount: 1, draftCount: 1, disabledCount: 0, totalCount: 2, publishedNow: 0 } } }) }
    if (path.endsWith('/endpoint/enableAll')) { enableAllCalls++; enabled = true; return route.fulfill({ json: { code: 0, data: { endpointsEnabled: true, publishedCount: 2, draftCount: 0, disabledCount: 0, totalCount: 2, publishedNow: 1 } } }) }
    if (path.endsWith('/endpoint/state')) return route.fulfill({ json: { code: 0, data: { endpointsEnabled: enabled, publishedCount: 1, draftCount: 1, disabledCount: 0, totalCount: 2, publishedNow: 0 } } })
    const data = path.endsWith('/table/list') ? tables
      : path.endsWith('/endpoint/list') ? endpoints
      : path.endsWith('/endpoint/get') ? endpoints.find((e) => e.endpointCode === url.searchParams.get('endpointCode'))
      : path.endsWith('/endpoint/versions') ? []
      : []
    return route.fulfill({ json: { code: 0, data } })
  })
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const workspace = page.locator('.app-workspace')
  await workspace.getByRole('link', { name: '接口配置', exact: true }).click()
  const panel = workspace.getByRole('region', { name: '接口配置' })
  await expect(workspace.getByText('接口调用总开关')).toBeVisible()
  await expect(workspace.getByRole('switch', { name: '启用全部接口调用' })).toBeVisible()
  await workspace.getByRole('switch', { name: '启用全部接口调用' }).click()
  await expect(workspace.getByText('接口调用已全局启用')).toBeVisible()
  expect(toggleCalls).toEqual([{ centerCode: 'knowledge-hub', enabled: true }])
  page.once('dialog', (dialog) => dialog.accept())
  await workspace.getByRole('button', { name: /一键发布待发布草稿并启用/ }).click()
  await expect(workspace.getByText(/已发布 1 个草稿/)).toBeVisible()
  expect(enableAllCalls).toBe(1)
})
