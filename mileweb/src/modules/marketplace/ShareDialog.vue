<script setup lang="ts">
import { computed } from 'vue'
import AppDialog from '@/components/AppDialog.vue'
import CardArt from '@/components/CardArt.vue'
import { exportTool, releaseView } from '@/api/tools'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const store = useWorkspace()
const ui = useUi()
const tool = computed(() => {
  if (ui.dialog !== 'share') return
  const base = store.apps[ui.id]
  return base && !base.deleted ? releaseView(base) : undefined
})

function download() {
  if (tool.value) exportTool(tool.value, store.cats[tool.value.cat])
  ui.toast('已生成工具包')
}
</script>

<template>
  <AppDialog v-if="tool" :title="'分享工具 · ' + tool.name">
    <div class="thumb shareThumb"><CardArt :id="tool.id" /></div>
    <h3 style="margin-top: 12px">{{ tool.name }}</h3>
    <p class="note" style="margin: 9px 0 15px">
      将工具打包为 JSON，另一位使用 MileDock 的人可以导入。当前阶段不产生公网分享链接。
    </p>
    <div class="row" style="flex-wrap: wrap">
      <button class="primary" @click="download">下载工具包</button>
      <button class="ghost" @click="ui.open('info', tool.id)">预览工具详情</button>
    </div>
  </AppDialog>
</template>

<style scoped lang="scss">
.shareThumb {
  aspect-ratio: 3;
  border-radius: 12px;
}
</style>
