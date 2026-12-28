import type { Workspace } from './types'
import { createDraft, releaseFields } from './tools'
import { defaultDeskTags } from './deskTags'

// 内置工具按 V9 顺序分配稳定 ID，运行组件、封面和导入导出共用这个编号。
const catalog: [string, string, number, string, number][] = [
  ['JSON 格式化', '格式化、压缩与校验 JSON 数据', 0, 'code', 1],
  ['Base64 转图片', '预览并下载 Base64 编码的图片', 1, 'pic', 1],
  ['星夜漫游', '在像素小镇里收集星星', 3, 'game', 0],
  ['家庭现金流', '估算每月结余与年度存款', 2, 'chart', 0],
  ['番茄专注钟', '给自己 25 分钟的专注时间', 2, 'clock', 1],
  ['贪吃蛇', '收集果实，挑战高分', 3, 'game', 0],
  ['时间戳转换', '在日期和 Unix 时间戳间转换', 0, 'clock', 0],
  ['图片压缩', '压缩图片并导出 JPEG', 1, 'pic', 0],
  ['灵感便签', '随手记下新的想法', 2, 'edit', 0],
  ['随机数生成器', '在指定范围内抽取数字', 0, 'box', 0],
  ['倒计时', '自定义专注时长', 2, 'clock', 0],
]
const authors = [
  '米乐',
  '橙子实验室',
  '林间像素',
  '米乐',
  '一颗番茄',
  '林间像素',
  '木木',
  '橙子实验室',
  '米乐',
  '小北',
  '小北',
]

/** 每次重置生成独立状态，防止改动污染示例或另一个会话。 */
export function initialWorkspace(dark = false): Workspace {
  const apps = catalog.map(([name, desc, cat, icon, fav], id) => {
    const version = id === 8 ? '0.1.0' : '1.0.0'
    const app = createDraft(id, { name, desc, cat, icon, type: 'builtin', version }, authors[id])
    app.custom = false
    app.mine = [0, 3, 8].includes(id)
    app.fav = Boolean(fav)
    app.owned = [0, 1, 2, 3, 4, 6, 7, 8].includes(id)
    if (id !== 8) {
      app.status = 'published'
      app.release = releaseFields(app)
    }
    return app
  })
  return {
    apps,
    cats: ['开发工具', '图片处理', '日常生活', '休闲游戏'],
    groups: [
      { id: 'work', name: '工作效率' },
      { id: 'life', name: '生活助手' },
      { id: 'play', name: '休闲娱乐' },
    ],
    me: {
      name: '米乐',
      handle: 'mile',
      bio: '喜欢把生活里的小麻烦，做成顺手的小工具。',
      tone: 0,
      picture: '',
      show: [0, 3],
    },
    recent: [1, 0, 3, 2],
    order: apps.filter((a) => a.owned).map((a) => a.id),
    best: {},
    theme: dark ? 'dark' : 'light',
    wall: 0,
    tags: defaultDeskTags(),
    marketView: 'grid',
    marketSort: 'default',
    desktop: { positions: {}, page: 0, size: 'normal' },
  }
}
