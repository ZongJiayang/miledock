import type { Desktop } from '@/api/types'

type Board = NonNullable<Desktop['board']>
type Anchor = Board['anchors'][string]

/** 首次升级桌面时只归拢内置图标，用户新增的应用留在桌面。 */
export function createDesktopBoard(): Board {
  return {
    folders: [
      { id: 'development', name: '开发工具' },
      { id: 'productivity', name: '办公协同' },
      { id: 'media', name: '媒体娱乐' },
      { id: 'study', name: '日常学习' },
    ],
    membership: {
      'tool:0': 'development', 'tool:1': 'development', 'tool:7': 'development', 'tag:tag-1': 'development',
      'tag:tag-3': 'productivity', 'tag:tag-4': 'productivity',
      'tag:tag-5': 'productivity', 'tag:tag-9': 'productivity',
      'tag:tag-2': 'media', 'tag:tag-6': 'media', 'tag:tag-8': 'media',
      'tool:4': 'study', 'tool:8': 'study', 'tag:tag-12': 'study',
    },
    anchors: {},
  }
}

// 文件夹占四列两行，单个图标占两列一行，吸附时避免覆盖其他手动摆放项。
export function snapDesktopAnchor(target: Anchor, key: string, anchors: Board['anchors']): Anchor {
  const width = (id: string) => id.startsWith('folder:') ? 4 : 2
  const height = (id: string) => id.startsWith('folder:') ? 2 : 1
  const column = Math.min(25 - width(key), Math.max(1, target.column))
  const row = Math.min(300, Math.max(1, target.row))
  const others = Object.entries(anchors).filter(([id]) => id !== key)
  const fits = (x: number, y: number) => others.every(([id, item]) =>
    x + width(key) <= item.column || x >= item.column + width(id) ||
    y + height(key) <= item.row || y >= item.row + height(id))
  if (fits(column, row)) return { column, row }

  let best = { column, row }
  let distance = Infinity
  for (let y = 1; y <= Math.min(300, Math.max(row, ...others.map(([, item]) => item.row)) + 2); y++) {
    for (let x = 1; x <= 25 - width(key); x++) {
      const next = (x - column) ** 2 + (y - row) ** 2
      if (next < distance && fits(x, y)) {
        best = { column: x, row: y }
        distance = next
      }
    }
  }
  return best
}
