import { constrain, nearestFree, overlaps, type Bounds, type Point } from './collision'

/** 持久化时 x、y 表示在可移动范围内的比例，取值为 0 至 1。 */
export interface SavedPosition extends Point {
  page: number
}

/** 实际排布以像素计，页码从零开始，隐藏工具时允许页码不连续。 */
export interface Placement extends Point {
  id: number
  page: number
}

export type IconSize = 'compact' | 'normal'

/** 延续 V9 的图标尺寸与居中排列间距。槽位仅用于初次排布与冲突补位。 */
function geometry(w: number, h: number, size: IconSize) {
  w = Math.max(1, Math.floor(w))
  h = Math.max(1, Math.floor(h))
  const compact = size === 'compact'
  const mobile = w < 560
  const width = Math.min(w, compact ? (mobile ? 70 : 87) : (mobile ? 83 : 106))
  const height = Math.min(h, compact ? (mobile ? 73 : 86) : (mobile ? 82 : 104))
  const badge = Math.max(1, Math.min(width - 9, height - 25, compact ? (mobile ? 45 : 51) : (mobile ? 53 : 66)))
  const gap = mobile ? 7 : 15
  const cols = Math.max(1, Math.min(mobile ? 5 : 6, Math.floor((w + gap) / (width + gap))))
  const rows = Math.max(1, Math.floor((h + gap) / (height + gap)))
  const left = Math.round((w - cols * width - (cols - 1) * gap) / 2)
  const slots: Point[] = []
  for (let row = 0; row < rows; row++) {
    for (let col = 0; col < cols; col++) {
      slots.push({ x: left + col * (width + gap), y: row * (height + gap) })
    }
  }
  return { width, height, maxX: w - width, maxY: h - height, badge, slots }
}

export function normalize(position: Placement, bounds: Bounds): SavedPosition {
  return {
    page: position.page,
    x: bounds.maxX ? position.x / bounds.maxX : 0,
    y: bounds.maxY ? position.y / bounds.maxY : 0,
  }
}

/**
 * 先保留手动坐标，再依次为新增工具和缩放后发生碰撞的工具补位。
 * 始终从保存的比例重新计算，缩小再放大窗口时，原始摆放可以精确还原。
 */
export function computeLayout(
  ids: number[],
  saved: Record<number, SavedPosition>,
  w: number,
  h: number,
  size: IconSize = 'normal',
) {
  const bounds = geometry(w, h, size)
  const byPage = new Map<number, Placement[]>()
  const missing: number[] = []

  function fits(page: number, point: Point) {
    return !byPage.get(page)?.some(p => overlaps(p, point, bounds))
  }

  function put(id: number, page: number, point: Point) {
    const items = byPage.get(page) ?? []
    items.push({ id, page, ...point })
    byPage.set(page, items)
  }

  for (const id of ids) {
    const previous = saved[id]
    if (previous) {
      const point = constrain({ x: previous.x * bounds.maxX, y: previous.y * bounds.maxY }, bounds)
      if (fits(previous.page, point)) {
        put(id, previous.page, point)
        continue
      }
    }
    missing.push(id)
  }

  function fillSlot(id: number, page: number) {
    const slot = bounds.slots.find(point => fits(page, point))
    if (!slot) return false
    put(id, page, slot)
    return true
  }

  for (const id of missing) {
    const desired = saved[id]?.page
    // 先尝试原页，再从第 0 页开始补位。首个空页至少容纳一个图标。
    if (desired !== undefined && fillSlot(id, desired)) continue
    for (let page = 0; page <= byPage.size; page++) {
      if (page !== desired && fillSlot(id, page)) break
    }
  }

  const pages = byPage.size ? [...byPage.keys()].sort((a, b) => a - b) : [0]
  return { bounds, byPage, pages }
}

/**
 * 拖放结束时同时保存这一页的响应式排布，以避免其他图标按旧位置回弹。
 * 返回值为当前页的局部更新，不覆盖其他页和隐藏工具的坐标。
 */
export function dropPositions(
  drag: Placement,
  items: Placement[],
  bounds: Bounds,
): Record<number, SavedPosition> {
  const others = items.filter(p => p.id !== drag.id)
  const next = nearestFree(drag, others, bounds)
  const positions: Record<number, SavedPosition> = {}
  for (const item of items) {
    const point = item.id === drag.id && next ? { ...item, ...next } : item
    positions[item.id] = normalize(point, bounds)
  }
  return positions
}

/** 在管理列表中调整顺序时一起交换坐标。没有保存位置的图标仍由排布算法补位。 */
export function swapPositions(saved: Record<number, SavedPosition>, id: number, other: number) {
  const previous = saved[id]
  if (saved[other]) saved[id] = saved[other]
  else delete saved[id]
  if (previous) saved[other] = previous
  else delete saved[other]
}
