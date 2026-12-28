<script setup lang="ts">
import { computed } from 'vue'
import type { Profile } from '@/api/types'

// 首字头像的底色与原型一致；上传的图片只接受平台自己生成的 JPEG 数据。
const props = defineProps<{ user: Profile; size?: number }>()
const paints = ['#dfd6ff', '#ffd6b0', '#bcecd5', '#c5e2ff', '#ffd0de']
const size = computed(() => props.size ?? 40)
const initial = computed(() => Array.from(props.user.name || '米')[0])
</script>

<template>
  <span
    class="pfp"
    :style="{
      background: paints[user.tone] ?? paints[0],
      color: '#342c50',
      width: size + 'px',
      height: size + 'px',
      fontSize: size * 0.39 + 'px',
    }"
  >
    <img v-if="user.picture.startsWith('data:image/jpeg;base64,')" alt="头像" :src="user.picture">
    <template v-else>{{ initial }}</template>
  </span>
</template>
