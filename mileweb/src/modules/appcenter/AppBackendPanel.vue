<script setup lang="ts">
import { loadPanel } from '@/components/loadPanel'

// 进入对应功能后再加载页面，避免首次打开工作台下载整套管理界面。
const AppDataTablesTab = loadPanel(() => import('./data/AppDataTablesTab.vue'))
const AppDataEndpointsTab = loadPanel(() => import('./data/AppDataEndpointsTab.vue'))

defineProps<{
  centerCode: string
  appName: string
  section: 'tables' | 'endpoints'
}>()
</script>

<template>
  <AppDataTablesTab v-if="section === 'tables'" :center-code="centerCode" :app-name="appName" />
  <AppDataEndpointsTab v-else :center-code="centerCode" :app-name="appName" />
</template>
