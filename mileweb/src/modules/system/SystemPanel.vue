<script setup lang="ts">
import { onMounted, ref, useId } from 'vue'
import Icon from '@/components/Icon.vue'

/** 系统管理的操作页，复用现有应用中心布局及页面滚动。 */
defineProps<{ title: string; busy?: boolean }>()
defineEmits<{ back: [] }>()
const titleId = useId()
const heading = ref<HTMLElement>()

onMounted(() => {
  heading.value?.focus({ preventScroll: true })
  heading.value?.scrollIntoView({ block: 'nearest' })
})
</script>

<template>
  <section class="sys-panel" :aria-labelledby="titleId" :aria-busy="busy">
    <header class="sys-panel-header">
      <button type="button" class="btn" :disabled="busy" @click="$emit('back')">
        <Icon name="arrowLeft" :size="15" />
        返回列表
      </button>
      <h2 :id="titleId" ref="heading" tabindex="-1">{{ title }}</h2>
    </header>
    <slot />
  </section>
</template>
