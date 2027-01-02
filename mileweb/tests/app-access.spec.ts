import { expect, test, type Page } from '@playwright/test'
import type { AccessApp, LoginPolicy } from '../src/api/appAccess'
import { stubAuth } from './auth-fixture'

async function login(
  page: Page,
  account: { username: string; password: string },
) {
  await page.goto('/#/appAccess')
  const dialog = page.getByRole('dialog', { name: '登录 MileDock' })
  await dialog.getByLabel('账号', { exact: true }).fill(account.username)
  await dialog.getByLabel('密码', { exact: true }).fill(account.password)
  await dialog.getByRole('button', { name: '账密登录', exact: true }).click()
}

test('管理接入应用和登录策略时使用认证中心接口与会话', async ({ page }) => {
  const account = await stubAuth(page)
  const apps: AccessApp[] = [
    {
      id: 8,
      appCode: 'bound-app',
      name: '已绑定应用',
      description: null,
      status: 'ENABLED',
      builtin: false,
      bound: true,
      createTime: null,
      updateTime: null,
    },
  ]
  const policies: LoginPolicy[] = []
  await page.route('**/adminApi/auth/app/**', async (route) => {
    const request = route.request()
    expect(request.headers()['miledock-token']).toBe(account.token)
    const url = new URL(request.url())
    const respond = (data: unknown) =>
      route.fulfill({ json: { code: 0, msg: '', data } })
    switch (url.pathname.split('/').at(-1)) {
      case 'page':
        expect(request.method()).toBe('GET')
        expect(Object.fromEntries(url.searchParams)).toEqual({
          pageNo: '1',
          pageSize: '10',
        })
        return respond({ list: apps, total: apps.length })
      case 'get':
        expect(request.method()).toBe('GET')
        return respond(apps.find((a) => String(a.id) === url.searchParams.get('id')) ?? null)
      case 'create': {
        expect(request.method()).toBe('POST')
        const details = {
          appCode: 'test-app',
          name: '测试应用',
          description: '应用说明',
        }
        expect(request.postDataJSON()).toEqual(details)
        apps.push({
          ...details,
          id: 9,
          status: 'DISABLED',
          builtin: false,
          bound: false,
          createTime: null,
          updateTime: null,
        })
        return respond(9)
      }
      case 'update':
        expect(request.method()).toBe('POST')
        expect(request.postDataJSON()).toEqual({
          id: 9,
          name: '更新后的应用',
          description: null,
        })
        Object.assign(apps[1], { name: '更新后的应用', description: null })
        return respond(true)
      case 'updateStatus':
        expect(request.method()).toBe('POST')
        expect(request.postDataJSON()).toEqual({ id: 8, status: 'DISABLED' })
        apps[0].status = 'DISABLED'
        return respond(true)
      case 'loginPolicies':
        expect(request.method()).toBe('GET')
        expect(url.searchParams.get('appId')).toBe('9')
        return respond(policies)
      case 'loginPolicy': {
        expect(request.method()).toBe('POST')
        const policy = {
          code: 'email-otp',
          name: '邮件验证码',
          authType: 'OTP',
          identityType: 'EMAIL',
          accessTokenTtl: 900,
          refreshTokenTtl: 3600,
          status: 'ENABLED',
        } as const
        expect(request.postDataJSON()).toEqual({ appId: 9, ...policy })
        policies.push({ ...policy, configurable: true })
        return respond(true)
      }
      default:
        throw new Error('发现未预期的应用接入请求')
    }
  })

  await login(page, account)
  const menu = page.getByRole('navigation', { name: '应用中心菜单' })
  const accessItem = menu.getByRole('button', { name: '应用接入管理' })
  const center = page.locator('.app-center-page')
  await expect(accessItem).toHaveAttribute('aria-current', 'page')
  await expect(center).toHaveAttribute('data-glass', 'dark')
  await menu.getByRole('button', { name: /我的应用/ }).click()
  await page.getByRole('button', { name: '切换到浅色毛玻璃' }).click()
  await accessItem.click()
  await expect(page).toHaveURL(/#\/appAccess$/)
  await expect(accessItem).toHaveAttribute('aria-current', 'page')
  await expect(center).toHaveAttribute('data-glass', 'light')
  await page.getByRole('button', { name: '切换到暗色毛玻璃' }).click()
  await page.getByRole('button', { name: '登记应用' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog).toHaveCSS('color-scheme', 'dark')
  await dialog.getByLabel('应用编码').fill('test-app')
  await dialog.getByLabel('应用名称').fill('测试应用')
  await dialog.getByLabel('应用说明').fill('应用说明')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()

  const row = page.getByRole('row').filter({ hasText: 'test-app' })
  await expect(
    row.getByRole('button', { name: '启用', exact: true }),
  ).toBeDisabled()
  await row.getByRole('button', { name: '详情', exact: true }).click()
  await expect(dialog).toContainText('test-app')
  await dialog.getByRole('button', { name: '关闭', exact: true }).first().click()
  await row.getByRole('button', { name: '编辑', exact: true }).click()
  await expect(dialog.getByLabel('应用编码')).toHaveAttribute('readonly', '')
  await dialog.getByLabel('应用名称').fill('更新后的应用')
  await dialog.getByLabel('应用说明').clear()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(row).toContainText('更新后的应用')

  const boundApp = page.getByRole('row').filter({ hasText: 'bound-app' })
  await boundApp.getByRole('button', { name: '停用', exact: true }).click()
  await expect(dialog).toContainText('撤销')
  await dialog.getByRole('button', { name: '停用', exact: true }).click()
  await expect(boundApp).toContainText('已停用')

  await row.getByRole('button', { name: '更多操作' }).click()
  await page.getByRole('menuitem', { name: '登录策略' }).click()
  await dialog.getByRole('button', { name: '新增策略' }).click()
  await dialog.getByLabel('策略编码').fill('email-otp')
  await dialog.getByLabel('登录方式名称').fill('邮件验证码')
  await dialog.getByLabel('认证方式').selectOption('OTP')
  await expect(dialog.getByLabel('登录标识')).toHaveValue('EMAIL')
  await dialog.getByLabel('访问令牌有效期（秒）').fill('900')
  await dialog.getByLabel('刷新会话有效期（秒）').fill('3600')
  await dialog.getByLabel('策略状态').selectOption('ENABLED')
  await dialog.getByRole('button', { name: '保存策略' }).click()
  await expect(dialog.getByText('邮件验证码', { exact: true })).toBeVisible()
})

test('应用接入查询被拒绝时展示后端提示并禁用登记', async ({ page }) => {
  const account = await stubAuth(page)
  await page.route('**/adminApi/auth/app/page?*', (route) =>
    route.fulfill({
      status: 403,
      json: { code: 403, msg: '没有应用接入查询权限', data: null },
    }),
  )
  await login(page, account)
  await expect(page.getByRole('alert')).toHaveText('没有应用接入查询权限')
  await expect(page.getByRole('button', { name: '登记应用' })).toBeDisabled()
  await expect(page.getByRole('table')).toHaveCount(0)
})
