<script setup lang="ts">
import { ref } from 'vue'
import { useUi } from '@/stores/ui'
import { copyResult } from '../clipboard'

const ui = useUi()
const min = ref<number | string>(1)
const max = ref<number | string>(100)
const history = ref<number[]>([])

// 仅从闭区间内的整数抽取，最近八次结果只在当前窗口保留。
function draw() {
  const low = Math.ceil(Number(min.value))
  const high = Math.floor(Number(max.value))
  if (
    min.value === '' ||
    max.value === '' ||
    !Number.isSafeInteger(low) ||
    !Number.isSafeInteger(high)
  ) {
    return ui.toast('请填写有效的数字范围')
  }
  if (low > high) return ui.toast('请确认最小值不大于最大值，且范围中包含整数')
  const value = low + Math.floor(Math.random() * (high - low + 1))
  history.value = [value, ...history.value.slice(0, 7)]
}
</script>

<template>
  <div class="row" style="gap: 14px">
    <label>最小值<input v-model.number="min" type="number" /></label>
    <label>最大值<input v-model.number="max" type="number" /></label>
  </div>
  <button class="primary" style="width: 100%" @click="draw">生成随机数</button>
  <button
    class="result"
    aria-label="复制结果"
    :disabled="!history.length"
    @click="copyResult(String(history[0]), '已复制结果')"
  >
    {{ history[0] ?? '?' }}
  </button>
  <div class="history">
    <span v-for="(n, i) in history" :key="i">{{ n }}</span>
  </div>
</template>

<style scoped lang="scss">
label {
  flex: 1;
  margin: 0 0 12px;
  min-width: 0;
}
input {
  margin: 0;
}
.result {
  width: 100%;
  display: block;
  padding: 0;
  overflow-wrap: anywhere;
}
</style>
