<script setup lang="ts">
import { cardArt } from '@/assets/art'

// 封面由平台内置的静态 SVG 字符串生成，编号来自工具 ID，不包含用户输入。
defineProps<{ id: number }>()
</script>

<template>
  <div class="cardArt" v-html="cardArt(id)" />
</template>

<style scoped>
.cardArt { position: absolute; inset: 0; }
.cardArt svg { display: block; width: 100%; height: 100%; }
</style>
