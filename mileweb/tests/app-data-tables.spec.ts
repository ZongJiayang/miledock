import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

const tables = [
  {
    tableCode: 'orders',
    name: '订单',
    schemaVersion: 2,
    status: 1,
    testCount: 2,
    prodCount: 0,
    schema: {
      tableCode: 'orders',
      name: '订单',
      fields: [
        { name: 'quantity', label: '数量', type: 'INTEGER', required: true, min: 1, max: 999999 },
        { name: 'unitPriceCents', label: '单价（分）', type: 'INTEGER', required: true, min: 0 },
        { name: 'totalCents', label: '金额（分）', type: 'INTEGER' },
        { name: 'status', label: '状态', type: 'STRING', required: true, defaultValue: 'NEW', enumValues: ['NEW', 'DONE'] },
        { name: 'note', label: '备注', type: 'STRING', maxLength: 500 },
      ],
      indexes: [
        { code: 'byStatus', field: 'status', type: 'TEXT' },
        { code: 'byTotal', field: 'totalCents', type: 'NUMBER' },
      ],
    },
    indexes: [
      { code: 'byStatus', field: 'status', type: 'TEXT' },
      { code: 'byTotal', field: 'totalCents', type: 'NUMBER' },
    ],
  },
  {
    tableCode: 'customers',
    name: '客户',
    schemaVersion: 1,
    status: 1,
    testCount: 0,
    prodCount: 1,
    schema: {
      tableCode: 'customers',
      name: '客户',
      fields: [
        { name: 'name', label: '姓名', type: 'STRING', required: true },
        { name: 'email', label: '邮箱', type: 'STRING' },
      ],
      indexes: [],
    },
    indexes: [],
  },
]

type PreviewRecord = {
  id: string
  data: Record<string, unknown>
  createTime: string
  updateTime: string
}

