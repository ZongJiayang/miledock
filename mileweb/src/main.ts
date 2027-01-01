import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useWorkspace } from './stores/workspace'
import { useWallpaper } from './stores/wallpaper'
import './styles/index.scss'

// 等候首个异步路由，避免短暂渲染成不带壁纸的普通页面。
const app = createApp(App).use(createPinia()).use(router)
// 刷新后用后端校验已保存的 token，失效则回到未登录；不阻塞首屏。
void useWorkspace().restoreAccount()
const root = document.documentElement
const startupWallpaper = root.hasAttribute('data-wallpaper-startup') ? useWallpaper() : undefined
const hasStartupColor = !!root.style.getPropertyValue('--startup-wallpaper-color')
void router.isReady().then(async () => {
  if (startupWallpaper && !hasStartupColor &&
    (router.currentRoute.value.meta.desk || router.currentRoute.value.meta.appCenter)) {
    // 给本机缓存一次解码机会，慢网下仍尽快显示桌面，期间保持纯色底。
    let timer: number | undefined
    await Promise.race([
      startupWallpaper.whenRestored(),
      new Promise<void>((resolve) => { timer = window.setTimeout(resolve, 180) }),
    ])
    window.clearTimeout(timer)
  }
  app.mount('#app')
  root.removeAttribute('data-wallpaper-startup')
})
