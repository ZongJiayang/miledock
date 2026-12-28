<script setup lang="ts">
import { computed, ref } from 'vue'
import Icon from '@/components/Icon.vue'
import { useUi } from '@/stores/ui'
import { copyResult } from '../clipboard'

// 时间戳按秒输入，日期输入使用本机时区。空值不能被转成 1970 年。
const ui = useUi()
const seconds = ref<number | string>(Math.floor(Date.now() / 1000))
const localDate = ref('')
const display = computed(() => {
  const time = new Date(Number(seconds.value) * 1000)
  if (seconds.value === '' || Number.isNaN(time.getTime())) return '请输入时间戳'
  const when = time.getTime() > Date.now() ? '未来' : '过去'
  return time.toLocaleString('zh-CN', { hour12: false }) + '（' + when + '）'
})

function convert() {
  const time = new Date(localDate.value).getTime()
  if (Number.isNaN(time)) return ui.toast('请先选择日期时间')
  seconds.value = Math.floor(time / 1000)
  ui.toast('已转换')
}
</script>

<template>
  <div class="row">
    <label for="unix">Unix 时间戳（秒）</label>
    <input id="unix" v-model.number="seconds" type="number" />
    <button class="ghost" @click="seconds = Math.floor(Date.now() / 1000)">现在</button>
    <button
      class="ghost"
      aria-label="复制时间戳"
      @click="copyResult(String(seconds), '已复制时间戳')"
    >
      <Icon name="copy" :size="15" />
    </button>
  </div>
  <h2 style="margin: 6px 0 16px" aria-live="polite">{{ display }}</h2>
  <label for="local-date">按日期反查</label>
  <div class="row">
    <input id="local-date" v-model="localDate" type="datetime-local" />
    <button class="ghost" @click="convert">转时间戳</button>
  </div>
</template>

<style scoped lang="scss">
.row {
  gap: 8px;
  flex-wrap: wrap;
}
input {
  flex: 1 1 145px;
  min-width: 0;
  margin: 0;
}
label {
  margin: 0;
}
</style>