test('数据表左右布局：目录选表与右侧字段/数据/Schema 页签', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await openAppCenter(page)

  const records: Record<string, PreviewRecord[]> = {
    'orders:TEST': [
      {
        id: 'rec-1',
        data: { quantity: 2, unitPriceCents: 500, totalCents: 1000, status: 'NEW', note: '第一条' },
        createTime: '2026-12-31T10:00:00+08:00',
        updateTime: '2026-12-31T10:00:00+08:00',
      },
      {
        id: 'rec-2',
        data: { quantity: 1, unitPriceCents: 300, totalCents: 300, status: 'DONE', note: '第二条' },
        createTime: '2026-12-31T11:00:00+08:00',
        updateTime: '2026-12-31T11:00:00+08:00',
      },
    ],
    'orders:PROD': [],
    'customers:TEST': [],
    'customers:PROD': [
      {
        id: 'cus-1',
        data: { name: '张三', email: 'zhangsan@example.com' },
        createTime: '2026-12-30T10:00:00+08:00',
        updateTime: '2026-12-30T10:00:00+08:00',
      },
    ],
  }
  let sequence = 3
  let previewDelayMs = 0

  await page.route('**/clientApi/appData/**', async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname
    if (path.endsWith('/table/list')) {
      return route.fulfill({ json: { code: 0, data: tables } })
    }
    if (path.endsWith('/table/get')) {
      const table = tables.find((item) => item.tableCode === url.searchParams.get('tableCode'))
      return route.fulfill({ json: { code: 0, data: table } })
    }
    if (path.endsWith('/record/preview')) {
      if (previewDelayMs) await new Promise((resolve) => setTimeout(resolve, previewDelayMs))
      const tableCode = url.searchParams.get('tableCode') ?? ''
      const env = url.searchParams.get('env') ?? 'TEST'
      const pageNumber = Number(url.searchParams.get('page') ?? 1)
      const pageSize = Number(url.searchParams.get('pageSize') ?? 20)
      const all = records[`${tableCode}:${env}`] ?? []
      const list = all.slice((pageNumber - 1) * pageSize, pageNumber * pageSize)
      return route.fulfill({
        json: { code: 0, data: { list, total: all.length, page: pageNumber, pageSize } },
      })
    }
    if (path.endsWith('/record/create')) {
      const body = route.request().postDataJSON() as { tableCode: string; env: string; data: Record<string, unknown> }
      const record: PreviewRecord = {
        id: `rec-${sequence++}`,
        data: body.data,
        createTime: '2026-12-31T12:00:00+08:00',
        updateTime: '2026-12-31T12:00:00+08:00',
      }
      const key = `${body.tableCode}:${body.env}`
      records[key] = [...(records[key] ?? []), record]
      return route.fulfill({ json: { code: 0, data: { id: record.id } } })
    }
    return route.fulfill({ json: { code: 0, data: [] } })
  })

  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const workspace = page.locator('.app-workspace')
  await workspace.getByRole('link', { name: '数据表', exact: true }).click()
  await expect(workspace.getByRole('link', { name: '数据预览', exact: true })).toHaveCount(0)

  const panel = workspace.getByRole('region', { name: '数据表' })
  const catalog = panel.getByRole('complementary', { name: '数据表目录' })
  const detail = panel.locator('.table-detail')
  await expect(catalog.getByRole('heading', { name: /虚拟数据表/ })).toBeVisible()
  await expect(panel.getByRole('heading', { name: '订单' })).toBeVisible()

  // 左侧目录在右侧详情之前且不撑满整行。
  const catalogBox = await catalog.boundingBox()
  const detailBox = await detail.boundingBox()
  expect(catalogBox).not.toBeNull()
  expect(detailBox).not.toBeNull()
  expect(catalogBox!.x).toBeLessThan(detailBox!.x)
  expect(catalogBox!.width).toBeLessThanOrEqual(320)
  expect(catalogBox!.x).toBeCloseTo(detailBox!.x - catalogBox!.width - 16, 0)

  // 目录项展示表名、标识、字段数与两环境记录数，并可搜索。
  await expect(catalog.getByRole('button', { name: /订单.*orders/ })).toContainText('5 字段')
  await expect(catalog.getByRole('button', { name: /订单.*orders/ })).toContainText('TEST 2')
  const search = catalog.getByRole('searchbox', { name: '搜索数据表' })
  await search.fill('customers')
  await expect(catalog.locator('.table-link')).toHaveCount(1)
  await search.fill('')

  // 默认落在「字段」页签：字段表 + 索引。
  await expect(panel.getByRole('button', { name: '字段', exact: true })).toHaveAttribute('aria-pressed', 'true')
  await expect(panel.getByText('quantity')).toBeVisible()
  await expect(panel.getByText('枚举 NEW / DONE')).toBeVisible()
  await expect(panel.getByText(/byStatus/)).toBeVisible()

  // 「数据」页签承载原数据预览：分页计数、记录与新增。
  // 切页签加载期间只显示页签栏右侧浮层，不插入文档流，页签栏与标题位置保持不变。
  const fieldsTabBox = await panel.getByRole('button', { name: '字段', exact: true }).boundingBox()
  previewDelayMs = 700
  await panel.getByRole('button', { name: '数据', exact: true }).click()
  const busyPill = panel.locator('.busy-pill')
  await expect(busyPill).toBeVisible()
  expect(await panel.locator('.detail-feedback')).toHaveCount(0)
  const fieldsTabBoxWhileBusy = await panel.getByRole('button', { name: '字段', exact: true }).boundingBox()
  expect(fieldsTabBoxWhileBusy?.y).toBeCloseTo(fieldsTabBox!.y, 0)
  previewDelayMs = 0
  await expect(panel.getByRole('button', { name: '数据', exact: true })).toHaveAttribute('aria-pressed', 'true')
  await expect(panel.getByText(/共 2 条记录/)).toBeVisible()
  await expect(panel.getByText('第一条')).toBeVisible()

  await panel.getByRole('button', { name: '新增记录' }).click()
  await panel.getByLabel(/数量/).fill('3')
  await panel.getByLabel(/单价/).fill('100')
  await panel.getByLabel(/金额/).fill('300')
  await panel.getByLabel(/状态/).selectOption('DONE')
  await panel.getByLabel(/备注/).fill('第三条')
  await panel.getByRole('button', { name: '确认新增' }).click()
  await expect(panel.getByText(/已新增记录/)).toBeVisible()
  await expect(panel.getByText(/共 3 条记录/)).toBeVisible()
  await expect(panel.getByText('第三条')).toBeVisible()

  // 「Schema」页签保留 JSON 编辑与导入入口。
  await panel.getByRole('button', { name: 'Schema', exact: true }).click()
  await expect(panel.getByRole('button', { name: 'Schema', exact: true })).toHaveAttribute('aria-pressed', 'true')
  const schemaBox = panel.getByRole('textbox').first()
  await expect(schemaBox).toHaveValue(/"tableCode": "orders"/)
  await expect(panel.getByRole('button', { name: '导入 / 更新 Schema' })).toBeVisible()

  // 左侧切换表后，右侧表头与字段同步更新且不串数据。
  await catalog.getByRole('button', { name: /客户.*customers/ }).click()
  await expect(panel.getByRole('heading', { name: '客户' })).toBeVisible()
  await panel.getByRole('button', { name: '字段', exact: true }).click()
  await expect(panel.getByText('email')).toBeVisible()
  await expect(panel.getByText('quantity')).toBeHidden()

  // 旧「数据预览」地址直接落到数据表。
  await page.goto('/#/appcenter/apps/knowledge-hub?section=preview')
  // 旧预览地址落到数据表，且不再渲染分区大标题。
  await expect(workspace.locator('.workspace-page-heading')).toHaveCount(0)
  await expect(workspace.getByRole('region', { name: '数据表' })).toBeVisible()

  // 窄屏时目录上下堆叠且不出现横向溢出。
  await page.setViewportSize({ width: 390, height: 700 })
  const narrowCatalog = await catalog.boundingBox()
  const narrowDetail = await detail.boundingBox()
  expect(narrowCatalog).not.toBeNull()
  expect(narrowDetail).not.toBeNull()
  expect(narrowCatalog!.y + narrowCatalog!.height).toBeLessThanOrEqual(narrowDetail!.y + 1)
  expect(await workspace.locator('main').evaluate((el) => el.scrollWidth - el.clientWidth)).toBe(0)
})
