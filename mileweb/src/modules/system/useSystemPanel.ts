import { nextTick, ref } from 'vue'

/** 保留列表状态及焦点，并防止上一项操作的请求回填当前页面。 */
export function useSystemPanel<Panel extends string>() {
  const panel = ref<Panel>()
  let revision = 0
  let returnFocus: HTMLElement | null = null

  function openPanel(view: Panel) {
    returnFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const current = ++revision
    panel.value = view
    return () => current === revision
  }

  function closePanel() {
    revision++
    panel.value = undefined
    const target = returnFocus
    returnFocus = null
    void nextTick(() => target?.focus())
  }

  return { panel, openPanel, closePanel }
}
