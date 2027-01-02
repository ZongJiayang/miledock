<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import Icon from './Icon.vue'
import { useUi } from '@/stores/ui'

const props = defineProps<{
  title: string
  wide?: boolean
  fullscreen?: boolean
  busy?: boolean
  closeAction?: () => void
}>()
const ui = useUi()
const dialog = ref<HTMLDialogElement>()
onMounted(() => {
  const el = dialog.value!
  el.showModal()
  el.querySelector<HTMLElement>(
    '[autofocus],.body input:not([type=file],[type=hidden]),.body textarea,.body select,.body .item',
  )?.focus({ preventScroll: true })
})
onBeforeUnmount(() => dialog.value?.close())

function close() {
  if (props.busy) return
  if (props.closeAction) props.closeAction()
  else ui.close()
}

// 仅点击原生遮罩时关闭，点击窗口内边距仍保留正在填写的内容。
function backdrop(event: MouseEvent) {
  if (event.target !== dialog.value) return
  const rect = dialog.value!.getBoundingClientRect()
  if (
    event.clientX < rect.left ||
    event.clientX > rect.right ||
    event.clientY < rect.top ||
    event.clientY > rect.bottom
  )
    close()
}
</script>
<template>
  <dialog
    ref="dialog"
    :aria-label="title"
    :class="{ wide, fullscreen }"
    @cancel.prevent="close"
    @click="backdrop"
  >
    <slot name="header" :close="close">
      <div class="dlg-head">
        <slot name="title">
          <h2 class="cut">{{ title }}</h2>
        </slot>
        <div class="row">
          <slot name="actions" /><button class="ui-icon-button" type="button" aria-label="关闭" :disabled="busy" @click="close">
            <Icon name="x" />
          </button>
        </div>
      </div>
    </slot>
    <div class="body"><slot /></div>
  </dialog>
</template>
