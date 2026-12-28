<script setup lang="ts">
import { paths } from '@/assets/icons'
defineProps<{ name: string; size?: number; stroke?: number }>()
</script>
<template>
  <svg
    :width="size ?? 18"
    :height="size ?? 18"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-linecap="round"
    stroke-linejoin="round"
    :stroke-width="stroke ?? (name === 'more' ? 3.6 : 1.8)"
    aria-hidden="true"
  >
    <path :d="Object.hasOwn(paths, name) ? paths[name] : paths.box" />
    <circle v-if="name === 'gear'" cx="12" cy="12" r="3.3" />
  </svg>
</template>
