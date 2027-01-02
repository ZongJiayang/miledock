import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

test('detail window modes and drag', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openAppCenter(page)
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const dialog = page.locator('dialog.app-detail-window[open]')
  await expect(dialog).toHaveCount(1)
  await expect(dialog).toHaveClass(/app-detail-window--float/)
  await page.screenshot({ path: 'test-results/detail-window.png' })

  // 最大化 / 还原
  await dialog.getByRole('button', { name: '最大化窗口' }).click()
  const maxBox = (await dialog.boundingBox())!
  expect(maxBox.width).toBeGreaterThan(1400)
  await page.screenshot({ path: 'test-results/detail-max.png' })
  await dialog.getByRole('button', { name: '还原窗口' }).click()
  const restored = (await dialog.boundingBox())!
  expect(restored.width).toBeLessThan(maxBox.width)

  // 拖动标题栏
  const before = (await dialog.boundingBox())!
  const header = await dialog.locator('.workspace-header').boundingBox()
  await page.mouse.move(header!.x + 220, header!.y + header!.height / 2)
  await page.mouse.down()
  await page.mouse.move(header!.x + 160, header!.y + 80, { steps: 5 })
  await page.mouse.up()
  const moved = (await dialog.boundingBox())!
  expect(moved.x).toBeLessThan(before.x)
  expect(moved.y).toBeGreaterThan(before.y)
  await page.screenshot({ path: 'test-results/detail-dragged.png' })

  // 关闭弹窗回到列表
  await dialog.getByRole('button', { name: '关闭应用详情' }).click()
  await expect(dialog).toHaveCount(0)
  await expect(page).toHaveURL(/#\/appcenter$/)
})
