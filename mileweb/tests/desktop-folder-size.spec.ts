import { expect, test } from '@playwright/test'

/** 文件夹默认 1×1 与普通图标等大，内部按迷你图标预览，右键可切换 1x1/2x1/1x2/2x2 布局；2×2 卡片边缘与相邻应用齐平。 */
test('文件夹默认 1×1，右键切换布局并等比缩放迷你预览', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/')
  const media = page.locator('.desktop-folder[aria-label="媒体娱乐"]')
  const dev = page.locator('.desktop-folder[aria-label="开发工具"]')
  const menu = page.locator('#contextMenu')
  await expect(media).toBeVisible()

  // 默认 1×1：与普通图标同格，内部以 2×2 迷你图标预览（容量不足 4 个时按实际数量展示）。
  await expect(media).toHaveCSS('grid-column-end', 'span 1')
  await expect(media).toHaveCSS('grid-row-end', 'span 1')
  const mediaMiniCells = await media.locator('.folder-mini-cell').count()
  expect(mediaMiniCells).toBeGreaterThan(0)
  expect(mediaMiniCells).toBeLessThanOrEqual(4)

  // 右键菜单切换为 2×2：卡片宽度 = 2 个单元格 + 1 个列间距，与相邻应用左右边缘齐平。
  await media.click({ button: 'right' })
  await expect(menu).toHaveClass(/show/)
  await menu.getByRole('button', { name: '2x2' }).click()
  await expect(media).toHaveCSS('grid-column-end', 'span 2')
  await expect(media).toHaveCSS('grid-row-end', 'span 2')

  const gridStyle = await page.locator('#desktopGrid').evaluate((el) => {
    const style = getComputedStyle(el)
    return { cell: parseFloat(style.gridTemplateColumns), columnGap: parseFloat(style.columnGap) }
  })
  const cardBox = (await media.locator('.folder-card').boundingBox())!
  expect(cardBox.width).toBeCloseTo(gridStyle.cell * 2 + gridStyle.columnGap, 0)

  // 文件夹名称与普通应用标题同为 12px，并位于卡片底部外侧。
  const nameLabel = media.locator('.folder-name-label')
  await expect(nameLabel).toHaveCSS('font-size', '12px')
  const labelBox = (await nameLabel.boundingBox())!
  expect(labelBox.y).toBeGreaterThan(cardBox.y + cardBox.height)

  // 再切换为 2×1 与 1×2，验证宽高跨度独立生效。
  await media.click({ button: 'right' })
  await menu.getByRole('button', { name: '2x1' }).click()
  await expect(media).toHaveCSS('grid-column-end', 'span 2')
  await expect(media).toHaveCSS('grid-row-end', 'span 1')
  await media.click({ button: 'right' })
  await menu.getByRole('button', { name: '1x2' }).click()
  await expect(media).toHaveCSS('grid-column-end', 'span 1')
  await expect(media).toHaveCSS('grid-row-end', 'span 2')

  // 切回默认 1×1，其他文件夹不受影响。
  await media.click({ button: 'right' })
  await menu.getByRole('button', { name: '1x1' }).click()
  await expect(media).toHaveCSS('grid-column-end', 'span 1')
  await expect(media).toHaveCSS('grid-row-end', 'span 1')
  await expect(dev).toHaveCSS('grid-column-end', 'span 1')
  await expect(dev).toHaveCSS('grid-row-end', 'span 1')

  // 菜单同时提供编辑名称与移除文件夹入口。
  await dev.click({ button: 'right' })
  await expect(menu).toHaveClass(/show/)
  await expect(menu).toContainText('编辑名称')
  await expect(menu).toContainText('移除文件夹')
  await page.keyboard.press('Escape')
  await expect(menu).not.toHaveClass(/show/)
})
