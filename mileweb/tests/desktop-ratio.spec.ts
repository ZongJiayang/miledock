import { expect, test } from '@playwright/test'

/** 校验桌面各区域严格遵守设计图标注的百分比与像素尺寸（1600×900 基准）。 */
test('桌面各区域严格遵守设计图比例', async ({ page }) => {
  await page.setViewportSize({ width: 1600, height: 900 })
  await page.goto('/')
  await expect(page.locator('#desktopGrid')).toBeVisible()

  const ratio = (actual: number, total: number, expected: number) =>
    expect(Math.abs(actual / total * 100 - expected)).toBeLessThan(0.3)

  const top = (await page.locator('.desktop-top').boundingBox())!
  const clock = (await page.locator('.clock').boundingBox())!
  const search = (await page.locator('.search-wrap').boundingBox())!
  const grid = (await page.locator('#desktopGrid').boundingBox())!
  const dock = (await page.locator('.dock').boundingBox())!

  expect(top.height).toBe(48)
  ratio(clock.height, 900, 9)
  ratio(search.width, grid.width, 58)
  ratio(search.height, 900, 4.5)
  expect(grid.width).toBe(1120)
  for (const region of [clock, search, grid, dock]) {
    expect(region.x + region.width / 2).toBeCloseTo(800, 0)
  }
  ratio(grid.height, 900, 58)
  const folders = (await page.locator('.desktop-folder').first().boundingBox())!
  expect(folders.y).toBeGreaterThan(search.y + search.height)
  expect(folders.y + folders.height).toBeLessThan(dock.y)
  expect(dock.width).toBe(440)
  ratio(dock.height, 900, 7)
  expect(dock.height).toBe(64)
  expect(900 - dock.y - dock.height).toBe(24)
})

test('宽屏整理时应用可吸附到空白网格，坐标随刷新恢复', async ({ page }) => {
  await page.setViewportSize({ width: 1600, height: 900 })
  await page.goto('/')
  const grid = page.locator('#desktopGrid')
  await expect(grid).toBeVisible()
  await page.locator('#organizeBtn').click()
  const icon = grid.getByRole('button', { name: '知乎', exact: true })
  await icon.dragTo(grid, { targetPosition: { x: 1040, y: 400 } })
  const placement = await icon.evaluate((el) => [getComputedStyle(el).gridColumnStart, getComputedStyle(el).gridRowStart])
  expect(placement.every((value) => Number.parseInt(value) > 1)).toBe(true)
  await page.reload()
  await expect.poll(() => icon.evaluate((el) => [getComputedStyle(el).gridColumnStart, getComputedStyle(el).gridRowStart])).toEqual(placement)
})

test('天气只在主动查询并授权后读取，显示当前温度', async ({ browser }) => {
  const context = await browser.newContext({
    geolocation: { latitude: 31.2304, longitude: 121.4737 },
    permissions: ['geolocation'],
  })
  try {
    const page = await context.newPage()
    let queries = 0
    await page.route('https://api.open-meteo.com/**', (route) => {
      queries++
      const url = new URL(route.request().url())
      expect(url.searchParams.get('latitude')).toBe('31.2')
      expect(url.searchParams.get('longitude')).toBe('121.5')
      return route.fulfill({
        headers: { 'access-control-allow-origin': '*' },
        json: { current: { temperature_2m: 12.4, weather_code: 0 } },
      })
    })
    await page.goto('http://127.0.0.1:5173/#/home')
    const weather = page.getByRole('button', { name: '查看天气' })
    await expect(weather).toBeVisible()
    expect(queries).toBe(0)
    await weather.click()
    await expect(page.getByRole('button', { name: '晴 12°C' })).toBeVisible()
    expect(queries).toBe(1)
  } finally {
    await context.close()
  }
})

test('文件夹和快捷方式分区对齐，玻璃材质和 Dock 提示统一', async ({ page }) => {
  await page.setViewportSize({ width: 1600, height: 900 })
  await page.goto('/')
  const grid = page.locator('#desktopGrid')
  const folders = grid.locator('.desktop-folder')
  await expect(folders).toHaveCount(4)
  const cards = await folders.evaluateAll((elements) => elements.map((el) => el.getBoundingClientRect().toJSON()))
  const free = grid.locator('[data-placement="free"] .desk-icon')
  const icons = await free.evaluateAll((elements) => elements.map((el) => el.getBoundingClientRect().toJSON()))
  expect(cards[1].left - cards[0].right).toBeCloseTo(16, 0)
  expect(Math.min(...icons.map((icon) => icon.top)) - Math.max(...cards.map((card) => card.bottom)))
    .toBeGreaterThanOrEqual(24)
  expect(new Set(icons.map((icon) => icon.top)).size).toBe(1)
  expect((cards[0].left + cards.at(-1)!.right) / 2).toBeCloseTo(800, 0)
  expect((icons[0].left + icons.at(-1)!.right) / 2).toBeCloseTo(800, 0)
  expect(icons[1].left - icons[0].right).toBeCloseTo(32, 0)
  const toolsFolder = grid.getByRole('region', { name: '开发工具' })
  const topEdges = await toolsFolder.locator('.desk-icon').evaluateAll((elements) =>
    elements.map((el) => Math.round(el.getBoundingClientRect().top)),
  )
  expect(topEdges).toHaveLength(4)
  expect(new Set(topEdges).size).toBe(1)
  await expect(grid).toHaveCSS('scrollbar-width', 'none')
  await expect(folders.first()).toHaveCSS('border-top-left-radius', '16px')
  for (const selector of ['.search-wrap', '.desktop-folder', '.dock']) {
    const panel = page.locator(selector).first()
    await expect(panel).toHaveCSS('background-color', 'rgba(18, 22, 26, 0.5)')
    await expect(panel).toHaveCSS('border-top-color', 'rgba(255, 255, 255, 0.14)')
    await expect(panel).toHaveCSS('backdrop-filter', 'blur(16px)')
  }
  const label = free.first().locator('.icon-label')
  await expect(label).toHaveCSS('font-size', '12px')
  await expect(label).toHaveCSS('white-space', 'nowrap')
  await expect(label).toHaveCSS('text-overflow', 'ellipsis')
  await expect(label).toHaveCSS('text-shadow', 'rgba(0, 0, 0, 0.85) 0px 1px 6px')
  await expect(free.first().locator('.icon-tile')).toHaveCSS('width', '50px')
  await expect(page.locator('#date')).toHaveCSS('background-color', 'rgba(18, 22, 26, 0.38)')
  await expect(free.first()).toHaveAttribute('title', /.+/)
  const dock = page.locator('.dock')
  await expect(dock).toHaveCSS('padding', '10px 20px')
  await expect(dock.locator('.dock-btn span')).toHaveCount(0)
  const action = dock.getByRole('button', { name: '快捷启动' })
  await action.focus()
  await expect(action).toBeFocused()
  await expect.poll(() => action.evaluate((el) => getComputedStyle(el, '::after').opacity)).toBe('1')
})
