<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { loadCenterApps } from '@/api/appCenter'
import type { HtmlApp } from '@/api/htmlApp'
import { useHtmlApps } from '@/composables/useHtmlApps'
import { useWorkspace } from '@/stores/workspace'
import HtmlRunner from './HtmlRunner.vue'
import RunDialog from './RunDialog.vue'

const route = useRoute()
const router = useRouter()
const workspace = useWorkspace()
const isHtml = route.name === 'runHtml'
const id = route.query.id
const toolId = typeof id === 'string' && /^\d+$/.test(id) ? Number(id) : -1
const tool = computed(() => workspace.apps[toolId])
const code = typeof route.query.appCode === 'string' ? route.query.appCode : ''
const { ownerId, htmlApps, loading, loadError, load, appLabel } = useHtmlApps(isHtml)
const app = computed(() => htmlApps.value.find((item) => item.appCode === code))
const runner = ref<InstanceType<typeof HtmlRunner>>()
const error = ref('')
const localApps = loadCenterApps()

function appearanceFor(item: HtmlApp) {
  return localApps.find((entry) => entry.appCode === item.centerCode)?.appearance
}

function run() {
  if (!app.value || !runner.value) return
  error.value = ''
  void runner.value.openApp(app.value.appCode)
}

function back() {
  void router.replace('/home')
}

watch([app, runner], run, { flush: 'post' })

const previousTitle = document.title
watch(
  () => (isHtml ? app.value?.name : tool.value?.name),
  (name) => {
    document.title = name ? `${name} · MileDock` : previousTitle
  },
  { immediate: true },
)
onBeforeUnmount(() => {
  document.title = previousTitle
})
</script>

<template>
  <template v-if="isHtml">
    <HtmlRunner
      v-if="app && ownerId !== null"
      ref="runner"
      standalone
      :owner-id="ownerId"
      :apps="htmlApps"
      :app-label="appLabel"
      :appearance-for="appearanceFor"
      back-label="返回空间"
      @exit="back"
      @error="error = $event"
    />
    <section class="run-status">
      <p v-if="error || loadError" role="alert">{{ error || loadError }}</p>
      <p v-else-if="ownerId === null" role="status">暂时无法验证账号</p>
      <p v-else-if="loading || app" role="status">正在打开应用…</p>
      <p v-else role="status">应用不存在或当前账号无权访问</p>
      <button v-if="error" type="button" @click="run">重试</button>
      <button v-else-if="loadError" type="button" @click="load">重试</button>
      <button v-else-if="ownerId === null" type="button" @click="workspace.restoreAccount()">
        重新验证
      </button>
      <button type="button" @click="back">返回空间</button>
    </section>
  </template>
  <RunDialog v-else-if="tool && !tool.deleted" :standalone-id="toolId" @exit="back" />
  <section v-else class="run-status">
    <p role="status">应用已不可用</p>
    <button type="button" @click="back">返回空间</button>
  </section>
</template>

<style scoped>
.run-status {
  display: grid;
  justify-items: center;
  align-content: center;
  gap: 10px;
  min-height: 100dvh;
}
.run-status button {
  background: var(--surface2);
}
</style>
