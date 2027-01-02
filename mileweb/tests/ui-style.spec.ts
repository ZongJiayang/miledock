import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('登录、桌面文件夹和应用创建共用弹窗圆角、遮罩和操作色', async ({ page }) => {
  await page.goto('/')
  await page.locator('.desktop-top').getByRole('button', { name: '登录' }).click()
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  const confirm = login.getByRole('button', { name: '账密登录', exact: true })
  await expect(confirm).toHaveCSS('background-color', 'rgb(45, 107, 85)')
  const surface = page.locator('dialog[open]')
  const backdrop = () => surface.evaluate((el) => getComputedStyle(el, '::backdrop').backgroundColor)
  const loginBackdrop = await backdrop()
  await expect(login).toHaveCSS('border-top-left-radius', '16px')
  await login.getByRole('button', { name: '关闭登录' }).click()

  await page.getByRole('button', { name: '新建文件夹' }).click()
  const folder = page.getByRole('dialog', { name: '新建桌面文件夹' })
  await expect(folder).toHaveCSS('border-top-left-radius', '16px')
  expect(await backdrop()).toBe(loginBackdrop)
  const save = folder.getByRole('button', { name: '保存' })
  await expect(save).toBeDisabled()
  await folder.getByLabel('文件夹名称').fill('新文件夹')
  await expect(save).toHaveCSS('background-color', 'rgb(45, 107, 85)')
  await folder.getByRole('button', { name: '关闭' }).click()

  await openAppCenter(page)
  await page.getByRole('button', { name: '创建应用' }).click()
  const create = page.getByRole('dialog', { name: '创建应用' })
  await expect(create).toHaveCSS('border-top-left-radius', '16px')
  await expect(create.getByRole('button', { name: '创建应用' })).toHaveCSS('background-color', 'rgb(45, 107, 85)')
  expect(await backdrop()).toBe(loginBackdrop)
})
