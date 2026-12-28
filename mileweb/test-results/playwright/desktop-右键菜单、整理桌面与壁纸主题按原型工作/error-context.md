# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: desktop.spec.ts >> 右键菜单、整理桌面与壁纸主题按原型工作
- Location: tests/desktop.spec.ts:144:1

# Error details

```
Error: expect(locator).toHaveCSS(expected) failed

Locator:  locator('.icon-remove').first()
Expected: "blur(12px)"
Received: "none"
Timeout:  5000ms

Call log:
  - Expect "toHaveCSS" locator('.icon-remove').first() with timeout 5000ms
  - waiting for locator('.icon-remove').first()
    14 × locator resolved to <button type="button" class="icon-remove" aria-label="从桌面移除 JSON 格式化">…</button>
       - unexpected value "none"

```

```yaml
- button "从桌面移除 JSON 格式化"
```

# Test source

```ts
  71  |   const settings = page.locator('#settingsPanel')
  72  |   await settings.getByRole('button', { name: /标签类应用/ }).click()
  73  |   await expect(grid.locator('.desk-icon')).toHaveCount(12)
  74  |   await settings.getByRole('button', { name: /标签类应用/ }).click()
  75  |   await expect(grid.locator('.desk-icon')).toHaveCount(20)
  76  | 
  77  |   await page.setViewportSize({ width: 360, height: 640 })
  78  |   await checkViewport(page)
  79  |   await expect(grid).toHaveCSS('width', '328px')
  80  |   await page.getByRole('searchbox', { name: '搜索应用' }).fill('JSON')
  81  |   await expect(tags).toHaveCount(0)
  82  | })
  83  | 
  84  | test('按自定义图标面板创建标签类应用并持久化，也可移除', async ({ page }) => {
  85  |   await page.goto('/')
  86  |   await page.getByRole('button', { name: '桌面设置' }).click()
  87  |   await page.locator('#settingsPanel').getByRole('button', { name: '新增应用' }).click()
  88  |   const dialog = page.getByRole('dialog', { name: '自定义图标' })
  89  |   await expect(dialog).toBeVisible()
  90  | 
  91  |   await dialog.locator('#tagUrl').fill('https://example.com')
  92  |   await dialog.getByRole('button', { name: '获取图标' }).click()
  93  |   await expect(dialog.locator('#tagName')).toHaveValue('example.com')
  94  |   await dialog.locator('#tagName').fill('示例站点')
  95  |   await dialog.locator('#tagText').fill('示')
  96  |   await dialog.getByRole('button', { name: '天蓝' }).click()
  97  |   await dialog.getByRole('button', { name: '保存', exact: true }).click()
  98  |   await expect(dialog).toBeHidden()
  99  | 
  100 |   const added = page.locator('#desktopGrid .tag-icon[data-name="示例站点"]')
  101 |   await expect(added).toHaveAttribute('data-category', 'tag')
  102 |   await expect(added.locator('.icon-tile b')).toHaveText('示')
  103 |   await page.reload()
  104 |   await expect(page.locator('#desktopGrid .tag-icon[data-name="示例站点"]')).toBeVisible()
  105 | 
  106 |   await added.click({ button: 'right' })
  107 |   await page.locator('#contextMenu').getByRole('button', { name: '移除图标' }).click()
  108 |   await page.getByRole('dialog', { name: '移除标签图标？' }).getByRole('button', { name: '移除图标' }).click()
  109 |   await expect(page.locator('#desktopGrid .tag-icon[data-name="示例站点"]')).toHaveCount(0)
  110 | })
  111 | 
  112 | test('搜索淡化不匹配图标，Ctrl K 聚焦并回车启动首个匹配', async ({ page }) => {
  113 |   await page.goto('/')
  114 |   const search = page.getByRole('searchbox', { name: '搜索应用' })
  115 |   // 等异步路由挂载完 AppShell 的快捷键监听后再发送按键。
  116 |   await expect(search).toBeVisible()
  117 |   await page.keyboard.press('Control+k')
  118 |   await expect(search).toBeFocused()
  119 |   await search.fill('JSON')
  120 |   await expect(page.getByRole('button', { name: 'JSON 格式化', exact: true })).toHaveCSS('opacity', '1')
  121 |   await expect(page.getByRole('button', { name: '灵感便签', exact: true })).toHaveCSS('opacity', '0.22')
  122 |   await search.press('Enter')
  123 |   await expect(page.getByRole('dialog', { name: 'JSON 格式化' })).toBeVisible()
  124 |   await page.keyboard.press('Escape')
  125 |   await expect(page.getByRole('dialog')).toHaveCount(0)
  126 |   await search.press('Escape')
  127 |   await expect(page.getByRole('button', { name: '灵感便签', exact: true })).toHaveCSS('opacity', '1')
  128 | })
  129 | 
  130 | test('拖动图标重排顺序并在刷新后保持', async ({ page }) => {
  131 |   await page.goto('/')
  132 |   const first = page.getByRole('button', { name: 'JSON 格式化', exact: true })
  133 |   const target = page.getByRole('button', { name: '时间戳转换', exact: true })
  134 |   await first.dragTo(target)
  135 |   await expect(page.getByRole('status')).toContainText('桌面布局已调整')
  136 |   const reordered = await page.locator('#desktopGrid .desk-icon').evaluateAll((els) =>
  137 |     els.map((el) => el.getAttribute('data-name') ?? ''),
  138 |   )
  139 |   expect(reordered.indexOf('JSON 格式化')).toBeGreaterThan(reordered.indexOf('Base64 转图片'))
  140 |   await page.reload()
  141 |   await expect(page.locator('#desktopGrid .desk-icon .icon-label')).toHaveText(reordered)
  142 | })
  143 | 
  144 | test('右键菜单、整理桌面与壁纸主题按原型工作', async ({ page }) => {
  145 |   await page.goto('/')
  146 |   const icon = page.getByRole('button', { name: '星夜漫游', exact: true })
  147 |   await icon.click({ button: 'right' })
  148 |   const menu = page.locator('#contextMenu')
  149 |   await expect(menu).toBeVisible()
  150 |   await expect(menu.getByRole('button')).toHaveText([
  151 |     '打开',
  152 |     '固定到桌面',
  153 |     '整理方式',
  154 |     '新增应用',
  155 |   ])
  156 |   await menu.getByRole('button', { name: '固定到桌面' }).click()
  157 |   await expect(page.getByRole('status')).toContainText('桌面快捷方式已固定')
  158 | 
  159 |   await page.getByRole('button', { name: '桌面设置' }).click()
  160 |   const settings = page.locator('#settingsPanel')
  161 |   await expect(settings).toBeVisible()
  162 |   await expect(settings.getByRole('button', { name: '暮色山湖' })).toHaveClass(/active/)
  163 |   await settings.getByRole('button', { name: '清晨薄雾' }).click()
  164 |   await expect(page.locator('#wallpaper')).toHaveCSS('filter', /hue-rotate\(24deg\)/)
  165 |   await page.reload()
  166 |   await expect(page.locator('#wallpaper')).toHaveCSS('filter', /hue-rotate\(24deg\)/)
  167 | 
  168 |   await page.locator('#organizeBtn').click()
  169 |   await expect(page.locator('#organizeBtn')).toHaveText('完成整理')
  170 |   await expect(page.locator('.desk-icon .icon-remove')).toHaveCount(20)
> 171 |   await expect(page.locator('.icon-remove').first()).toHaveCSS('backdrop-filter', 'blur(12px)')
      |                                                      ^ Error: expect(locator).toHaveCSS(expected) failed
  172 |   // 删除角标约四分之一压在图标右上角，而非悬在格子外。
  173 |   const overlap = await page.locator('.icon-remove').first().evaluate((el) => {
  174 |     const tile = el.closest('.icon-tile')!.getBoundingClientRect()
  175 |     const r = el.getBoundingClientRect()
  176 |     const w = Math.max(0, Math.min(r.right, tile.right) - Math.max(r.left, tile.left))
  177 |     const h = Math.max(0, Math.min(r.bottom, tile.bottom) - Math.max(r.top, tile.top))
  178 |     return (w * h) / (r.width * r.height)
  179 |   })
  180 |   expect(overlap).toBeGreaterThan(0.18)
  181 |   expect(overlap).toBeLessThan(0.35)
  182 |   await page.locator('#organizeBtn').click()
  183 |   await expect(page.locator('#organizeBtn')).toHaveText('整理桌面')
  184 | })
  185 | 
  186 | test('单击打开应用，双击进入编辑面板而不启动应用', async ({ page }) => {
  187 |   await page.goto('/')
  188 |   const icon = page.getByRole('button', { name: 'JSON 格式化', exact: true })
  189 |   await icon.click()
  190 |   await expect(page.getByRole('dialog', { name: 'JSON 格式化' })).toBeVisible()
  191 |   await page.keyboard.press('Escape')
  192 |   await expect(page.getByRole('dialog')).toHaveCount(0)
  193 | 
  194 |   await icon.dblclick()
  195 |   await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  196 |   await expect(page.getByRole('heading', { name: '编辑应用图标' })).toBeVisible()
  197 |   await expect(page.getByRole('dialog', { name: 'JSON 格式化' })).toHaveCount(0)
  198 |   await expect(page.locator('.app-row.current')).toContainText('JSON 格式化')
  199 |   await page.getByRole('button', { name: '关闭' }).click()
  200 | 
  201 |   const tag = page.getByRole('button', { name: 'GitHub', exact: true })
  202 |   await tag.dblclick()
  203 |   await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  204 |   await expect(page.locator('#tagName')).toHaveValue('GitHub')
  205 | })
  206 | 
  207 | test('桌面空白区域右击弹出菜单，首项为新增应用', async ({ page }) => {
  208 |   await page.goto('/')
  209 |   await page.locator('#desktop').click({ button: 'right', position: { x: 20, y: 130 } })
  210 |   const menu = page.locator('#contextMenu')
  211 |   await expect(menu).toBeVisible()
  212 |   await expect(menu.getByRole('button').first()).toHaveText('新增应用')
  213 |   await menu.getByRole('button', { name: '新增应用', exact: true }).click()
  214 |   await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  215 | })
  216 | 
  217 | test('整理桌面时图标右上角出现删除按钮，可移除工具与标签', async ({ page }) => {
  218 |   await page.goto('/')
  219 |   await expect(page.locator('.icon-remove')).toHaveCount(0)
  220 |   await page.locator('#organizeBtn').click()
  221 |   await expect(page.locator('.desk-icon .icon-remove')).toHaveCount(20)
  222 | 
  223 |   const json = page.getByRole('button', { name: 'JSON 格式化', exact: true })
  224 |   await json.locator('.icon-remove').click()
  225 |   await page.getByRole('dialog', { name: '从桌面移除？' }).getByRole('button', { name: '确认移除' }).click()
  226 |   await expect(page.locator('#desktopGrid [data-name="JSON 格式化"]')).toHaveCount(0)
  227 |   await expect(page.locator('.desk-icon .icon-remove')).toHaveCount(19)
  228 | 
  229 |   const github = page.getByRole('button', { name: 'GitHub', exact: true })
  230 |   await github.locator('.icon-remove').click()
  231 |   await page.getByRole('dialog', { name: '移除标签图标？' }).getByRole('button', { name: '移除图标' }).click()
  232 |   await expect(page.locator('#desktopGrid [data-name="GitHub"]')).toHaveCount(0)
  233 | })
  234 | 
  235 | test('Dock 进入应用中心，搜索、详情抽屉与返回桌面', async ({ page }) => {
  236 |   await page.addInitScript(() => sessionStorage.setItem('miledock.web.demo', 'guest'))
  237 |   await page.goto('/')
  238 |   await page.getByRole('button', { name: '我的应用', exact: true }).click()
  239 |   await expect(page).toHaveURL(/#\/appcenter$/)
  240 |   await expect(page.getByRole('heading', { name: '把灵感，变成自己的小应用。' })).toBeVisible()
  241 |   await expect(page.locator('#totalCount')).toContainText('6')
  242 |   await expect(page.locator('.app-card')).toHaveCount(6)
  243 | 
  244 |   await page.locator('#searchInput').fill('知识库')
  245 |   await expect(page.locator('.app-card')).toHaveCount(1)
  246 |   await page.locator('.app-card').first().click()
  247 |   await expect(page.getByRole('dialog', { name: '知识库助手' })).toBeVisible()
  248 |   await expect(page.locator('#detailName')).toHaveText('知识库助手')
  249 |   await page.locator('.drawer-back').click()
  250 |   await expect(page.locator('#detailDrawer')).toBeHidden()
  251 | 
  252 |   await page.locator('.brand-home').click()
  253 |   await expect(page).toHaveURL(/#\/home$/)
  254 |   await expect(page.locator('#desktopGrid')).toBeVisible()
  255 | })
  256 | 
  257 | test('应用中心登录后创建应用并更新统计', async ({ page, request }) => {
  258 |   const username = `e2e${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`
  259 |   const password = 'Mile#E2E2026'
  260 |   const res = await request.post('/client-api/auth/register', { data: { username, password } })
  261 |   expect(res.ok()).toBe(true)
  262 | 
  263 |   await page.goto('/#/appcenter')
  264 |   await expect(page).toHaveURL(/#\/home$/)
  265 |   const login = page.getByRole('dialog', { name: '登录 MileDock' })
  266 |   await login.getByLabel('账号', { exact: true }).fill(username)
  267 |   await login.getByLabel('密码', { exact: true }).fill(password)
  268 |   await login.getByRole('button', { name: '账密登录', exact: true }).click()
  269 |   await expect(page).toHaveURL(/#\/appcenter$/)
  270 |   await expect(page.locator('#topLoginBtn')).toHaveCount(0)
  271 | 
```