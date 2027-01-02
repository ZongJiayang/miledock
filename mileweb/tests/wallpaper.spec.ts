import { expect, test, type Page } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'

async function openLibrary(page: Page) {
  await page.getByRole('button', { name: '桌面设置' }).click()
  await page.getByRole('button', { name: '壁纸库' }).click()
  const library = page.getByRole('dialog', { name: '壁纸库' })
  await expect(library).toBeVisible()
  return library
}

test('内置壁纸按需加载高清图，应用后同步工作台并可恢复默认', async ({ page }) => {
  const images: string[] = []
  page.on('request', (request) => {
    const path = new URL(request.url()).pathname
    if (request.resourceType() === 'image') images.push(path)
  })

  await openAppCenter(page)
  await page.locator('.brand-home').click()
  const background = page.locator('#wallpaper')
  const desktop = background.locator('img')
  await expect(background).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect(desktop).toHaveCount(0)
  const library = await openLibrary(page)
  await library.getByRole('button', { name: '内置壁纸' }).click()
  const coast = library.getByRole('button', { name: '雾色海岸' })
  await expect.poll(() => images.includes('/wallpapers/coast-thumb.jpg')).toBe(true)
  expect(images).not.toContain('/wallpapers/coast.jpg')
  expect(images).not.toContain('/wallpapers/desert.jpg')

  // 按住大图请求，加载期间仍显示原壁纸，完成后也只更新预览。
  let finish!: () => void
  const pending = new Promise<void>((resolve) => { finish = resolve })
  await page.route('**/wallpapers/coast.jpg', async (route) => {
    await pending
    await route.continue()
  })
  try {
    await coast.click()
    await expect(library.getByRole('status')).toHaveText('正在准备预览…')
    await expect(library.getByRole('button', { name: '应用壁纸' })).toBeDisabled()
    await expect(desktop).toHaveCount(0)
  } finally {
    finish()
  }
  await expect(library.locator('.library-preview img')).toHaveAttribute('src', /\/coast\.jpg$/)
  await expect(desktop).toHaveCount(0)
  await library.getByRole('button', { name: '应用壁纸' }).click()
  await expect(desktop).toHaveAttribute('src', /\/coast\.jpg$/)
  await expect.poll(() => background.evaluate((el) => getComputedStyle(el, '::after').content)).not.toBe('none')
  await page.unroute('**/wallpapers/coast.jpg')

  await page.locator('.dock').getByRole('button', { name: '我的应用' }).click()
  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  await expect(page.locator('.app-workspace')).toBeVisible()
  await expect(page.locator('.glass-wallpaper img')).toHaveAttribute('src', /\/coast\.jpg$/)

  await page.goto('/#/home')
  await expect(desktop).toHaveAttribute('src', /\/coast\.jpg$/)

  // 刷新时卡住已选高清图，桌面仍能先显示，并保持纯色底直到照片解码。
  let resume!: () => void
  const restoreImage = new Promise<void>((resolve) => { resume = resolve })
  await page.route('**/wallpapers/coast.jpg', async (route) => {
    await restoreImage
    await route.continue()
  })
  try {
    await page.reload({ waitUntil: 'domcontentloaded' })
    await expect(background).toHaveCSS('background-color', 'rgb(22, 59, 60)')
    await expect(desktop).toHaveCount(0)
  } finally {
    resume()
  }
  await expect(desktop).toHaveAttribute('src', /\/coast\.jpg$/)
  await page.unroute('**/wallpapers/coast.jpg')
  expect(images.some((path) => path.includes('desktop-alpine-lake'))).toBe(false)

  await openLibrary(page)
  await library.getByRole('button', { name: '恢复默认' }).click()
  await expect(library.getByRole('img', { name: '壁纸预览' })).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect(desktop).toHaveAttribute('src', /\/coast\.jpg$/)
  await library.getByRole('button', { name: '应用壁纸' }).click()
  await expect(library).toBeHidden()
  await expect(desktop).toHaveCount(0)
  await page.reload()
  await expect(background).toHaveCSS('background-color', 'rgb(22, 59, 60)')
  await expect(desktop).toHaveCount(0)
})

test('窄屏下可应用纯色和本地壁纸，关闭预览保留旧壁纸', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 720 })
  await page.goto('/#/home')
  const background = page.locator('#wallpaper')
  const library = await openLibrary(page)
  await library.getByRole('button', { name: '纯色', exact: true }).click()
  await library.getByRole('button', { name: '深海蓝' }).click()
  await expect(library.getByRole('img', { name: '壁纸预览' })).toHaveCSS('background-color', 'rgb(33, 60, 97)')
  await library.getByRole('button', { name: '应用壁纸' }).click()
  await expect(background).toHaveCSS('background-color', 'rgb(33, 60, 97)')
  await expect(background.locator('img')).toHaveCount(0)

  // 阻塞应用入口，确认 JS 尚未启动时页面背景就已是用户选中的颜色。
  let startApp!: () => void
  const blocked = new Promise<void>((resolve) => { startApp = resolve })
  const entry = /\/src\/main\.ts(?:\?.*)?$/
  await page.route(entry, async (route) => {
    await blocked
    await route.continue()
  })
  const reload = page.reload()
  try {
    await expect(page.locator('html[data-wallpaper-startup]')).toHaveCSS('background-color', 'rgb(33, 60, 97)')
  } finally {
    startApp()
    await reload
  }
  await page.unroute(entry)
  await expect(background).toHaveCSS('background-color', 'rgb(33, 60, 97)')

  await openLibrary(page)
  await library.getByRole('button', { name: '本地上传' }).click()
  const filePicker = library.getByLabel('选择图片')
  await filePicker.setInputFiles({
    name: 'broken.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('invalid image'),
  })
  await expect(library.getByRole('alert')).toHaveText('无法读取这张图片，请选择其他文件。')
  await filePicker.setInputFiles('public/wallpapers/alpine-thumb.jpg')
  const preview = library.getByRole('img', { name: '壁纸预览' })
  await expect(preview.locator('img')).toHaveAttribute('src', /^blob:/)
  await expect.poll(() => preview.evaluate((el) => getComputedStyle(el, '::after').content)).toBe('none')
  await library.getByRole('button', { name: '关闭' }).click()
  await expect(background.locator('img')).toHaveCount(0)

  await openLibrary(page)
  await library.getByRole('button', { name: '本地上传' }).click()
  await filePicker.setInputFiles('public/wallpapers/alpine-thumb.jpg')
  await library.getByRole('button', { name: '应用壁纸' }).click()
  await expect(background.locator('img')).toHaveAttribute('src', /^blob:/)
  await expect.poll(() => background.evaluate((el) => getComputedStyle(el, '::after').content)).toBe('none')
  await page.reload()
  await expect(background.locator('img')).toHaveAttribute('src', /^blob:/)
  await expect.poll(() => background.locator('img').evaluate((image: HTMLImageElement) => image.naturalWidth)).toBe(420)
  await expect.poll(() => background.evaluate((el) => getComputedStyle(el, '::after').content)).toBe('none')
})
