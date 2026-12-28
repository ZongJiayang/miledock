<script setup lang="ts">
import { ref } from 'vue'
import Icon from '@/components/Icon.vue'
import { copyResult } from '../clipboard'

const sample = JSON.stringify(
  { name: 'MileDock', version: 1, active: true, tags: ['工具', '效率'] },
  null,
  2,
)
const source = ref(sample)
const message = ref('')
const invalid = ref(false)

// 各浏览器的解析错误可能只给出字符偏移量，换算成行号后保留原文供用户修正。
function format(indent: number) {
  try {
    source.value = JSON.stringify(JSON.parse(source.value), null, indent)
    message.value = '✓ 有效的 JSON'
    invalid.value = false
  } catch (error) {
    const description = String(error)
    const location = description.match(/line (\d+) column (\d+)/i)
    const offset = description.match(/position (\d+)/i)
    invalid.value = true
    if (location) {
      message.value = `✕ 格式错误（第 ${location[1]} 行 第 ${location[2]} 列）`
    } else if (offset) {
      const line = source.value.slice(0, Number(offset[1])).split('\n').length
      message.value = `✕ 格式错误（第 ${line} 行）`
    } else {
      message.value = '✕ 格式错误，请检查引号与括号'
    }
  }
}

function restore() {
  source.value = sample
  message.value = ''
}
</script>

<template>
  <textarea
    v-model="source"
    aria-label="JSON 数据"
    spellcheck="false"
    style="height: 250px"
    @input="message = ''"
  />
  <div class="row" style="gap: 8px; flex-wrap: wrap">
    <button class="primary" @click="format(2)">格式化</button>
    <button class="ghost" @click="format(0)">压缩</button>
    <button class="ghost" @click="copyResult(source, '已复制 JSON')">
      <Icon name="copy" :size="15" />复制
    </button>
    <button class="ghost" @click="restore">示例</button>
    <small
      role="status"
      :class="{ danger: invalid }"
      style="margin-left: auto; color: var(--accent)"
      >{{ message }}</small
    >
  </div>
</template>
