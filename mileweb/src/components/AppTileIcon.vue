<script setup lang="ts">
import { computed } from 'vue'
import Icon from '@/components/Icon.vue'
import type { AppAppearance } from '@/api/appCenter'

const props = defineProps<{ appearance?: AppAppearance | null; fallback?: string; size: number }>()

const image = computed(() => {
  const value = props.appearance
  return value?.type === 'image' && /^data:image\/png;base64,[a-z0-9+/]+=*$/i.test(value.src)
    ? value.src
    : ''
})
const colors = computed(() => {
  const value = props.appearance
  if (value?.type !== 'symbol' || !/^#[0-9a-f]{6}$/i.test(value.background)) return
  const rgb = [1, 3, 5].map((i) => {
    const channel = parseInt(value.background.slice(i, i + 2), 16) / 255
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  })
  const luminance = rgb[0] * 0.2126 + rgb[1] * 0.7152 + rgb[2] * 0.0722
  return { background: value.background, color: luminance > 0.18 ? '#000' : '#fff' }
})
</script>

<template>
  <span class="app-tile" :class="{ 'app-tile--image': Boolean(image) }" :style="colors" aria-hidden="true">
    <img v-if="image" :src="image" alt="" draggable="false" />
    <Icon
      v-else
      :name="appearance?.type === 'symbol' ? appearance.icon : (fallback ?? 'box')"
      :size="size"
    />
  </span>
</template>

<style scoped>
.app-tile {
  overflow: hidden;
}
.app-tile img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
/* 图片图标直接展示图片本身，不显示图标底色、描边与阴影；仅背景色 + 文字图标保留卡片底色。 */
.app-tile.app-tile--image {
  border-color: transparent;
  background: transparent;
  box-shadow: none;
}
.app-tile.app-tile--image img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  border-radius: inherit;
}
</style>
