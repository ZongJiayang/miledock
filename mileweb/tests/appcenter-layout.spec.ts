import { expect, test, type Page } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

/** 应用中心布局用例使用独立的已登录游客会话，不请求后端。 */
async function useGuestSession(page: Page) {
  await page.addInitScript(() => sessionStorage.setItem('miledock.web.demo', 'guest'))
}

test('应用中心各菜单正文等宽，短视口仅滚动内部区域', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 620 })
  // 测量最终布局，入场动画期间应用中心会临时缩放。
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await openAppCenter(page)
  const center = page.locator('.app-center-page')
  const menu = center.getByRole('navigation', { name: '应用中心菜单' })
  const scroll = center.getByRole('main')
  const heading = center.getByRole('heading', { level: 1 })
  const panel = scroll.locator('.apps-panel, .settings-panel-card')
  const initial = await panel.boundingBox()
  expect(initial).not.toBeNull()

  await center.getByRole('button', { name: '列表视图' }).click()
  await expect(center.getByRole('button', { name: '列表视图' })).toHaveAttribute(
    'aria-pressed',
    'true',
  )
  await scroll.hover()
  await page.mouse.wheel(0, 800)
  await expect.poll(() => scroll.evaluate((element) => element.scrollTop)).toBeGreaterThan(0)
  await expect(center.getByRole('banner')).toBeInViewport()
  await expect(menu).toBeInViewport()
  expect(
    await center.evaluate((element) => [
      element.scrollTop,
      element.scrollHeight - element.clientHeight,
      document.documentElement.scrollHeight - window.innerHeight,
    ]),
  ).toEqual([0, 0, 0])

  for (const label of ['发现灵感', '账号与安全', '偏好设置', '我的应用']) {
    await menu.getByRole('button', { name: label }).click()
    await expect(heading).toBeVisible()
    await expect(menu.getByRole('button', { name: label })).toHaveAttribute('aria-current', 'page')
    const next = await panel.boundingBox()
    expect(next?.x).toBe(initial?.x)
    expect(next?.width).toBe(initial?.width)
    expect(await scroll.evaluate((element) => element.scrollTop)).toBe(0)
  }
})

test('窄屏应用工作台支持键盘进入、独立地址及返回焦点', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 640 })
  await openAppCenter(page)
  const center = page.locator('.app-center-page')
  const menu = center.getByRole('navigation', { name: '应用中心菜单' })
  await menu.getByRole('button', { name: '偏好设置' }).click()
  await expect(center.getByRole('heading', { level: 1 })).toHaveText('偏好设置')
  await menu.getByRole('button', { name: '我的应用' }).click()

  const app = center.getByRole('link', { name: '知识库助手' })
  await app.focus()
  await page.keyboard.press('Enter')
  const workspace = center.locator('.app-workspace')
  await expect(page).toHaveURL(/#\/appcenter\/apps\/knowledge-hub$/)
  await expect(workspace.getByRole('heading', { name: '知识库助手' })).toBeVisible()
  // 详情以浮动弹窗展示，列表仍保留在下层。
  const detail = page.locator('dialog.app-detail-window[open]')
  await expect(detail).toHaveCount(1)
  await expect(detail).toHaveClass(/app-detail-window--float/)
  await workspace.getByRole('link', { name: '资料与文件' }).click()
  await page.reload()
  // 分区页不再渲染大标题（入口由左侧导航表达），改为直接展示内容面板且无标题元素。
  await expect(workspace.getByRole('region', { name: '你的页面文件' })).toBeVisible()
  await expect(workspace.locator('.workspace-page-heading')).toHaveCount(0)
  await expect(workspace.getByRole('link', { name: '资料与文件' })).toHaveAttribute('aria-current', 'page')
  await expect(workspace.getByRole('link', { name: '概览' })).not.toHaveAttribute('aria-current', 'page')
  const navigation = await workspace.getByRole('navigation', { name: '应用功能' }).boundingBox()
  const content = await workspace.getByRole('main').boundingBox()
  expect((navigation?.y ?? 0) + (navigation?.height ?? 0)).toBeLessThanOrEqual(content?.y ?? 0)
  expect(await workspace.locator('main').evaluate((el) => el.scrollWidth - el.clientWidth)).toBe(0)
  await workspace.getByRole('button', { name: '关闭应用详情' }).click()
  await expect(workspace).toBeHidden()
  await expect(app).toBeFocused()

  expect(
    await center.evaluate((element) => [
      element.scrollWidth - element.clientWidth,
      element.scrollHeight - element.clientHeight,
    ]),
  ).toEqual([0, 0])
})

