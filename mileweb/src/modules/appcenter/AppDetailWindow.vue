<script setup lang="ts">
import type { AppProfile, CenterApp } from '@/api/appCenter'
import { useFloatingWindow } from '@/runtime/useFloatingWindow'
import AppWorkspace from './AppWorkspace.vue'

const RESIZE_DIRS = ['n', 's', 'e', 'w', 'ne', 'nw', 'se', 'sw'] as const

const props = defineProps<{
  app?: CenterApp
  loading: boolean
  error: string
  theme: 'dark' | 'light'
  saveProfile: (appCode: string, profile: AppProfile) => Promise<void>
  operating: boolean
  toggleStatus: (app: CenterApp) => void
  togglePublish: (app: CenterApp) => void
  removeApp: (app: CenterApp) => void
}>()
const emit = defineEmits<{ close: []; reload: [] }>()

// 详情以浮动弹窗打开，复用运行器的窗口行为：拖动、八向缩放、贴靠分屏、最大化与全屏。
const {
  dialog,
  place,
  snapZone,
  interacting,
  inWindow,
  dialogStyle,
  previewStyle,
  toggleMax,
  startDrag,
  startResize,
  requestClose,
} = useFloatingWindow({
  initialMode: 'window',
  zIndex: () => 90,
  onClose: () => emit('close'),
})
</script>

<template>
  <dialog
    ref="dialog"
    class="fullscreen app-detail-window"
    :class="{ 'app-detail-window--float': inWindow, 'is-interacting': interacting }"
    :data-theme="theme"
    :style="dialogStyle"
    aria-label="应用详情"
    @cancel.prevent="requestClose"
    @keydown.escape.stop="requestClose"
  >
    <!-- 拖动靠近屏幕边缘时显示的贴靠预览；挂到 body 上避免被其它窗口遮挡。 -->
    <Teleport to="body">
      <div v-if="snapZone" class="win-snap-preview" :style="previewStyle" aria-hidden="true" />
    </Teleport>
    <AppWorkspace
      :app="app"
      :loading="loading"
      :error="error"
      :theme="theme"
      :save-profile="saveProfile"
      :in-window="inWindow"
      :maximized="place === 'max'"
      :operating="operating"
      :toggle-status="toggleStatus"
      :toggle-publish="togglePublish"
      :remove-app="removeApp"
      @reload="emit('reload')"
      @drag-start="startDrag"
      @toggle-max="toggleMax"
      @close-detail="requestClose"
    />
    <!-- 自由窗口的八向缩放手柄；最大化与贴边分屏时隐藏。 -->
    <template v-if="inWindow && place === 'free'">
      <span
        v-for="dir in RESIZE_DIRS"
        :key="dir"
        class="win-resize"
        :class="`win-resize--${dir}`"
        aria-hidden="true"
        @pointerdown="startResize($event, dir)"
      />
    </template>
  </dialog>
</template>

<style scoped lang="scss">
.win-snap-preview {
  position: fixed;
  z-index: 10000;
  border: 2px solid rgb(255 255 255 / 78%);
  border-radius: 14px;
  background: rgb(255 255 255 / 16%);
  box-shadow: inset 0 0 0 1px rgb(0 0 0 / 10%);
  pointer-events: none;
  transition:
    left 0.12s ease,
    top 0.12s ease,
    width 0.12s ease,
    height 0.12s ease;
}

.app-detail-window {
  // 非模态弹窗：列表仍可见，窗口位置与层级由弹窗自身控制。
  position: fixed;
  inset: 0;
  margin: 0;

  // 浮动窗口：带圆角、描边、阴影与毛玻璃底，避免透出背后列表影响阅读。
  &.app-detail-window--float {
    position: fixed;
    inset: auto;
    margin: 0;
    max-width: none;
    max-height: none;
    border: 1px solid rgb(255 255 255 / 38%);
    border-radius: 14px;
    background: rgba(18, 24, 30, 0.9);
    backdrop-filter: blur(24px);
    -webkit-backdrop-filter: blur(24px);
    box-shadow:
      0 24px 64px rgb(0 0 0 / 42%),
      0 2px 10px rgb(0 0 0 / 26%);
    overflow: hidden;
  }

  &[data-theme='light'].app-detail-window--float {
    border-color: rgb(15 23 42 / 12%);
    background: rgba(247, 250, 252, 0.94);
    box-shadow:
      0 24px 56px rgb(15 23 42 / 22%),
      0 2px 8px rgb(15 23 42 / 12%);
  }

  // 拖动与缩放期间让指针事件停留在宿主文档，避免指针进入内部 iframe 后丢失移动事件。
  &.is-interacting :deep(iframe) {
    pointer-events: none;
  }

  .win-resize {
    position: absolute;
    z-index: 12;
    touch-action: none;
  }

  .win-resize--n {
    top: 0;
    left: 14px;
    right: 14px;
    height: 6px;
    cursor: ns-resize;
  }

  .win-resize--s {
    bottom: 0;
    left: 14px;
    right: 14px;
    height: 6px;
    cursor: ns-resize;
  }

  .win-resize--e {
    top: 14px;
    right: 0;
    bottom: 14px;
    width: 6px;
    cursor: ew-resize;
  }

  .win-resize--w {
    top: 14px;
    left: 0;
    bottom: 14px;
    width: 6px;
    cursor: ew-resize;
  }

  .win-resize--ne {
    top: 0;
    right: 0;
    width: 14px;
    height: 14px;
    cursor: nesw-resize;
  }

  .win-resize--nw {
    top: 0;
    left: 0;
    width: 14px;
    height: 14px;
    cursor: nwse-resize;
  }

  .win-resize--se {
    right: 0;
    bottom: 0;
    width: 14px;
    height: 14px;
    cursor: nwse-resize;
  }

  .win-resize--sw {
    bottom: 0;
    left: 0;
    width: 14px;
    height: 14px;
    cursor: nesw-resize;
  }
}
</style>
