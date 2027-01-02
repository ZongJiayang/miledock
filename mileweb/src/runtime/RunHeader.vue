<script setup lang="ts">
import { ref, type CSSProperties } from 'vue'
import Icon from '@/components/Icon.vue'
import { openAppTab } from './openAppTab'

const props = withDefaults(
  defineProps<{
    title: string
    subtitle: string
    badgeStyle?: CSSProperties
    closeLabel?: string
    newTab?: { toolId: number } | { appCode: string }
    /** 窗口模式：标题栏常驻显示并作为拖动把手，不再自动隐藏。 */
    docked?: boolean
  }>(),
  { closeLabel: '关闭' },
)
const emit = defineEmits<{ close: []; dragStart: [event: PointerEvent]; toggleMax: [] }>()
const pinned = ref(false)
const hovered = ref(false)

function reveal(event: PointerEvent) {
  if (event.pointerType === 'mouse') hovered.value = true
}

function hide() {
  hovered.value = false
}

function close() {
  hide()
  pinned.value = false
  emit('close')
}

function togglePanel(event: MouseEvent) {
  if (event.detail === 0 || !matchMedia('(hover: hover)').matches) pinned.value = !pinned.value
}

function leavePanel(event: FocusEvent) {
  const area = event.currentTarget as HTMLElement
  if (!area.contains(event.relatedTarget as Node | null)) pinned.value = false
}

// 按钮内的图标是 SVG 元素，需按 Element 判断，避免点击图标被当成拖拽标题栏。
function isHeaderControl(target: EventTarget | null) {
  return target instanceof Element && Boolean(target.closest('button, a, input, select, textarea'))
}

function onHeaderPointerDown(event: PointerEvent) {
  if (!props.docked || event.button !== 0 || isHeaderControl(event.target)) return
  emit('dragStart', event)
}

function onHeaderDblclick(event: MouseEvent) {
  if (!props.docked || isHeaderControl(event.target)) return
  emit('toggleMax')
}
</script>

<template>
  <div class="run-chrome" :class="{ pinned, hovered, docked }" @focusout="leavePanel" @pointerleave="hide">
    <!-- 先在宿主页面接住离开的指针，再交给 iframe，避免跨文档时标题栏一直停留。 -->
    <div v-if="!docked && hovered" class="run-dismiss" aria-hidden="true" @pointerenter="hide" @pointerdown="hide" />
    <button
      v-if="!docked"
      type="button"
      class="run-reveal"
      aria-label="显示应用标题栏"
      @click="togglePanel"
      @pointerenter="reveal"
    >
      <span />
    </button>
    <div class="run-panel" @pointerenter="reveal">
      <header
        class="dlg-head run-header"
        @pointerdown="onHeaderPointerDown"
        @dblclick="onHeaderDblclick"
      >
        <div class="run-title">
          <span class="run-badge" :style="badgeStyle" aria-hidden="true">
            <slot name="badge" />
          </span>
          <div class="run-heading">
            <h2 class="cut" :title="title">{{ title }}</h2>
            <small class="cut" :title="subtitle">{{ subtitle }}</small>
          </div>
        </div>
        <div class="row">
          <button
            v-if="newTab"
            type="button"
            class="run-act run-open-tab"
            aria-label="在新标签页打开"
            title="在新标签页打开"
            @click="openAppTab(newTab)"
          >
            <Icon name="external" :size="16" />
          </button>
          <slot name="actions" />
          <button
            type="button"
            class="run-close"
            :aria-label="closeLabel"
            :title="closeLabel"
            @click="close"
          >
            <Icon name="x" />
          </button>
        </div>
      </header>
    </div>
  </div>
</template>

<style scoped lang="scss">
.run-chrome {
  position: absolute;
  inset: 0 0 auto;
  z-index: 2;
  pointer-events: none;
}
// 窗口模式：标题栏常驻在窗口内，并作为拖动把手。
.run-chrome.docked {
  position: relative;
  inset: auto;
  flex: none;
  z-index: 4;
  pointer-events: auto;

  .run-panel {
    position: static;
    visibility: visible;
    pointer-events: auto;
    transform: none;
    transition: none;
  }
  .run-header {
    cursor: grab;
    touch-action: none;
    user-select: none;
  }
  .run-header button {
    cursor: pointer;
  }
}
.run-reveal {
  position: absolute;
  inset: 0 0 auto;
  z-index: 2;
  height: 10px;
  width: 100%;
  padding: 0;
  border-radius: 0;
  pointer-events: auto;

  span {
    width: 44px;
    height: 3px;
    border-radius: 999px;
    background: var(--muted);
    opacity: 0.55;
  }
}
.run-panel {
  position: relative;
  z-index: 1;
  transform: translateY(-100%);
  visibility: hidden;
  transition:
    transform 160ms ease,
    visibility 160ms;
}
.run-dismiss {
  position: fixed;
  inset: 0;
  pointer-events: auto;
}
.run-chrome.pinned,
.run-chrome.hovered,
.run-chrome:has(:focus-visible) {
  .run-panel {
    visibility: visible;
    pointer-events: auto;
    transform: translateY(0);
  }
}
@media (pointer: coarse) {
  .run-reveal {
    width: 64px;
    height: 24px;
    margin-inline: auto;
  }
}
@media (prefers-reduced-motion: reduce) {
  .run-panel {
    transition: none;
  }
}
.run-header {
  flex-wrap: wrap;
  gap: 10px 14px;

  .row {
    margin-left: auto;
    gap: 6px;
    flex-wrap: wrap;
  }

  .run-close {
    width: 34px;
    height: 34px;
    padding: 0;
    border: 1px solid var(--ui-border);
    border-radius: var(--ui-control-radius);
    background: var(--ui-control);
    color: var(--ui-muted);
  }

  .run-close:hover {
    border-color: var(--ui-focus);
    background: var(--ui-control-hover);
    color: var(--ui-accent);
  }
}
.run-title {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
  flex: 1;
}
.run-badge {
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: 11px;
  overflow: hidden;
  color: #fff;
  display: grid;
  place-items: center;
  box-shadow:
    inset 0 1px 1px #ffffff70,
    0 4px 12px #14193a24;
}
.run-heading {
  min-width: 0;

  h2 {
    font-size: 17px;
    line-height: 1.25;
  }
  small {
    display: block;
    color: var(--muted);
    font-size: 12px;
    line-height: 1.3;
  }
}
.run-header :deep(.run-act) {
  gap: 5px;
  height: 34px;
  padding: 0 11px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
  font-size: 13px;
  background: var(--ui-control);
  color: var(--ui-ink);

  &:hover {
    border-color: var(--ui-focus);
    background: var(--ui-control-hover);
    color: var(--ui-accent);
  }
}
@media (max-width: 520px) {
  .run-title {
    flex: 1 1 100%;
  }
  .run-badge {
    width: 34px;
    height: 34px;
    border-radius: 10px;
  }
  .run-header :deep(.run-act) {
    padding: 0 9px;
    min-width: 34px;
  }
}
</style>
