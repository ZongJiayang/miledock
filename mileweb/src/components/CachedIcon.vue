<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { isRemoteIcon, peekCachedIcon, readCachedIcon, warmIconCache } from '@/composables/useIconCache'

// 图标图片：远程地址优先读取本地缓存，命中时不再发起网络请求；
// 仅当图标地址变化或缓存未命中时才加载并后台缓存。
const props = defineProps<{ src: string }>()
const emit = defineEmits<{ error: [] }>()
const rendered = ref('')
let token = 0

async function update(src: string) {
  const current = ++token
  if (!src) {
    rendered.value = ''
    return
  }
  if (!isRemoteIcon(src)) {
    rendered.value = src
    return
  }
  const known = peekCachedIcon(src)
  if (known !== undefined) {
    rendered.value = known
    return
  }
  rendered.value = ''
  const cached = await readCachedIcon(src)
  if (current !== token) return
  if (cached !== undefined) {
    rendered.value = cached
    return
  }
  // 缓存未命中时先按原地址展示，同时后台缓存供下次直接读取。
  rendered.value = src
  warmIconCache(src)
}

watch(() => props.src, (src) => void update(src ?? ''), { immediate: true })
onBeforeUnmount(() => {
  token++
})
</script>

<template>
  <img v-if="rendered" :src="rendered" alt="" @error="emit('error')" />
</template>
