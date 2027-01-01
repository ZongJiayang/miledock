import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vitest/config'

const apiProxy = {
  // 同域部署：前端接口走相对路径，开发时由 Vite 代理转发到后端 10088 端口。
  target: process.env.MILEDOCK_API || 'http://localhost:10088',
  changeOrigin: true,
}

// 与 TypeScript 使用同一个源码别名，单测沿用应用的模块解析规则。
export default defineConfig({
  plugins: [vue()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  // 开发时统一代理用户端和管理端接口，目标地址可用 MILEDOCK_API 覆盖。
  server: {
    proxy: {
      '/clientApi': apiProxy,
      '/adminApi': apiProxy,
    },
  },
  test: { include: ['tests/**/*.test.ts'] },
})
