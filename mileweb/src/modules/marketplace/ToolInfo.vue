<script setup lang="ts">
import { computed } from 'vue'
import AppDialog from '@/components/AppDialog.vue'
import CardArt from '@/components/CardArt.vue'
import Icon from '@/components/Icon.vue'
import { releaseView, typeName } from '@/api/tools'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const store = useWorkspace()
const ui = useUi()
const base = computed(() => {
  if (ui.dialog !== 'info') return
  const tool = store.apps[ui.id]
  return tool && !tool.deleted ? tool : undefined
})
// 详情展示发布快照，收藏、安装等操作作用于原工具。
const tool = computed(() => base.value && releaseView(base.value))

const defaultInstructions: Record<string, string> = {
  html: '在独立沙箱中运行，外部依赖受限。',
  url: '将在新标签页打开目标网址。',
  picker: '点击随机选择，从候选项中抽取一个结果。',
  builtin: '点击试用，按工具窗口中的提示操作。',
}

function install() {
  if (tool.value) store.addToDesk(tool.value.id)
}

function share() {
  ui.open('share', ui.id)
}
</script>

<template>
  <AppDialog v-if="tool && base" title="工具详情" wide>
    <div class="toolDetail8">
      <div class="thumb"><CardArt :id="tool.id" /></div>
      <div class="row spread">
        <div>
          <h2>{{ tool.name }}</h2>
          <p class="muted">@{{ store.authorOf(tool) }} · {{ store.cats[tool.cat] || '其他' }}</p>
        </div>
        <span v-if="base.owned" class="pill8 green">{{ base.hidden ? '已隐藏' : '已添加' }}</span>
        <span v-else class="pill8">未添加</span>
      </div>
      <p class="toolDesc">{{ tool.desc }}</p>
      <div class="detailFacts8">
        <div><small>版本</small><b>{{ tool.version || '1.0.0' }}</b></div>
        <div><small>工具类型</small><b>{{ typeName(tool) }}</b></div>
        <div><small>本地使用次数</small><b>{{ base.uses || 0 }}</b></div>
      </div>
      <h3>使用说明</h3>
      <p class="note toolDesc">{{ tool.instructions || defaultInstructions[tool.type] }}</p>
      <div class="row">
        <button class="primary" @click="ui.run(tool.id)">{{ base.owned ? '打开工具' : '立即试用' }}</button>
        <button v-if="base.owned" class="ghost" @click="store.removeFromDesk(tool.id)">移除桌面</button>
        <button v-else class="ghost" @click="install">＋ 添加空间</button>
        <button class="ghost" @click="store.favorite(tool.id)">
          <Icon name="heart" :size="15" /> {{ base.fav ? '取消收藏' : '收藏' }}
        </button>
        <button class="ghost" @click="share"><Icon name="share" :size="15" /> 分享</button>
      </div>
    </div>
  </AppDialog>
</template>

<style scoped lang="scss">
.toolDesc {
  margin: 12px 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
