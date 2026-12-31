import { expect, test, type Page } from '@playwright/test'
import { initialWorkspace } from '../src/api/mock'
import { backup } from '../src/api/storage'

// 使用已有备份格式，在测试浏览器安装这组用例需要的额外工具。
test.beforeEach(async ({ page }) => {
  const workspace = initialWorkspace()
  for (const tool of workspace.apps.filter(({ id }) => [5, 9, 10].includes(id))) {
    tool.owned = true
    workspace.order.push(tool.id)
  }
  await page.addInitScript((data) => {
    const key = 'miledock.web.v1'
    if (!localStorage.getItem(key)) localStorage.setItem(key, JSON.stringify(data))
  }, backup(workspace))
})

/** 通过桌面快捷方式启动工具，用名称确认打开对应的运行窗口。 */
async function launch(page: Page, name: string) {
  const active = page.getByRole('dialog')
  if (await active.isVisible()) await page.keyboard.press('Escape')
  await page.getByRole('button', { name, exact: true }).click()
  await expect(active).toHaveAccessibleName(name)
  return active
}

test('格式化器保留错误原文，便签可独立恢复', async ({ page }) => {
  await page.goto('/')
  const json = await launch(page, 'JSON 格式化')
  const source = json.getByLabel('JSON 数据')
  await source.fill('{')
  await json.getByText('格式化', { exact: true }).click()
  await expect(json.getByRole('status')).toContainText('格式错误')
  await expect(source).toHaveValue('{')
  await source.fill('{ "值": 42 }')
  await json.getByText('压缩', { exact: true }).click()
  await expect(source).toHaveValue('{"值":42}')

  const memo = await launch(page, '灵感便签')
  await memo.getByRole('textbox').fill('一条灵感')
  await page.reload()
  await launch(page, '灵感便签')
  await expect(memo.getByRole('textbox')).toHaveValue('一条灵感')
})

test('像素游戏计分、重新开始和关闭后的键盘释放', async ({ page }) => {
  await page.goto('/')
  for (const name of ['贪吃蛇', '星夜漫游']) {
    const game = await launch(page, name)
    // V9 初始目标在右侧第六格；贪吃蛇收集后回头会撞到自身。
    for (let step = 0; step < 6; step++) await page.keyboard.press('ArrowRight')
    await expect(game.getByText('得分 1')).toBeVisible()
    if (name === '贪吃蛇') {
      await page.keyboard.press('ArrowLeft')
      await expect(game.getByText('游戏结束 · 得分 1')).toBeVisible()
    }
    await game.getByText('重新开始').click()
    await expect(game.getByText('得分 0')).toBeVisible()
  }
  const unix = await launch(page, '时间戳转换')
  const input = unix.getByLabel('Unix 时间戳（秒）')
  await input.fill('0')
  await input.press('ArrowUp')
  await expect(input).toHaveValue('1')
  await expect(unix).toContainText('过去')
})

test('计时器关闭后释放定时任务并恢复标题，倒计时按自定义时长结束', async ({ page }) => {
  await page.clock.install()
  await page.goto('/')
  const title = await page.title()
  const timer = await launch(page, '番茄专注钟')
  await expect(timer.getByRole('timer')).toHaveText('25:00')
  await timer.getByText('开始').click()
  await expect(page).toHaveTitle(/⏱ .*番茄专注钟/)
  await page.mouse.move(60, 3)
  await timer.getByRole('button', { name: '关闭' }).click()
  await page.clock.fastForward(2000)
  await expect(page).toHaveTitle(title)
  const countdown = await launch(page, '倒计时')
  await countdown.getByLabel('分钟数').fill('1')
  await countdown.getByText('开始').click()
  await page.clock.fastForward(61000)
  await expect(countdown.getByRole('timer')).toHaveText('00:00')
  await expect(page).toHaveTitle(title)
})

test('图片本地解码和 JPEG 编码均可生成下载链接', async ({ page }) => {
  await page.goto('/')
  const base64 = await launch(page, 'Base64 转图片')
  // 从空画布生成最小测试图，避免网络依赖和额外样本文件。
  const bytes = await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 2
    return canvas.toDataURL()
  })
  await base64.getByRole('textbox').fill(bytes)
  await base64.getByText('转换图片').click()
  await expect(base64.getByRole('link', { name: '下载 PNG' })).toHaveAttribute(
    'download',
    'image.png',
  )
  const jpeg = await launch(page, '图片压缩')
  await jpeg.getByLabel('选择图片').setInputFiles({
    name: 'small.png',
    mimeType: 'image/png',
    buffer: Buffer.from(bytes.split(',')[1], 'base64'),
  })
  await expect(jpeg.getByRole('link', { name: '下载 JPEG' })).toHaveAttribute(
    'download',
    'image.jpg',
  )
  await expect(jpeg.getByRole('status')).toContainText('2 × 2 px')
})

test('家庭现金流更新结余，随机数允许仅含一个整数的区间', async ({ page }) => {
  await page.goto('/')
  const cash = await launch(page, '家庭现金流')
  await cash.getByRole('spinbutton', { name: '每月收入（元）' }).fill('20000')
  await expect(cash).toContainText('45%')
  await page.keyboard.press('Escape')
  await page.setViewportSize({ width: 360, height: 780 })
  const random = await launch(page, '随机数生成器')
  await page.mouse.move(60, 3)
  const title = random.getByRole('heading', { name: '随机数生成器' })
  await expect.poll(() => title.evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(true)
  await page.mouse.move(60, 180)
  await random.getByLabel('最小值').fill('100')
  await random.getByText('生成随机数').click()
  await expect(random.getByRole('button', { name: '复制结果' })).toHaveText('100')
})
