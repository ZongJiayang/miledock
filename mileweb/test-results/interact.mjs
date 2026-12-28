import { chromium } from 'playwright'
const base = 'http://localhost:5178'
const browser = await chromium.launch({ channel: 'chrome' })
const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
const page = await ctx.newPage()
const errors = []
const log = (...a) => console.log(...a)
page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()) })
page.on('pageerror', (e) => errors.push('PAGEERROR ' + e.message))
const step = async (name, fn) => { try { await fn(); log('OK  ', name) } catch (e) { log('FAIL', name, '::', String(e.message).split('\n')[0]) } }
const pos = () => page.evaluate(() => JSON.parse(localStorage.getItem('miledock.web.v1') || '{}').desktop?.positions || JSON.parse(localStorage.getItem('miledock.web.v1') || '{}').desktop)
const overlaps = () => page.evaluate(() => { const rs = [...document.querySelectorAll('.launch')].map((e) => e.getBoundingClientRect()); let n = 0; for (let i = 0; i < rs.length; i++) for (let j = i + 1; j < rs.length; j++) { const a = rs[i], b = rs[j]; if (a.left < b.right - 2 && b.left < a.right - 2 && a.top < b.bottom - 2 && b.top < a.bottom - 2) n++ } const st = document.getElementById('deskStage9').getBoundingClientRect(); const out = rs.filter((r) => r.left < st.left - 1 || r.right > st.right + 1 || r.top < st.top - 1 || r.bottom > st.bottom + 1).length; return { icons: rs.length, overlaps: n, outOfBounds: out, pagerVisible: getComputedStyle(document.getElementById('deskPager9')).visibility } })

await page.goto(base + '/#/home'); await page.waitForTimeout(1200)
await step('登录：打开窗口并一键体验登录', async () => {
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.locator('dialog#auth[open]').waitFor({ timeout: 3000 })
  await page.getByRole('button', { name: /一键体验登录/ }).click()
  await page.waitForTimeout(400)
  if (await page.locator('dialog#auth[open]').count()) throw new Error('登录窗口未关闭')
})
await step('点击图标运行工具', async () => {
  await page.locator('.launch[title="JSON 格式化"]').click()
  await page.locator('dialog[open]').waitFor({ timeout: 3000 })
  log('     运行窗口:', (await page.locator('dialog[open]').innerText()).replace(/\s+/g, ' ').slice(0, 60))
  await page.keyboard.press('Escape'); await page.waitForTimeout(300)
  if (await page.locator('dialog[open]').count()) throw new Error('Esc 未关闭')
})
await step('拖拽图标并持久化', async () => {
  const el = page.locator('.launch[title="贪吃蛇"]'); const b = await el.boundingBox()
  await page.mouse.move(b.x + 20, b.y + 20); await page.mouse.down()
  await page.mouse.move(b.x - 200, b.y + 120, { steps: 8 }); await page.mouse.up(); await page.waitForTimeout(500)
  const nb = await el.boundingBox(); const d = await pos()
  if (Math.abs(nb.x - (b.x - 200)) > 12 || Math.abs(nb.y - (b.y + 120)) > 12) throw new Error(`位移不符 ${JSON.stringify({ b, nb })}`)
  log('     位置:', JSON.stringify((d.positions || d)[6] ?? d))
})
await step('拖出边界被限制', async () => {
  const el = page.locator('.launch[title="贪吃蛇"]'); const b = await el.boundingBox()
  await page.mouse.move(b.x + 20, b.y + 20); await page.mouse.down()
  await page.mouse.move(b.x + 20, -200, { steps: 6 }); await page.mouse.move(b.x + 20, 900, { steps: 6 }); await page.mouse.up(); await page.waitForTimeout(400)
  const o = await overlaps(); log('     ', JSON.stringify(o)); if (o.outOfBounds || o.overlaps) throw new Error('越界或重叠')
})
await step('窗口缩放后自动适配', async () => {
  for (const [w, h] of [[1100, 700], [800, 600], [1440, 900]]) {
    await page.setViewportSize({ width: w, height: h }); await page.waitForTimeout(700)
    const o = await overlaps(); const doc = await page.evaluate(() => [document.documentElement.scrollWidth, innerWidth, document.documentElement.scrollHeight, innerHeight])
    log(`     ${w}x${h}`, JSON.stringify(o), JSON.stringify(doc))
    if (o.overlaps || o.outOfBounds) throw new Error('缩放后重叠或越界')
  }
})
await step('刷新后位置保持', async () => {
  await page.reload(); await page.waitForTimeout(1200)
  const nb = await page.locator('.launch[title="贪吃蛇"]').boundingBox(); log('     贪吃蛇刷新后 y =', Math.round(nb.y))
})
await step('搜索过滤桌面工具', async () => {
  await page.keyboard.press('Control+k'); await page.waitForTimeout(200)
  await page.keyboard.type('贪'); await page.waitForTimeout(400)
  const n = await page.locator('.launch').count(); log('     匹配数', n); if (n !== 1) throw new Error('过滤结果不对')
  await page.keyboard.press('Escape')
})
await step('右键菜单', async () => {
  await page.locator('.launch[title="贪吃蛇"]').click({ button: 'right' }); await page.waitForTimeout(300)
  const m = page.locator('.menu.show'); log('     菜单项:', (await m.innerText()).replace(/\s+/g, ' ').slice(0, 80)); if (!(await m.count())) throw new Error('菜单未出现')
  await page.keyboard.press('Escape'); await page.waitForTimeout(200)
})
await step('桌面设置侧边栏', async () => {
  await page.locator('#deskSettings9').click(); await page.waitForTimeout(400)
  const dlg = page.locator('dialog[open]'); log('     设置栏:', (await dlg.innerText()).replace(/\s+/g, ' ').slice(0, 90)); if (!(await dlg.count())) throw new Error('设置栏未打开')
  await page.locator('dialog[open]').getByRole('button', { name: /紧凑/ }).first().click(); await page.waitForTimeout(300)
  await page.locator('dialog[open]').getByRole('button', { name: /标准/ }).first().click(); await page.waitForTimeout(200)
  await page.keyboard.press('Escape'); await page.waitForTimeout(200)
})
await step('Ctrl+K 跳回个人空间', async () => {
  await page.goto(base + '/#/explore'); await page.waitForTimeout(500)
  await page.keyboard.press('Control+k'); await page.waitForTimeout(500)
  if (!page.url().endsWith('/home')) throw new Error('未回到 home，当前 ' + page.url())
  if (await page.evaluate(() => document.activeElement?.id) !== 'q') throw new Error('搜索框未聚焦')
})
await page.screenshot({ path: 'test-results/shots/home-dragged.png' })

