import { expect, test } from '@playwright/test'
import { stubAppCenter } from './appcenter-fixture'
import { stubAuth } from './auth-fixture'

test('可同时打开多个应用窗口，各自拖动分屏并保持运行状态', async ({ page }) => {
  const account = await stubAuth(page)
  await stubAppCenter(page, account.token)
  const fileName = 'counter.html'
  const source = `<!doctype html>
    <style>body { color: red }</style>
    <button id="count" onclick="this.textContent=++window.counter">0</button>
    <script>window.counter = 0</script>`
  const apps = ['first', 'second'].map((appCode) => ({
    appCode,
    fileName,
    name: 'counter',
    size: Buffer.byteLength(source),
    createTime: new Date().toISOString(),
  }))
  await page.route('**/clientApi/htmlApp/**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    expect(request.headers()['miledock-token']).toBe(account.token)
    const respond = (data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
    if (url.pathname.endsWith('/list')) return respond(apps)
    const app = apps.find((entry) => entry.appCode === url.searchParams.get('appCode'))
    expect(app).toBeDefined()
    return respond({ ...app, source })
  })

  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await expect(page.locator('#appGrid')).toBeVisible()
  await expect(page.getByRole('region', { name: 'HTML 应用' })).toHaveCount(0)
  await page.locator('.brand-home').click()
  const rows = page.locator('#desktopGrid [data-html-code]')
  await expect(rows).toHaveCount(2)

  const runners = page.locator('dialog.html-runner')
  await expect(runners).toHaveCount(0)
  // 首个应用默认满屏展示，标题栏随鼠标在顶部显隐。
  await rows.first().click()
  const first = runners.nth(0)
  await expect(first.locator('.run-header')).toBeHidden()
  await page.mouse.move(60, 3)
  await expect(first.locator('.run-header').getByRole('heading')).toHaveText('counter')
  await expect(first.locator('.run-header')).toContainText('网页应用 · counter.html')
  await page.mouse.move(60, 170)
  await expect(first.locator('.run-header')).toBeHidden()
  const firstCount = first.frameLocator('iframe').getByRole('button')
  await expect(firstCount).toHaveText('0')
  await firstCount.click()
  await expect(firstCount).toHaveText('1')

  // 切换为窗口模式，标题栏常驻，拖到右半屏贴靠。
  await page.mouse.move(60, 3)
  await first.getByRole('button', { name: '切换为窗口' }).click()
  await expect(first).toHaveClass(/html-runner--window/)
  const firstHeader = first.locator('.run-header')
  await expect(firstHeader).toBeVisible()
  const vw = page.viewportSize()!.width
  let headerBox = (await firstHeader.boundingBox())!
  await page.mouse.move(headerBox.x + 60, headerBox.y + headerBox.height / 2)
  await page.mouse.down()
  await page.mouse.move(640, 300, { steps: 5 })
  await page.mouse.move(vw - 2, 300, { steps: 5 })
  await page.mouse.up()
  await expect.poll(async () => (await first.boundingBox())!.x).toBeGreaterThan(vw / 2)
  const firstBox = (await first.boundingBox())!
  await expect(firstCount).toHaveText('1')

  // 桌面仍可操作：再开第二个应用，以独立窗口层叠打开，两个应用同时运行。
  await page.mouse.move(120, 620)
  await rows.last().click()
  await expect(runners).toHaveCount(2)
  const second = runners.nth(1)
  await expect(second).toHaveClass(/html-runner--window/)
  await expect(first).toBeVisible()
  const secondCount = second.frameLocator('iframe').getByRole('button')
  await expect(secondCount).toHaveText('0')
  await secondCount.click()
  await expect(secondCount).toHaveText('1')
  await expect(firstCount).toHaveText('1')
  const zOf = (locator: typeof first) => locator.evaluate((el) => Number(getComputedStyle(el).zIndex))
  expect(await zOf(second)).toBeGreaterThan(await zOf(first))

  // 把第二个窗口拖到左半屏：两个窗口并排分屏且互不遮挡。
  headerBox = (await second.locator('.run-header').boundingBox())!
  await page.mouse.move(headerBox.x + 60, headerBox.y + headerBox.height / 2)
  await page.mouse.down()
  await page.mouse.move(400, 300, { steps: 5 })
  await page.mouse.move(2, 300, { steps: 5 })
  await page.mouse.up()
  await expect.poll(async () => Math.round((await second.boundingBox())!.x)).toBeLessThanOrEqual(10)
  const secondBox = (await second.boundingBox())!
  expect(secondBox.width).toBeLessThan(vw / 2)
  expect(secondBox.x + secondBox.width).toBeLessThanOrEqual(firstBox.x + 1)

  // 点击右侧窗口标题栏把它置顶并继续交互，状态各自保留。
  await first.locator('.run-header').getByRole('heading').click()
  expect(await zOf(first)).toBeGreaterThan(await zOf(second))
  await expect(firstCount).toHaveText('1')
  await firstCount.click()
  await expect(firstCount).toHaveText('2')

  // 关闭第二个窗口只销毁该应用实例，第一个窗口不受影响。
  await second.getByRole('button', { name: '返回空间' }).click()
  await expect(runners).toHaveCount(1)
  await expect(first).toBeVisible()
  await expect(firstCount).toHaveText('2')

  // 已有窗口时重新打开已关闭的应用：以新的独立窗口运行。
  await rows.last().click()
  await expect(runners).toHaveCount(2)
  await expect(runners.nth(1).frameLocator('iframe').getByRole('button')).toHaveText('0')
})

