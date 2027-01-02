<script setup lang="ts">
import AppDialog from './AppDialog.vue'
import { useUi } from '@/stores/ui'
const ui = useUi()
function submit() {
  const action = ui.prompt?.action
  ui.close()
  action?.()
}
function invoke() {
  const action = ui.notice?.action
  ui.notice = undefined
  action?.()
}
</script>
<template>
  <AppDialog v-if="ui.dialog === 'confirm' && ui.prompt" :title="ui.prompt.title">
    <p>{{ ui.prompt.message }}</p>
    <div class="dialogFoot8">
      <button type="button" class="btn" autofocus @click="ui.close">取消</button>
      <button type="button" class="btn btn-danger-solid" @click="submit">
        {{ ui.prompt.button }}
      </button>
    </div>
  </AppDialog>
  <div role="status" class="toast" :class="{ show: ui.notice }">
    {{ ui.notice?.message
    }}<button v-if="ui.notice?.action" @click="invoke">{{ ui.notice.label }}</button>
  </div>
</template>
