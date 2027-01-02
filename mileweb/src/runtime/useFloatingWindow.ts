import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { RunnerMode, SnapZone, WinPlace, WinRect } from './runnerTypes'

const WIN_GAP = 6
const WIN_MIN_W = 420
const WIN_MIN_H = 300
// 指针进入距屏幕边缘 20px 的区域即提示可贴靠分屏。
const SNAP_EDGE = 20

export interface FloatingWindowOptions {
  /** 打开时的初始展示方式：window 为居中浮动窗口，fullscreen 为满屏。 */
  initialMode: RunnerMode
  initialRect?: WinRect
  /** 独立整页运行时不允许切回窗口，并支持按 Esc 退出。 */
  standalone?: boolean
  /** 层级支持响应式读取，用于多窗口置顶切换。 */
  zIndex?: () => number
  /** 窗口请求关闭时的回调（标题栏关闭、Esc 等）。 */
  onClose: () => void
}

/**
 * 浮窗行为：管理满屏/窗口模式、拖动、八向缩放、贴靠分屏与最大化/还原。
 * 运行器窗口与应用详情弹窗共用该组合式函数，保持一致的窗口操作体验。
 */
export function useFloatingWindow(options: FloatingWindowOptions) {
  const dialog = ref<HTMLDialogElement>()
  const mode = ref<RunnerMode>(options.standalone ? 'fullscreen' : options.initialMode)
  const place = ref<WinPlace>('free')
  const freeRect = ref<WinRect>(options.initialRect ? { ...options.initialRect } : { x: 0, y: 0, w: 0, h: 0 })
  const viewport = ref({ w: 0, h: 0 })
  const snapZone = ref<SnapZone | null>(null)
  const interacting = ref(false)
  const inWindow = computed(() => mode.value === 'window')

  function clamp(value: number, min: number, max: number) {
    return Math.min(Math.max(value, min), Math.max(min, max))
  }

  function readViewport() {
    viewport.value = { w: window.innerWidth, h: window.innerHeight }
  }

  function onViewportResize() {
    readViewport()
    if (inWindow.value && place.value === 'free') clampFreeRect()
  }

  function onStandaloneKeydown(event: KeyboardEvent) {
    if (event.key === 'Escape') requestClose()
  }

  // 贴边分屏与最大化区域：与屏幕边缘保留小间距，左右各半、四角各四分之一。
  function snapRect(zone: SnapZone): WinRect {
    const { w: vw, h: vh } = viewport.value
    const halfW = Math.round(vw / 2)
    const halfH = Math.round(vh / 2)
    const halfRect = (x: number, y: number, w: number, h: number): WinRect => ({
      x: Math.round(x),
      y: Math.round(y),
      w: Math.max(WIN_MIN_W, Math.round(w)),
      h: Math.max(WIN_MIN_H, Math.round(h)),
    })
    switch (zone) {
      case 'max':
        return {
          x: WIN_GAP,
          y: WIN_GAP,
          w: Math.max(WIN_MIN_W, vw - WIN_GAP * 2),
          h: Math.max(WIN_MIN_H, vh - WIN_GAP * 2),
        }
      case 'left':
        return halfRect(WIN_GAP, WIN_GAP, halfW - WIN_GAP * 1.5, vh - WIN_GAP * 2)
      case 'right':
        return halfRect(halfW + WIN_GAP * 0.5, WIN_GAP, halfW - WIN_GAP * 1.5, vh - WIN_GAP * 2)
      case 'tl':
        return halfRect(WIN_GAP, WIN_GAP, halfW - WIN_GAP * 1.5, halfH - WIN_GAP * 1.5)
      case 'tr':
        return halfRect(halfW + WIN_GAP * 0.5, WIN_GAP, halfW - WIN_GAP * 1.5, halfH - WIN_GAP * 1.5)
      case 'bl':
        return halfRect(WIN_GAP, halfH + WIN_GAP * 0.5, halfW - WIN_GAP * 1.5, halfH - WIN_GAP * 1.5)
      default:
        return halfRect(halfW + WIN_GAP * 0.5, halfH + WIN_GAP * 0.5, halfW - WIN_GAP * 1.5, halfH - WIN_GAP * 1.5)
    }
  }

  const winRect = computed<WinRect>(() => (place.value === 'free' ? freeRect.value : snapRect(place.value)))
  const dialogStyle = computed(() => {
    const base: Record<string, string> = {}
    if (options.zIndex) base.zIndex = String(options.zIndex())
    if (!inWindow.value) return base
    return {
      ...base,
      left: `${winRect.value.x}px`,
      top: `${winRect.value.y}px`,
      width: `${winRect.value.w}px`,
      height: `${winRect.value.h}px`,
    }
  })
  const previewStyle = computed(() => {
    if (!snapZone.value) return undefined
    const rect = snapRect(snapZone.value)
    return { left: `${rect.x}px`, top: `${rect.y}px`, width: `${rect.w}px`, height: `${rect.h}px` }
  })

  function ensureRect() {
    readViewport()
    const { w: vw, h: vh } = viewport.value
    if (!vw || !vh) return
    if (!freeRect.value.w || !freeRect.value.h) {
      const w = clamp(Math.round(vw * 0.74), WIN_MIN_W, Math.max(WIN_MIN_W, vw - WIN_GAP * 2))
      const h = clamp(Math.round(vh * 0.78), WIN_MIN_H, Math.max(WIN_MIN_H, vh - WIN_GAP * 2))
      freeRect.value = { x: Math.round((vw - w) / 2), y: Math.round((vh - h) / 2), w, h }
    }
  }

  function clampFreeRect() {
    const { w: vw, h: vh } = viewport.value
    if (!vw || !vh) return
    const rect = freeRect.value
    if (!rect.w || !rect.h) return
    const w = clamp(rect.w, Math.min(WIN_MIN_W, vw - WIN_GAP * 2), vw - WIN_GAP * 2)
    const h = clamp(rect.h, Math.min(WIN_MIN_H, vh - WIN_GAP * 2), vh - WIN_GAP * 2)
    freeRect.value = {
      x: Math.round(clamp(rect.x, 0, vw - w)),
      y: Math.round(clamp(rect.y, 0, vh - h)),
      w: Math.round(w),
      h: Math.round(h),
    }
  }

  function enterWindow() {
    if (options.standalone) return
    readViewport()
    ensureRect()
    place.value = 'free'
    snapZone.value = null
    mode.value = 'window'
    clampFreeRect()
  }

  function enterFullscreen() {
    stopDrag()
    stopResize()
    snapZone.value = null
    mode.value = 'fullscreen'
  }

  function toggleMax() {
    if (!inWindow.value) return
    place.value = place.value === 'max' ? 'free' : 'max'
    snapZone.value = null
  }

  // 指针靠近屏幕边缘时返回对应贴靠区域，用于拖动分屏与预览。
  function zoneAt(px: number, py: number): SnapZone | null {
    const { w: vw, h: vh } = viewport.value
    const nearLeft = px <= SNAP_EDGE
    const nearRight = px >= vw - SNAP_EDGE
    const nearTop = py <= SNAP_EDGE
    const nearBottom = py >= vh - SNAP_EDGE
    if (nearLeft && nearTop) return 'tl'
    if (nearRight && nearTop) return 'tr'
    if (nearLeft && nearBottom) return 'bl'
    if (nearRight && nearBottom) return 'br'
    if (nearLeft) return 'left'
    if (nearRight) return 'right'
    if (nearTop) return 'max'
    return null
  }

  let dragOffset = { x: 0, y: 0 }
  let dragStart = { x: 0, y: 0 }
  let dragRatio = 0.5
  // 贴边/最大化状态下按下标题栏时先不改变窗口位置，拖动超过阈值后再恢复为自由窗口。
  let dragPendingSnap = false
  let capturing: HTMLElement | null = null
  let capturePointerId = -1

  function releaseCapture() {
    if (capturing && capturePointerId >= 0 && capturing.hasPointerCapture?.(capturePointerId)) {
      capturing.releasePointerCapture(capturePointerId)
    }
    capturing = null
    capturePointerId = -1
  }

  function stopDrag() {
    window.removeEventListener('pointermove', onDragMove)
    window.removeEventListener('pointerup', onDragEnd)
    window.removeEventListener('pointercancel', onDragCancel)
    releaseCapture()
    dragPendingSnap = false
    interacting.value = false
  }

  function startDrag(event: PointerEvent) {
    if (!inWindow.value || event.button !== 0) return
    readViewport()
    dragStart = { x: event.clientX, y: event.clientY }
    dragPendingSnap = place.value !== 'free'
    if (dragPendingSnap) {
      // 贴边/最大化时按住标题栏先保持原位，移动超过阈值后再拖出为自由窗口。
      dragRatio = clamp((event.clientX - winRect.value.x) / Math.max(winRect.value.w, 1), 0.12, 0.88)
      dragOffset = { x: event.clientX - winRect.value.x, y: Math.max(event.clientY - winRect.value.y, 0) }
    } else {
      dragOffset = { x: event.clientX - freeRect.value.x, y: event.clientY - freeRect.value.y }
    }
    snapZone.value = null
    interacting.value = true
    event.preventDefault()
    capturing = (event.currentTarget as HTMLElement | null) ?? dialog.value ?? null
    capturePointerId = event.pointerId
    capturing?.setPointerCapture?.(event.pointerId)
    window.addEventListener('pointermove', onDragMove)
    window.addEventListener('pointerup', onDragEnd)
    window.addEventListener('pointercancel', onDragCancel)
  }

  function onDragMove(event: PointerEvent) {
    if (!interacting.value) return
    const { w: vw, h: vh } = viewport.value
    if (dragPendingSnap) {
      if (Math.hypot(event.clientX - dragStart.x, event.clientY - dragStart.y) < 4) return
      // 从贴边分屏或最大化拖出：按上次自由窗口尺寸恢复，保持指针在标题栏上的相对位置。
      const w = clamp(freeRect.value.w || Math.round(vw * 0.74), WIN_MIN_W, vw - WIN_GAP * 2)
      const h = clamp(freeRect.value.h || Math.round(vh * 0.78), WIN_MIN_H, vh - WIN_GAP * 2)
      freeRect.value = {
        x: Math.round(clamp(event.clientX - w * dragRatio, 0, vw - w)),
        y: Math.round(clamp(event.clientY - dragOffset.y, 0, vh - h)),
        w: Math.round(w),
        h: Math.round(h),
      }
      dragOffset = { x: w * dragRatio, y: dragOffset.y }
      dragPendingSnap = false
      place.value = 'free'
    }
    const rect = freeRect.value
    freeRect.value = {
      ...rect,
      x: Math.round(clamp(event.clientX - dragOffset.x, -(rect.w - 120), vw - 120)),
      y: Math.round(clamp(event.clientY - dragOffset.y, 0, vh - 44)),
    }
    snapZone.value = zoneAt(event.clientX, event.clientY)
  }

  function onDragEnd(event: PointerEvent) {
    if (!interacting.value) return
    const zone = snapZone.value
    stopDrag()
    snapZone.value = null
    if (event.type === 'pointerup' && zone) place.value = zone
  }

  function onDragCancel() {
    stopDrag()
    snapZone.value = null
  }

  let resizeDir = ''
  let resizeBase: WinRect = { x: 0, y: 0, w: 0, h: 0 }
  let resizeStart = { x: 0, y: 0 }

  function stopResize() {
    window.removeEventListener('pointermove', onResizeMove)
    window.removeEventListener('pointerup', stopResize)
    window.removeEventListener('pointercancel', stopResize)
    releaseCapture()
    resizeDir = ''
    interacting.value = false
  }

  function startResize(event: PointerEvent, dir: string) {
    if (!inWindow.value || place.value !== 'free' || event.button !== 0) return
    readViewport()
    event.preventDefault()
    event.stopPropagation()
    resizeDir = dir
    resizeBase = { ...freeRect.value }
    resizeStart = { x: event.clientX, y: event.clientY }
    interacting.value = true
    capturing = (event.currentTarget as HTMLElement | null) ?? dialog.value ?? null
    capturePointerId = event.pointerId
    capturing?.setPointerCapture?.(event.pointerId)
    window.addEventListener('pointermove', onResizeMove)
    window.addEventListener('pointerup', stopResize)
    window.addEventListener('pointercancel', stopResize)
  }

  function onResizeMove(event: PointerEvent) {
    if (!resizeDir) return
    const { w: vw, h: vh } = viewport.value
    const base = resizeBase
    const dx = event.clientX - resizeStart.x
    const dy = event.clientY - resizeStart.y
    let { x, y, w, h } = base
    if (resizeDir.includes('e')) w = clamp(base.w + dx, WIN_MIN_W, vw - base.x)
    if (resizeDir.includes('s')) h = clamp(base.h + dy, WIN_MIN_H, vh - base.y)
    if (resizeDir.includes('w')) {
      const nextX = clamp(base.x + dx, 0, base.x + base.w - WIN_MIN_W)
      w = base.w + (base.x - nextX)
      x = nextX
    }
    if (resizeDir.includes('n')) {
      const nextY = clamp(base.y + dy, 0, base.y + base.h - WIN_MIN_H)
      h = base.h + (base.y - nextY)
      y = nextY
    }
    freeRect.value = { x: Math.round(x), y: Math.round(y), w: Math.round(w), h: Math.round(h) }
  }

  function requestClose() {
    stopDrag()
    stopResize()
    snapZone.value = null
    options.onClose()
  }

  onMounted(() => {
    readViewport()
    window.addEventListener('resize', onViewportResize)
    if (options.standalone) window.addEventListener('keydown', onStandaloneKeydown)
    if (inWindow.value) ensureRect()
    clampFreeRect()
    dialog.value?.show()
  })

  onBeforeUnmount(() => {
    window.removeEventListener('resize', onViewportResize)
    if (options.standalone) window.removeEventListener('keydown', onStandaloneKeydown)
    stopDrag()
    stopResize()
    snapZone.value = null
    const el = dialog.value
    if (el?.open) el.close()
  })

  return {
    dialog,
    mode,
    place,
    snapZone,
    interacting,
    inWindow,
    winRect,
    dialogStyle,
    previewStyle,
    enterWindow,
    enterFullscreen,
    toggleMax,
    startDrag,
    startResize,
    requestClose,
  }
}