test('上传页面可加载 https CDN 脚本与样式，隐藏面板不再错位堆叠', async ({ page }) => {
  const account = await stubAuth(page)
  await stubAppCenter(page, account.token)
  const source = `<!doctype html>
    <head>
      <script src="https://cdn.jsdelivr.net/tailwind.js"></script>
      <link rel="stylesheet" href="https://cdn.jsdelivr.net/icons.css">
    </head>
    <body>
      <div id="visible" class="cdn-style">可见面板</div>
      <div id="hiddenPanel" class="hidden cdn-style">隐藏面板</div>
      <script>
        window.__markCdn = () => { if (window.__cdnLoaded === true) document.getElementById('visible').dataset.cdn = 'true' }; window.__markCdn(); window.addEventListener('load', window.__markCdn); setInterval(window.__markCdn, 100)
      </script>
    </body>`
  const app = {
    appCode: 'cdn-app',
    fileName: 'admin.html',
    name: 'cdn应用',
    size: Buffer.byteLength(source),
    createTime: new Date().toISOString(),
  }
  await page.context().route('**/cdn.jsdelivr.net/**', async (route) => {
    const pathname = new URL(route.request().url()).pathname
    if (pathname.endsWith('.js')) {
      return route.fulfill({
        headers: {
          'Content-Type': 'text/javascript; charset=utf-8',
          'Access-Control-Allow-Origin': '*',
          'Cross-Origin-Resource-Policy': 'cross-origin',
          'Cache-Control': 'no-store',
        },
        body: "window.__cdnLoaded = true; var s = document.createElement('style');"
          + "s.textContent = '.hidden{display:none}'; document.head.appendChild(s);"
          + "var v = document.getElementById('visible'); if (v) v.dataset.cdn = 'true';",
      })
    }
    return route.fulfill({
      headers: {
        'Content-Type': 'text/css; charset=utf-8',
        'Access-Control-Allow-Origin': '*',
        'Cross-Origin-Resource-Policy': 'cross-origin',
        'Cache-Control': 'no-store',
      },
      body: '.cdn-style { color: rgb(12, 42, 89) } .hidden { display: none }',
    })
  })
  await page.route('**/clientApi/htmlApp/**', async (route) => {
    const url = new URL(route.request().url())
    const respond = (data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
    if (url.pathname.endsWith('/list')) return respond([app])
    return respond({ ...app, source })
  })

  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await expect(page.locator('#appGrid')).toBeVisible()
  await page.locator('.brand-home').click()
  await page.locator('#desktopGrid [data-html-code="cdn-app"]').click()

  const frame = page.frameLocator('iframe')
  // 沙箱策略必须放行 https 外部脚本与样式（Tailwind/图标库等 CDN），iframe 仍无 allow-same-origin。
  const srcdoc = await page.locator('iframe').first().getAttribute('srcdoc') ?? ''
  expect(srcdoc).toContain("script-src 'unsafe-inline' https:")
  expect(srcdoc).toContain("style-src 'unsafe-inline' https:")
  // CDN 样式表确实被加载生效（颜色与 .hidden 都来自拦截返回的 CSS）。
  await expect(frame.locator('#visible')).toHaveCSS('color', 'rgb(12, 42, 89)')
  // hidden 面板被 CDN 生成的规则隐藏，不再与可见面板一起堆叠在页面上。
  await expect(frame.locator('#hiddenPanel')).toBeHidden()
  await expect(page.locator('iframe')).toHaveAttribute('sandbox', 'allow-scripts')
})

test('详情上传和替换绑定同一应用，在我的空间刷新、搜索和运行，退出后移除', async ({ page }) => {
  const account = await stubAuth(page)
  await stubAppCenter(page, account.token)
  const name = '知识库助手'
  const app = {
    appCode: 'private-web-1',
    centerCode: 'knowledge-hub',
    name,
    fileName: '',
    createTime: new Date().toISOString(),
    version: '',
    size: 0,
  }
  let source = ''
  let uploads = 0
  let downloads = 0
  await page.route('**/clientApi/htmlApp/**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    expect(request.headers()['miledock-token']).toBe(account.token)
    const respond = (data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
    if (url.pathname.endsWith('/list')) return respond(source ? [app] : [])
    if (url.pathname.endsWith('/upload')) {
      const body = request.postDataBuffer()?.toString()
      expect(body).toContain('name="centerCode"\r\n\r\n' + app.centerCode)
      expect(body).toContain('name="name"\r\n\r\n' + name)
      app.fileName = ++uploads === 1 ? 'first.html' : 'second.htm'
      app.version = String(uploads)
      expect(body).toContain('filename="' + app.fileName + '"')
      source = `<p>私有版本${uploads}</p>`
      expect(body).toContain(source)
      app.size = Buffer.byteLength(source)
      return respond(app)
    }
    expect(url.searchParams.get('appCode')).toBe(app.appCode)
    if (url.pathname.endsWith('/summary')) return respond(app)
    downloads++
    return respond({ ...app, source })
  })
  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await page.locator('#appGrid').getByRole('link', { name }).click()
  const workspace = page.locator('.app-workspace')
  const send = (fileName: string, version: number) =>
    workspace.getByLabel('选择应用 HTML 文件').setInputFiles({
      name: fileName,
      mimeType: 'text/html',
      buffer: Buffer.from(`<p>私有版本${version}</p>`),
    })
  await send('first.html', 1)
  await expect(workspace.locator('.html-file-info').getByText('first.html', { exact: true })).toBeVisible()
  await workspace.getByRole('button', { name: '运行', exact: true }).click()
  const frame = page.frameLocator('iframe')
  await expect(frame.locator('p')).toHaveText('私有版本1')
  await page.mouse.move(60, 3)
  await page.getByRole('button', { name: '返回列表', exact: true }).click()
  await workspace.getByRole('link', { name: '资料与文件' }).click()
  await send('invalid.txt', 2)
  await expect(workspace.getByRole('alert')).toContainText('HTML 或 ZIP 文件')
  await expect(workspace.locator('.html-file-info').getByText('first.html', { exact: true })).toBeVisible()
  await send('second.htm', 2)
  await expect(workspace.locator('.html-file-info').getByText('second.htm')).toBeVisible()
  await expect(page.locator('iframe')).toHaveCount(0)
  await workspace.getByRole('button', { name: '去我的空间' }).click()
  const icon = page.locator('#desktopGrid').getByRole('button', { name, exact: true })
  await expect(icon).toHaveCount(1)
  await page.reload()
  await expect(icon).toHaveAttribute('data-category', 'self')
  await page.getByRole('searchbox', { name: '搜索应用' }).fill('second.htm')
  await expect(icon).toHaveClass(/selected/)
  await page.keyboard.press('Enter')
  await expect(frame.locator('p')).toHaveText('私有版本2')
  await expect(page.locator('iframe')).toHaveAttribute('sandbox', 'allow-scripts')
  expect(downloads).toBe(2)
  await page.mouse.move(60, 3)
  await page.getByRole('button', { name: '返回空间', exact: true }).click()
  await page.reload()
  await icon.click()
  await expect(frame.locator('p')).toHaveText('私有版本2')
  expect(downloads).toBe(2)
  await page.mouse.move(60, 3)
  await page.getByRole('button', { name: '返回空间', exact: true }).click()
  await page.getByRole('button', { name: '个人菜单' }).click()
  await page.getByRole('button', { name: '退出登录', exact: true }).click()
  await page
    .getByRole('dialog', { name: '退出登录？' })
    .getByText('退出登录', { exact: true })
    .click()
  await expect(icon).toHaveCount(0)
  await expect(page.locator('iframe')).toHaveCount(0)
  expect(await page.evaluate(() => JSON.stringify(localStorage))).not.toMatch(
    /私有版本|second\.htm/,
  )
  expect(uploads).toBe(2)
})

test('私有网页可在新标签页打开，并复用当前会话和浏览器缓存', async ({ page, context }) => {
  const account = await stubAuth(page)
  const app = {
    appCode: 'tab-site',
    name: '私有应用',
    fileName: 'index.html',
    size: 32,
    createTime: new Date().toISOString(),
    version: '123',
  }
  let downloads = 0
  await context.route('**/clientApi/auth/getUserInfo', (r) => {
    expect(r.request().headers()['miledock-token']).toBe(account.token)
    return r.fulfill({ json: { code: 0, msg: '', data: { accountId: 7 } } })
  })
  await context.route('**/clientApi/htmlApp/**', (r) => {
    expect(r.request().headers()['miledock-token']).toBe(account.token)
    if (r.request().url().endsWith('/list')) {
      return r.fulfill({ json: { code: 0, msg: '', data: [app] } })
    }
    if (new URL(r.request().url()).pathname.endsWith('/summary')) {
      return r.fulfill({ json: { code: 0, msg: '', data: app } })
    }
    downloads++
    return r.fulfill({
      json: {
        code: 0, msg: '',
        data: { ...app, source: '<button onclick="this.textContent=1">0</button>' },
      },
    })
  })
  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await page.locator('.brand-home').click()
  await page.getByRole('button', { name: app.name }).click()
  const original = page.frameLocator('iframe').getByRole('button')
  await original.click()
  await page.mouse.move(60, 3)
  const opened = context.waitForEvent('page')
  await page.getByRole('button', { name: '在新标签页打开' }).click()
  const tab = await opened
  await expect(tab).toHaveURL(/#\/run\/html\?appCode=tab-site$/)
  await expect(tab).toHaveTitle('私有应用 · MileDock')
  const second = tab.frameLocator('iframe').getByRole('button')
  await expect(second).toHaveText('0')
  await expect(original).toHaveText('1')
  expect(downloads).toBe(1)
  expect(await tab.evaluate(() => window.opener)).toBeNull()
  await tab.keyboard.press('Escape')
  await expect(tab).toHaveURL(/#\/home$/)
  await tab.close()
})

test('游客只能进入登录，不请求账号的应用列表或 HTML 接口', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('miledock.web.demo', 'guest'))
  const calls: string[] = []
  await page.route('**/clientApi/{htmlApp,appCenter}/**', (route) => {
    calls.push(route.request().url())
    return route.abort()
  })
  await page.goto('/#/appcenter')
  await expect(page.getByText('登录后查看我的应用')).toBeVisible()
  await expect(page.locator('.app-card')).toHaveCount(0)
  await page.getByRole('button', { name: '创建应用' }).click()
  await expect(page.getByRole('dialog', { name: '登录 MileDock' })).toBeVisible()
  expect(calls).toEqual([])
})

test('应用详情上传 ZIP 或文件夹，沙箱加载相对路径的样式和脚本', async ({ page }) => {
  const account = await stubAuth(page)
  await stubAppCenter(page, account.token)
  const app = {
    appCode: 'packaged-app',
    centerCode: 'knowledge-hub',
    name: '知识库助手',
    fileName: 'demo.zip',
    size: 250,
    createTime: new Date().toISOString(),
    version: '',
  }
  const files = {
    'css/main.css': 'body.colors { color: rgb(12, 42, 89) }',
    'js/main.js': "document.querySelector('button').textContent = '脚本已加载'",
  }
  const source = `<!doctype html><html><head><link rel="stylesheet" href="./css/main.css">
      </head><body class="colors"><button>初始化</button><script src="/js/main.js"></script>
      <img src="/clientApi/private-probe"></body></html>`
  const assets = JSON.stringify(
    Object.fromEntries(
      Object.entries(files).map(([path, text]) => [path, Buffer.from(text).toString('base64')]),
    ),
  )
  let uploads = 0
  let downloads = 0
  let privateRequests = 0
  await page.route('**/clientApi/private-probe', (route) => {
    privateRequests++
    return route.abort()
  })
  await page.route('**/clientApi/htmlApp/**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    expect(request.headers()['miledock-token']).toBe(account.token)
    const respond = (data: unknown) => route.fulfill({ json: { code: 0, msg: '', data } })
    if (url.pathname.endsWith('/list')) return respond(uploads ? [app] : [])
    if (url.pathname.endsWith('/upload')) {
      const multipart = request.postDataBuffer()?.toString()
      if (++uploads === 1) expect(multipart).toContain('filename="demo.zip"')
      else {
        expect(multipart).toContain('filename="demo/index.html"')
        expect(multipart).toContain('filename="demo/css/main.css"')
        app.fileName = 'demo'
      }
      app.version = String(uploads)
      return respond(app)
    }
    if (url.pathname.endsWith('/summary')) return respond(app)
    downloads++
    return respond({ ...app, source, assets })
  })
  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  await page.locator('#appGrid').getByRole('link', { name: app.name }).click()
  const workspace = page.locator('.app-workspace')
  await workspace.getByLabel('选择应用 HTML 文件').setInputFiles({
    name: 'demo.zip',
    mimeType: 'application/zip',
    buffer: Buffer.from('mocked zip upload'),
  })
  await expect(workspace.locator('.html-file-info').getByText('demo.zip')).toBeVisible()
  // 注入 webkitRelativePath 模拟浏览器原生目录选择的 FileList。
  await workspace.getByLabel('选择应用文件夹').evaluate((input) => {
    const transfer = new DataTransfer()
    for (const path of ['demo/index.html', 'demo/css/main.css']) {
      const file = new File(['test'], path.split('/').at(-1)!)
      Object.defineProperty(file, 'webkitRelativePath', { value: path })
      transfer.items.add(file)
    }
    const picker = input as HTMLInputElement
    picker.files = transfer.files
    picker.dispatchEvent(new Event('change', { bubbles: true }))
  })
  await expect(workspace.locator('.html-file-info b')).toHaveText('demo')
  await workspace.getByRole('button', { name: '去我的空间' }).click()
  const icon = page.locator('#desktopGrid').getByRole('button', { name: app.name })
  await icon.click()
  const frame = page.frameLocator('iframe')
  await expect(frame.getByRole('button')).toHaveText('脚本已加载')
  await expect(frame.locator('body')).toHaveCSS('color', 'rgb(12, 42, 89)')
  await expect(page.locator('iframe')).toHaveAttribute('sandbox', 'allow-scripts')
  await page.reload()
  await icon.click()
  await expect(frame.getByRole('button')).toHaveText('脚本已加载')
  await expect(frame.locator('body')).toHaveCSS('color', 'rgb(12, 42, 89)')
  expect(downloads).toBe(1)

  // 让测试账号换一个账号 ID，即使接口返回同一摘要也不能命中原账号的缓存。
  await page.route('**/clientApi/auth/getUserInfo', (route) =>
    route.fulfill({ json: { code: 0, msg: '', data: { accountId: 8 } } }),
  )
  await page.reload()
  await icon.click()
  await expect(frame.getByRole('button')).toHaveText('脚本已加载')
  expect(downloads).toBe(2)
  expect(privateRequests).toBe(0)
})

