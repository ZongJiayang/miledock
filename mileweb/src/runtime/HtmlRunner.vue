<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { appDataApi } from '@/api/appData'
import type { AppAppearance } from '@/api/appCenter'
import type { HtmlApp, HtmlAppDetail } from '@/api/htmlApp'
import AppTileIcon from '@/components/AppTileIcon.vue'
import SandboxFrame from '@/runtime/SandboxFrame.vue'
import RunHeader from './RunHeader.vue'
import { loadHtmlResources } from './htmlResourceCache'

const props = defineProps<{
  ownerId: number
  apps: HtmlApp[]
  appLabel: (app: HtmlApp, label?: string) => string
  appearanceFor: (app: HtmlApp) => AppAppearance | undefined
  backLabel?: string
  standalone?: boolean
}>()
const emit = defineEmits<{ error: [message: string]; exit: [] }>()
const runner = ref<HTMLDialogElement>()
const running = ref<HtmlAppDetail[]>([])
const activeCode = ref('')
const active = computed(() => running.value.find((app) => app.appCode === activeCode.value))
const opening = ref('')
const headerSession = ref(0)
let requestId = 0

onBeforeUnmount(() => {
  requestId++
  opening.value = ''
})

async function openApp(appCode: string) {
  if (opening.value) return
  const summary = props.apps.find((app) => app.appCode === appCode)
  if (!summary) return
  const current = running.value.find((app) => app.appCode === appCode)
  if (current && summary.version && current.version !== summary.version) stopApp(appCode)
  const id = ++requestId
  opening.value = appCode
  try {
    if (!running.value.some((app) => app.appCode === appCode)) {
      const app = await loadHtmlResources(props.ownerId, summary)
      if (requestId !== id) return
      running.value.push(app)
    }
    activeCode.value = appCode
    if (!runner.value?.open) headerSession.value++
    runner.value?.showModal()
  } catch (cause) {
    if (requestId === id)
      emit('error', cause instanceof ApiError ? cause.message : '无法打开应用，请重试')
  } finally {
    if (requestId === id) opening.value = ''
  }
}

// 更新文件后只销毁该应用的旧实例，其他标签的状态保持不变。
function stopApp(appCode: string) {
  if (opening.value === appCode) {
    requestId++
    opening.value = ''
  }
  const index = running.value.findIndex((app) => app.appCode === appCode)
  if (index < 0) return
  running.value.splice(index, 1)
  if (activeCode.value !== appCode) return
  const next = running.value[index] ?? running.value.at(-1)
  activeCode.value = next?.appCode ?? ''
  if (!next) runner.value?.close()
}

function onClose() {
  if (props.standalone && runner.value) emit('exit')
}

// 外层代理固定使用当前运行实例绑定的 appCode，iframe 无法自行指定应用或环境。
function invokeFor(app: HtmlAppDetail) {
  return (endpointCode: string, data: Record<string, unknown>) =>
    appDataApi.invoke({ appCode: app.appCode, endpointCode, data })
}

defineExpose({ openApp, stopApp, opening })
</script>

<template>
  <!-- 返回列表只收起窗口。稳定的应用编码和 v-show 保留每个独立文档的运行状态。 -->
  <dialog
    ref="runner"
    class="fullscreen html-runner"
    :aria-label="active?.name ?? '运行 HTML 应用'"
    @close="onClose"
  >
    <RunHeader
      v-if="active"
      :key="headerSession"
      :title="active.name"
      :subtitle="`网页应用 · ${active.fileName}`"
      :close-label="backLabel ?? '返回列表'"
      :new-tab="standalone ? undefined : { appCode: active.appCode }"
      @close="runner?.close()"
    >
      <template #badge>
        <AppTileIcon
          class="html-badge"
          :appearance="appearanceFor(active)"
          fallback="code"
          :size="20"
        />
      </template>
      <template v-if="!standalone" #actions>
        <button class="run-act" type="button" @click="stopApp(activeCode)">关闭当前</button>
      </template>
      <template v-if="running.length > 1" #below>
        <div class="run-tabs" role="navigation" aria-label="正在运行的网页">
          <button
            v-for="app in running"
            :key="app.appCode"
            type="button"
            :aria-pressed="app.appCode === activeCode"
            @click="activeCode = app.appCode"
          >
            <span class="cut">{{ appLabel(app, app.centerCode ? app.name : app.fileName) }}</span>
          </button>
        </div>
      </template>
    </RunHeader>
    <SandboxFrame
      v-for="app in running"
      v-show="app.appCode === activeCode"
      :key="app.appCode"
      :code="app.source"
      :assets="app.assets"
      :title="app.fileName"
      :invoke="invokeFor(app)"
    />
  </dialog>
</template>

<style scoped lang="scss">
.html-runner {
  .html-badge {
    display: grid;
    place-items: center;
    width: 100%;
    height: 100%;
    background: #278371;
  }

  .run-tabs {
    display: flex;
    align-items: center;
    gap: 6px;
    flex: none;
    padding: 6px clamp(16px, 3vw, 28px);
    border-bottom: 1px solid var(--line);
    background: var(--surface);
    overflow-x: auto;
  }
  .run-tabs button {
    max-width: 210px;
    flex-shrink: 0;
    padding: 5px 10px;
    font-size: 13px;
    color: var(--ink2);
  }
  .run-tabs button:hover,
  .run-tabs [aria-pressed='true'] {
    color: var(--accent);
    background: var(--accent-soft);
  }
  iframe {
    flex: 1;
    width: 100%;
    min-height: 0;
    border: none;
    background: white;
  }
}
</style>
