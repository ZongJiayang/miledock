<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ code: string }>()

// 编辑预览与正式打开共用隔离边界，策略必须在工具源码之前生效。
// 只允许单文件内联脚本与样式、内嵌图片和媒体，不授予同源权限或平台数据接口。
const policy = [
  "default-src 'none'",
  "script-src 'unsafe-inline'",
  "style-src 'unsafe-inline'",
  'img-src data: blob:',
  'media-src data: blob:',
  "connect-src 'none'",
  "frame-src 'none'",
  "form-action 'none'",
  "base-uri 'none'",
].join('; ')

const documentSource = computed(
  () =>
    '<!doctype html><meta charset="utf-8">' +
    `<meta http-equiv="Content-Security-Policy" content="${policy}">` +
    '<meta name="referrer" content="no-referrer">' +
    props.code,
)
</script>

<template>
  <iframe
    sandbox="allow-scripts"
    referrerpolicy="no-referrer"
    allow="
      camera 'none';
      microphone 'none';
      geolocation 'none';
      clipboard-read 'none';
      clipboard-write 'none';
    "
    :srcdoc="documentSource"
  />
</template>
