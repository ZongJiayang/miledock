<script setup lang="ts">
import { ref } from 'vue'
import AppDialog from '@/components/AppDialog.vue'
import Icon from '@/components/Icon.vue'
import { addGroup, countInGroup, deleteGroup, renameGroup } from './groups'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const store = useWorkspace()
const ui = useUi()
// 重命名在同一个窗口内切换，不再叠加新的对话框。
const editing = ref('')
const name = ref('')
const error = ref('')

function beginRename(id: string) {
  name.value = store.groups.find((g) => g.id === id)?.name ?? ''
  error.value = ''
  editing.value = id
}

function create() {
  try {
    addGroup(store, name.value)
    name.value = ''
    error.value = ''
    ui.toast('分组已创建')
  } catch (cause) {
    error.value = (cause as Error).message
  }
}

function saveRename() {
  try {
    renameGroup(store, editing.value, name.value)
    editing.value = ''
    ui.toast('已重命名')
  } catch (cause) {
    error.value = (cause as Error).message
  }
}

function remove(id: string) {
  const name = store.groups.find((g) => g.id === id)?.name ?? ''
  ui.confirm('删除分组？', `「${name}」内的工具将移至未分组，工具本身不会被删除。`, '删除分组', () => {
    deleteGroup(store, id)
    ui.toast('分组已删除')
  })
}
</script>

<template>
  <AppDialog :title="editing ? '重命名分组' : '桌面分组'">
    <form v-if="editing" @submit.prevent="saveRename">
      <label>分组名称<input v-model="name" required maxlength="16"></label>
      <p v-if="error" class="danger" role="alert">{{ error }}</p>
      <div class="dialogFoot8">
        <button type="button" class="ghost" @click="editing = ''; error = ''">返回</button>
        <button class="primary">保存</button>
      </div>
    </form>
    <template v-else>
      <p class="note">分组只影响个人桌面，不改动工具集的分类。</p>
      <div class="manage8list groupList">
        <div v-for="group in store.groups" :key="group.id" class="manage8row">
          <b>{{ group.name }}</b>
          <small>{{ countInGroup(store, group.id) }} 个工具</small>
          <button class="ghost" @click="beginRename(group.id)">重命名</button>
          <button class="ghost danger" @click="remove(group.id)">删除</button>
        </div>
      </div>
      <form @submit.prevent="create">
        <label>新建分组<input v-model="name" required maxlength="16" placeholder="例如 开发调试"></label>
        <p v-if="error" class="danger" role="alert">{{ error }}</p>
        <div class="dialogFoot8">
          <button type="button" class="ghost" @click="ui.open('manage')">返回桌面管理</button>
          <button class="primary">创建</button>
        </div>
      </form>
    </template>
  </AppDialog>
</template>

<style scoped lang="scss">
.groupList {
  margin-top: 12px;
}
.manage8row small {
  color: var(--muted);
}
</style>
