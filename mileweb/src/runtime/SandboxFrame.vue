<script setup lang="ts">
import { computed } from 'vue'
import { siteDocument } from './siteDocument'

const props = defineProps<{ code: string; assets?: string }>()

// 编辑预览与正式打开共用隔离边界，策略必须在工具源码之前生效。
// 多文件应用允许 data URL 加载包内资源，仍禁止外部网络和访问平台数据。
const documentSource = computed(() => {
  const data = props.assets === undefined ? '' : ' data:'
  const policy = [
    "default-src 'none'",
    "script-src 'unsafe-inline'" + data,
    "style-src 'unsafe-inline'" + data,
    'img-src data: blob:',
    'media-src data: blob:',
    'font-src' + (data || " 'none'"),
    "connect-src 'none'",
    "frame-src 'none'",
    "form-action 'none'",
    "base-uri 'none'",
  ].join('; ')
  const preamble =
    '<!doctype html><meta charset="utf-8">' +
    `<meta http-equiv="Content-Security-Policy" content="${policy}">` +
    '<meta name="referrer" content="no-referrer">'
  return props.assets === undefined
    ? preamble + props.code
    : siteDocument(preamble, props.code, props.assets)
})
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
