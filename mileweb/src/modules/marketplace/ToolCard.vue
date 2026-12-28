<script setup lang="ts">
import { computed } from 'vue'
import Icon from '@/components/Icon.vue'
import CardArt from '@/components/CardArt.vue'
import type { Tool } from '@/api/types'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const props = defineProps<{ tool: Tool }>()
const store = useWorkspace()
const ui = useUi()
// 收藏与添加到个人空间是两个独立状态，这里只看是否已在桌面显示。
const installed = computed(() => props.tool.owned && !props.tool.hidden)

function info() {
  ui.open('info', props.tool.id)
}

function add() {
  store.addToDesk(props.tool.id)
}
</script>

<template>
  <article class="card" :data-id="tool.id">
    <div
      class="thumb" role="button" tabindex="0" :aria-label="'查看 ' + tool.name + ' 详情'"
      @click="info" @keydown.enter="info"
    >
      <CardArt :id="tool.id" />
      <button
        class="heart" :class="{ liked: tool.fav }" :aria-label="tool.fav ? '取消收藏' : '收藏'"
        @click.stop="store.favorite(tool.id)"
      >
        <Icon name="heart" :size="16" />
      </button>
    </div>
    <div class="info">
      <b tabindex="0" role="button" @click="info" @keydown.enter="info">{{ tool.name }}</b>
      <p class="desc8">{{ tool.desc }}</p>
      <div class="meta8">
        <span class="pill8">{{ store.cats[tool.cat] || '其他' }}</span>
        <span v-if="installed" class="pill8 green">已添加</span>
        <span v-else-if="tool.owned" class="pill8 orange">已隐藏</span>
        <small>@{{ store.authorOf(tool) }}</small>
      </div>
      <div class="action8">
        <button v-if="installed" class="ghost" @click="ui.run(tool.id)">打开工具</button>
        <button v-else class="primary" @click="add">{{ tool.owned ? '恢复桌面' : '＋ 添加空间' }}</button>
        <button class="ghost" @click="info">详情</button>
        <button v-if="!installed" class="ghost" aria-label="试用工具" @click="ui.run(tool.id)">试用</button>
      </div>
    </div>
  </article>
</template>
