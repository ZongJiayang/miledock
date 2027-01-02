import { expect, type Page } from '@playwright/test'
import type { AppAppearance, CenterApp } from '../src/api/appCenter'
import { stubAuth } from './auth-fixture'

/** 用带登录校验的接口桩代替原型里的浏览器种子数据。 */
export async function stubAppCenter(page: Page, token: string) {
  const createdAt = '2026-12-01T12:00:00Z'
  const apps: CenterApp[] = [
    ['knowledge-hub', '知识库助手'],
    ['star-planet', '拾星星球'],
    ['toolbox', '个人工具箱'],
    ['api-lab', '接口调试平台'],
    ['automation', '自动化实验室'],
    ['archived', '旧版测试项目'],
  ].map(([appCode, name]) => ({
    appCode, name, createdAt, updatedAt: createdAt,
    description: null,
    status: appCode === 'archived' ? 'DISABLED' : 'ENABLED',
    published: false,
  }))
  await page.route('**/clientApi/appCenter/list', (route) => {
    expect(route.request().method()).toBe('GET')
    expect(route.request().headers()['miledock-token']).toBe(token)
    return route.fulfill({ json: { code: 0, data: apps } })
  })
  await page.route('**/clientApi/appCenter/create', (route) => {
    expect(route.request().method()).toBe('POST')
    expect(route.request().headers()['miledock-token']).toBe(token)
    const { name, description, appearance } = route.request().postDataJSON() as {
      name: string; description: string; appearance: AppAppearance
    }
    const app: CenterApp = {
      appCode: `server-app-${apps.length}`,
      name, description,
      appearanceJson: JSON.stringify(appearance),
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
      status: 'ENABLED',
      published: false,
    }
    apps.unshift(app)
    return route.fulfill({ json: { code: 0, data: app } })
  })
  return apps
}

/** 通过账密登录打开指定页面，并保留同一接口桩用于刷新验证。 */
export async function openAppCenter(page: Page, path = '/#/appcenter') {
  const account = await stubAuth(page)
  const apps = await stubAppCenter(page, account.token)
  await page.route('**/clientApi/htmlApp/list', (route) =>
    route.fulfill({ json: { code: 0, data: [] } }),
  )
  await page.goto(path)
  if (path === '/#/home') await page.locator('.dock').getByRole('button', { name: '我的应用' }).click()
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await expect(page.locator('#appGrid')).toBeVisible()
  return apps
}
