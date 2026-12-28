/** 坐标原点位于桌面工具区左上角，所有距离均为 CSS 像素。 */
export interface Point {
  x: number
  y: number
}

export interface Bounds {
  width: number
  height: number
  maxX: number
  maxY: number
}

export function clamp(value: number, max: number) {
  return Math.min(max, Math.max(0, value))
}

export function constrain(point: Point, bounds: Bounds): Point {
  return {
    x: clamp(Math.round(point.x), bounds.maxX),
    y: clamp(Math.round(point.y), bounds.maxY),
  }
}

/** 碰撞区域包含图标及标题。两个矩形只接触边缘时仍可放置。 */
export function overlaps(a: Point, b: Point, bounds: Bounds) {
  return Math.abs(a.x - b.x) < bounds.width && Math.abs(a.y - b.y) < bounds.height
}

/**
 * V9 自由摆放规则：无碰撞时保留原落点。碰撞时沿其他工具的边缘
 * 和桌面边界寻找最近的空位，预留 2px 缝隙。没有候选时由调用方复位。
 */
export function nearestFree(point: Point, others: Point[], bounds: Bounds): Point | null {
  const target = constrain(point, bounds)
  const free = (candidate: Point) => !others.some(p => overlaps(p, candidate, bounds))
  if (free(target)) return target

  const xs = new Set([0, bounds.maxX, target.x])
  const ys = new Set([0, bounds.maxY, target.y])
  for (const p of others) {
    for (const direction of [-1, 1]) {
      xs.add(clamp(p.x + direction * (bounds.width + 2), bounds.maxX))
      ys.add(clamp(p.y + direction * (bounds.height + 2), bounds.maxY))
    }
  }

  let best: Point | null = null
  let distance = Infinity
  for (const x of xs) {
    for (const y of ys) {
      const d = (x - target.x) ** 2 + (y - target.y) ** 2
      if (d < distance && free({ x, y })) {
        best = { x, y }
        distance = d
      }
    }
  }
  return best
}
