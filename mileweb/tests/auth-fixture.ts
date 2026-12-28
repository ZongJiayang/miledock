import { expect, type Page, type Route } from '@playwright/test'

/** 用浏览器请求拦截验证新版认证契约，无需创建服务端账号或使用真实密码。 */
export async function stubAuth(page: Page) {
  const account = { username: 'e2eAccount', password: 'example-password' }
  const token = 'test-access-token'
  const nextToken = 'test-renewed-access-token'
  const refreshToken = 'r'.repeat(43)
  let currentToken: string | undefined

  const response = (route: Route, data: unknown, code = 0, msg = '') =>
    route.fulfill({ json: { code, msg, data } })

  await page.route('**/clientApi/auth/login', (route) => {
    const body = route.request().postDataJSON()
    expect(route.request().method()).toBe('POST')
    expect(body.policyCode).toBe('PASSWORD')
    if (body.username !== account.username || body.password !== account.password) {
      return response(route, null, 401, '账号或密码错误')
    }
    currentToken = token
    return response(route, {
      token,
      expiresIn: 1800,
      refreshToken,
      refreshExpiresIn: 3600,
    })
  })
  await page.route('**/clientApi/auth/getUserInfo', (route) =>
    currentToken && route.request().headers()['miledock-token'] === currentToken
      ? response(route, {
          accountId: 7,
          accountSubjectId: 11,
          subjectSource: 'miledock',
          subjectScope: 'test',
          subjectType: 'USER',
          subjectId: '42',
        })
      : response(route, null, 401, '未登录'),
  )
  await page.route('**/clientApi/auth/refresh', (route) => {
    expect(route.request().method()).toBe('POST')
    expect(route.request().headers()['miledock-token']).toBe(token)
    expect(route.request().postDataJSON()).toEqual({ refreshToken })
    currentToken = nextToken
    return response(route, {
      token: nextToken,
      expiresIn: 1800,
      refreshToken: 's'.repeat(43),
      refreshExpiresIn: 1800,
    })
  })
  await page.route('**/clientApi/auth/logout', (route) => {
    expect(route.request().method()).toBe('POST')
    expect(route.request().headers()['miledock-token']).toBe(currentToken)
    currentToken = undefined
    return response(route, true)
  })

  return { ...account, token, nextToken }
}
