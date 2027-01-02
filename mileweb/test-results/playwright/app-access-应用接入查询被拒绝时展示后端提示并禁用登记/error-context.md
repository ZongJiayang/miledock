# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: app-access.spec.ts >> 应用接入查询被拒绝时展示后端提示并禁用登记
- Location: tests/app-access.spec.ts:160:1

# Error details

```
Error: Channel closed
```

```
Error: expect(locator).toHaveText(expected) failed

Locator: getByRole('alert')
Expected: "没有应用接入查询权限"
Error: element(s) not found

Call log:
  - Expect "toHaveText" getByRole('alert') with timeout 5000ms
  - waiting for getByRole('alert')
  - Target page, context or browser has been closed

```

```yaml
- banner:
  - text: MileDock 我的空间
  - button "发现灵感"
  - button "设置快捷入口"
  - button "个人菜单": 米
- text: 11:15 1月2日 星期六
- button "查看天气"
- text: 午后好，保持好奇
- searchbox "搜索应用"
- text: Ctrl K
- region "开发工具":
  - button "打开文件夹 开发工具": 开发工具
  - button "JSON 格式化"
  - button "Base64 转图片"
  - button "图片压缩"
  - button "GitHub"
- region "办公协同":
  - button "打开文件夹 办公协同": 办公协同
  - button "Gmail"
  - button "Notion"
  - button "Figma"
  - button "Google Drive"
- region "媒体娱乐":
  - button "打开文件夹 媒体娱乐": 媒体娱乐
  - button "哔哩哔哩"
  - button "YouTube"
  - button "Spotify"
- region "日常学习":
  - button "打开文件夹 日常学习": 日常学习
  - button "番茄专注钟"
  - button "灵感便签"
  - button "维基百科"
- button "星夜漫游"
- button "家庭现金流"
- button "时间戳转换"
- button "知乎"
- button "Discord"
- button "Reddit"
- button "我的应用": 应用中心
- button "快捷启动"
- button "视图切换"
- button "桌面设置"
- button "新增应用"
- status: 欢迎回来，米乐
```

# Test source

