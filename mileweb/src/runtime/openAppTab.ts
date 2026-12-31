import router from '@/router'
import { useUi } from '@/stores/ui'

/** 保留当前标签页的登录范围，在新页面加载前断开对原窗口的引用。 */
export function openAppTab(target: { toolId: number } | { appCode: string }) {
  const route =
    'toolId' in target
      ? { name: 'runTool', query: { id: target.toolId } }
      : { name: 'runHtml', query: { appCode: target.appCode } }
  const url = new URL(router.resolve(route).href, location.href)
  const tab = window.open('about:blank', '_blank')
  if (!tab) {
    useUi().toast('新标签页被浏览器拦截，请允许弹出窗口后重试')
    return
  }
  tab.opener = null
  tab.location.replace(url.href)
}
