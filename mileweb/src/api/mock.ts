import type { Workspace } from './types'
import { defaultDeskTags } from './deskTags'

/** 每次重置生成独立状态，防止改动污染示例或另一个会话。 */
export function initialWorkspace(dark = false): Workspace {
  return {
    apps: [],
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
      show: [],
    },
    recent: [],
    order: [],
    theme: dark ? 'dark' : 'light',
    wall: 0,
    tags: defaultDeskTags(),
    desktop: { positions: {}, page: 0, size: 'normal', removedApps: [] },
  }
}
