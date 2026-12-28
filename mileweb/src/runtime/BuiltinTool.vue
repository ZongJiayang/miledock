<script setup lang="ts">
import { useWorkspace } from '@/stores/workspace'
import CashFlow from './builtins/CashFlow.vue'
import FocusTimer from './builtins/FocusTimer.vue'
import ImageTool from './builtins/ImageTool.vue'
import JsonFormatter from './builtins/JsonFormatter.vue'
import PixelGame from './builtins/PixelGame.vue'
import RandomNumber from './builtins/RandomNumber.vue'
import TimestampConverter from './builtins/TimestampConverter.vue'

// V9 内置 ID 固定，改名或重新发布不会改变对应的执行组件。
// 便签和最佳分数属于本地用户数据，不写入工具发布快照。
defineProps<{ id: number; name: string }>()
const store = useWorkspace()
</script>

<template>
  <JsonFormatter v-if="id === 0" />
  <ImageTool v-else-if="id === 1 || id === 7" :base64="id === 1" />
  <PixelGame v-else-if="id === 2 || id === 5" v-model:best="store.best[id]" :star="id === 2" />
  <CashFlow v-else-if="id === 3" />
  <FocusTimer v-else-if="id === 4 || id === 10" :custom="id === 10" :name="name" />
  <TimestampConverter v-else-if="id === 6" />
  <template v-else-if="id === 8">
    <textarea
      v-model="store.apps[id].note"
      placeholder="在这里记录灵感，会自动保存在当前浏览器"
      style="min-height: 230px"
    />
    <p class="note">
      {{ store.apps[id].note?.length ?? 0 }} 字 ·
      {{ store.saved ? '自动保存' : '当前会话，存储失败' }}
    </p>
  </template>
  <RandomNumber v-else-if="id === 9" />
  <p v-else class="empty">未找到对应的内置工具。</p>
</template>
