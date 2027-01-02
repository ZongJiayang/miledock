<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import Icon from '@/components/Icon.vue'
import AppTileIcon from '@/components/AppTileIcon.vue'
import type { AppAppearance } from '@/api/appCenter'
import { galleryApi, type GalleryAsset } from '@/api/gallery'
import { openGalleryPicker } from '@/composables/useGalleryPicker'
import { useWorkspace } from '@/stores/workspace'
import {
  cropImageToSquarePng, galleryBlobToDataUrl,
} from '@/modules/gallery/imageTools'

const props = defineProps<{
  /** 已保存应用的应用编码；创建流程没有编码时仅设置图标，不归档派生图标素材。 */
  appCode?: string
  /** 应用名称，用于生成图标素材名称与使用说明。 */
  appName?: string
}>()

const appearance = defineModel<AppAppearance | null>({ required: true })
const workspace = useWorkspace()
const symbols = [
  ['box', '工具箱'],
  ['sparkles', '灵感'],
  ['star', '星星'],
  ['code', '代码'],
  ['layers', '图层'],
  ['pic', '图片'],
  ['chart', '图表'],
  ['game', '游戏'],
  ['clock', '时钟'],
  ['folder', '文件夹'],
  ['heart', '爱心'],
  ['compass', '指南针'],
]
const colors = [
  ['#e1f1ea', '浅绿'],
  ['#c5e2ff', '蓝色'],
  ['#bcecd5', '绿色'],
  ['#ffdda8', '橙色'],
  ['#ffd0de', '粉色'],
  ['#263946', '深青色'],
]
const initial = appearance.value
const mode = ref<'symbol' | 'image'>(initial?.type ?? 'symbol')
const icon = ref(initial?.type === 'symbol' ? initial.icon : 'box')
const background = ref(initial?.type === 'symbol' ? initial.background : colors[0][0])
const image = ref(initial?.type === 'image' ? initial.src : '')
const picker = ref<HTMLInputElement>()
const error = ref('')
const reading = ref(false)
let requestId = 0
onBeforeUnmount(() => requestId++)

function update() {
  if (mode.value === 'symbol') {
    appearance.value = { type: 'symbol', icon: icon.value, background: background.value }
  } else {
    appearance.value = image.value && !reading.value ? { type: 'image', src: image.value } : null
  }
}

function setMode(value: 'symbol' | 'image') {
  mode.value = value
  update()
}

function setIcon(value: string) {
  icon.value = value
  update()
}

function setBackground(value: string) {
  background.value = value
  update()
}

function chooseColor(event: Event) {
  setBackground((event.target as HTMLInputElement).value)
}

async function readImage(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  const id = ++requestId
  error.value = ''
  reading.value = true
  update()
  try {
    if (!/^image\/(?:png|jpeg|webp)$/.test(file.type) || file.size > 5 * 1024 ** 2) {
      error.value = '请选择 5 MiB 内的 PNG、JPG 或 WebP 图片'
      return
    }
    const bitmap = await createImageBitmap(file)
    try {
      if (id !== requestId) return
      const canvas = document.createElement('canvas')
      canvas.width = canvas.height = 128
      const context = canvas.getContext('2d')
      if (!context) throw new Error()
      const side = Math.min(bitmap.width, bitmap.height)
      context.drawImage(
        bitmap,
        (bitmap.width - side) / 2,
        (bitmap.height - side) / 2,
        side,
        side,
        0,
        0,
        128,
        128,
      )
      image.value = canvas.toDataURL('image/png')
    } finally {
      bitmap.close()
    }
  } catch {
    if (id === requestId) error.value = '无法读取图片，请换一张重试'
  } finally {
    if (id === requestId) {
      reading.value = false
      update()
    }
  }
}

// 从图库选择图标时先裁剪为 128×128 PNG 写入应用外观，再按需归档派生图标素材并登记引用。
async function pickFromGallery() {
  if (!workspace.isAccount) {
    error.value = '登录后可从我的图库选择图标'
    return
  }
  error.value = ''
  const [asset] = await openGalleryPicker({ title: '选择应用图标', category: 'app' })
  if (!asset) return
  const id = ++requestId
  reading.value = true
  update()
  try {
    const source = await galleryApi.contentBlob(asset.id)
    const png = await cropImageToSquarePng(source, 128)
    if (id !== requestId) return
    const dataUrl = await galleryBlobToDataUrl(png)
    if (id !== requestId) return
    mode.value = 'image'
    image.value = dataUrl
    void archiveGalleryIcon(asset, png)
  } catch {
    if (id === requestId) error.value = '无法读取所选图库图片，请换一张重试'
  } finally {
    if (id === requestId) {
      reading.value = false
      update()
    }
  }
}

