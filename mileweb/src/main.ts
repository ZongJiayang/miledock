import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useWorkspace } from './stores/workspace'
import './styles/index.scss'

// 等候首个异步路由，避免短暂渲染成不带壁纸的普通页面。
const app = createApp(App).use(createPinia()).use(router)
// 刷新后用后端校验已保存的 token，失效则回到未登录；不阻塞首屏。
void useWorkspace().restoreAccount()
void router.isReady().then(() => app.mount('#app'))
