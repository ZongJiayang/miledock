import { expect, test } from '@playwright/test'

// 1×1 透明 PNG，模拟远程站点图标。
const png = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
  'base64',
)

test('我的空间远程图标首次加载后缓存，切换页面和刷新不再重复请求', async ({ page }) => {
  let iconRequests = 0
  await page.route('**/favicon-cache-test.png', (route) => {
    iconRequests++
    return route.fulfill({
      status: 200,
      headers: { 'content-type': 'image/png', 'access-control-allow-origin': '*' },
      body: png,
    })
  })
  await page.route('**/clientApi/defaultTag/list', (route) => route.fulfill({
    json: {
      code: 0,
      msg: '',
      data: [{
        id: 1,
        name: '缓存站点',
        url: 'https://cache.example.com',
        icon: `${new URL(page.url() || 'http://127.0.0.1:5173').origin}/favicon-cache-test.png`,
        color: '#e2e8ef',
        groupName: null,
        status: 'ENABLED',
        visible: true,
        sort: 10,
      }],
    },
  }))

  await page.goto('/')
  const tag = page.locator('#desktopGrid .tag-icon[data-name="缓存站点"]')
  await expect(tag).toBeVisible()
  await expect(tag.locator('img')).toHaveAttribute('src', /favicon-cache-test\.png/)
  await expect.poll(() => tag.locator('img').evaluate(
    (image) => image instanceof HTMLImageElement && image.complete && image.naturalWidth > 0,
  )).toBe(true)

  // 切到应用中心再回到我的空间，继续复用同一份缓存。
  const before = iconRequests
  await page.evaluate(() => { location.hash = '#/appcenter' })
  await page.evaluate(() => { location.hash = '#/home' })
  await expect(tag).toBeVisible()
  await page.reload()
  await expect(tag).toBeVisible()
  await expect(tag.locator('img')).toHaveAttribute('src', /^data:image\/png;base64,/)
  await expect.poll(() => tag.locator('img').evaluate(
    (image) => image instanceof HTMLImageElement && image.complete && image.naturalWidth > 0,
  )).toBe(true)
  expect(iconRequests).toBe(before)
})
