<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useUi } from '@/stores/ui'

const props = defineProps<{ name: string; custom: boolean }>()
const ui = useUi()
const minutes = ref<number | string>(props.custom ? 5 : 25)
const total = computed(() => Math.max(1, Math.min(99, Math.floor(Number(minutes.value) || 5))) * 60)
const remaining = ref(total.value * 1000)
const seconds = computed(() => Math.ceil(remaining.value / 1000))
const display = computed(() =>
  [Math.floor(seconds.value / 60), seconds.value % 60]
    .map((n) => String(n).padStart(2, '0'))
    .join(':'),
)
const active = ref(false)
const originalTitle = document.title
let deadline = 0
let timer: number | undefined

function stop() {
  window.clearInterval(timer)
  active.value = false
  if (document.title.startsWith('⏱ ')) document.title = originalTitle
}

function reset() {
  stop()
  remaining.value = total.value * 1000
}

// 以截止时间为准，避免浏览器后台节流或反复暂停引入累计误差。
function update() {
  remaining.value = Math.max(0, deadline - Date.now())
  if (!remaining.value) {
    stop()
    ui.toast(props.name + ' 时间到')
  } else {
    document.title = `⏱ ${display.value} · ${props.name}`
  }
}

function toggle() {
  if (active.value) {
    update()
    stop()
    return
  }
  if (!remaining.value) reset()
  deadline = Date.now() + remaining.value
  active.value = true
  timer = window.setInterval(update, 250)
  update()
}

watch(minutes, reset)
onBeforeUnmount(stop)
</script>

<template>
  <label v-if="custom"
    >分钟数<input v-model.number="minutes" type="number" min="1" max="99"
  /></label>
  <div class="ring" :class="{ done: !seconds }">
    <svg viewBox="0 0 200 200" aria-hidden="true">
      <circle class="track" cx="100" cy="100" r="88" />
      <circle
        class="prog"
        cx="100"
        cy="100"
        r="88"
        stroke-dasharray="553"
        :stroke-dashoffset="553 * (1 - seconds / total)"
      />
    </svg>
    <div class="timer" role="timer">{{ display }}</div>
  </div>
  <div class="row" style="justify-content: center">
    <button class="primary" @click="toggle">
      {{ active ? '暂停' : !remaining || remaining === total * 1000 ? '开始' : '继续' }}
    </button>
    <button class="ghost" @click="reset">重置</button>
  </div>
</template>
