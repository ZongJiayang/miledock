import { defineAsyncComponent, defineComponent, h, type AsyncComponentLoader } from 'vue'

const LoadingPanel = defineComponent({
  inheritAttrs: false,
  setup: () => () => h('p', { class: 'workspace-empty', role: 'status' }, '正在加载…'),
})

const UnavailablePanel = defineComponent({
  inheritAttrs: false,
  setup: () => () => h('p', { class: 'workspace-empty', role: 'alert' }, '页面加载失败，请刷新后重试。'),
})

/** 按需加载工作台的独立面板，分包尚未返回时在原位显示反馈。 */
export function loadPanel(loader: AsyncComponentLoader) {
  return defineAsyncComponent({
    loader,
    loadingComponent: LoadingPanel,
    errorComponent: UnavailablePanel,
    delay: 0,
  })
}
