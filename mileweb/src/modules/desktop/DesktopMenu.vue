<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import Icon from '@/components/Icon.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import { swapPositions } from './layout'

const emit = defineEmits<{ arrange: [] }>()
const store = useWorkspace()
const ui = useUi()
const menu = ref<HTMLElement>()
const id = ref(-1)
const tool = computed(() => store.apps[id.value])
const left = ref(0)
const top = ref(0)
let trigger: HTMLElement | undefined

/** 按原型对齐图标右侧；下方不足时向上弹出，移动设备通过样式固定在底部。 */
async function open(toolId: number, anchor: HTMLElement) {
  id.value = toolId
  trigger = anchor
  await nextTick()
  if (!menu.value) return
  const rect = anchor.getBoundingClientRect()
  const { offsetWidth: w, offsetHeight: h } = menu.value
  left.value = Math.max(8, Math.min(rect.right - w, window.innerWidth - w - 8))
  top.value = rect.bottom + h + 8 < window.innerHeight ? rect.bottom + 6 : Math.max(8, rect.top - h - 6)
  menu.value.querySelector('button')?.focus({ preventScroll: true })
}
defineExpose({ open })

function close() {
  id.value = -1
}

function outside(event: Event) {
  if (!menu.value?.contains(event.target as Node)) close()
}

function escape(event: KeyboardEvent) {
  if (event.key === 'Escape' && tool.value) {
    close()
    trigger?.focus({ preventScroll: true })
  }
}

// 置顶保留工具的自由位置语义，只与第一页的首项交换，不重排其余图标。
function pin() {
  const a = tool.value
  a.pinned = !a.pinned
  if (a.pinned) {
    const first = store.order.find(i => !store.apps[i].hidden && store.desktop.positions[i]?.page === 0)
    if (first !== undefined && first !== a.id) swapPositions(store.desktop.positions, a.id, first)
    store.order = [a.id, ...store.order.filter(i => i !== a.id)]
    store.desktop.page = 0
  }
  ui.toast(a.pinned ? '已标记为置顶工具' : '已取消置顶标记')
}

function hide() {
  tool.value.hidden = true
  ui.toast('已隐藏，可在管理桌面恢复')
}

watch(() => ui.dialog, close)
onMounted(() => {
  document.addEventListener('pointerdown', outside, true)
  document.addEventListener('scroll', outside, true)
  document.addEventListener('keydown', escape)
  window.addEventListener('resize', close)
})
onUnmounted(() => {
  document.removeEventListener('pointerdown', outside, true)
  document.removeEventListener('scroll', outside, true)
  document.removeEventListener('keydown', escape)
  window.removeEventListener('resize', close)
})
</script>

<template>
  <Teleport to="body">
    <div v-if="tool" id="menu" ref="menu" class="menu show" role="menu"
      :style="{ left: left + 'px', top: top + 'px' }" @click="close">
      <button @click="ui.open('info', id)"><Icon name="box" />工具详情</button>
      <button @click="ui.run(id)"><Icon name="compass" />打开工具</button>
      <button @click="store.favorite(id)"><Icon name="heart" />{{ tool.fav ? '取消收藏' : '收藏工具' }}</button>
      <button @click="pin"><Icon name="clock" />{{ tool.pinned ? '取消置顶' : '置顶桌面' }}</button>
      <button @click="ui.open('moveGroup', id)"><Icon name="grid" />移动分组</button>
      <button @click="emit('arrange')"><Icon name="edit" />整理桌面</button>
      <button @click="hide"><Icon name="x" />隐藏工具</button>
      <button @click="ui.open('share', id)"><Icon name="share" />分享工具</button>
      <hr />
      <button class="danger" @click="store.removeFromDesk(id)"><Icon name="trash" />移除桌面</button>
    </div>
  </Teleport>
</template>

<style scoped lang="scss">
.menu {
  max-height: calc(100dvh - 20px);
  overflow-y: auto;
}
</style>
