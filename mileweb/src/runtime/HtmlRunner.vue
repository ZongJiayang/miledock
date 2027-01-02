<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { appDataApi } from '@/api/appData'
import type { HtmlApp, HtmlAppDetail } from '@/api/htmlApp'
import RunnerWindow from './RunnerWindow.vue'
import { loadHtmlResources } from './htmlResourceCache'
import type { RunnerMode, WinRect } from './runnerTypes'

interface RunnerWindowState {
  /** 应用编码，同一应用只保留一个运行窗口。 */
  id: string
  app: HtmlAppDetail
  /** 初始展示方式：桌面首个应用默认满屏，后续应用以窗口层叠打开。 */
  mode: RunnerMode
  /** 窗口模式下的初始位置与尺寸。 */
  rect?: WinRect
  z: number
}

const props = defineProps<{
  ownerId: number
  apps: HtmlApp[]
  appLabel: (app: HtmlApp, label?: string) => string
  backLabel?: string
  standalone?: boolean
}>()
const emit = defineEmits<{ error: [message: string]; exit: [] }>()

const windows = ref<RunnerWindowState[]>([])
const opening = ref('')
let requestId = 0
let zSeed = 100

function nextZ() {
  return ++zSeed
}

function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), Math.max(min, max))
}

/** 新窗口在屏幕中央偏左上依次错开，避免完全遮住已打开的窗口。 */
function cascadeRect(index: number): WinRect {
  const vw = window.innerWidth
  const vh = window.innerHeight
  const gap = 6
  const minW = Math.min(420, Math.max(200, vw - gap * 2))
  const minH = Math.min(300, Math.max(160, vh - gap * 2))
  const w = Math.round(clamp(vw * 0.68, minW, Math.max(minW, vw - gap * 2)))
  const h = Math.round(clamp(vh * 0.72, minH, Math.max(minH, vh - gap * 2)))
  const step = 36 * (((index - 1) % 4) + 1)
  return {
    x: Math.round(clamp((vw - w) / 2 - 120 + step, gap, Math.max(gap, vw - w - gap))),
    y: Math.round(clamp((vh - h) / 2 - 70 + step, gap, Math.max(gap, vh - h - gap))),
    w,
    h,
  }
}

onBeforeUnmount(() => {
  requestId++
  opening.value = ''
})

function bringToFront(id: string) {
  const win = windows.value.find((item) => item.id === id)
  if (!win) return
  const topZ = windows.value.reduce((max, item) => Math.max(max, item.z), 0)
  if (win.z === topZ) return
  win.z = nextZ()
}

async function openApp(appCode: string) {
  if (opening.value) return
  const summary = props.apps.find((app) => app.appCode === appCode)
  if (!summary) return
  const existing = windows.value.find((win) => win.id === appCode)
  if (existing && !(summary.version && existing.app.version !== summary.version)) {
    bringToFront(existing.id)
    return
  }
  const id = ++requestId
  opening.value = appCode
  try {
    const app = await loadHtmlResources(props.ownerId, summary)
    if (requestId !== id) return
    const current = windows.value.find((win) => win.id === appCode)
    if (current) {
      // 文件更新后只替换窗口内的应用内容，保留窗口位置与尺寸。
      current.app = app
      bringToFront(current.id)
      return
    }
    if (props.standalone && windows.value.length) windows.value.splice(0)
    const index = windows.value.length
    windows.value.push({
      id: appCode,
      app,
      mode: props.standalone || !index ? 'fullscreen' : 'window',
      rect: !props.standalone && index ? cascadeRect(index) : undefined,
      z: nextZ(),
    })
  } catch (cause) {
    if (requestId === id)
      emit('error', cause instanceof ApiError ? cause.message : '无法打开应用，请重试')
  } finally {
    if (requestId === id) opening.value = ''
  }
}

// 不再需要该应用（如从我的空间移除）时销毁对应窗口，其他应用窗口不受影响。
function stopApp(appCode: string) {
  if (opening.value === appCode) {
    requestId++
    opening.value = ''
  }
  const index = windows.value.findIndex((win) => win.id === appCode)
  if (index < 0) return
  windows.value.splice(index, 1)
}

function closeWindow(id: string) {
  const index = windows.value.findIndex((win) => win.id === id)
  if (index >= 0) windows.value.splice(index, 1)
  if (props.standalone) emit('exit')
}

// 外层代理固定使用当前运行实例绑定的 appCode，iframe 无法自行指定应用或环境。
function invokeFor(app: HtmlAppDetail) {
  return (endpointCode: string, data: Record<string, unknown>) =>
    appDataApi.invoke({ appCode: app.centerCode ?? app.appCode, endpointCode, data })
}

defineExpose({ openApp, stopApp, opening })
</script>

<template>
  <!-- 每个应用独立窗口：关闭仅销毁该应用实例，其余窗口保持运行。 -->
  <RunnerWindow
    v-for="win in windows"
    :key="win.id"
    :app="win.app"
    :initial-mode="win.mode"
    :initial-rect="win.rect"
    :z-index="win.z"
    :standalone="standalone"
    :back-label="backLabel"
    :invoke="invokeFor(win.app)"
    @close="closeWindow(win.id)"
    @activate="bringToFront(win.id)"
  />
</template>