test('桌面搜索建议位于图标上方，游客登录后继续前往发现灵感', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/#/home')
  await page.getByRole('searchbox', { name: '搜索应用' }).focus()
  const suggestion = page.locator('#suggest .sug').first()
  await expect(suggestion).toBeVisible()
  // 真实命中测试可捕获较低层叠背景下被桌面图标拦截的点击。
  await suggestion.click({ trial: true })
  await page.keyboard.press('ArrowDown')
  await expect(suggestion).toHaveClass(/\bact\b/)
  await page.keyboard.press('Escape')
  await expect(suggestion).toBeHidden()

  await page.locator('.desktop-top').getByRole('button', { name: '发现灵感' }).click()
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await expect(login).toBeVisible()
  await expect(page).toHaveURL(/#\/home$/)

  await login.getByRole('tab', { name: '游客登录' }).click()
  await login.getByRole('button', { name: '以游客身份登录' }).click()
  await expect(page).toHaveURL(/#\/appcenter\?section=discover$/)
  await expect(page.getByRole('heading', { name: '发现灵感', exact: true })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: '发现灵感', exact: true })).toBeVisible()
})

test('应用中心默认暗色毛玻璃，主题切换持久化并与工作台一致', async ({ page }) => {
  await openAppCenter(page)
  const center = page.locator('.app-center-page')
  await expect(center).toHaveAttribute('data-glass', 'dark')
  await expect(center.locator('.glass-wallpaper')).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect
    .poll(() =>
      center.locator('.glass-scrim').evaluate((el) => getComputedStyle(el).backdropFilter),
    )
    .toBe('blur(24px)')

  await page.locator('#glassThemeBtn').click()
  await expect(center).toHaveAttribute('data-glass', 'light')
  await page.reload()
  await expect(center).toHaveAttribute('data-glass', 'light')

  await center.getByRole('link', { name: '知识库助手' }).click()
  const workspace = center.locator('.app-workspace')
  await expect(workspace).toHaveAttribute('data-theme', 'light')
  // 工作台与应用中心共用毛玻璃壁纸，容器本身透明、卡片带模糊。
  await expect(workspace).toHaveCSS('background-color', 'rgba(0, 0, 0, 0)')
  await expect(center.locator('.glass-wallpaper')).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect
    .poll(() =>
      workspace.locator('.detail-card').first().evaluate((el) => getComputedStyle(el).backdropFilter),
    )
    .toBe('blur(12px)')
  await page.locator('#glassThemeBtn').dispatchEvent('click')
  await expect(workspace).toHaveAttribute('data-theme', 'dark')
  await page.goBack()
  await expect(center).toHaveAttribute('data-glass', 'dark')
})

test('旧工具集和工作台地址回到桌面，应用中心仍可从 Dock 打开', async ({ page }) => {
  await useGuestSession(page)
  for (const route of ['/explore', '/studio']) {
    await page.goto('/#' + route)
    await expect(page).toHaveURL(/#\/home$/)
    await expect(page.locator('#desktopGrid')).toBeVisible()
  }

  await page.locator('.dock').getByRole('button', { name: '我的应用' }).click()
  await expect(page).toHaveURL(/#\/appcenter$/)
  await expect(page.getByRole('heading', { name: '我的应用', exact: true })).toBeVisible()
})

test('未登录时 Dock 和普通导航均保留当前页面，直达偏好设置也受保护', async ({ page }) => {
  await page.goto('/#/home')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await page.locator('.dock').getByRole('button', { name: '我的应用' }).click()
  await expect(login).toBeVisible()
  await expect(page).toHaveURL(/#\/home$/)
  await expect(page.locator('.app-center-page')).toHaveCount(0)
  await page.keyboard.press('Escape')
  await expect(login).toBeHidden()

  await page.goto('/#/history')
  await page
    .getByRole('navigation', { name: '主导航' })
    .getByRole('button', { name: '应用中心' })
    .click()
  await expect(login).toBeVisible()
  await expect(page).toHaveURL(/#\/history$/)

  await page.goto('about:blank')
  await page.goto('/#/appcenter?section=preferences')
  await expect(page).toHaveURL(/#\/home$/)
  await expect(login).toBeVisible()
  await expect(page.locator('.app-center-page')).toHaveCount(0)
})

test('账密会话失效后直接访问应用中心会回到桌面', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('miledock.web.demo', 'account')
    sessionStorage.setItem('miledock.web.token', 'expired-session')
  })
  await page.route('**/clientApi/auth/getUserInfo', (route) =>
    route.fulfill({ json: { code: 401, msg: '未登录', data: null } }),
  )

  await page.goto('/#/appcenter')
  await expect(page).toHaveURL(/#\/home$/)
  await expect(page.getByRole('dialog', { name: '登录 MileDock' })).toBeVisible()
  await expect(page.locator('.app-center-page')).toHaveCount(0)
})
