import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('从我的空间进入工作台时复用进行中的网页文件列表请求', async ({ page }) => {
  await openAppCenter(page)
  let finishList!: () => void
  const waitForList = new Promise<void>((resolve) => { finishList = resolve })
  let listRequests = 0
  await page.route('**/clientApi/htmlApp/list', async (route) => {
    listRequests++
    await waitForList
    await route.fulfill({ json: { code: 0, data: [] } })
  })
  for (const path of ['table/list', 'endpoint/list']) {
    await page.route('**/clientApi/appData/' + path + '?**', (route) =>
      route.fulfill({ json: { code: 0, data: [] } }),
    )
  }

  try {
    await page.locator('.brand-home').click()
    await expect.poll(() => listRequests).toBe(1)
    await page.locator('.dock').getByRole('button', { name: '我的应用' }).click()
    await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
    await page.getByRole('navigation', { name: '应用功能' }).getByRole('link', { name: '资料与文件' }).click()
    await expect(page.getByText('正在加载文件…')).toBeVisible()
    finishList()
    await expect(page.getByRole('button', { name: '上传 HTML 或 ZIP' })).toBeVisible()
    expect(listRequests).toBe(1)
  } finally {
    finishList()
  }
})
