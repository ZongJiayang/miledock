import { onScopeDispose, shallowRef } from 'vue'
import { constrain, type Bounds } from './collision'
import type { Placement } from './layout'

/** 指针会话只维护拖动中的临时坐标，松手时才通知布局层做碰撞检测与保存。 */
export function useIconDrag(
  onDrop: (position: Placement) => void,
  onMenu: (id: number, anchor: HTMLElement) => void,
) {
  const moving = shallowRef<Placement>()
  let drag: {
    pointer: number
    startX: number
    startY: number
    origin: Placement
    bounds: Bounds
  } | undefined
  let suppressClick = false
  let hold: number | undefined

  function cancel() {
    clearTimeout(hold)
    drag = undefined
    moving.value = undefined
  }

  function start(event: PointerEvent, origin: Placement, bounds: Bounds, enabled: boolean) {
    if (event.button !== 0 || drag) return
    suppressClick = false
    const element = event.currentTarget as HTMLElement
    if (event.pointerType !== 'mouse') {
      hold = window.setTimeout(() => menu(origin.id, element), 500)
    }
    if (!enabled) return
    drag = { pointer: event.pointerId, startX: event.clientX, startY: event.clientY, origin, bounds }
    element.setPointerCapture(event.pointerId)
  }

  function move(event: PointerEvent) {
    if (!drag || drag.pointer !== event.pointerId) return
    const dx = event.clientX - drag.startX
    const dy = event.clientY - drag.startY
    if (!moving.value && Math.hypot(dx, dy) < 5) return
    clearTimeout(hold)
    suppressClick = true
    const { origin, bounds } = drag
    moving.value = { ...origin, ...constrain({ x: origin.x + dx, y: origin.y + dy }, bounds) }
  }

  function finish(event: PointerEvent, abort = false) {
    if (drag && drag.pointer !== event.pointerId) return
    if (!abort && moving.value) onDrop(moving.value)
    cancel()
  }

  function menu(id: number, anchor: HTMLElement) {
    if (moving.value) return
    cancel()
    suppressClick = true
    onMenu(id, anchor)
  }

  /** 只屏蔽拖动或长按生成的合成点击，新按下的鼠标及键盘操作不受影响。 */
  function canLaunch(event: MouseEvent) {
    return !suppressClick || event.detail === 0
  }

  onScopeDispose(cancel)
  return { moving, start, move, finish, cancel, canLaunch, menu }
}
