<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import Icon from '@/components/Icon.vue'
import { useUi } from '@/stores/ui'

const props = defineProps<{ base64: boolean }>()
const ui = useUi()
const text = ref('')
const quality = ref(65)
const output = ref('')
const error = ref('')
const busy = ref(false)
const originalSize = ref(0)
const outputSize = ref(0)
const format = props.base64 ? 'png' : 'jpeg'
const canvas = document.createElement('canvas')
const reduction = computed(() => Math.max(0, 100 - (outputSize.value / originalSize.value) * 100))
let request = 0

function replaceOutput(blob?: Blob) {
  if (output.value) URL.revokeObjectURL(output.value)
  output.value = blob ? URL.createObjectURL(blob) : ''
  outputSize.value = blob?.size ?? 0
}

// 同一张图调整画质只重新编码，较早完成的旧请求不能覆盖新的转换结果。
function encode() {
  const id = ++request
  busy.value = true
  canvas.toBlob(
    (blob) => {
      if (id !== request) return
      busy.value = false
      replaceOutput(blob ?? undefined)
      error.value = blob ? '' : '图片编码失败，请检查尺寸'
    },
    'image/' + format,
    quality.value / 100,
  )
}

async function convert(blob: Blob) {
  const id = ++request
  replaceOutput()
  error.value = ''
  busy.value = true
  originalSize.value = 0
  let bitmap: ImageBitmap | undefined
  try {
    bitmap = await createImageBitmap(blob)
    if (id !== request) return
    canvas.width = bitmap.width
    canvas.height = bitmap.height
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error()
    ctx.drawImage(bitmap, 0, 0)
    originalSize.value = blob.size
    encode()
  } catch {
    if (id !== request) return
    busy.value = false
    error.value = '未能识别图片，请检查输入'
  } finally {
    bitmap?.close()
  }
}

function selectFile(event: Event) {
  const input = event.target as HTMLInputElement
  const image = input.files?.[0]
  if (image) void convert(image)
  input.value = ''
}

// 根据文件头判断格式，不将用户粘贴的内容当作网址或 SVG 标记加载。
function convertText() {
  const raw = text.value.replace(/\s/g, '')
  if (!raw) return ui.toast('请先粘贴 Base64 字符串')
  request++
  replaceOutput()
  busy.value = false
  const data = raw.replace(/^data:image\/(png|jpeg|webp|gif|bmp);base64,/i, '')
  if (data.length > 14_000_000 || !/^[A-Za-z0-9+/]+={0,2}$/.test(data)) {
    error.value = 'Base64 格式不正确或图片过大'
    return
  }
  try {
    const bytes = atob(data)
    const header = bytes.slice(0, 12)
    const valid =
      ['\x89PNG\r\n\x1a\n', '\xff\xd8', 'GIF8', 'BM'].some((prefix) => header.startsWith(prefix)) ||
      (header.startsWith('RIFF') && header.endsWith('WEBP'))
    if (!valid) {
      error.value = '无法识别图片格式'
      return
    }
    const buffer = new Uint8Array(bytes.length)
    for (let i = 0; i < bytes.length; i++) buffer[i] = bytes.charCodeAt(i)
    void convert(new Blob([buffer]))
  } catch {
    error.value = 'Base64 格式不正确或图片过大'
  }
}

async function paste() {
  const id = ++request
  try {
    const raw = await navigator.clipboard.readText()
    if (id !== request) return
    text.value = raw
    convertText()
  } catch {
    if (id === request) ui.toast('无法读取剪贴板，请手动粘贴')
  }
}

watch(quality, () => {
  if (originalSize.value) encode()
})
onBeforeUnmount(() => {
  request++
  replaceOutput()
  canvas.width = canvas.height = 0
})
</script>

<template>
  <template v-if="base64">
    <textarea
      v-model="text"
      placeholder="粘贴 Base64 图片字符串，支持 data:image/... 前缀"
      spellcheck="false"
      style="min-height: 110px"
    />
    <div class="row" style="gap: 8px; flex-wrap: wrap">
      <button class="primary" @click="convertText">转换图片</button>
      <button class="ghost" @click="paste"><Icon name="copy" :size="15" />读取剪贴板</button>
    </div>
  </template>
  <template v-else>
    <input type="file" accept="image/*" aria-label="选择图片" @change="selectFile" />
    <label
      >画质 <b>{{ quality }}%</b><input v-model.number="quality" type="range" min="10" max="100"
    /></label>
  </template>
  <div class="empty" style="padding: 20px" role="status" :aria-busy="busy">
    <p v-if="error" class="danger">{{ error }}</p>
    <template v-else-if="output">
      <img :src="output" alt="转换结果" />
      <p class="muted" style="margin: 8px 0">
        {{ canvas.width }} × {{ canvas.height }} px
        <template v-if="!base64">
          · 原图 {{ (originalSize / 1024).toFixed(1) }} KB →
          {{ (outputSize / 1024).toFixed(1) }} KB，减少 {{ reduction.toFixed(0) }}%
        </template>
      </p>
      <a class="primary" :href="output" :download="base64 ? 'image.png' : 'image.jpg'"
        >下载 {{ format.toUpperCase() }}</a
      >
    </template>
    <p v-else-if="busy">正在处理图片…</p>
    <template v-else>
      <Icon name="image" :size="36" />
      <p style="margin-top: 6px">图片将在这里显示</p>
    </template>
  </div>
</template>

<style scoped lang="scss">
img {
  max-width: 100%;
  border-radius: 10px;
}
a {
  display: inline-block;
  border-radius: 10px;
  text-decoration: none;
}
</style>
