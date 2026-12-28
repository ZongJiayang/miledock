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

const store = useWorkspace()
const ui = useUi()

// 运行内容读取发布快照，收藏、安装与删除始终操作原工具。
const tool = computed(() => {
  if (ui.dialog !== 'run') return
  const base = store.apps[ui.id]
  if (base && !base.deleted) return releaseView(base)
})
const external = computed(() => safeURL(tool.value?.url))
const badgeStyle = computed(() => {
  if (!tool.value) return undefined
  const color = palette[tool.value.id % palette.length]
  return { background: `linear-gradient(140deg, ${color}, ${color}df), #fff` }
})

function install() {
  store.addToDesk(ui.id)
  ui.close()
}

function remove() {
  if (!tool.value) return
  store.removeFromDesk(tool.value.id)
}
</script>

<template>
  <AppDialog v-if="tool" :key="tool.id" :title="tool.name" class="run-dialog" fullscreen>
    <template #title>
      <div class="run-title">
        <span class="run-badge" :style="badgeStyle" aria-hidden="true">
          <strong v-if="tool.id === 0">{ }</strong>
          <strong v-else-if="tool.id === 6" class="run-unix">Unix</strong>
          <Icon v-else :name="tool.icon" :size="20" :stroke="1.9" />
        </span>
        <div class="run-heading">
          <h2 class="cut">{{ tool.name }}</h2>
          <small class="cut">{{ store.cats[tool.cat] || '工具' }} · {{ typeName(tool) }}</small>
        </div>
      </div>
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
.run-title {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
  flex: 1;
}
.run-badge {
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: 11px;
  color: #fff;
  display: grid;
  place-items: center;
  box-shadow:
    inset 0 1px 1px #ffffff70,
    0 4px 12px #14193a24;
  strong {
    font: 700 15px monospace;
    &.run-unix {
      font-size: 11px;
    }
  }
}
.run-heading {
  min-width: 0;
  h2 {
    font-size: 17px;
    line-height: 1.25;
  }
  small {
    display: block;
    color: var(--muted);
    font-size: 12px;
    line-height: 1.3;
  }
}
.run-dialog :deep(.dlg-head) {
  flex-wrap: wrap;
  gap: 10px 14px;
  .row {
    margin-left: auto;
    gap: 6px;
    flex-wrap: wrap;
  }
}
.run-act {
  gap: 5px;
  height: 34px;
  padding: 0 11px;
  border-radius: 10px;
  font-size: 13px;
  background: var(--surface2);
  color: var(--ink2);
  &:hover {
    background: var(--line);
    color: var(--ink);
  }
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
  .run-title {
    flex: 1 1 100%;
  }
  .run-badge {
    width: 34px;
    height: 34px;
    border-radius: 10px;
  }
  .run-act span {
    display: none;
  }
  .run-act {
    padding: 0 9px;
    min-width: 34px;
  }
}
</style>
