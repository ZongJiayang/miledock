# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: appcenter-layout.spec.ts >> 应用中心各菜单正文等宽，短视口仅滚动内部区域
- Location: tests/appcenter-layout.spec.ts:9:1

# Error details

```
Error: write EPIPE
```

```
Error: locator.evaluate: Target page, context or browser has been closed
Call log:
  - waiting for locator('.app-center-page').getByRole('main')

```

# Test source

```ts
  1   | import { expect, test, type Page } from '@playwright/test'
  2   | import { openAppCenter } from './appcenter-fixture'
  3   | 
  4   | /** 应用中心布局用例使用独立的已登录游客会话，不请求后端。 */
  5   | async function useGuestSession(page: Page) {
  6   |   await page.addInitScript(() => sessionStorage.setItem('miledock.web.demo', 'guest'))
  7   | }
  8   | 
  9   | test('应用中心各菜单正文等宽，短视口仅滚动内部区域', async ({ page }) => {
  10  |   await page.setViewportSize({ width: 1440, height: 620 })
  11  |   // 测量最终布局，入场动画期间应用中心会临时缩放。
  12  |   await page.emulateMedia({ reducedMotion: 'reduce' })
  13  |   await openAppCenter(page)
  14  |   const center = page.locator('.app-center-page')
  15  |   const menu = center.getByRole('navigation', { name: '应用中心菜单' })
  16  |   const scroll = center.getByRole('main')
  17  |   const heading = center.getByRole('heading', { level: 1 })
  18  |   const panel = scroll.locator('.apps-panel, .settings-panel-card')
  19  |   const initial = await panel.boundingBox()
  20  |   expect(initial).not.toBeNull()
  21  | 
  22  |   await center.getByRole('button', { name: '列表视图' }).click()
  23  |   await expect(center.getByRole('button', { name: '列表视图' })).toHaveAttribute(
  24  |     'aria-pressed',
  25  |     'true',
  26  |   )
  27  |   await scroll.hover()
  28  |   await page.mouse.wheel(0, 800)
  29  |   await expect.poll(() => scroll.evaluate((element) => element.scrollTop)).toBeGreaterThan(0)
  30  |   await expect(center.getByRole('banner')).toBeInViewport()
  31  |   await expect(menu).toBeInViewport()
  32  |   expect(
  33  |     await center.evaluate((element) => [
  34  |       element.scrollTop,
  35  |       element.scrollHeight - element.clientHeight,
  36  |       document.documentElement.scrollHeight - window.innerHeight,
  37  |     ]),
  38  |   ).toEqual([0, 0, 0])
  39  | 
  40  |   for (const label of ['发现灵感', '账号与安全', '偏好设置', '我的应用']) {
  41  |     await menu.getByRole('button', { name: label }).click()
  42  |     await expect(heading).toBeVisible()
  43  |     await expect(menu.getByRole('button', { name: label })).toHaveAttribute('aria-current', 'page')
  44  |     const next = await panel.boundingBox()
  45  |     expect(next?.x).toBe(initial?.x)
  46  |     expect(next?.width).toBe(initial?.width)
> 47  |     expect(await scroll.evaluate((element) => element.scrollTop)).toBe(0)
      |                         ^ Error: locator.evaluate: Target page, context or browser has been closed
  48  |   }
  49  | })
  50  | 
  51  | test('窄屏应用工作台支持键盘进入、独立地址及返回焦点', async ({ page }) => {
  52  |   await page.setViewportSize({ width: 390, height: 640 })
  53  |   await openAppCenter(page)
  54  |   const center = page.locator('.app-center-page')
  55  |   const menu = center.getByRole('navigation', { name: '应用中心菜单' })
  56  |   await menu.getByRole('button', { name: '偏好设置' }).click()
  57  |   await expect(center.getByRole('heading', { level: 1 })).toHaveText('偏好设置')
  58  |   await menu.getByRole('button', { name: '我的应用' }).click()
  59  | 
  60  |   const app = center.getByRole('link', { name: '知识库助手' })
  61  |   await app.focus()
  62  |   await page.keyboard.press('Enter')
  63  |   const workspace = center.locator('.app-workspace')
  64  |   await expect(page).toHaveURL(/#\/appcenter\/apps\/knowledge-hub$/)
  65  |   await expect(workspace.getByRole('heading', { name: '知识库助手' })).toBeVisible()
  66  |   await expect(page.locator('dialog[open]')).toHaveCount(0)
  67  |   await workspace.getByRole('link', { name: '资料与文件' }).click()
  68  |   await page.reload()
  69  |   // 分区页不再渲染大标题（入口由左侧导航表达），改为直接展示内容面板且无标题元素。
  70  |   await expect(workspace.getByRole('region', { name: '你的页面文件' })).toBeVisible()
  71  |   await expect(workspace.locator('.workspace-page-heading')).toHaveCount(0)
  72  |   await expect(workspace.getByRole('link', { name: '资料与文件' })).toHaveAttribute('aria-current', 'page')
  73  |   await expect(workspace.getByRole('link', { name: '概览' })).not.toHaveAttribute('aria-current', 'page')
  74  |   const navigation = await workspace.getByRole('navigation', { name: '应用功能' }).boundingBox()
  75  |   const content = await workspace.getByRole('main').boundingBox()
  76  |   expect((navigation?.y ?? 0) + (navigation?.height ?? 0)).toBeLessThanOrEqual(content?.y ?? 0)
  77  |   expect(await workspace.locator('main').evaluate((el) => el.scrollWidth - el.clientWidth)).toBe(0)
  78  |   await workspace.getByRole('link', { name: '返回我的应用' }).click()
  79  |   await expect(workspace).toBeHidden()
  80  |   await expect(app).toBeFocused()
  81  | 
  82  |   expect(
  83  |     await center.evaluate((element) => [
  84  |       element.scrollWidth - element.clientWidth,
  85  |       element.scrollHeight - element.clientHeight,
  86  |     ]),
  87  |   ).toEqual([0, 0])
  88  | })
  89  | 
  90  | test('桌面搜索建议位于图标上方，游客登录后继续前往发现灵感', async ({ page }) => {
  91  |   await page.setViewportSize({ width: 1440, height: 900 })
  92  |   await page.goto('/#/home')
  93  |   await page.getByRole('searchbox', { name: '搜索应用' }).focus()
  94  |   const suggestion = page.locator('#suggest .sug').first()
  95  |   await expect(suggestion).toBeVisible()
  96  |   // 真实命中测试可捕获较低层叠背景下被桌面图标拦截的点击。
  97  |   await suggestion.click({ trial: true })
  98  |   await page.keyboard.press('ArrowDown')
  99  |   await expect(suggestion).toHaveClass(/\bact\b/)
  100 |   await page.keyboard.press('Escape')
  101 |   await expect(suggestion).toBeHidden()
  102 | 
  103 |   await page.locator('.desktop-top').getByRole('button', { name: '发现灵感' }).click()
  104 |   const login = page.getByRole('dialog', { name: '登录 MileDock' })
  105 |   await expect(login).toBeVisible()
  106 |   await expect(page).toHaveURL(/#\/home$/)
  107 | 
  108 |   await login.getByRole('tab', { name: '游客登录' }).click()
  109 |   await login.getByRole('button', { name: '以游客身份登录' }).click()
  110 |   await expect(page).toHaveURL(/#\/appcenter\?section=discover$/)
  111 |   await expect(page.getByRole('heading', { name: '发现灵感', exact: true })).toBeVisible()
  112 |   await page.reload()
  113 |   await expect(page.getByRole('heading', { name: '发现灵感', exact: true })).toBeVisible()
  114 | })
  115 | 
  116 | test('应用中心默认暗色毛玻璃，主题切换持久化并与工作台一致', async ({ page }) => {
  117 |   await openAppCenter(page)
  118 |   const center = page.locator('.app-center-page')
  119 |   await expect(center).toHaveAttribute('data-glass', 'dark')
  120 |   await expect(center.locator('.glass-wallpaper')).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  121 |   await expect
  122 |     .poll(() =>
  123 |       center.locator('.glass-scrim').evaluate((el) => getComputedStyle(el).backdropFilter),
  124 |     )
  125 |     .toBe('blur(24px)')
  126 | 
  127 |   await page.locator('#glassThemeBtn').click()
  128 |   await expect(center).toHaveAttribute('data-glass', 'light')
  129 |   await page.reload()
  130 |   await expect(center).toHaveAttribute('data-glass', 'light')
  131 | 
  132 |   await center.getByRole('link', { name: '知识库助手' }).click()
  133 |   const workspace = center.locator('.app-workspace')
  134 |   await expect(workspace).toHaveAttribute('data-theme', 'light')
  135 |   // 工作台与应用中心共用毛玻璃壁纸，容器本身透明、卡片带模糊。
  136 |   await expect(workspace).toHaveCSS('background-color', 'rgba(0, 0, 0, 0)')
  137 |   await expect(center.locator('.glass-wallpaper')).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  138 |   await expect
  139 |     .poll(() =>
  140 |       workspace.locator('.detail-card').first().evaluate((el) => getComputedStyle(el).backdropFilter),
  141 |     )
  142 |     .toBe('blur(12px)')
  143 |   await workspace.getByRole('button', { name: '切换到深色主题' }).click()
  144 |   await expect(workspace).toHaveAttribute('data-theme', 'dark')
  145 |   await page.goBack()
  146 |   await expect(center).toHaveAttribute('data-glass', 'dark')
  147 | })
```