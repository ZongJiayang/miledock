<script setup lang="ts">
import { computed, ref } from 'vue'
import AppDialog from '@/components/AppDialog.vue'
import { useWorkspace } from '@/stores/workspace'
import { moveTools } from './groups'

const props = defineProps<{ ids: number[] }>()
const emit = defineEmits<{ done: [message: string]; cancel: [] }>()
const store = useWorkspace()
const single = computed(() => props.ids.length === 1)
const group = ref(single.value ? (store.apps[props.ids[0]]?.group ?? '') : '')

function save() {
  moveTools(store, props.ids, group.value)
  emit('done', single.value ? '分组已更新' : '已移动分组')
}
</script>

<template>
  <AppDialog :title="single ? '移动桌面分组' : '批量移动分组'">
    <form @submit.prevent="save">
      <label>
        {{ single ? '选择分组' : `移动 ${ids.length} 个工具` }}
        <select v-model="group">
          <option value="">未分组</option>
          <option v-for="item in store.groups" :key="item.id" :value="item.id">{{ item.name }}</option>
        </select>
      </label>
      <div class="dialogFoot8">
        <button type="button" class="ghost" @click="emit('cancel')">取消</button>
        <button class="primary">{{ single ? '保存' : '确认移动' }}</button>
      </div>
    </form>
  </AppDialog>
</template>
