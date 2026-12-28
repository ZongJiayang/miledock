import { chromium } from 'playwright'
const browser = await chromium.launch({ channel: 'chrome' })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
const errors = []
page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()) })
page.on('pageerror', (e) => errors.push('PAGEERROR ' + e.message))
await page.goto('http://localhost:5178/#/home')
await page.waitForTimeout(1500)
console.log('canvas', await page.evaluate(() => { const c = document.getElementById('dawn'); return [c.width, c.height, c.getBoundingClientRect().width] }))
console.log('launch', await page.evaluate(() => document.querySelectorAll('.launch').length), 'errors', errors)
await page.screenshot({ path: 'test-results/shots/home.png' })
await browser.close()
