<script setup lang="ts">
import { computed } from 'vue'
import { palette, releaseView, safeURL, typeName } from '@/api/tools'
import AppDialog from '@/components/AppDialog.vue'
import Icon from '@/components/Icon.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import BuiltinTool from './BuiltinTool.vue'
import PickerTemplate from './PickerTemplate.vue'
import HtmlTool from './HtmlTool.vue'
import RunHeader from './RunHeader.vue'

const store = useWorkspace()
const ui = useUi()
const props = defineProps<{ standaloneId?: number }>()
const emit = defineEmits<{ exit: [] }>()

// 运行内容读取发布快照，收藏、安装与删除始终操作原工具。
const tool = computed(() => {
  if (props.standaloneId === undefined && ui.dialog !== 'run') return
  const base = store.apps[props.standaloneId ?? ui.id]
  if (base && !base.deleted) return releaseView(base)
})
const external = computed(() => safeURL(tool.value?.url))
const badgeStyle = computed(() => {
  if (!tool.value) return undefined
  const color = palette[tool.value.id % palette.length]
  return { background: `linear-gradient(140deg, ${color}, ${color}df), #fff` }
})

function install() {
  if (!tool.value) return
  store.addToDesk(tool.value.id)
  if (props.standaloneId === undefined) ui.close()
}

function remove() {
  if (!tool.value) return
  store.removeFromDesk(tool.value.id)
}
</script>

<template>
  <AppDialog
    v-if="tool"
    :key="tool.id"
    :title="tool.name"
    class="run-dialog"
    :close-action="standaloneId === undefined ? undefined : () => emit('exit')"
    fullscreen
  >
    <template #header="{ close }">
      <RunHeader
        :title="tool.name"
        :subtitle="`${store.cats[tool.cat] || '工具'} · ${typeName(tool)}`"
        :badge-style="badgeStyle"
        :new-tab="standaloneId === undefined ? { toolId: tool.id } : undefined"
        @close="close"
      >
        <template #badge>
          <strong v-if="tool.id === 0">{ }</strong>
          <strong v-else-if="tool.id === 6" class="run-unix">Unix</strong>
          <Icon v-else :name="tool.icon" :size="20" :stroke="1.9" />
        </template>
        <template #actions>
          <button
            class="run-act heartBtn"
            :class="{ liked: tool.fav }"
            :title="tool.fav ? '取消收藏' : '收藏'"
            :aria-label="tool.fav ? '取消收藏' : '收藏'"
            @click="store.favorite(tool.id)"
          >
            <Icon name="heart" :size="17" />
          </button>
          <button v-if="!tool.owned" class="run-act run-add" @click="install">＋ 加入空间</button>
          <button class="run-act" @click="ui.open('share', tool.id)">
            <Icon name="share" :size="16" /><span>分享</span>
          </button>
          <button
            v-if="tool.owned"
            class="run-act run-del"
            title="从桌面删除"
            aria-label="删除"
            @click="remove"
          >
            <Icon name="trash" :size="16" /><span>删除</span>
          </button>
        </template>
      </RunHeader>
    </template>
    <div class="run-inner" :class="{ 'is-html': tool.type === 'html' && tool.source }">
      <BuiltinTool v-if="tool.type === 'builtin'" :id="tool.id" :name="tool.name" />
      <PickerTemplate v-else-if="tool.type === 'picker' && tool.items" :items="tool.items" />
      <HtmlTool
        v-else-if="tool.type === 'html' && tool.source"
        :code="tool.source"
        :name="tool.name"
      />
      <div v-else-if="tool.type === 'url' && external" class="run-url">
        <a class="link" target="_blank" rel="noopener noreferrer" :href="external">
          打开外部网址 ↗
        </a>
        <p class="note">{{ external }}</p>
      </div>
      <p v-else class="empty">工具内容无效，请检查后再试。</p>
    </div>
  </AppDialog>
</template>

<style scoped lang="scss">
strong {
  font: 700 15px monospace;
}
.run-unix {
  font-size: 11px;
}
.run-act.heartBtn {
  width: 34px;
  padding: 0;
}
.run-act.run-add {
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 560;
  &:hover {
    background: var(--accent);
    color: #fff;
  }
}
.run-act.run-del {
  color: var(--danger);
  background: color-mix(in srgb, var(--danger) 10%, transparent);
  &:hover {
    background: var(--danger);
    color: #fff;
  }
}
.run-inner {
  width: 100%;
  max-width: 960px;
  margin: 0 auto;
  &.is-html {
    max-width: none;
    height: 100%;
    display: flex;
    flex-direction: column;
    gap: 12px;
  }
}
.run-url {
  padding: 36px 20px;
  text-align: center;
  .note {
    margin-top: 12px;
    overflow-wrap: anywhere;
  }
}
@media (max-width: 520px) {
  .run-act span {
    display: none;
  }
}
</style>
