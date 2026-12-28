<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { palette } from '@/api/tools'
import type { Tool } from '@/api/types'
import Icon from '@/components/Icon.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import { computeLayout, dropPositions, normalize, type Placement } from './layout'
import { useIconDrag } from './useIconDrag'
import DesktopMenu from './DesktopMenu.vue'
import StageMenu from './StageMenu.vue'

const props = defineProps<{ tools: Tool[]; keyword: string }>()
const store = useWorkspace()
const ui = useUi()
const stage = ref<HTMLElement>()
const menu = ref<InstanceType<typeof DesktopMenu>>()
const stageMenu = ref<InstanceType<typeof StageMenu>>()
const width = ref(0)
const height = ref(0)
const searchPage = ref(0)
const editing = ref(false)
const layout = computed(() => computeLayout(
  props.tools.map(a => a.id), store.desktop.positions, width.value, height.value, store.desktop.size,
))
const bounds = computed(() => layout.value.bounds)
const pages = computed(() => layout.value.pages)
const page = computed({
  get: () => props.keyword ? searchPage.value : store.desktop.page,
  set(next: number) {
    if (props.keyword) searchPage.value = next
    else store.desktop.page = next
  },
})
const index = computed(() => pages.value.indexOf(page.value))
const items = computed(() => layout.value.byPage.get(page.value) ?? [])
const launchers = computed(() => {
  const byId = new Map(props.tools.map(a => [a.id, a]))
  return items.value.map(position => ({ position, tool: byId.get(position.id)! }))
})

const drag = useIconDrag(
  position => Object.assign(store.desktop.positions, dropPositions(position, items.value, bounds.value)),
  (id, anchor) => {
    stageMenu.value?.close()
    menu.value?.open(id, anchor)
  },
)

function openStageMenu(x: number, y: number) {
  drag.cancel()
  stageMenu.value?.open(x, y)
}

function launchFirst() {
  if (items.value[0]) ui.run(items.value[0].id)
}
defineExpose({ launchFirst, openStageMenu })

function positionStyle(item: Placement) {
  const point = drag.moving.value?.id === item.id ? drag.moving.value : item
  return { left: point.x + 'px', top: point.y + 'px' }
}

function badge(id: number) {
  const color = palette[id % palette.length]
  return 'linear-gradient(140deg,' + color + ',' + color + 'df),white'
}

function context(event: Event, id: number) {
  event.preventDefault()
  drag.menu(id, event.currentTarget as HTMLElement)
}

function launch(event: MouseEvent, id: number) {
  if (editing.value || !drag.canLaunch(event)) return
  ui.run(id)
}

function exitEditOnEsc(event: KeyboardEvent) {
  if (event.key === 'Escape' && editing.value && !document.querySelector('dialog[open]')) {
    editing.value = false
  }
}

watch(() => props.keyword, () => {
  searchPage.value = 0
  if (props.keyword) editing.value = false
})
watch(() => props.tools.length, len => { if (!len) editing.value = false })
watch(layout, next => {
  if (!width.value || !height.value) return
  drag.cancel()
  if (!next.pages.includes(page.value)) page.value = next.pages[0]
  // 搜索临时排布不得写回。窗口变化只为新增工具生成坐标，已有坐标留待放大后还原。
  if (props.keyword) return
  for (const placements of next.byPage.values()) {
    for (const item of placements) {
      store.desktop.positions[item.id] ??= normalize(item, next.bounds)
    }
  }
})

let observer: ResizeObserver
function measure() {
  if (!stage.value) return
  width.value = stage.value.clientWidth
  height.value = stage.value.clientHeight
}
onMounted(() => {
  measure()
  observer = new ResizeObserver(measure)
  observer.observe(stage.value!)
  document.addEventListener('keydown', exitEditOnEsc)
})
onUnmounted(() => {
  observer.disconnect()
  document.removeEventListener('keydown', exitEditOnEsc)
})
</script>

<template>
  <div id="deskStage9" ref="stage" :class="{ editing9: editing }" aria-label="自由布局桌面"
    :style="{
      '--desk-icon': bounds.width + 'px',
      '--desk-icon-h': bounds.height + 'px',
      '--desk-badge': bounds.badge + 'px',
      '--desk-name': bounds.width < 90 ? '11px' : '13px',
    }" @click.self="editing = false">
    <button v-for="{ tool, position } in launchers" :key="tool.id" class="launch"
      :class="{ dragging9: drag.moving.value?.id === tool.id }" :data-id="tool.id" :title="tool.name"
      :aria-label="tool.name" :style="positionStyle(position)"
      @click="launch($event, tool.id)"
      @contextmenu="context($event, tool.id)"
      @keydown.shift.f10="context($event, tool.id)"
      @keydown.context-menu="context($event, tool.id)"
      @pointerdown="drag.start($event, position, bounds, !keyword)"
      @pointermove="drag.move"
      @pointerup="drag.finish($event)"
      @pointercancel="drag.finish($event, true)"
      @lostpointercapture="drag.finish($event, true)">
      <span class="badge7" :style="{ background: badge(tool.id) }">
        <strong v-if="tool.id === 0" class="mark8">{ }</strong>
        <strong v-else-if="tool.id === 6" style="font-size: 18px">Unix</strong>
        <Icon v-else :name="tool.icon" :size="32" :stroke="1.9" />
      </span>
      <span class="name7">{{ tool.name }}</span>
      <span v-if="editing" class="delBadge9" role="button" tabindex="0"
        :title="'删除 ' + tool.name" :aria-label="'删除 ' + tool.name"
        @pointerdown.stop @click.stop="store.removeFromDesk(tool.id)"
        @keydown.enter.stop.prevent="store.removeFromDesk(tool.id)"
        @keydown.space.stop.prevent="store.removeFromDesk(tool.id)">×</span>
      <span v-else-if="tool.pinned" class="flag8" title="已置顶">↑</span>
    </button>
    <div v-if="!launchers.length" class="emptyDesk9">
      {{ keyword ? '没有匹配的桌面工具' : '桌面还没有工具' }}
      <small>{{ keyword ? '可前往工具集搜索与添加' : '通过右上角设置添加工具' }}</small>
    </div>
  </div>
  <!-- 分页与整理胶囊始终占位，避免显隐变化反复改变舞台尺寸。 -->
  <div id="deskPager9" aria-label="桌面分页">
    <div v-if="pages.length > 1" class="pagerPill9">
      <button aria-label="上一页" :disabled="index <= 0" @click="page = pages[index - 1]">‹</button>
      <template v-if="pages.length <= 12">
        <button v-for="(value, i) in pages" :key="value" class="dotPage9" :class="{ on: value === page }"
          :title="'第 ' + (i + 1) + ' 页'" :aria-label="'第 ' + (i + 1) + ' 页'" @click="page = value" />
      </template>
      <small v-else>{{ index + 1 }} / {{ pages.length }}</small>
      <button aria-label="下一页" :disabled="index >= pages.length - 1" @click="page = pages[index + 1]">›</button>
    </div>
    <button v-if="!keyword && tools.length" class="editPill9" :class="{ on: editing }"
      @click="editing = !editing">
      {{ editing ? '完成' : '整理' }}
    </button>
  </div>
  <DesktopMenu ref="menu" @arrange="editing = true" />
  <StageMenu ref="stageMenu" :editing="editing" @toggle-edit="editing = !editing" />
</template>

<style scoped lang="scss">
.launch {
  -webkit-touch-callout: none;
}
</style>
