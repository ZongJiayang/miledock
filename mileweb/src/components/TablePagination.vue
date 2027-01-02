<script setup lang="ts">
import { computed } from 'vue'
import Icon from '@/components/Icon.vue'
import { DEFAULT_PAGE_SIZE, pageCount } from '@/composables/usePagination'

const props = withDefaults(
  defineProps<{
    page: number
    total: number
    pageSize?: number
    disabled?: boolean
    label?: string
  }>(),
  { pageSize: DEFAULT_PAGE_SIZE, disabled: false, label: '列表分页' },
)
const emit = defineEmits<{ 'update:page': [page: number] }>()

const pages = computed(() => pageCount(props.total, props.pageSize))
// 数据刷新后页码可能暂时越界，展示时收敛到有效范围。
const current = computed(() => Math.min(Math.max(1, props.page), pages.value))

function go(target: number) {
  if (props.disabled) return
  const next = Math.min(Math.max(1, target), pages.value)
  if (next !== current.value) emit('update:page', next)
}
</script>

<template>
  <nav v-if="pages > 1" class="pagination" :aria-label="label">
    <button
      type="button"
      aria-label="上一页"
      :disabled="disabled || current <= 1"
      @click="go(current - 1)"
    >
      <Icon name="chevronLeft" :size="16" />
    </button>
    <span aria-live="polite">{{ current }} / {{ pages }}</span>
    <button
      type="button"
      aria-label="下一页"
      :disabled="disabled || current >= pages"
      @click="go(current + 1)"
    >
      <Icon name="chevronRight" :size="16" />
    </button>
  </nav>
</template>
