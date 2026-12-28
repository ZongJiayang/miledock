<script setup lang="ts">
import { watch } from 'vue'
import AppShell from '@/layouts/AppShell.vue'
import Feedback from '@/components/Feedback.vue'
import DesktopDialogs from '@/modules/desktop/DesktopDialogs.vue'
import RunDialog from '@/runtime/RunDialog.vue'
import ToolInfo from '@/modules/marketplace/ToolInfo.vue'
import ShareDialog from '@/modules/marketplace/ShareDialog.vue'
import LoginDialog from '@/modules/auth/LoginDialog.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

// 主题是持久化的个人偏好，与页面无关，因此在应用根部同步到 <html>。
const store = useWorkspace()
const ui = useUi()
watch(
  () => store.theme,
  (theme) => {
    document.documentElement.dataset.theme = theme
  },
  { immediate: true },
)
</script>

<template>
  <AppShell />
  <!-- 浮层统一挂在路由之外，弹窗切换与关闭由共享状态统一控制。 -->
  <Feedback />
  <DesktopDialogs />
  <RunDialog />
  <ToolInfo />
  <ShareDialog />
  <LoginDialog v-if="ui.dialog === 'login'" />
</template>
