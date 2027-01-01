<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import Icon from '@/components/Icon.vue'
import { palette } from '@/api/tools'
import type { Tool } from '@/api/types'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const props = defineProps<{ tools: Tool[] }>()
const query = defineModel<string>({ required: true })
const emit = defineEmits<{ launchFirst: [] }>()
const store = useWorkspace()
const ui = useUi()
const root = ref<HTMLElement>()
const input = ref<HTMLInputElement>()
const suggestion = ref<HTMLElement>()
const focused = ref(false)
const active = ref(-1)
const visible = computed(() => focused.value && !query.value.trim() && suggestions.value.length > 0)

// 最近与常用各显示四项，不重复，工具隐藏或移除后不再参与快捷启动。
const groups = computed(() => {
  const byId = new Map(props.tools.map((a) => [a.id, a]))
  const recent = store.recent
    .map((id) => byId.get(id))
    .filter((a): a is Tool => !!a)
    .slice(0, 4)
  const quick = props.tools.filter((a) => !recent.includes(a)).slice(0, 4)
  return [
    { title: '最近打开', tools: recent },
    { title: '常用工具', tools: quick },
  ]
})
const suggestions = computed(() => groups.value.flatMap((g) => g.tools))

watch(visible, () => {
  active.value = -1
})

function leave(event: FocusEvent) {
  if (!root.value?.contains(event.relatedTarget as Node | null)) focused.value = false
}

function clearQuery() {
  query.value = ''
  void nextTick(() => input.value?.focus())
}

function close() {
  focused.value = false
  if (root.value?.contains(document.activeElement)) (document.activeElement as HTMLElement).blur()
}

function launch(tool?: Tool) {
  close()
  if (tool) ui.run(tool.id)
  else emit('launchFirst')
}

function keydown(event: KeyboardEvent) {
  if (event.isComposing) return
  if (event.key === 'Escape') {
    event.preventDefault()
    query.value = ''
    close()
  } else if (event.target !== input.value) {
    return
  } else if (event.key === 'Enter') {
    event.preventDefault()
    launch(visible.value ? suggestions.value[active.value] : undefined)
  } else if (visible.value && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
    event.preventDefault()
    const count = suggestions.value.length
    const direction = event.key === 'ArrowDown' ? 1 : -1
    active.value =
      active.value < 0 && direction < 0 ? count - 1 : (active.value + direction + count) % count
    nextTick(() => suggestion.value?.querySelector('.act')?.scrollIntoView({ block: 'nearest' }))
  }
}
</script>

<template>
  <div
    id="searchBox"
    ref="root"
    class="search-wrap"
    :class="{ 'suggest-open': visible }"
    @focusout="leave"
    @keydown="keydown"
  >
    <Icon class="search-icon" name="search" :size="16" />
    <input
      id="q"
      ref="input"
      v-model="query"
      type="search"
      placeholder="搜索桌面工具，或 Ctrl K 快速启动"
      autocomplete="off"
      aria-label="搜索应用"
      @focus="focused = true"
      :aria-controls="visible ? 'suggest' : undefined"
    />
    <button
      v-if="query"
      type="button"
      class="clear"
      aria-label="清除搜索"
      @click="clearQuery"
    >
      <Icon name="x" :size="13" />
    </button>
    <kbd v-else class="shortcut">Ctrl K</kbd>
    <div v-if="visible" id="suggest" ref="suggestion" class="show" @mousedown.prevent>
      <template v-for="group in groups" :key="group.title">
        <h6 v-if="group.tools.length">{{ group.title }}</h6>
        <button
          v-for="tool in group.tools"
          :key="tool.id"
          type="button"
          class="sug"
          :class="{ act: suggestions[active]?.id === tool.id }"
          @click="launch(tool)"
        >
          <span class="mini" :style="{ background: palette[tool.id % palette.length] }">
            <Icon :name="tool.icon" :size="15" />
          </span>
          <b>{{ tool.name }}</b>
          <small>{{ store.cats[tool.cat] }}</small>
        </button>
      </template>
    </div>
  </div>
</template>
