import { chromium } from 'playwright'
const base = 'http://localhost:5178'
const browser = await chromium.launch({ channel: 'chrome' })
const page = await (await browser.newContext({ viewport: { width: 1440, height: 900 } })).newPage()
const errors = []
page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()) })
page.on('pageerror', (e) => errors.push('PAGEERROR ' + e.message))
const top = () => page.evaluate(() => { const r = document.getElementById('app').querySelector(':scope > .top').getBoundingClientRect(); const cs = getComputedStyle(document.getElementById('app').querySelector(':scope > .top')); const p = document.getElementById('pageScroll9').getBoundingClientRect(); const st = document.getElementById('deskStage9')?.getBoundingClientRect(); return { topBottom: Math.round(r.bottom), position: cs.position, pageTop: Math.round(p.top), pageH: Math.round(p.height), stage: st && [Math.round(st.width), Math.round(st.height)], barOpen: document.body.classList.contains('barOpen9'), body: document.body.className, edgeTab: document.querySelector('.workReveal9').tabIndex } })
const settled = async (ms = 900) => { await page.mouse.move(720, 700); await page.waitForTimeout(ms) }
const hoverTop = async () => { await page.mouse.move(720, 2); await page.waitForTimeout(500) }

await page.goto(base + '/#/home'); await page.waitForTimeout(1300)
console.log('home 初始     ', JSON.stringify(await top()))
await hoverTop(); console.log('home 移到顶部', JSON.stringify(await top()))
await page.screenshot({ path: 'test-results/shots/home-topbar-open.png' })
await page.mouse.move(720, 60); await page.waitForTimeout(300); console.log('home 栏内     ', JSON.stringify(await top()))
await settled(); console.log('home 离开后   ', JSON.stringify(await top()))
await page.screenshot({ path: 'test-results/shots/home-topbar-hidden.png' })
await hoverTop(); await page.mouse.click(720, 500); await page.waitForTimeout(400); console.log('home 点击外部', JSON.stringify(await top()))

await page.goto(base + '/#/explore'); await page.waitForTimeout(800)
console.log('explore       ', JSON.stringify(await top()))
await page.goto(base + '/#/profile'); await page.waitForTimeout(800)
console.log('profile       ', JSON.stringify(await top())); await page.keyboard.press('Escape'); await page.waitForTimeout(400); console.log('profile 关登录窗', JSON.stringify(await top()))
await page.goto(base + '/#/studio'); await page.waitForTimeout(800)
console.log('studio 初始   ', JSON.stringify(await top()))
await hoverTop(); console.log('studio 顶部   ', JSON.stringify(await top()))
await settled(1200); console.log('studio 离开后 ', JSON.stringify(await top()))
console.log('ERRORS', JSON.stringify(errors))
await browser.close()
