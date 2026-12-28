import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vitest/config'

// 与 TypeScript 使用同一个源码别名，单测沿用应用的模块解析规则。
export default defineConfig({
  plugins: [vue()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  // 后端未返回跨域响应头，开发时把 client-api 代理到本机后端；目标地址可用 MILEDOCK_API 覆盖。
  server: {
    proxy: {
      '/clientApi': {
        target: process.env.MILEDOCK_API || 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  test: { include: ['tests/**/*.test.ts'] },
})
