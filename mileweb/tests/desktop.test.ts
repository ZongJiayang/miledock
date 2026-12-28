import { describe, expect, it } from 'vitest'
import { nearestFree, overlaps } from '../src/modules/desktop/collision'
import { computeLayout, dropPositions, normalize } from '../src/modules/desktop/layout'

describe('V9 自由桌面', () => {
  it('初次排布沿用六列居中，超出容量后自动分页', () => {
    const ids = Array.from({ length: 13 }, (_, i) => i)
    const { pages, byPage } = computeLayout(ids, {}, 1000, 223)
    expect(pages).toEqual([0, 1])
    expect(byPage.get(0)).toHaveLength(12)
    expect(byPage.get(0)?.[0]).toMatchObject({ x: 145, y: 0 })
    expect(byPage.get(1)?.[0]).toMatchObject({ id: 12, x: 145, y: 0 })
  })

  it('缩小时先保留已有坐标，将冲突项移到空页，放大时仍按原比例定位', () => {
    const saved = { 0: { x: 0, y: 0, page: 0 }, 1: { x: 1, y: 1, page: 0 } }
    const small = computeLayout([2, 0, 1], saved, 120, 90)
    expect(small.pages).toEqual([0, 1, 2])
    expect(small.byPage.get(0)?.[0].id).toBe(0)
    const large = computeLayout([2, 0, 1], saved, 900, 800)
    expect(large.pages).toEqual([0])
    expect(large.byPage.get(0)?.find(p => p.id === 1)).toMatchObject({ x: 794, y: 696 })
  })

  it('自由落点不吸附网格，刷新后按比例恢复，超出边界则限制到可移动范围', () => {
    const initial = computeLayout([1, 2], {}, 1280, 600)
    const items = initial.byPage.get(0)!
    const drop = { id: 1, page: 0, x: 105, y: 359 }
    const saved = dropPositions(drop, items, initial.bounds)
    expect(saved[2]).toEqual(normalize(items[1], initial.bounds))
    expect(computeLayout([1, 2], saved, 1280, 600).byPage.get(0)?.[0]).toEqual(drop)
    expect(nearestFree({ x: -8, y: 600 }, [], initial.bounds)).toEqual({ x: 0, y: 496 })
  })

  it('碰撞时优先选择最近边缘，空间不足时不覆盖其他图标', () => {
    const obstacle = { x: 60, y: 30 }
    const bounds = { width: 40, height: 32, maxX: 220, maxY: 140 }
    expect(overlaps({ x: 100, y: 30 }, obstacle, bounds)).toBe(false)
    expect(nearestFree({ x: 99, y: 30 }, [obstacle], bounds)).toEqual({ x: 102, y: 30 })
    const tiny = computeLayout([0], {}, 25, 16)
    expect(nearestFree({ x: 0, y: 0 }, tiny.byPage.get(0)!, tiny.bounds)).toBeNull()
    expect(normalize(tiny.byPage.get(0)![0], tiny.bounds)).toEqual({ x: 0, y: 0, page: 0 })
  })

  it('搜索与隐藏造成页码不连续时仅保留含图标的页，空桌面始终有默认页', () => {
    const saved = { 3: { x: 0.2, y: 0.8, page: 5 }, 7: { x: 1, y: 0, page: 2 } }
    expect(computeLayout([3, 7], saved, 800, 450).pages).toEqual([2, 5])
    expect(computeLayout([], saved, 800, 450).pages).toEqual([0])
  })

  it.each(['normal', 'compact'] as const)('各尺寸和密度下不越界、不重叠且不会丢失工具（%s）', size => {
    const ids = Array.from({ length: 45 }, (_, i) => i)
    const saved = Object.fromEntries(ids.map(id => [id, {
      x: (id % 7) / 6, y: (id % 4) / 3, page: id % 2,
    }]))
    for (const [w, h] of [[1, 1], [320, 420], [760, 145], [1412, 900]]) {
      const { bounds, byPage } = computeLayout(ids, saved, w, h, size)
      const placed = Array.from(byPage.values()).flat()
      expect(placed.map(p => p.id).sort((a, b) => a - b)).toEqual(ids)
      for (const page of byPage.values()) {
        for (const p of page) {
          expect(p.x >= 0 && p.x + bounds.width <= w).toBe(true)
          expect(p.y >= 0 && p.y + bounds.height <= h).toBe(true)
          expect(page.some(q => p !== q && overlaps(p, q, bounds))).toBe(false)
        }
      }
    }
  })
})