await page.goto(base + '/#/explore'); await page.waitForTimeout(900)
await step('工具集：卡片详情、收藏、添加', async () => {
  const card = page.locator('#tools8 > *').first(); log('     卡片数', await page.locator('#tools8 > *').count())
  await card.click(); await page.waitForTimeout(400)
  const dlg = page.locator('dialog[open]'); if (!(await dlg.count())) throw new Error('详情未打开')
  log('     详情:', (await dlg.innerText()).replace(/\s+/g, ' ').slice(0, 70))
  const favBtn = dlg.getByRole('button', { name: /收藏/ }).first(); await favBtn.click(); await page.waitForTimeout(300)
  log('     收藏后按钮:', (await dlg.getByRole('button', { name: /收藏|已收藏/ }).first().innerText()))
  const addBtn = dlg.getByRole('button', { name: /添加|已添加|打开/ }).first(); await addBtn.click(); await page.waitForTimeout(400)
  log('     添加后:', (await page.locator('dialog[open]').count()) ? '弹窗仍打开: ' + (await page.locator('dialog[open]').innerText()).replace(/\s+/g, ' ').slice(0, 50) : '弹窗已关闭')
  await page.keyboard.press('Escape')
})
await step('工具集：搜索与排序', async () => {
  await page.locator('#q').fill('JSON'); await page.waitForTimeout(400); log('     搜索 JSON →', await page.locator('#tools8 > *').count())
  await page.locator('#q').fill('zzzz'); await page.waitForTimeout(400); log('     搜索 zzzz →', await page.locator('#tools8 > *').count(), (await page.locator('#tools8').innerText()).replace(/\s+/g, ' ').slice(0, 30))
  await page.locator('#q').fill('')
})
await step('主题切换', async () => { await page.locator('#themeBtn').click(); await page.waitForTimeout(400); log('     html class:', await page.evaluate(() => document.documentElement.className)); await page.screenshot({ path: 'test-results/shots/explore-dark.png' }); await page.locator('#themeBtn').click() })

await page.goto(base + '/#/studio'); await page.waitForTimeout(900)
await step('工作台：顶部感应显示工作栏', async () => {
  const hidden = await page.evaluate(() => getComputedStyle(document.getElementById('workActions9')).transform)
  await page.mouse.move(720, 4); await page.waitForTimeout(700)
  const shown = await page.evaluate(() => document.getElementById('workActions9').getBoundingClientRect().bottom)
  log('     显示前', hidden.slice(0, 40), '→ 显示后底边', Math.round(shown)); if (shown < 20) throw new Error('工作栏未显示')
  await page.mouse.move(720, 600); await page.waitForTimeout(900)
  const after = await page.evaluate(() => document.getElementById('workActions9').getBoundingClientRect().bottom); log('     离开后底边', Math.round(after))
})
await step('工作台：打开编辑器（Monaco）', async () => {
  await page.getByRole('button', { name: '编辑', exact: true }).first().click(); await page.waitForTimeout(3500)
  const mono = await page.locator('.monaco-editor').count(); const dlg = await page.locator('dialog[open]').count()
  log('     monaco', mono, 'dialog', dlg); await page.screenshot({ path: 'test-results/shots/editor.png' })
  if (!mono && !dlg) throw new Error('编辑器未出现')
})
log('ERRORS', JSON.stringify(errors))
await browser.close()
