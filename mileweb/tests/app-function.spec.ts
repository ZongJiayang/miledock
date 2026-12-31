import { expect, test } from '@playwright/test'
import { stubAppCenter } from './appcenter-fixture'
import { stubAuth } from './auth-fixture'

test('从应用详情创建函数、保存草稿并用 JSON 测试', async ({ page }) => {
  const account = await stubAuth(page)
  await stubAppCenter(page, account.token)
  const starter = 'async function handler(event) { return event }'
  const savedCode = 'async function handler(event) { return { total: event.a + event.b } }'
  let fn: { functionCode: string; name: string; source: string; updateTime: string } | undefined
  let tests = 0
  await page.route('**/clientApi/appFunction/**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    expect(request.headers()['miledock-token']).toBe(account.token)
    const respond = (data: unknown) => route.fulfill({ json: { code: 0, msg: '成功', data } })
    if (url.pathname.endsWith('/list')) {
      expect(url.searchParams.get('centerCode')).toBe('knowledge-hub')
      return respond(fn ? [fn] : [])
    }
    if (url.pathname.endsWith('/get')) {
      expect(url.searchParams.get('functionCode')).toBe('add')
      return respond(fn)
    }
    const body = request.postDataJSON()
    expect(body.centerCode).toBe('knowledge-hub')
    expect(body.functionCode).toBe('add')
    if (url.pathname.endsWith('/create')) {
      expect(body.appName).toBe('知识库助手')
      fn = {
        functionCode: 'add',
        name: body.name,
        source: starter,
        updateTime: new Date().toISOString(),
      }
      return respond(fn)
    }
    if (url.pathname.endsWith('/save')) {
      expect(body.source).toBe(savedCode)
      fn = { ...fn!, source: savedCode }
      return respond(fn)
    }
    expect(url.pathname).toMatch(/\/test$/)
    expect(body.event).toEqual(tests ? { a: 'bad', b: 7 } : { a: 5, b: 7 })
    expect(body.source).toBeUndefined()
    return respond(
      tests++ === 0
        ? { success: true, result: { total: 12 }, elapsedMs: 43 }
        : { success: false, error: 'a 必须是数字', elapsedMs: 20 },
    )
  })
  await page.route('**/clientApi/htmlApp/list', (route) =>
    route.fulfill({ json: { code: 0, msg: '', data: [] } }),
  )

  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  const openDetail = () =>
    page.locator('#appGrid').getByRole('link', { name: '知识库助手' }).click()
  await openDetail()
  const workspace = page.locator('.app-workspace')
  const backend = workspace.getByRole('link', { name: 'JavaScript 函数' })
  await backend.click()
  await workspace.getByRole('button', { name: '新建函数' }).click()
  await workspace.getByLabel('函数名称').fill('求和')
  await workspace.getByLabel('函数标识').fill('add')
  await workspace.getByRole('button', { name: '创建函数' }).click()

  const editor = workspace.getByLabel('JavaScript 代码')
  const params = workspace.getByLabel('测试参数（JSON）')
  const run = workspace.getByRole('button', { name: '测试运行' })
  await expect(editor).toHaveValue(starter)
  await editor.fill(savedCode)
  await expect(run).toBeDisabled()
  await workspace.getByRole('button', { name: '保存代码' }).click()
  await expect(workspace.getByText('代码已保存')).toBeVisible()
  await params.fill('{invalid')
  await run.click()
  await expect(workspace.getByRole('alert')).toHaveText('请输入有效的 JSON')
  expect(tests).toBe(0)
  await params.fill('{"a":5,"b":7}')
  await run.click()
  const result = workspace.getByRole('region', { name: '测试结果' })
  await expect(result).toContainText('执行成功 · 43 ms')
  await expect(result.locator('pre')).toContainText('"total": 12')
  await params.fill('{"a":"bad","b":7}')
  await run.click()
  await expect(result).toContainText('a 必须是数字')

  await page.reload()
  await expect(page).toHaveURL(/section=functions$/)
  await expect(editor).toHaveValue(savedCode)
})
