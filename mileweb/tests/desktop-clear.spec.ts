import { expect, test } from '@playwright/test'

test('我的空间一键清空需输入确认删除且清空后展示空状态', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/')
  await expect(page.locator('#desktopGrid .desk-icon').first()).toBeVisible()

  // 空白处右键同样提供一键清空入口。
  await page.mouse.click(60, 660, { button: 'right' })
  const menu = page.locator('#contextMenu')
  await expect(menu.getByRole('button', { name: '一键清空' })).toBeVisible()
  await page.keyboard.press('Escape')

  await page.locator('.desktop-top-settings').click()
  await page.locator('#settingsPanel').getByRole('button', { name: '一键清空' }).click()
  const dialog = page.getByRole('dialog', { name: '清空我的空间' })
  await expect(dialog).toBeVisible()
  const confirm = dialog.getByRole('button', { name: '确认清空' })
  await expect(confirm).toBeDisabled()
  // 提示语中的“确认删除”与输入文字均为红色警示。
  for (const selector of ['.clear-word', '.clear-input']) {
    const color = await dialog.locator(selector).evaluate((el) => getComputedStyle(el).color)
    const [r, g, b] = color.match(/\d+/g)!.map(Number)
    expect(r).toBeGreaterThan(g)
    expect(r).toBeGreaterThan(b)
  }

  const input = dialog.getByLabel('输入确认删除以清空我的空间')
  await input.fill('确认')
  await expect(confirm).toBeDisabled()
  await input.fill('确认删除')
  await expect(confirm).toBeEnabled()
  await page.screenshot({ path: 'test-results/desktop-clear-dialog.png' })
  await confirm.click()
  await expect(dialog).toHaveCount(0)
  await expect(page.locator('#desktopGrid .desk-icon')).toHaveCount(0)
  await expect(page.locator('.desk-empty')).toContainText('我的空间还没有内容')
  await page.screenshot({ path: 'test-results/desktop-cleared.png' })
})
