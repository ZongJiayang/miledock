# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: desktop-ratio.spec.ts >> 时钟、搜索框、统一栅格与 Dock 共享中轴线，顶部右侧仅保留设置与头像
- Location: tests/desktop-ratio.spec.ts:4:1

# Error details

```
Error: expect(locator).toBeVisible() failed

Locator: locator('#desktopGrid')
Expected: visible
Error: Target page, context or browser has been closed

Call log:
  - Expect "toBeVisible" locator('#desktopGrid') with timeout 5000ms
  - waiting for locator('#desktopGrid')
  - Target page, context or browser has been closed

```

# Test source

```ts
  1   | import { expect, test } from '@playwright/test'
  2   | 
  3   | /** 校验统一 CSS Grid 栅格、1×1 与 3×2 精确尺寸比例、中轴线对齐及整格吸附（1600×900 基准）。 */
  4   | test('时钟、搜索框、统一栅格与 Dock 共享中轴线，顶部右侧仅保留设置与头像', async ({ page }) => {
  5   |   await page.setViewportSize({ width: 1600, height: 900 })
  6   |   await page.goto('/')
> 7   |   await expect(page.locator('#desktopGrid')).toBeVisible()
      |                                              ^ Error: expect(locator).toBeVisible() failed
  8   | 
  9   |   const top = (await page.locator('.desktop-top').boundingBox())!
  10  |   const clock = (await page.locator('.clock').boundingBox())!
  11  |   const search = (await page.locator('.search-wrap').boundingBox())!
  12  |   const grid = (await page.locator('#desktopGrid').boundingBox())!
  13  |   const firstFolder = (await page.locator('.desktop-folder').first().boundingBox())!
  14  |   const dock = (await page.locator('.dock').boundingBox())!
  15  | 
  16  |   expect(top.height).toBe(48)
  17  |   await expect(page.locator('.desktop-status-actions')).toHaveCount(0)
  18  |   await expect(page.locator('#organizeBtn')).toHaveCount(0)
  19  |   await expect(page.locator('.top-right .desktop-top-settings')).toBeVisible()
  20  |   await expect(page.locator('.top-right .who')).toBeVisible()
  21  | 
  22  |   // 时钟留白舒展（≥ 96px），搜索框与栅格保持 40px 间距，12 列宽度 = 12×88 + 11×16 = 1232px。
  23  |   expect(clock.y).toBeGreaterThanOrEqual(96)
  24  |   expect(firstFolder.y - (search.y + search.height)).toBeCloseTo(40, 1)
  25  |   expect(grid.width).toBeCloseTo(1232, 0)
  26  |   for (const region of [clock, search, grid, dock]) {
  27  |     expect(region.x + region.width / 2).toBeCloseTo(800, 0)
  28  |   }
  29  |   expect(dock.width).toBe(440)
  30  |   expect(dock.height).toBe(64)
  31  |   expect(900 - dock.y - dock.height).toBe(24)
  32  | })
  33  | 
  34  | test('文件夹严格占 3×2 格，普通应用占 1×1 格，边缘与间距严丝合缝且标题强制单行省略', async ({ page }) => {
  35  |   await page.setViewportSize({ width: 1600, height: 900 })
  36  |   await page.goto('/')
  37  |   const grid = page.locator('#desktopGrid')
  38  |   const folders = grid.locator('.desktop-folder')
  39  |   const freeItems = grid.locator('.desk-grid-item')
  40  |   await expect(folders).toHaveCount(4)
  41  |   await expect(freeItems).toHaveCount(6)
  42  | 
  43  |   const folderBoxes = await folders.evaluateAll((els) => els.map((el) => el.getBoundingClientRect().toJSON()))
  44  |   const itemBoxes = await freeItems.evaluateAll((els) => els.map((el) => el.getBoundingClientRect().toJSON()))
  45  | 
  46  |   // 1×1 应用单元格 = 88×82，3×2 文件夹 = (3×88 + 2×16) × (2×82 + 16) = 296×180。
  47  |   expect(itemBoxes[0].width).toBeCloseTo(88, 0)
  48  |   expect(itemBoxes[0].height).toBeCloseTo(82, 0)
  49  |   expect(folderBoxes[0].width).toBeCloseTo(296, 0)
  50  |   expect(folderBoxes[0].height).toBeCloseTo(180, 0)
  51  | 
  52  |   // 左右边线、水平与垂直间距完全对齐（统一 16px）。
  53  |   expect(folderBoxes[1].left - folderBoxes[0].right).toBeCloseTo(16, 0)
  54  |   expect(itemBoxes[0].left).toBeCloseTo(folderBoxes[0].left, 0)
  55  |   expect(itemBoxes[2].right).toBeCloseTo(folderBoxes[0].right, 0)
  56  |   expect(itemBoxes[3].left).toBeCloseTo(folderBoxes[1].left, 0)
  57  |   expect(itemBoxes[5].right).toBeCloseTo(folderBoxes[1].right, 0)
  58  |   expect(itemBoxes[0].top - folderBoxes[0].bottom).toBeCloseTo(16, 0)
  59  |   expect(itemBoxes[1].left - itemBoxes[0].right).toBeCloseTo(16, 0)
  60  | 
  61  |   // 文件夹内部标题在左上角，统一 3 列 × 2 行；深色毛玻璃材质一致。
  62  |   const headerBox = (await folders.first().locator('.folder-header').boundingBox())!
  63  |   expect(headerBox.y).toBeGreaterThanOrEqual(folderBoxes[0].top)
  64  |   expect(headerBox.x).toBeGreaterThanOrEqual(folderBoxes[0].left)
  65  |   await expect(folders.first().locator('.folder-items')).toHaveCSS('grid-template-columns', /^\S+\s+\S+\s+\S+$/)
  66  |   for (const selector of ['.search-wrap', '.folder-card', '.dock']) {
  67  |     const panel = page.locator(selector).first()
  68  |     await expect(panel).toHaveCSS('background-color', 'rgba(18, 22, 26, 0.55)')
  69  |     await expect(panel).toHaveCSS('border-top-color', 'rgba(255, 255, 255, 0.14)')
  70  |     await expect(panel).toHaveCSS('backdrop-filter', 'blur(16px)')
  71  |   }
  72  | 
  73  |   // 所有标题强制单行省略。
  74  |   for (const label of [freeItems.first().locator('.icon-label'), folders.first().locator('.desk-icon .icon-label').first()]) {
  75  |     await expect(label).toHaveCSS('white-space', 'nowrap')
  76  |     await expect(label).toHaveCSS('overflow', 'hidden')
  77  |     await expect(label).toHaveCSS('text-overflow', 'ellipsis')
  78  |   }
  79  | })
  80  | 
  81  | test('自由拖拽严格整格吸附且不重叠，支持一键归位对齐', async ({ page }) => {
  82  |   await page.setViewportSize({ width: 1600, height: 900 })
  83  |   await page.goto('/')
  84  |   const grid = page.locator('#desktopGrid')
  85  |   const icon = grid.getByRole('button', { name: '知乎', exact: true })
  86  | 
  87  |   // 拖到第 10 列第 4 行附近（空白区域），应严格吸附为整数格且刷新后保持。
  88  |   await icon.dragTo(grid, { targetPosition: { x: 1000, y: 310 } })
  89  |   const placement = await icon.evaluate((el) => [getComputedStyle(el).gridColumnStart, getComputedStyle(el).gridRowStart])
  90  |   expect(placement.map((v) => Number.parseInt(v)).every((n) => Number.isInteger(n) && n >= 1)).toBe(true)
  91  |   expect(Number.parseInt(placement[0])).toBeGreaterThan(6)
  92  |   await page.reload()
  93  |   await expect.poll(() => icon.evaluate((el) => [getComputedStyle(el).gridColumnStart, getComputedStyle(el).gridRowStart])).toEqual(placement)
  94  | 
  95  |   // 将「知乎」拖到「开发工具」(1~3 列, 1~2 行) 正下方的第 3 行空白/已有锚点冲突区，验证整格避让不重叠。
  96  |   await icon.dragTo(grid, { targetPosition: { x: 44, y: 236 } })
  97  |   const starIcon = grid.getByRole('button', { name: '星夜漫游', exact: true })
  98  |   await expect.poll(async () => {
  99  |     const starBox = (await starIcon.boundingBox())!
  100 |     const iconBox = (await icon.boundingBox())!
  101 |     const overlaps =
  102 |       iconBox.x < starBox.x + starBox.width - 1 &&
  103 |       iconBox.x + iconBox.width > starBox.x + 1 &&
  104 |       iconBox.y < starBox.y + starBox.height - 1 &&
  105 |       iconBox.y + iconBox.height > starBox.y + 1
  106 |     return overlaps
  107 |   }).toBe(false)
```