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

test('登录后返回个人资料，保存昵称和头像并切换访客视角', async ({ page }) => {
  const account = await stubAuth(page)
  await page.goto('/#/profile')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await expect(login.getByRole('tab', { name: '账密登录' })).toHaveAttribute(
    'aria-selected',
    'true',
  )
  // 密码错误由后端返回业务码与提示，弹窗原样展示。
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill('wrong-password-1')
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await expect(login.getByRole('alert')).toContainText('账号或密码错误')
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await expect(page).toHaveURL(/#\/profile$/)
  await expect(page.getByRole('status')).toContainText('欢迎回来')

  const nickname = page.getByLabel('昵称')
  await nickname.fill('未保存昵称')
  await expect(page.getByRole('heading', { name: '未保存昵称' })).toBeVisible()
  await page.getByRole('button', { name: '取消修改' }).click()
  await expect(nickname).toHaveValue('米乐')
  await nickname.fill('小满')
  await page.getByLabel('作品主页标识').fill('xiaoman')
  await page.getByLabel('个人简介').fill('我的常用工具')

  // 用本页封面的截图作为上传样本，验证实际解码、居中裁剪与本地持久化。
  const image = await page.locator('.canvasCover').screenshot()
  await page
    .getByLabel('选择头像')
    .setInputFiles({ name: 'avatar.png', mimeType: 'image/png', buffer: image })
  await expect(page.getByRole('img', { name: '头像' }).first()).toHaveAttribute(
    'src',
    /^data:image\/jpeg;base64,/,
  )
  await page.getByRole('button', { name: '保存修改' }).click()
  await expect(page.getByRole('status')).toContainText('个人资料已保存')
  await page.reload()
  await expect(nickname).toHaveValue('小满')
  await page.getByRole('button', { name: '查看作品主页' }).click()
  await expect(page.getByRole('heading', { name: /小满.*@xiaoman/ })).toBeVisible()
  await expect(page.getByText('我的常用工具')).toBeVisible()
  await expect(page.getByRole('main').getByAltText('头像')).toHaveJSProperty('naturalWidth', 240)
  await page.getByRole('button', { name: '访客视角', exact: true }).click()
  await expect(page.getByText('访客预览')).toBeVisible()
  await expect(page.getByRole('button', { name: '编辑资料' })).toHaveCount(0)
  await expect(page.getByRole('article')).toHaveCount(2)
  await page.getByRole('button', { name: '退出访客视角' }).click()
  await page.getByRole('button', { name: '编辑资料' }).click()
  await page.getByRole('button', { name: '退出登录' }).click()
  await page.getByRole('dialog').getByRole('button', { name: '退出登录' }).click()
  await expect(page).toHaveURL(/#\/home$/)
  await page.goto('/#/profile')
  await expect(login).toBeVisible()
})

test('取消受保护页面的登录后，后续登录保留当前页', async ({ page }) => {
  const account = await stubAuth(page)
  await page.goto('/#/profile')
  await page.getByRole('button', { name: '暂不登录，继续浏览' }).click()
  await page.goto('/#/history')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await loginWith(page, account)
  await expect(page.getByRole('button', { name: '个人菜单' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '使用记录', exact: true, level: 1 })).toBeVisible()
  await expect(page).toHaveURL(/#\/history$/)
})

test('支持游客登录，游客访问个人信息时提示切换账密登录', async ({ page }) => {
  const account = await stubAuth(page)
  await page.goto('/#/history')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByRole('tab', { name: '游客登录' }).click()
  await expect(login.getByRole('tabpanel', { name: '游客登录' })).toBeVisible()
  await login.getByRole('button', { name: '以游客身份登录' }).click()
  await expect(page.getByRole('status')).toContainText('已以游客身份登录')
  await expect(page.getByRole('button', { name: '个人菜单' })).toBeVisible()

  await page.getByRole('button', { name: '个人菜单' }).click()
  await expect(page.getByText('游客模式 · 本次会话')).toBeVisible()
  await expect(page.getByRole('button', { name: '切换账密登录' })).toBeVisible()
  await page.keyboard.press('Escape')

  await page.goto('/#/profile')
  await expect(login).toBeVisible()
  await expect(page).toHaveURL(/#\/home$/)
  await loginWith(page, account)
  await expect(page).toHaveURL(/#\/profile$/)
  await expect(page.getByRole('heading', { name: '个人信息' })).toBeVisible()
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
