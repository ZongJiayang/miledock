import { useUi } from '@/stores/ui'

/** 复制内置工具的纯文本输出；兼容无剪贴板权限的浏览器与原生模态框。 */
export async function copyResult(value: string, message: string) {
  const ui = useUi()
  try {
    await navigator.clipboard.writeText(value)
  } catch {
    // 原生对话框开启期间外层页面不可聚焦，临时文本框须放在当前对话框中。
    const dialog = document.querySelector('dialog[open]')
    const input = document.createElement('textarea')
    const previous = document.activeElement
    input.value = value
    input.style.cssText = 'position:fixed;left:0;top:0;opacity:0'
    ;(dialog ?? document.body).append(input)
    input.select()
    let copied = false
    try {
      copied = document.execCommand('copy')
    } catch {
      copied = false
    } finally {
      input.remove()
      if (previous instanceof HTMLElement) previous.focus({ preventScroll: true })
    }
    if (!copied) return ui.toast('复制失败，请手动选择文本')
  }
  ui.toast(message)
}
