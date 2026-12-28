import { chromium } from 'playwright'
const base = 'http://localhost:5178'
const browser = await chromium.launch({ channel: 'chrome' })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
const errors = []
page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()) })
page.on('pageerror', (e) => errors.push('PAGEERROR ' + e.message))
const routes = process.argv.slice(2).length ? process.argv.slice(2) : ['home', 'explore', 'games', 'fav', 'studio', 'space', 'history', 'data', 'profile']
for (const r of routes) {
  await page.goto(base + '/#' + r)
  await page.waitForTimeout(1000)
  await page.screenshot({ path: `test-results/shots/${r}.png` })
  const info = await page.evaluate(() => ({
    h1: document.querySelector('h1')?.textContent?.trim().slice(0, 30),
    doc: [document.documentElement.scrollWidth, innerWidth, document.documentElement.scrollHeight, innerHeight],
    page: (() => { const p = document.getElementById('pageScroll9'); return p && [p.scrollWidth, p.clientWidth, p.scrollHeight, p.clientHeight] })(),
    body: document.body.className,
  }))
  console.log(r, JSON.stringify(info))
}
console.log('ERRORS', JSON.stringify(errors, null, 1))
await browser.close()
