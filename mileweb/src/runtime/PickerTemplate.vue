<script setup lang="ts">
import { ref } from 'vue'

// 模板仅接收候选项文本，无需加载用户脚本。
const props = defineProps<{ items: string[] }>()
const choice = ref('')
function draw() {
  choice.value = props.items[Math.floor(Math.random() * props.items.length)]
}
</script>

<template>
  <div class="empty" style="padding: 40px 12px; overflow-wrap: anywhere">
    <h2 aria-live="polite">{{ choice || `从 ${items.length} 项中选一个` }}</h2>
    <br />
    <button class="primary" :disabled="!items.length" @click="draw">
      {{ choice ? '再选一次' : '随机选择' }}
    </button>
  </div>
</template>
