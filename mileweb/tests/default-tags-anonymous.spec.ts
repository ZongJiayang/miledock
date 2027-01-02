import { expect, test } from '@playwright/test'

function managedTag(id: number, name: string, visible: boolean) {
  return {
    id,
    name,
    url: `https://site-${id}.example`,
    icon: null,
    color: null,
    groupName: null,
    status: 'ENABLED',
    visible,
    sort: id,
  }
}

test('无登录态进入我的空间时按默认标签管理展示可见标签并保留自建标签', async ({ page }) => {
  let list = [managedTag(1, '公开站点', true), managedTag(2, '隐藏站点', false)]
  await page.route('**/clientApi/defaultTag/list', (route) =>
    route.fulfill({ json: { code: 0, msg: '', data: list } }),
  )

  await page.goto('/')
  const grid = page.locator('#desktopGrid')
  await expect(grid.locator('.tag-icon[data-name="公开站点"]')).toBeVisible()
  await expect(grid.locator('.tag-icon[data-name="隐藏站点"]')).toHaveCount(0)
  // 首次同步用管理端默认标签替换内置示例标签。
  await expect(grid.locator('.tag-icon')).toHaveCount(1)

  // 模拟本机已有历史工作区，并保留一个用户自建标签。
  await page.evaluate(() => {
    const raw = JSON.parse(localStorage.getItem('miledock.web.v1')!)
    raw.tags.push({
      id: 'tag-m9x2-custom',
      name: '自建书签',
      url: 'https://custom.example',
      text: '自',
      color: '#fce4dc',
      icon: '',
    })
    localStorage.setItem('miledock.web.v1', JSON.stringify(raw))
  })

  // 管理端把「公开站点」设为不展示，并新增展示「新站点」。
  list = [managedTag(1, '公开站点', false), managedTag(3, '新站点', true)]
  await page.reload()
  await expect(grid.locator('.tag-icon[data-name="新站点"]')).toBeVisible()
  await expect(grid.locator('.tag-icon[data-name="自建书签"]')).toBeVisible()
  await expect(grid.locator('.tag-icon[data-name="公开站点"]')).toHaveCount(0)
  await expect(grid.locator('.tag-icon[data-name="隐藏站点"]')).toHaveCount(0)
  await expect(grid.locator('.tag-icon')).toHaveCount(2)
})
