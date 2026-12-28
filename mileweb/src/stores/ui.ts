import { defineStore } from 'pinia'
import { ref, shallowRef } from 'vue'
import { useWorkspace } from './workspace'

/** 浮层始终只有一个活动窗口；对话框切换不销毁底下的当前页面。 */
export const useUi = defineStore('ui', () => {
  const dialog = ref('')
  // 顶部搜索框由各个页面共用，切换路由时清空。
  const query = ref('')
  // 需要登录的页面被拦截时记下目标，登录成功后继续前往。
  const redirect = ref('')
  const id = ref(-1)
  // 打开自定义图标弹窗时携带待编辑的标签或工具编号。
  const tagId = ref('')
  const editToolId = ref(-1)
  const prompt = shallowRef<{
    title: string
    message: string
    button: string
    action: () => void
  }>()
  const notice = shallowRef<{ message: string; label?: string; action?: () => void }>()
  let timer: ReturnType<typeof setTimeout>

  function open(name: string, toolId = -1, editTagId = '', targetToolId = -1) {
    if (name !== 'login') redirect.value = ''
    dialog.value = name
    id.value = toolId
    tagId.value = editTagId
    editToolId.value = targetToolId
    if (name !== 'confirm') prompt.value = undefined
  }

  function close() {
    open('')
  }

  function confirm(title: string, message: string, button: string, action: () => void) {
    prompt.value = { title, message, button, action }
    open('confirm')
  }

  function toast(message: string, label?: string, action?: () => void) {
    clearTimeout(timer)
    notice.value = { message, label, action }
    timer = setTimeout(
      () => {
        notice.value = undefined
      },
      action ? 4400 : 2400,
    )
  }

  /** 启动现有工具并记录使用情况，供桌面快捷启动与使用记录读取。 */
  function run(toolId: number) {
    const store = useWorkspace()
    const app = store.apps[toolId]
    if (!app || app.deleted) return
    app.uses++
    app.lastUsed = Date.now()
    store.recent = [toolId, ...store.recent.filter((id) => id !== toolId)].slice(0, 30)
    open('run', toolId)
  }

  return { dialog, query, redirect, id, tagId, editToolId, prompt, notice, open, close, confirm, toast, run }
})
