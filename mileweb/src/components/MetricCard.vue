<script setup lang="ts">
import Icon from './Icon.vue'

defineProps<{ label: string; value: number; icon: string }>()
</script>

<template>
  <div class="metric8">
    <span class="symbol8"><Icon :name="icon" :size="21" /></span>
    <div>
      <small>{{ label }}</small>
      <strong>{{ value }}</strong>
    </div>
  </div>
</template>