test('创建应用可选择图标和背景或上传图片，图标随卡片和网页桌面保存', async ({ page }) => {
  const account = await stubAuth(page)
  const cards = await stubAppCenter(page, account.token)
  const websites: unknown[] = []
  await page.route('**/clientApi/htmlApp/**', async (route) => {
    if (route.request().url().endsWith('/list')) {
      return route.fulfill({ json: { code: 0, msg: '', data: websites } })
    }
    const body = route.request().postDataBuffer()?.toString() ?? ''
    const centerCode = /name="centerCode"\r\n\r\n([^\r]+)/.exec(body)?.[1]
    const card = cards.find((entry) => entry.appCode === centerCode)
    expect(card?.name).toBe('番茄应用')
    const app = {
      appCode: 'linked-site',
      centerCode,
      appearanceJson: card?.appearanceJson,
      fileName: 'index.html',
      name: '番茄应用',
      createTime: new Date().toISOString(),
      size: 14,
    }
    websites.push(app)
    return route.fulfill({ json: { code: 0, msg: '', data: app } })
  })

  await page.goto('/#/appcenter')
  const login = page.getByRole('dialog', { name: '登录 MileDock' })
  await login.getByLabel('账号', { exact: true }).fill(account.username)
  await login.getByLabel('密码', { exact: true }).fill(account.password)
  await login.getByRole('button', { name: '账密登录', exact: true }).click()
  const create = page.locator('#createModal')
  const open = page.locator('#createBtn')
  const submit = page.locator('#confirmCreate')
  await open.click()
  await create.getByLabel('应用名称').fill('番茄应用')
  await create.getByRole('button', { name: '时钟', exact: true }).click()
  await create.getByLabel('自定义背景色').fill('#24589c')
  await expect(create.locator('.icon-preview')).toHaveCSS('background-color', 'rgb(36, 88, 156)')
  await submit.click()
  const card = page.locator('.app-card').filter({ hasText: '番茄应用' })
  await expect(card.locator('.app-logo')).toHaveCSS('background-color', 'rgb(36, 88, 156)')

  await open.click()
  await create.getByLabel('应用名称').fill('图片应用')
  await create.getByRole('button', { name: '上传图片' }).click()
  await expect(submit).toBeDisabled()
  const picker = create.getByLabel('选择图标图片')
  await picker.setInputFiles({
    name: 'invalid.png',
    mimeType: 'image/png',
    buffer: Buffer.from('not an image'),
  })
  await expect(create.getByRole('alert')).toContainText('无法读取图片')
  await expect(submit).toBeDisabled()
  const png = await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    const ctx = canvas.getContext('2d')!
    ctx.fillStyle = '#e84b61'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    return canvas.toDataURL('image/png').split(',')[1]
  })
  await picker.setInputFiles({
    name: 'icon.png',
    mimeType: 'image/png',
    buffer: Buffer.from(png, 'base64'),
  })
  await expect(create.locator('.icon-preview img')).toBeVisible()
  await submit.click()
  await expect(create).toBeHidden()
  await page.reload()
  const pictureCard = page.locator('.app-card').filter({ hasText: '图片应用' })
  await expect(pictureCard.locator('.app-logo img')).toHaveAttribute(
    'src',
    /^data:image\/png;base64,/,
  )
  await pictureCard.getByRole('link', { name: '图片应用' }).click()
  await expect(page.locator('#detailLogo img')).toBeVisible()
  await page.getByRole('button', { name: '关闭应用详情' }).click()

  await card.getByRole('link', { name: '番茄应用' }).click()
  const workspace = page.locator('.app-workspace')
  await workspace.getByLabel('选择应用 HTML 文件').setInputFiles({
    name: 'index.html',
    mimeType: 'text/html',
    buffer: Buffer.from('<p>应用</p>'),
  })
  await workspace.getByRole('button', { name: '去我的空间' }).click()
  const tile = page.locator('[data-html-code="linked-site"] .icon-tile')
  await expect(tile).toHaveCSS('background-color', 'rgb(36, 88, 156)')
  await expect(tile.locator('path')).toHaveAttribute('d', /^M21 12a9/)
})
