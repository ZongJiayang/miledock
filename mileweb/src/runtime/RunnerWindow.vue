<script setup lang="ts">
import { computed } from 'vue'
import type { HtmlAppDetail } from '@/api/htmlApp'
import AppTileIcon from '@/components/AppTileIcon.vue'
import Icon from '@/components/Icon.vue'
import { readAppAppearance } from '@/api/appCenter'
import SandboxFrame from '@/runtime/SandboxFrame.vue'
import RunHeader from './RunHeader.vue'
import type { RunnerMode, WinRect } from './runnerTypes'
import { useFloatingWindow } from './useFloatingWindow'

const RESIZE_DIRS = ['n', 's', 'e', 'w', 'ne', 'nw', 'se', 'sw'] as const

const props = defineProps<{
  app: HtmlAppDetail
  /** 打开时的初始展示方式：桌面首个应用默认满屏，后续应用以窗口层叠打开。 */
  initialMode: RunnerMode
  initialRect?: WinRect
  zIndex: number
  standalone?: boolean
  backLabel?: string
  /** 外层代理固定使用当前窗口绑定的 appCode，iframe 无法自行指定应用或环境。 */
  invoke: (endpointCode: string, data: Record<string, unknown>) => Promise<unknown>
}>()
const emit = defineEmits<{ close: []; activate: [] }>()

const title = computed(() => props.app.name || props.app.fileName || '运行 HTML 应用')
const fileName = computed(() => props.app.fileName)

const {
  dialog,
  place,
  snapZone,
  interacting,
  inWindow,
  dialogStyle,
  previewStyle,
  enterWindow,
  enterFullscreen,
  toggleMax,
  startDrag,
  startResize,
  requestClose,
} = useFloatingWindow({
  initialMode: props.standalone ? 'fullscreen' : props.initialMode,
  initialRect: props.initialRect,
  standalone: props.standalone,
  zIndex: () => props.zIndex,
  onClose: () => emit('close'),
})

function activate() {
  emit('activate')
}
</script>

<template>
  <dialog
    ref="dialog"
    class="fullscreen html-runner"
    :class="{ 'html-runner--window': inWindow, 'is-interacting': interacting }"
    :style="dialogStyle"
    :aria-label="title"
    @cancel.prevent="requestClose"
    @keydown.escape.stop="requestClose"
    @pointerdown="activate"
    @focus.capture="activate"
  >
    <!-- 拖动靠近屏幕边缘时显示的贴靠预览；挂到 body 上避免被其它窗口遮挡。 -->
    <Teleport to="body">
      <div v-if="snapZone" class="win-snap-preview" :style="previewStyle" aria-hidden="true" />
    </Teleport>
    <RunHeader
      :docked="inWindow"
      :title="title"
      :subtitle="`网页应用 · ${fileName}`"
      :close-label="backLabel ?? '返回列表'"
      :new-tab="standalone ? undefined : { appCode: app.appCode }"
      @close="requestClose"
      @drag-start="startDrag"
      @toggle-max="toggleMax"
    >
      <template #badge>
        <AppTileIcon
          class="html-badge"
          :appearance="readAppAppearance(app.appearanceJson)"
          fallback="code"
          :size="20"
        />
      </template>
      <template v-if="!standalone" #actions>
        <button
          v-if="!inWindow"
          class="run-act run-win-act"
          type="button"
          aria-label="切换为窗口"
          title="切换为窗口"
          @click="enterWindow"
        >
          <Icon name="window" :size="15" />
        </button>
        <button
          v-else
          class="run-act run-win-act"
          type="button"
          aria-label="满屏显示"
          title="满屏显示"
          @click="enterFullscreen"
        >
          <Icon name="fullscreen" :size="15" />
        </button>
        <button
          v-if="inWindow"
          class="run-act run-win-act"
          type="button"
          :aria-label="place === 'max' ? '还原窗口' : '最大化窗口'"
          :title="place === 'max' ? '还原窗口' : '最大化窗口'"
          @click="toggleMax"
        >
          <Icon :name="place === 'max' ? 'restore' : 'maximize'" :size="15" />
        </button>
      </template>
    </RunHeader>
    <SandboxFrame
      :code="app.source"
      :assets="app.assets"
      :title="fileName"
      :invoke="invoke"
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

.html-runner {
  // 非模态窗口：位置与层级由自身控制，多个应用可同时显示并各自层叠。
  position: fixed;
  inset: 0;
  margin: 0;

  .html-badge {
    display: grid;
    place-items: center;
    width: 100%;
    height: 100%;
    background: #278371;
  }
  iframe {
    flex: 1;
    width: 100%;
    min-height: 0;
    border: none;
    background: white;
  }

  .run-win-act {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    padding: 0;
  }

  // 窗口模式：脱离满屏布局，位置与尺寸由窗口状态驱动，保留圆角与阴影。
  &.html-runner--window {
    position: fixed;
    inset: auto;
    margin: 0;
    max-width: none;
    max-height: none;
    border: 1px solid rgb(255 255 255 / 38%);
    border-radius: 14px;
    background: var(--surface);
    box-shadow:
      0 24px 64px rgb(0 0 0 / 42%),
      0 2px 10px rgb(0 0 0 / 26%);
    overflow: hidden;
  }
  // 拖动与缩放期间让指针事件停留在宿主文档，避免进入 iframe 后丢失移动事件。
  &.is-interacting iframe {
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
