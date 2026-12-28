import { defineConfig } from '@playwright/test'

// 使用独立的浏览器上下文，测试创建的草稿和备份不会写入日常浏览器。
// 可用 PLAYWRIGHT_CHANNEL=chromium 切换到 Playwright 安装的 Chromium。
export default defineConfig({
  testDir: 'tests',
  testMatch: '**/*.spec.ts',
  outputDir: 'test-results/playwright',
  use: {
    baseURL: 'http://127.0.0.1:5173',
    channel: process.env.PLAYWRIGHT_CHANNEL || 'chrome',
    locale: 'zh-CN',
    screenshot: 'only-on-failure',
  },
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1 --port 5173 --strictPort',
    url: 'http://127.0.0.1:5173',
    reuseExistingServer: true,
  },
})
