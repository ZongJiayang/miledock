<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

// 两种玩法均按一次输入走一格，只有贪吃蛇在收集后增长。
const props = defineProps<{ star: boolean }>()
const best = defineModel<number>('best')
const canvas = ref<HTMLCanvasElement>()
const score = ref(0)
const ended = ref(false)
const width = 16
const height = 12
const cell = 20
const directions = [
  { key: 'ArrowLeft', label: '←', dx: -1, dy: 0 },
  { key: 'ArrowUp', label: '↑', dx: 0, dy: -1 },
  { key: 'ArrowDown', label: '↓', dx: 0, dy: 1 },
  { key: 'ArrowRight', label: '→', dx: 1, dy: 0 },
]

type Point = [number, number]
let trail: Point[] = []
let fruit: Point | undefined
let pointer: PointerEvent | undefined

function draw() {
  const ctx = canvas.value?.getContext('2d')
  if (!ctx) return
  ctx.fillStyle = '#171b39'
  ctx.fillRect(0, 0, width * cell, height * cell)
  ctx.fillStyle = '#666fa0'
  for (let i = 0; i < 50; i++) ctx.fillRect((i * 53) % 320, (i * i * 19) % 240, 2, 2)
  if (fruit) {
    ctx.font = '19px Arial'
    ctx.fillStyle = props.star ? '#ffda66' : '#ff8a7a'
    ctx.fillText(props.star ? '★' : '●', fruit[0] * cell, fruit[1] * cell + 17)
  }
  trail.forEach(([x, y], index) => {
    ctx.fillStyle = props.star ? '#ffd0a8' : index ? '#85de69' : '#c4f5a8'
    ctx.fillRect(x * cell, y * cell, cell - 2, cell - 2)
  })
}

// 只在空格投放新目标，走满棋盘后正常结束本局。
function nextFruit() {
  const occupied = new Set(trail.map(([x, y]) => x + y * width))
  const free: Point[] = []
  for (let i = 0; i < width * height; i++) {
    if (!occupied.has(i)) free.push([i % width, Math.floor(i / width)])
  }
  return free[Math.floor(Math.random() * free.length)]
}

function move(index: number) {
  if (!fruit || ended.value) return
  const { dx, dy } = directions[index]
  const x = (trail[0][0] + dx + width) % width
  const y = (trail[0][1] + dy + height) % height
  if (trail.some(([a, b]) => x === a && y === b)) {
    ended.value = true
    return
  }
  trail.unshift([x, y])
  const hit = x === fruit[0] && y === fruit[1]
  if (!hit || props.star) trail.pop()
  if (hit) {
    score.value++
    if (score.value > (best.value ?? 0)) best.value = score.value
    fruit = nextFruit()
    ended.value = !fruit
  }
  draw()
}

function reset() {
  trail = [[5, 6]]
  fruit = [11, 6]
  score.value = 0
  ended.value = false
  draw()
}

function onKey(event: KeyboardEvent) {
  const index = directions.findIndex((direction) => event.key === direction.key)
  if (index === -1 || event.ctrlKey || event.metaKey || event.altKey) return
  event.preventDefault()
  move(index)
}

function startSwipe(event: PointerEvent) {
  if (!event.isPrimary || event.button !== 0) return
  pointer = event
  canvas.value?.setPointerCapture(event.pointerId)
}

function finishSwipe(event: PointerEvent) {
  if (pointer?.pointerId !== event.pointerId) return
  const dx = event.clientX - pointer.clientX
  const dy = event.clientY - pointer.clientY
  pointer = undefined
  if (Math.hypot(dx, dy) < 18) return
  move(Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 3 : 0) : dy > 0 ? 2 : 1)
}

onMounted(() => {
  reset()
  document.addEventListener('keydown', onKey)
})
onBeforeUnmount(() => document.removeEventListener('keydown', onKey))
</script>

<template>
  <div class="game">
    <canvas
      ref="canvas"
      :width="width * cell"
      :height="height * cell"
      @pointerdown="startSwipe"
      @pointerup="finishSwipe"
      @pointercancel="pointer = undefined"
    />
  </div>
  <div class="row spread">
    <b aria-live="polite">{{ ended ? '游戏结束 · ' : '' }}得分 {{ score }}</b>
    <span class="muted"
      >最佳 <b>{{ best ?? 0 }}</b></span
    >
    <button class="ghost" @click="reset">重新开始</button>
  </div>
  <p class="note" style="text-align: center; margin: 6px 0 10px">
    方向键 / 滑动屏幕移动，{{ star ? '收集星星获得分数' : '吃到果实身体会变长' }}
  </p>
  <div class="row" style="justify-content: center; gap: 6px">
    <button v-for="(dir, i) in directions" :key="dir.key" class="dir" @click="move(i)">
      {{ dir.label }}
    </button>
  </div>
</template>
