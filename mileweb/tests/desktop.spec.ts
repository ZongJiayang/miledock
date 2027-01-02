import { expect, test } from '@playwright/test'
import { openAppCenter, stubAppCenter } from './appcenter-fixture'
import { stubAuth } from './auth-fixture'

const prototypeIcons = [
  'JSON 格式化',
  'Base64 转图片',
  '星夜漫游',
  '家庭现金流',
  '番茄专注钟',
  '时间戳转换',
  '图片压缩',
  '灵感便签',
]

/** 与 v3 原型一致：视口内不出现滚动条，所有图标可见。 */
async function checkViewport(page: import('@playwright/test').Page) {
  await expect.poll(() =>
    page.evaluate(() =>
      document.documentElement.scrollWidth <= innerWidth &&
      document.documentElement.scrollHeight <= innerHeight &&
      document.querySelectorAll('#desktopGrid .desk-icon').length > 0),
  ).toBe(true)
}

test('按原型展示壁纸、顶部信息、三类共 20 个图标与 Dock，多尺寸无溢出', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/')
  await expect(page.locator('#clock')).toBeVisible()
  await expect(page.locator('#date')).toContainText('星期')
  await expect(page.locator('#greeting')).not.toBeEmpty()
  await expect(page.locator('.top-brand')).toHaveText('MileDock')
  await expect(page.locator('.desktop-top')).toContainText('我的空间')
  await expect(page.locator('.wallpaper')).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect(page.locator('.wallpaper img')).toHaveCount(0)
  await expect(page.locator('#desktopGrid .desk-icon')).toHaveCount(20)
  await expect(page.locator('#desktopGrid [data-category="self"]')).toHaveCount(3)
  await expect(page.locator('#desktopGrid [data-category="tag"]')).toHaveCount(12)
  await expect(page.locator('#desktopGrid [data-category="library"]')).toHaveCount(5)
  await expect(page.locator('#desktopGrid .desk-icon .icon-label').first()).toHaveText(prototypeIcons[0])
  await expect(page.locator('.dock-btn')).toHaveCount(5)
  await expect(page.locator('#organizeBtn')).toHaveText('整理桌面')
  await checkViewport(page)
  for (const [width, height] of [[960, 620], [700, 680], [360, 640]]) {
    await page.setViewportSize({ width, height })
    await checkViewport(page)
  }
})

test('宽屏应用区排列精致，标签类图标支持编辑', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/')
  const grid = page.locator('#desktopGrid')
  const tags = grid.locator('.tag-icon')
  await expect(grid).toBeVisible()
  await expect(grid).toHaveCSS('background-color', 'rgba(0, 0, 0, 0)')
  const gridBox = (await grid.boundingBox())!
  expect(gridBox.width).toBeCloseTo(1440 * 0.8, 0)
  await expect(grid.locator('.desktop-folder')).toHaveCount(4)
  await expect(grid.getByRole('region', { name: '开发工具' }).getByRole('button', { name: 'GitHub' })).toBeVisible()
  await expect(tags).toHaveCount(12)
  await expect(grid.locator('.desk-icon')).toHaveCount(20)
  await expect.poll(() => tags.locator('img').evaluateAll(
    icons => icons.every(icon => icon instanceof HTMLImageElement && icon.complete && icon.naturalWidth > 0),
  )).toBe(true)

  await tags.filter({ hasText: 'GitHub' }).click({ button: 'right' })
  const menu = page.locator('#contextMenu')
  await expect(menu.getByRole('button')).toHaveText(['打开链接', '编辑图标', '移除图标', '新增应用'])
  await menu.getByRole('button', { name: '编辑图标' }).click()
  await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  await expect(page.locator('#tagName')).toHaveValue('GitHub')
  await page.getByRole('button', { name: '关闭' }).click()

  await expect(page.locator('.desk-filters')).toHaveCount(0)

  await page.setViewportSize({ width: 360, height: 640 })
  await checkViewport(page)
  expect((await grid.boundingBox())!.width).toBeCloseTo(360 * 0.9, 0)
  await page.getByRole('searchbox', { name: '搜索应用' }).fill('JSON')
  await expect(tags.filter({ hasText: 'GitHub' })).toHaveCSS('opacity', '0.22')
})