```ts
  69  |         expect(request.method()).toBe('POST')
  70  |         expect(request.postDataJSON()).toEqual({
  71  |           id: 9,
  72  |           name: '更新后的应用',
  73  |           description: null,
  74  |         })
  75  |         Object.assign(apps[1], { name: '更新后的应用', description: null })
  76  |         return respond(true)
  77  |       case 'updateStatus':
  78  |         expect(request.method()).toBe('POST')
  79  |         expect(request.postDataJSON()).toEqual({ id: 8, status: 'DISABLED' })
  80  |         apps[0].status = 'DISABLED'
  81  |         return respond(true)
  82  |       case 'loginPolicies':
  83  |         expect(request.method()).toBe('GET')
  84  |         expect(url.searchParams.get('appId')).toBe('9')
  85  |         return respond(policies)
  86  |       case 'loginPolicy': {
  87  |         expect(request.method()).toBe('POST')
  88  |         const policy = {
  89  |           code: 'email-otp',
  90  |           name: '邮件验证码',
  91  |           authType: 'OTP',
  92  |           identityType: 'EMAIL',
  93  |           accessTokenTtl: 900,
  94  |           refreshTokenTtl: 3600,
  95  |           status: 'ENABLED',
  96  |         } as const
  97  |         expect(request.postDataJSON()).toEqual({ appId: 9, ...policy })
  98  |         policies.push({ ...policy, configurable: true })
  99  |         return respond(true)
  100 |       }
  101 |       default:
  102 |         throw new Error('发现未预期的应用接入请求')
  103 |     }
  104 |   })
  105 | 
  106 |   await login(page, account)
  107 |   const menu = page.getByRole('navigation', { name: '应用中心菜单' })
  108 |   const accessItem = menu.getByRole('button', { name: '应用接入管理' })
  109 |   const center = page.locator('.app-center-page')
  110 |   await expect(accessItem).toHaveAttribute('aria-current', 'page')
  111 |   await expect(center).toHaveAttribute('data-glass', 'dark')
  112 |   await menu.getByRole('button', { name: /我的应用/ }).click()
  113 |   await page.getByRole('button', { name: '切换到浅色毛玻璃' }).click()
  114 |   await accessItem.click()
  115 |   await expect(page).toHaveURL(/#\/appAccess$/)
  116 |   await expect(accessItem).toHaveAttribute('aria-current', 'page')
  117 |   await expect(center).toHaveAttribute('data-glass', 'light')
  118 |   await page.getByRole('button', { name: '切换到暗色毛玻璃' }).click()
  119 |   await page.getByRole('button', { name: '登记应用' }).click()
  120 |   const dialog = page.getByRole('dialog')
  121 |   await expect(dialog).toHaveCSS('color-scheme', 'dark')
  122 |   await dialog.getByLabel('应用编码').fill('test-app')
  123 |   await dialog.getByLabel('应用名称').fill('测试应用')
  124 |   await dialog.getByLabel('应用说明').fill('应用说明')
  125 |   await dialog.getByRole('button', { name: '保存', exact: true }).click()
  126 | 
  127 |   const row = page.getByRole('row').filter({ hasText: 'test-app' })
  128 |   await expect(
  129 |     row.getByRole('button', { name: '启用', exact: true }),
  130 |   ).toBeDisabled()
  131 |   await row.getByRole('button', { name: '详情', exact: true }).click()
  132 |   await expect(dialog).toContainText('test-app')
  133 |   await dialog.getByRole('button', { name: '关闭', exact: true }).first().click()
  134 |   await row.getByRole('button', { name: '编辑', exact: true }).click()
  135 |   await expect(dialog.getByLabel('应用编码')).toHaveAttribute('readonly', '')
  136 |   await dialog.getByLabel('应用名称').fill('更新后的应用')
  137 |   await dialog.getByLabel('应用说明').clear()
  138 |   await dialog.getByRole('button', { name: '保存', exact: true }).click()
  139 |   await expect(row).toContainText('更新后的应用')
  140 | 
  141 |   const boundApp = page.getByRole('row').filter({ hasText: 'bound-app' })
  142 |   await boundApp.getByRole('button', { name: '停用', exact: true }).click()
  143 |   await expect(dialog).toContainText('撤销')
  144 |   await dialog.getByRole('button', { name: '停用', exact: true }).click()
  145 |   await expect(boundApp).toContainText('已停用')
  146 | 
  147 |   await row.getByRole('button', { name: '登录策略' }).click()
  148 |   await dialog.getByRole('button', { name: '新增策略' }).click()
  149 |   await dialog.getByLabel('策略编码').fill('email-otp')
  150 |   await dialog.getByLabel('登录方式名称').fill('邮件验证码')
  151 |   await dialog.getByLabel('认证方式').selectOption('OTP')
  152 |   await expect(dialog.getByLabel('登录标识')).toHaveValue('EMAIL')
  153 |   await dialog.getByLabel('访问令牌有效期（秒）').fill('900')
  154 |   await dialog.getByLabel('刷新会话有效期（秒）').fill('3600')
  155 |   await dialog.getByLabel('策略状态').selectOption('ENABLED')
  156 |   await dialog.getByRole('button', { name: '保存策略' }).click()
  157 |   await expect(dialog.getByText('邮件验证码', { exact: true })).toBeVisible()
  158 | })
  159 | 
  160 | test('应用接入查询被拒绝时展示后端提示并禁用登记', async ({ page }) => {
  161 |   const account = await stubAuth(page)
  162 |   await page.route('**/adminApi/auth/app/page?*', (route) =>
  163 |     route.fulfill({
  164 |       status: 403,
  165 |       json: { code: 403, msg: '没有应用接入查询权限', data: null },
  166 |     }),
  167 |   )
  168 |   await login(page, account)
> 169 |   await expect(page.getByRole('alert')).toHaveText('没有应用接入查询权限')
      |                                         ^ Error: expect(locator).toHaveText(expected) failed
  170 |   await expect(page.getByRole('button', { name: '登记应用' })).toBeDisabled()
  171 |   await expect(page.getByRole('table')).toHaveCount(0)
  172 | })
  173 | 
```