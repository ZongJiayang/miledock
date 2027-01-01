import { expect, test } from '@playwright/test'

test('新增书签时提交区固定，管理已有书签独立于新建表单', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 630 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.goto('/')
  await page.getByRole('button', { name: '桌面设置' }).click()
  await page.locator('#settingsPanel').getByRole('button', { name: '新增应用' }).click()

  const dialog = page.getByRole('dialog', { name: '自定义图标' })
  const url = dialog.getByLabel('网址', { exact: true })
  const saveAndContinue = dialog.getByRole('button', { name: '保存并继续' })
  await expect(dialog.getByRole('heading', { name: '新建书签' })).toBeVisible()
  await expect(dialog.getByRole('heading', { name: '已有书签' })).toHaveCount(0)
  await expect(url).toBeFocused()
  const footerFits = await dialog.evaluate((element) => {
    const bounds = element.getBoundingClientRect()
    const footer = element.querySelector('.bookmark-footer')!.getBoundingClientRect()
    return footer.top >= bounds.top && footer.bottom <= bounds.bottom
  })
  expect(footerFits).toBe(true)

  await url.fill('example.org')
  await saveAndContinue.click()
  await expect(url).toHaveValue('')
  await expect(url).toBeFocused()
  await dialog.getByRole('button', { name: /管理书签/ }).click()
  await expect(dialog.getByRole('heading', { name: '已有书签' })).toBeVisible()
  await expect(url).toHaveCount(0)

  const search = dialog.getByRole('searchbox', { name: '搜索书签' })
  await search.fill('example.org')
  await expect(dialog.locator('.bookmark-row')).toHaveCount(1)
  await dialog.getByRole('button', { name: '编辑 example.org' }).click()
  await expect(url).toHaveValue('https://example.org/')
  await dialog.getByLabel('名称', { exact: false }).fill('示例网站')
  await dialog.getByRole('button', { name: '保存修改' }).click()
  await expect(dialog.getByRole('heading', { name: '已有书签' })).toBeVisible()
  await expect(dialog.getByText('示例网站', { exact: true })).toBeVisible()
})
