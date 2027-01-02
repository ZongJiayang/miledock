import type { Desktop } from '@/api/types'

type Board = NonNullable<Desktop['board']>
type Anchor = Board['anchors'][string]

/** 桌面统一栅格默认列数（12 列刚好容纳 4 张 3×2 文件夹卡片）。 */
export const DESKTOP_GRID_COLUMNS = 12

/** 返回桌面元素占用的栅格跨度：文件夹固定 3×2，普通应用固定 1×1。 */
export function desktopSpan(key: string): { width: number; height: number } {
  return key.startsWith('folder:') ? { width: 3, height: 2 } : { width: 1, height: 1 }
}

/** 限制坐标落在有效列范围内，兼容旧版宽栅格保存的坐标。 */
export function normalizeDesktopAnchor(
  anchor: Anchor,
  key: string,
  columns: number = DESKTOP_GRID_COLUMNS,
): Anchor {
  const { width } = desktopSpan(key)
  const maxColumn = Math.max(1, columns - width + 1)
  return {
    column: Math.min(maxColumn, Math.max(1, Math.round(anchor.column))),
    row: Math.min(300, Math.max(1, Math.round(anchor.row))),
  }
}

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

/**
 * 将拖拽目标吸附到最近的无重叠整格坐标：普通应用按 1×1 吸附，文件夹按 3×2 吸附。
 * `occupied` 包含除当前元素外的其他锚点（及运行时自动排布元素的当前占位），严禁重叠或停在半格。
 */
export function snapDesktopAnchor(
  target: Anchor,
  key: string,
  occupied: Board['anchors'],
  columns: number = DESKTOP_GRID_COLUMNS,
): Anchor {
  const currentSpan = desktopSpan(key)
  const normalized = normalizeDesktopAnchor(target, key, columns)
  const maxColumn = Math.max(1, columns - currentSpan.width + 1)
  const others = Object.entries(occupied)
    .filter(([id]) => id !== key)
    .map(([id, item]) => ({
      ...normalizeDesktopAnchor(item, id, columns),
      ...desktopSpan(id),
    }))

  const fits = (x: number, y: number): boolean =>
    others.every(
      (item) =>
        x + currentSpan.width <= item.column ||
        x >= item.column + item.width ||
        y + currentSpan.height <= item.row ||
        y >= item.row + item.height,
    )

  if (fits(normalized.column, normalized.row)) return normalized

  const maxRow = Math.min(
    300,
    Math.max(normalized.row, ...others.map((item) => item.row + item.height - 1)) + 2,
  )
  let best: Anchor = normalized
  let distance = Infinity
  for (let y = 1; y <= maxRow; y++) {
    for (let x = 1; x <= maxColumn; x++) {
      const next = (x - normalized.column) ** 2 + (y - normalized.row) ** 2
      if (next < distance && fits(x, y)) {
        best = { column: x, row: y }
        distance = next
      }
    }
  }
  return best
}
