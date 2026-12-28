import { onMounted, onUnmounted, type Ref } from 'vue'

/**
 * 自动隐藏的顶栏：平时收起，鼠标移到顶部或键盘聚焦时展开。
 * 显隐与动画全部交给样式，避免布局跳动；仅在 active() 为 true 的页面生效。
 * 只切换 body 上的 barOpen9，显隐与动画全部交给样式，避免布局跳动。
 */
export function useWorkBar(
  header: Ref<HTMLElement | undefined>,
  edge: Ref<HTMLElement | undefined>,
  active: () => boolean,
) {
  let timer: ReturnType<typeof setTimeout> | undefined

  function show() {
    if (!active()) return
    clearTimeout(timer)
    timer = undefined
    document.body.classList.add('barOpen9')
    edge.value?.setAttribute('aria-expanded', 'true')
  }

  function hide(force = false) {
    clearTimeout(timer)
    timer = undefined
    const el = header.value
    // 鼠标仍在栏内、栏内元素持有焦点或账号菜单展开时不收起。
    if (
      !force &&
      active() &&
      el &&
      (el.matches(':hover') ||
        el.contains(document.activeElement) ||
        document.getElementById('whoMenu'))
    ) {
      return
    }
    document.body.classList.remove('barOpen9')
    edge.value?.setAttribute('aria-expanded', 'false')
  }

  const schedule = () => {
    clearTimeout(timer)
    timer = setTimeout(() => hide(), 450)
  }

  function blur() {
    const focused = document.activeElement
    if (focused instanceof HTMLElement && header.value?.contains(focused)) focused.blur()
  }

  function inside(target: EventTarget | null) {
    const node = target as Node | null
    return !!node && (!!header.value?.contains(node) || !!edge.value?.contains(node))
  }

  function leave(event: PointerEvent) {
    if (active() && event.pointerType === 'mouse') {
      blur()
      schedule()
    }
  }

  /** 顶栏展开后，指针在栏外移动（例如从顶部边缘直接下移）也按延时收起处理。 */
  function roam(event: PointerEvent) {
    if (timer || event.pointerType !== 'mouse') return
    if (document.body.classList.contains('barOpen9') && active() && !inside(event.target))
      schedule()
  }

  function down(event: PointerEvent) {
    if (active() && !inside(event.target)) {
      blur()
      hide(true)
    }
  }

  function escape(event: KeyboardEvent) {
    if (event.key === 'Escape' && active() && !document.querySelector('dialog[open]')) {
      blur()
      hide(true)
    }
  }

  onMounted(() => {
    const bar = header.value
    const handle = edge.value
    // 应用中心等自带布局的页面没有全局顶栏，跳过事件绑定。
    if (!bar || !handle) return
    handle.addEventListener('pointerenter', show)
    handle.addEventListener('focus', show)
    handle.addEventListener('click', show)
    bar.addEventListener('pointerenter', show)
    bar.addEventListener('pointerleave', leave)
    bar.addEventListener('focusin', show)
    bar.addEventListener('focusout', schedule)
    document.addEventListener('pointerdown', down, true)
    document.addEventListener('pointermove', roam, true)
    document.addEventListener('keydown', escape)
  })
  onUnmounted(() => {
    clearTimeout(timer)
    const bar = header.value
    const handle = edge.value
    handle?.removeEventListener('pointerenter', show)
    handle?.removeEventListener('focus', show)
    handle?.removeEventListener('click', show)
    bar?.removeEventListener('pointerenter', show)
    bar?.removeEventListener('pointerleave', leave)
    bar?.removeEventListener('focusin', show)
    bar?.removeEventListener('focusout', schedule)
    document.removeEventListener('pointerdown', down, true)
    document.removeEventListener('pointermove', roam, true)
    document.removeEventListener('keydown', escape)
    document.body.classList.remove('barOpen9')
  })

  return { show, hide }
}