// 仅对已保存的应用归档派生图标并登记引用，归档失败不影响图标立即生效。
async function archiveGalleryIcon(source: GalleryAsset, png: Blob) {
  const appCode = props.appCode
  if (!appCode) return
  try {
    const baseName = (props.appName || source.name || 'icon').replace(/\.[^.]+$/, '')
    const fileName = `${baseName}-图标.png`
    const [created] = await galleryApi.upload(
      [new File([png], fileName, { type: 'image/png' })],
      [null],
      { categoryCodes: ['icon'], sourceAssetId: source.id },
    )
    if (!created) return
    await galleryApi.bindReference({
      assetId: created.id,
      businessType: 'app',
      businessId: appCode,
      businessObjectId: 'icon',
      usageNote: `应用：${props.appName || appCode} 图标`,
    })
  } catch {
    // 图标已经写入应用外观，素材归档与引用登记属于附加信息。
  }
}
</script>

<template>
  <fieldset class="icon-picker">
    <legend>应用图标</legend>
    <div class="icon-main">
      <AppTileIcon class="app-logo icon-preview" :appearance="appearance" :size="24" />
      <div class="icon-modes" role="group" aria-label="图标类型">
        <button
          class="btn"
          type="button"
          :aria-pressed="mode === 'symbol'"
          @click="setMode('symbol')"
        >
          选择图标
        </button>
        <button
          class="btn"
          type="button"
          :aria-pressed="mode === 'image'"
          @click="setMode('image')"
        >
          上传图片
        </button>
      </div>
    </div>

    <template v-if="mode === 'symbol'">
      <div class="icon-symbols" role="group" aria-label="内置图标">
        <button
          v-for="[name, label] in symbols"
          :key="name"
          type="button"
          :aria-label="label"
          :title="label"
          :aria-pressed="icon === name"
          @click="setIcon(name)"
        >
          <Icon :name="name" :size="17" />
        </button>
      </div>
      <div class="icon-colors" role="group" aria-label="背景颜色">
        <button
          v-for="[color, label] in colors"
          :key="color"
          class="swatch"
          type="button"
          :style="{ backgroundColor: color }"
          :aria-label="label"
          :title="label"
          :aria-pressed="background === color"
          @click="setBackground(color)"
        />
        <label class="custom-color">
          <input type="color" aria-label="自定义背景色" :value="background" @input="chooseColor" />
          自定义
        </label>
      </div>
    </template>
    <template v-else>
      <div class="image-picker">
        <input
          ref="picker"
          type="file"
          hidden
          aria-label="选择图标图片"
          accept="image/png,image/jpeg,image/webp"
          @change="readImage"
        />
        <button class="btn" type="button" :disabled="reading" @click="picker?.click()">
          <Icon name="image" :size="16" />
          {{ reading ? '正在读取图片…' : image ? '更换图片' : '选择图片' }}
        </button>
        <button class="btn" type="button" :disabled="reading" @click="pickFromGallery">
          <Icon name="pic" :size="16" />
          从图库选择
        </button>
      </div>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-else class="hint">支持 PNG、JPG、WebP，最大 5 MiB；也可从我的图库选择。图片会裁成正方形。</p>
    </template>
  </fieldset>
</template>

<style scoped>
.icon-picker {
  min-width: 0;
  margin: 18px 0 20px;
  padding: 18px;
  border: 1px solid var(--glass-border);
  border-radius: 10px;
  background: var(--glass-input);
}
.icon-picker legend {
  padding: 0 4px;
}
.icon-main,
.icon-modes,
.icon-symbols,
.icon-colors {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.icon-main {
  gap: 14px;
}
.icon-preview.app-logo {
  width: 58px;
  height: 58px;
  margin-right: 4px;
}
.icon-symbols,
.icon-colors {
  margin-top: 14px;
}
.icon-symbols button {
  width: 42px;
  height: 42px;
  padding: 0;
  border-radius: 10px;
}
button[aria-pressed='true']:not(.swatch) {
  color: var(--center-accent);
  background: var(--glass-chip);
  box-shadow: inset 0 0 0 1px var(--center-accent);
}
.swatch {
  width: 28px;
  height: 28px;
  padding: 0;
  margin: 3px;
  border-radius: 50%;
}
.swatch[aria-pressed='true'] {
  outline: 1px solid var(--text-primary);
  outline-offset: 2px;
}
.custom-color {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--text-secondary);
  font-size: 12px;
}
.custom-color input {
  width: 32px;
  height: 32px;
  padding: 0;
  cursor: pointer;
}
.image-picker {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 10px;
}
.icon-picker p {
  margin-top: 5px;
  font-size: 12px;
}
</style>
