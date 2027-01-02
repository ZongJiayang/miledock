import { expect, test } from '@playwright/test'
import { stubAuth } from './auth-fixture'

async function loginWith(
  page: import('@playwright/test').Page,
  account: { username: string; password: string },
) {
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
}

test('取消受保护页面的登录后，后续登录保留当前页', async ({ page }) => {
  const account = await stubAuth(page)
  await page.goto('/#/systemUsers')
  await page.getByRole('button', { name: '暂不登录，继续浏览' }).click()
  await page.goto('/#/history')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await loginWith(page, account)
  await expect(page.getByRole('button', { name: '个人菜单' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '使用记录', exact: true, level: 1 })).toBeVisible()
  await expect(page).toHaveURL(/#\/history$/)
})


test('恢复登录时续签临近到期的令牌，退出使用轮换后的令牌', async ({ page }) => {
  const account = await stubAuth(page)
  await page.goto('/#/history')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await loginWith(page, account)
  const menu = page.getByRole('button', { name: '个人菜单' })
  await expect(menu).toBeVisible()
  expect(await page.evaluate(() => sessionStorage.getItem('miledock.web.token'))).toBe(
    account.token,
  )

  // 只缩短浏览器中记录的剩余有效期，模拟访问令牌仍有效但接近超时。
  await page.evaluate(() => {
    const key = 'miledock.web.renewal'
    const renewal = JSON.parse(sessionStorage.getItem(key)!)
    renewal.accessExpiresAt = Date.now() + 10_000
    sessionStorage.setItem(key, JSON.stringify(renewal))
  })
  const refresh = page.waitForResponse('**/clientApi/auth/refresh')
  await page.reload()
  await refresh
  await expect
    .poll(() => page.evaluate(() => sessionStorage.getItem('miledock.web.token')))
    .toBe(account.nextToken)
  await expect(menu).toBeVisible()

  await menu.click()
  await page.getByRole('button', { name: '退出登录' }).click()
  const logout = page.waitForResponse('**/clientApi/auth/logout')
  await page.getByRole('dialog').getByRole('button', { name: '退出登录' }).click()
  await logout
  await expect(page.getByRole('button', { name: '登录', exact: true })).toBeVisible()
  expect(await page.evaluate(() => sessionStorage.getItem('miledock.web.renewal'))).toBeNull()
})


test('清空使用记录后从备份恢复，取消或导入无效文件不会覆盖现有数据', async ({ page }) => {
  await page.goto('/#/space')
  await page.getByRole('article', { name: /JSON 格式化/ }).click()
  await page.mouse.move(60, 3)
  await page.getByRole('button', { name: '关闭', exact: true }).click()
  await page.goto('/#/history')
  const row = page.getByRole('row', { name: /JSON 格式化/ })
  await row.getByRole('button', { name: '打开工具' }).click()
  await page.mouse.move(60, 3)
  await page.getByRole('button', { name: '关闭', exact: true }).click()
  await expect(row.getByRole('cell', { name: '2', exact: true })).toBeVisible()

  await page.goto('/#/data')
  const download = page.waitForEvent('download')
  await page.getByRole('button', { name: /导出全部数据/ }).click()
  const file = await (await download).path()
  await page.goto('/#/history')
  await page.getByRole('button', { name: '清空记录' }).click()
  await page.getByRole('dialog').getByRole('button', { name: '清空', exact: true }).click()
  await expect(page.getByText('还没有使用记录。')).toBeVisible()

  const picker = page.getByLabel('选择备份文件')
  await page.goto('/#/data')
  await picker.setInputFiles({
    name: 'bad.json',
    mimeType: 'application/json',
    buffer: Buffer.from('{}'),
  })
  await expect(page.getByRole('alert')).toContainText('备份')
  await picker.setInputFiles(file)
  await page.getByRole('button', { name: '取消', exact: true }).click()
  await page.goto('/#/history')
  await expect(page.getByText('还没有使用记录。')).toBeVisible()

  await page.goto('/#/data')
  await picker.setInputFiles(file)
  await page.getByRole('button', { name: '确认恢复' }).click()
  await expect(page.getByRole('status')).toContainText('备份恢复完成')
  await page.reload()
  await expect(page.getByRole('heading', { name: '数据与备份' })).toBeVisible()
  await page.goto('/#/history')
  await expect(row.getByRole('cell', { name: '2', exact: true })).toBeVisible()
})
