<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ApiError } from '@/api/auth'
import { buildBridgeScript, createNonce, parseInvokeMessage, BRIDGE_CHANNEL, RESULT_TYPE } from './appDataBridge'
import { siteDocument } from './siteDocument'

const props = defineProps<{
  code: string
  assets?: string
  /** 只有绑定真实应用上下文时才传入调用代理，本地工具预览不启用数据桥接。 */
  invoke?: (endpointCode: string, data: Record<string, unknown>) => Promise<unknown>
}>()

const iframe = ref<HTMLIFrameElement>()
// docNonce 写入隔离文档，validNonce 是外层当前接受的消息凭证；文档重载或导航后只轮换 validNonce。
const docNonce = ref(createNonce())
const validNonce = ref(docNonce.value)
const inflight = new Set<number>()
let loadedOnce = false
let mounted = false

const bridgeEnabled = computed(() => typeof props.invoke === 'function')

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
    '<meta name="referrer" content="no-referrer">' +
    (bridgeEnabled.value ? buildBridgeScript(docNonce.value) : '')
  return props.assets === undefined
    ? preamble + props.code
    : siteDocument(preamble, props.code, props.assets)
})

// 文档正文变化时重新生成 nonce，原文档的凭证随即失效。
watch(
  [() => props.code, () => props.assets],
  () => {
    docNonce.value = createNonce()
    validNonce.value = docNonce.value
    loadedOnce = false
    inflight.clear()
  },
)

function rotateValidNonce() {
  validNonce.value = createNonce()
  inflight.clear()
}

// 首次加载对应当前文档；之后的加载意味着 iframe 被导航或重新载入，旧 nonce 必须失效。
function onFrameLoad() {
  if (!loadedOnce) {
    loadedOnce = true
    return
  }
  rotateValidNonce()
}

function reply(message: { nonce: string; requestId: number }, payload: Record<string, unknown>) {
  if (!mounted || validNonce.value !== message.nonce) return
  const target = iframe.value?.contentWindow
  if (!target) return
  target.postMessage(
    {
      channel: BRIDGE_CHANNEL,
      type: RESULT_TYPE,
      nonce: message.nonce,
      requestId: message.requestId,
      ...payload,
    },
    '*',
  )
}

function onMessage(event: MessageEvent) {
  const frame = iframe.value
  if (!frame || event.source !== frame.contentWindow || !props.invoke) return
  const message = parseInvokeMessage(event.data, validNonce.value)
  if (!message || inflight.has(message.requestId)) return
  inflight.add(message.requestId)
  Promise.resolve()
    .then(() => props.invoke!(message.endpointCode, message.data))
    .then((result) => reply(message, { ok: true, data: result === undefined ? null : result }))
    .catch((cause) => {
      const error =
        cause instanceof ApiError
          ? { code: cause.code, message: cause.message }
          : { code: 'APP_DATA_EXECUTION_ERROR', message: '调用失败，请稍后重试' }
      reply(message, { ok: false, error })
    })
    .finally(() => inflight.delete(message.requestId))
}

onMounted(() => {
  mounted = true
  window.addEventListener('message', onMessage)
})

onBeforeUnmount(() => {
  mounted = false
  validNonce.value = ''
  inflight.clear()
  window.removeEventListener('message', onMessage)
})
</script>

<template>
  <iframe
    ref="iframe"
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
    @load="onFrameLoad"
  />
</template>