test('按自定义图标面板创建标签类应用并持久化，也可移除', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('button', { name: '桌面设置' }).click()
  await page.locator('#settingsPanel').getByRole('button', { name: '新增应用' }).click()
  const dialog = page.getByRole('dialog', { name: '自定义图标' })
  await expect(dialog).toBeVisible()

  await dialog.locator('#tagUrl').fill('https://example.com')
  await dialog.getByRole('button', { name: '获取图标' }).click()
  await expect(dialog.locator('#tagName')).toHaveValue('example.com')
  await dialog.locator('#tagName').fill('示例站点')
  await dialog.getByRole('button', { name: '文字图标' }).click()
  await dialog.locator('#tagText').fill('示')
  await dialog.getByRole('button', { name: '天蓝' }).click()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).toBeHidden()

  const added = page.locator('#desktopGrid .tag-icon[data-name="示例站点"]')
  await expect(added).toHaveAttribute('data-category', 'tag')
  await expect(added.locator('.icon-tile b')).toHaveText('示')
  await page.reload()
  await expect(page.locator('#desktopGrid .tag-icon[data-name="示例站点"]')).toBeVisible()

  await added.click({ button: 'right' })
  await page.locator('#contextMenu').getByRole('button', { name: '移除图标' }).click()
  await page.getByRole('dialog', { name: '移除标签图标？' }).getByRole('button', { name: '移除图标' }).click()
  await expect(page.locator('#desktopGrid .tag-icon[data-name="示例站点"]')).toHaveCount(0)
})

