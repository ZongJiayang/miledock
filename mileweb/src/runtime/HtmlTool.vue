<script setup lang="ts">
import { ref } from 'vue'
import SandboxFrame from './SandboxFrame.vue'

// 打开窗口本身不运行导入的代码，需用户明确启动；关闭时卸载整个 iframe。
defineProps<{ code: string; name: string }>()
const launched = ref(false)
</script>

<template>
  <p class="note">本地沙箱预览，仅运行你信任的代码。外部依赖与部分浏览器功能受限。</p>
  <button v-if="!launched" class="primary" @click="launched = true">启动工具</button>
  <SandboxFrame v-else :code="code" :title="name" class="html-tool" />
</template>

<style scoped lang="scss">
.html-tool {
  display: block;
  width: 100%;
  flex: 1;
  min-height: 62dvh;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: white;
}
</style>
