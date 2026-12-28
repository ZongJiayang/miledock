<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import AppDialog from '@/components/AppDialog.vue'
import { releaseView } from '@/api/tools'
import MoveGroup from './MoveGroup.vue'
import { swapPositions } from './layout'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

type Status = 'all' | 'visible' | 'hidden'

const store = useWorkspace()
const ui = useUi()
const statuses = [['all', '全部'], ['visible', '显示'], ['hidden', '隐藏']] as const
const status = ref<Status>('all')
// 隐藏与移到其他分组只改变桌面状态，不删除工具。
const chosen = reactive(new Set<number>())
const bulk = ref(false)

const rows = computed(() =>
  store.order
    .map((id) => store.apps[id])
    .filter(
      (a) =>
        !!a && a.owned && !a.deleted && (status.value === 'all' || (status.value === 'hidden') === !!a.hidden),
    ),
)

const allChecked = computed({
  get: () => rows.value.length > 0 && rows.value.every((a) => chosen.has(a.id)),
  set: (value: boolean) => {
    for (const a of rows.value) {
      if (value) chosen.add(a.id)
      else chosen.delete(a.id)
    }
  },
})

function resetStatus(value: Status) {
  status.value = value
  chosen.clear()
}

function setHidden(ids: number[], hidden: boolean) {
  for (const id of ids) {
    const tool = store.apps[id]
    if (tool && !tool.deleted) tool.hidden = hidden
  }
}

function bulkHide(hidden: boolean) {
  if (!chosen.size) return ui.toast('请先选择工具')
  setHidden([...chosen], hidden)
  chosen.clear()
  ui.toast(hidden ? '已批量隐藏' : '已批量恢复')
}

// 上移、下移在可见工具之间交换顺序，并连同桌面坐标一起交换。
function shift(id: number, direction: number) {
  const visible = store.order.filter((n) => {
    const a = store.apps[n]
    return a && !a.deleted && !a.hidden
  })
  const index = visible.indexOf(id)
  const other = visible[index + direction]
  if (index < 0 || other === undefined) return
  const x = store.order.indexOf(id)
  const y = store.order.indexOf(other)
  ;[store.order[x], store.order[y]] = [store.order[y], store.order[x]]
  swapPositions(store.desktop.positions, id, other)
}

function finished(message: string) {
  bulk.value = false
  chosen.clear()
  ui.toast(message)
}
</script>

<template>
  <MoveGroup v-if="bulk" :ids="[...chosen]" @done="finished" @cancel="bulk = false" />
  <AppDialog v-else title="管理桌面" wide>
      <div class="row spread">
        <div class="tabs statusTabs">
          <button
            v-for="([value, label]) in statuses" :key="value" :class="{ on: status === value }"
            @click="resetStatus(value)"
          >
            {{ label }}
          </button>
        </div>
        <button class="ghost" @click="ui.open('groups')">分组管理</button>
      </div>
      <div class="row spread toolbar">
        <label class="check"><input v-model="allChecked" type="checkbox">全选</label>
        <small>已选 {{ chosen.size }} 项</small>
        <button class="ghost" :disabled="!chosen.size" @click="bulk = true">移动分组</button>
        <button class="ghost" :disabled="!chosen.size" @click="bulkHide(true)">隐藏</button>
        <button class="ghost" :disabled="!chosen.size" @click="bulkHide(false)">恢复</button>
      </div>
      <div class="manage8list">
        <div v-for="tool in rows" :key="tool.id" class="manage8row">
          <input v-model="chosen" type="checkbox" :value="tool.id" :aria-label="'选择 ' + releaseView(tool).name">
          <b>{{ releaseView(tool).name }}</b>
          <span v-if="tool.pinned" class="pill8 purple">置顶</span>
          <span v-if="tool.hidden" class="pill8 orange">已隐藏</span>
          <span v-else class="pill8 green">显示中</span>
          <select v-model="tool.group" aria-label="分组">
            <option value="">未分组</option>
            <option v-for="group in store.groups" :key="group.id" :value="group.id">{{ group.name }}</option>
          </select>
          <button class="ghost" title="上移" @click="shift(tool.id, -1)">↑</button>
          <button class="ghost" title="下移" @click="shift(tool.id, 1)">↓</button>
          <button class="ghost" @click="tool.hidden = !tool.hidden">{{ tool.hidden ? '恢复' : '隐藏' }}</button>
        </div>
        <p v-if="!rows.length" class="empty">没有符合条件的工具。</p>
      </div>
      <div class="dialogFoot8">
        <small>隐藏不会删除工具；拖动桌面图标可自由摆放。</small>
        <button class="primary" @click="ui.close">完成</button>
      </div>
  </AppDialog>
</template>

<style scoped lang="scss">
.statusTabs {
  flex: 1;
  margin: 0;
}
.toolbar {
  margin: 12px 0;
  label.check {
    display: flex;
    align-items: center;
    gap: 6px;
    margin: 0;
    font-weight: 550;
  }
}
input[type='checkbox'] {
  width: 17px;
  height: 17px;
  margin: 0;
  accent-color: var(--accent);
}
</style>
