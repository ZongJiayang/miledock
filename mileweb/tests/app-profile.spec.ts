import { expect, test } from '@playwright/test'
import { openAppCenter } from './appcenter-fixture'
import type { AppProfile } from '../src/api/appCenter'

test('概览编辑图标及资料，失败可重试，列表与刷新显示已保存的信息', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  const apps = await openAppCenter(page)
  const card = apps.find((app) => app.appCode === 'knowledge-hub')!
  const picture = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aD1sAAAAASUVORK5CYII='
  card.appearanceJson = JSON.stringify({ type: 'image', src: picture })
  let attempts = 0
  await page.route('**/clientApi/appCenter/update', (route) => {
    const request = route.request()
    const body = request.postDataJSON() as AppProfile & { appCode: string }
    expect(request.method()).toBe('POST')
    expect(body).toEqual({
      appCode: 'knowledge-hub', name: '知识书架', description: '整理阅读摘录',
      appearance: { type: 'symbol', icon: 'star', background: '#bcecd5' },
    })
    if (++attempts === 1) {
      return route.fulfill({ status: 409, json: { code: 409, msg: '保存失败，请重试' } })
    }
    Object.assign(card, {
      name: body.name, description: body.description, appearanceJson: JSON.stringify(body.appearance),
    })
    return route.fulfill({ json: { code: 0, data: card } })
  })
  for (const resource of ['table', 'endpoint']) {
    await page.route('**/clientApi/appData/' + resource + '/list?**', (route) =>
      route.fulfill({ json: { code: 0, data: [] } }),
    )
  }

  await page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  const profile = page.getByRole('region', { name: '应用信息' })
  await profile.getByRole('button', { name: '编辑信息' }).click()
  const name = profile.getByLabel('应用名称')
  await expect(name).toBeFocused()
  // 从已保存的自定义图标进入编辑时，选择器应显示该图片和对应的类型。
  await page.reload()
  await profile.getByRole('button', { name: '编辑信息' }).click()
  await expect(profile.getByRole('button', { name: '上传图片' })).toHaveAttribute('aria-pressed', 'true')
  await expect(profile.locator('.icon-preview img')).toHaveAttribute('src', picture)
  await name.fill('临时名称')
  await profile.getByRole('button', { name: '取消' }).click()
  await expect(page.getByRole('heading', { name: '知识库助手', level: 1 })).toBeVisible()
  expect(attempts).toBe(0)

  await profile.getByRole('button', { name: '编辑信息' }).click()
  await name.fill(' 知识书架 ')
  await profile.getByLabel('应用简介').fill('整理阅读摘录')
  await profile.getByRole('button', { name: '选择图标' }).click()
  await profile.getByRole('button', { name: '星星' }).click()
  await profile.getByRole('button', { name: '绿色' }).click()
  const save = profile.getByRole('button', { name: '保存修改' })
  await save.click()
  await expect(profile.getByRole('alert')).toHaveText('保存失败，请重试')
  await expect(name).toHaveValue(' 知识书架 ')
  await save.click()
  await expect(profile.getByRole('status')).toHaveText('应用信息已保存')
  await expect(page.getByRole('heading', { level: 1, name: '知识书架' })).toBeVisible()
  await expect(profile.getByText('整理阅读摘录')).toBeVisible()
  await expect(profile.locator('.profile-icon')).toHaveCSS('background-color', 'rgb(188, 236, 213)')

  await page.getByRole('button', { name: '关闭应用详情' }).click()
  const link = page.locator('#appGrid').getByRole('link', { name: '知识书架' })
  await expect(link).toBeVisible()
  await expect(link).toHaveAttribute('href', /\/knowledge-hub$/)
  await link.click()
  await page.reload()
  await expect(profile.getByText('整理阅读摘录')).toBeVisible()
  await page.getByRole('link', { name: '应用设置' }).click()
  await expect(profile.getByLabel('应用名称')).toHaveValue('知识书架')
})
