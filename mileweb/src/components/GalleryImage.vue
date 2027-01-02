<script setup lang="ts">
import { ref, watch } from 'vue'
import Icon from './Icon.vue'
import { galleryBlobUrl } from '@/composables/useGalleryBlobs'

const props = withDefaults(defineProps<{
  assetId: number
  /** thumb 读取缩略图，full 读取原图。 */
  variant?: 'thumb' | 'full'
  alt?: string
}>(), { variant: 'thumb', alt: '' })

const src = ref('')
const failed = ref(false)
let ticket = 0

watch(
  () => [props.assetId, props.variant] as const,
  async ([id, variant]) => {
    const current = ++ticket
    src.value = ''
    failed.value = false
    try {
      const url = await galleryBlobUrl(id, variant)
      if (current === ticket) src.value = url
    } catch {
      if (current === ticket) failed.value = true
    }
  },
  { immediate: true },
)
</script>

<template>
  <span class="gallery-image" :aria-busy="!src && !failed">
    <img v-if="src" :src="src" :alt="alt" draggable="false" />
    <span v-else-if="failed" class="gallery-image-fallback" role="img" :aria-label="alt || '图片加载失败'">
      <Icon name="pic" :size="20" />
    </span>
    <span v-else class="gallery-image-loading" role="status" aria-label="图片加载中" />
  </span>
</template>