test('搜索淡化不匹配图标，Ctrl K 聚焦并回车启动首个匹配', async ({ page }) => {
  await page.goto('/')
  const search = page.getByRole('searchbox', { name: '搜索应用' })
  // 等异步路由挂载完 AppShell 的快捷键监听后再发送按键。
  await expect(search).toBeVisible()
  await page.keyboard.press('Control+k')
  await expect(search).toBeFocused()
  await search.fill('JSON')
  await expect(page.getByRole('button', { name: 'JSON 格式化', exact: true })).toHaveCSS('opacity', '1')
  await expect(page.getByRole('button', { name: '灵感便签', exact: true })).toHaveCSS('opacity', '0.22')
  await search.press('Enter')
  await expect(page.getByRole('dialog', { name: 'JSON 格式化' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await search.press('Escape')
  await expect(page.getByRole('button', { name: '灵感便签', exact: true })).toHaveCSS('opacity', '1')
})

test('可创建和重命名文件夹，拖动应用归组后刷新仍保留', async ({ page }) => {
  await page.setViewportSize({ width: 1600, height: 900 })
  await page.goto('/')
  await page.getByRole('button', { name: '新建文件夹' }).click()
  let dialog = page.getByRole('dialog', { name: '新建桌面文件夹' })
  await dialog.getByLabel('文件夹名称').fill('日常常用')
  await dialog.getByRole('button', { name: '保存' }).click()
  await page.locator('#organizeBtn').click()

  const source = page.getByRole('button', { name: 'JSON 格式化', exact: true })
  const folder = page.getByRole('region', { name: '日常常用' })
  await source.dragTo(folder.getByRole('button', { name: '展开文件夹 日常常用' }))
  await expect(folder.getByRole('button', { name: 'JSON 格式化', exact: true })).toBeVisible()
  await folder.getByRole('button', { name: '编辑文件夹 日常常用' }).click()
  dialog = page.getByRole('dialog', { name: '编辑桌面文件夹' })
  await dialog.getByLabel('文件夹名称').fill('精选应用')
  await dialog.getByRole('button', { name: '保存' }).click()
  await page.reload()
  await expect(page.getByRole('region', { name: '精选应用' }).getByRole('button', { name: 'JSON 格式化', exact: true })).toBeVisible()
})

test('右键菜单与整理桌面按原型工作', async ({ page }) => {
  await page.goto('/')
  const icon = page.getByRole('button', { name: '星夜漫游', exact: true })
  await icon.click({ button: 'right' })
  const menu = page.locator('#contextMenu')
  await expect(menu).toBeVisible()
  await expect(menu.getByRole('button')).toHaveText([
    '打开',
    '在新标签页打开',
    '编辑图标',
    '整理桌面',
    '新增应用',
  ])
  await menu.getByRole('button', { name: '编辑图标' }).click()
  await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  await page.getByRole('button', { name: '关闭' }).click()

  await page.locator('#organizeBtn').click()
  await expect(page.locator('#organizeBtn')).toHaveText('完成整理')
  await expect(page.locator('.desk-icon .icon-remove')).toHaveCount(20)
  const remove = page.locator('.icon-remove').first()
  // 减号保持小尺寸，点击区仍有 28px，并锚在图标右上角。
  await expect(remove).toHaveCSS('width', '28px')
  expect(await remove.evaluate((button) => getComputedStyle(button, '::after').height)).toBe('2px')
  const inCorner = await remove.evaluate((button) => {
    const tile = button.closest('.icon-tile')!.getBoundingClientRect()
    const rect = button.getBoundingClientRect()
    const x = rect.left + rect.width / 2
    const y = rect.top + rect.height / 2
    return x > tile.left + tile.width / 2 && x <= tile.right &&
      y >= tile.top && y < tile.top + tile.height / 2
  })
  expect(inCorner).toBe(true)
  await page.locator('#organizeBtn').click()
  await expect(page.locator('#organizeBtn')).toHaveText('整理桌面')
})

test('自定义图标弹窗固定框高，切库与应用范围只换内容不改框高', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.goto('/')
  await page.getByRole('button', { name: '桌面设置' }).click()
  await page.locator('#settingsPanel').getByRole('button', { name: '新增应用' }).click()
  const dialog = page.getByRole('dialog', { name: '自定义图标' })
  await expect(dialog).toBeVisible()
  const nav = dialog.getByRole('navigation', { name: '图标分类' })
  await expect(nav.getByRole('button')).toHaveText(['组件库 (Widgets)', '应用库 (Apps)', '自定义书签'])
  const boxHeight = () => dialog.evaluate((el) => el.clientHeight)
  const box = await boxHeight()
  expect(box).toBeGreaterThan(0)
  await nav.getByRole('button', { name: '组件库' }).click()
  await expect(dialog.getByRole('heading', { name: '组件库' })).toBeVisible()
  expect(await boxHeight()).toBeCloseTo(box, 0)
  await nav.getByRole('button', { name: '应用库' }).click()
  await expect(dialog.getByRole('button', { name: /我的应用/ })).toBeVisible()
  await expect(dialog.getByRole('button', { name: /全部应用/ })).toBeVisible()
  await expect(dialog.locator('.app-row').first()).toContainText('JSON 格式化')
  await dialog.getByRole('button', { name: /全部应用/ }).click()
  const count = await dialog.locator('.app-row').count()
  expect(count).toBeGreaterThan(3)
  expect(await boxHeight()).toBeCloseTo(box, 0)
  await nav.getByRole('button', { name: '自定义书签' }).click()
  await expect(dialog.locator('#tagUrl')).toBeVisible()
  await dialog.getByRole('button', { name: /管理书签/ }).click()
  await expect(dialog.getByRole('heading', { name: '已有书签' })).toBeVisible()
  expect(await boxHeight()).toBeCloseTo(box, 0)
})

test('单击打开应用，双击进入编辑面板而不启动应用', async ({ page }) => {
  await page.goto('/')
  const icon = page.getByRole('button', { name: 'JSON 格式化', exact: true })
  await icon.click()
  const dialog = page.getByRole('dialog', { name: 'JSON 格式化' })
  const title = dialog.locator('.run-header')
  await expect(title).toBeHidden()
  await page.mouse.move(60, 3)
  await expect(title.getByRole('heading', { name: 'JSON 格式化' })).toBeVisible()
  await expect(title.locator('small')).toContainText('内置工具')
  await expect(title.getByRole('button', { name: '分享' })).toHaveCount(0)
  await page.mouse.move(80, 260)
  await expect(title).toBeHidden()
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toHaveCount(0)

  await icon.dblclick()
  await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  // 顶部标题区已移除：双击内置组件应直接定位到组件库并高亮当前行
  await expect(
    page.getByRole('dialog', { name: '自定义图标' }).getByRole('button', { name: /组件库/ }),
  ).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByRole('dialog', { name: 'JSON 格式化' })).toHaveCount(0)
  await expect(page.locator('.app-row.current')).toContainText('JSON 格式化')
  await page.getByRole('button', { name: '关闭' }).click()

  const tag = page.getByRole('button', { name: 'GitHub', exact: true })
  await tag.dblclick()
  await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  await expect(page.locator('#tagName')).toHaveValue('GitHub')
})

test('桌面右键可在新标签页运行工具，标题栏随鼠标显隐', async ({ page, context }) => {
  await page.goto('/#/home')
  await page.getByRole('button', { name: 'JSON 格式化', exact: true }).click({ button: 'right' })
  const opened = context.waitForEvent('page')
  await page.locator('#contextMenu').getByRole('button', { name: '在新标签页打开' }).click()
  const tab = await opened
  await expect(tab).toHaveURL(/#\/run\/tool\?id=0$/)
  const app = tab.getByRole('dialog', { name: 'JSON 格式化' })
  await expect(app.getByLabel('JSON 数据')).toBeVisible()
  const title = app.locator('.run-header')
  await expect(title).toBeHidden()
  await tab.mouse.move(60, 3)
  await expect(title.getByRole('heading')).toHaveText('JSON 格式化')
  await tab.mouse.move(70, 200)
  await expect(title).toBeHidden()
  await tab.keyboard.press('Tab')
  await app.getByRole('button', { name: '显示应用标题栏' }).focus()
  await expect(title).toBeVisible()
  await expect(page).toHaveURL(/#\/home$/)
  expect(await tab.evaluate(() => window.opener)).toBeNull()
  await tab.close()
})

test('桌面空白区域右击弹出菜单，首项为新增应用', async ({ page }) => {
  await page.goto('/')
  await page.locator('#desktop').click({ button: 'right', position: { x: 20, y: 130 } })
  const menu = page.locator('#contextMenu')
  await expect(menu).toBeVisible()
  await expect(menu.getByRole('button').first()).toHaveText('新增应用')
  await menu.getByRole('button', { name: '新增应用', exact: true }).click()
  await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
})

test('整理桌面时图标右上角出现删除按钮，可移除工具与标签', async ({ page }) => {
  await page.goto('/')
  await expect(page.locator('.icon-remove')).toHaveCount(0)
  await page.locator('#organizeBtn').click()
  await expect(page.locator('.desk-icon .icon-remove')).toHaveCount(20)

  const json = page.getByRole('button', { name: 'JSON 格式化', exact: true })
  await json.locator('.icon-remove').click()
  await page.getByRole('dialog', { name: '从桌面移除？' }).getByRole('button', { name: '确认移除' }).click()
  await expect(page.locator('#desktopGrid [data-name="JSON 格式化"]')).toHaveCount(0)
  await expect(page.locator('.desk-icon .icon-remove')).toHaveCount(19)

  const github = page.getByRole('button', { name: 'GitHub', exact: true })
  await github.locator('.icon-remove').click()
  await page.getByRole('dialog', { name: '移除标签图标？' }).getByRole('button', { name: '移除图标' }).click()
  await expect(page.locator('#desktopGrid [data-name="GitHub"]')).toHaveCount(0)
})

test('Dock 进入应用中心，搜索、进入应用工作台与返回桌面', async ({ page }) => {
  await openAppCenter(page, '/#/home')
  await expect(page).toHaveURL(/#\/appcenter$/)
  await expect(page.getByRole('heading', { level: 1, name: '我的应用' })).toBeVisible()
  await expect(page.locator('#totalCount')).toContainText('6')
  await expect(page.locator('.app-card')).toHaveCount(6)

  await page.locator('#searchInput').fill('知识库')
  await expect(page.locator('.app-card')).toHaveCount(1)
  await page.locator('.app-card').getByRole('link', { name: '知识库助手' }).click()
  await expect(page).toHaveURL(/#\/appcenter\/apps\/knowledge-hub$/)
  await expect(page.locator('.app-workspace')).toBeVisible()
  await expect(page.locator('#detailName')).toHaveText('知识库助手')
  await expect(page.locator('.app-workspace').getByRole('button', { name: '上传 HTML 或 ZIP' })).toBeVisible()
  await page.getByRole('link', { name: '返回我的应用' }).click()
  await expect(page.locator('.app-workspace')).toBeHidden()
  await expect(page.locator('#searchInput')).toHaveValue('知识库')

  await page.locator('.brand-home').click()
  await expect(page).toHaveURL(/#\/home$/)
  await expect(page.locator('#desktopGrid')).toBeVisible()
})

test('应用中心登录后创建应用并更新统计', async ({ page }) => {
  const { username, password, token } = await stubAuth(page)
  await stubAppCenter(page, token)

  await page.goto('/#/appcenter')
  await expect(page).toHaveURL(/#\/home$/)
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(username)
  await login.getByLabel('密码', { exact: true }).fill(password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await expect(page).toHaveURL(/#\/appcenter$/)
  await expect(page.locator('#topLoginBtn')).toHaveCount(0)

  await page.locator('#createBtn').click()
  await expect(page.getByRole('dialog', { name: '创建应用' })).toBeVisible()
  await page.locator('#appName').fill('我的学习搭子')
  await page.locator('#appDesc').fill('整理课程笔记')
  await page.route('**/clientApi/appCenter/create', (route) =>
    route.fulfill({ json: { code: 500, msg: '暂时无法创建' } }), { times: 1 })
  await page.locator('#confirmCreate').click()
  await expect(page.locator('#createModal').getByRole('alert')).toHaveText('暂时无法创建')
  await expect(page.locator('#appName')).toHaveValue('我的学习搭子')
  await page.locator('#confirmCreate').click()
  await expect(page.locator('#totalCount')).toContainText('7')
  await expect(page.locator('.app-card').first()).toContainText('我的学习搭子')
  await page.addInitScript(() => {
    localStorage.setItem('miledock.web.centerApps', JSON.stringify([{ name: '旧本地卡片', appCode: 'local' }]))
  })
  await page.route('**/clientApi/appCenter/list', (route) =>
    route.fulfill({ json: { code: 500, msg: '暂时无法加载' } }), { times: 1 })
  await page.reload()
  await expect(page.getByRole('alert').filter({ hasText: '暂时无法加载' })).toBeVisible()
  await expect(page.locator('.app-card')).toHaveCount(0)
  await page.getByRole('button', { name: '重新加载' }).click()
  await expect(page.locator('[data-code="server-app-6"]')).toContainText('整理课程笔记')
  await expect(page.getByText('旧本地卡片')).toHaveCount(0)

  await page.getByRole('navigation', { name: '应用中心菜单' }).getByRole('button', { name: '账号与安全' }).click()
  await page.getByRole('button', { name: '退出登录', exact: true }).click()
  await page.getByRole('dialog', { name: '退出登录？' }).getByRole('button', { name: '退出登录', exact: true }).click()
  await expect(page).toHaveURL(/#\/home$/)
  await expect(page.locator('.app-center-page')).toHaveCount(0)
})

test('我的空间：Dock 新增应用、搜索清除与无结果空状态', async ({ page }) => {
  await page.goto('/')
  await expect(page.locator('.dock-btn')).toHaveCount(5)
  await page.locator('.dock-btn[aria-label="新增应用"]').click()
  await expect(page.getByRole('dialog', { name: '自定义图标' })).toBeVisible()
  await page.getByRole('button', { name: '关闭' }).click()
  const search = page.getByRole('searchbox', { name: '搜索应用' })
  await search.fill('不存在的图标xyz')
  await expect(page.locator('.desk-empty')).toContainText('没有找到')
  await expect(page.getByRole('button', { name: '清除搜索' })).toBeVisible()
  await page.getByRole('button', { name: '清除搜索' }).click()
  await expect(search).toHaveValue('')
  await expect(page.locator('.desk-empty')).toHaveCount(0)
  // 建议下拉在输入聚焦时打开，会盖住下方筛选条，先按 Esc 收起再点筛选。
  await page.keyboard.press('Escape')
  await expect(page.locator('.desk-filters')).toHaveCount(0)
  await page.locator('.dock-btn[aria-label="新增应用"]').click()
  await page.getByRole('dialog', { name: '自定义图标' }).getByRole('button', { name: /应用库/ }).click()
  await expect(page.getByRole('dialog', { name: '自定义图标' }).locator('.app-row').first()).toBeVisible()
})
