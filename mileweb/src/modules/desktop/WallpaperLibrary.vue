<script setup lang="ts">
import { computed, onBeforeUnmount, ref, shallowRef } from 'vue'
import AppDialog from '@/components/AppDialog.vue'
import Icon from '@/components/Icon.vue'
import { galleryApi } from '@/api/gallery'
import { openGalleryPicker } from '@/composables/useGalleryPicker'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import {
  defaultWallpaper, loadWallpaperImage, presets, useWallpaper, type WallpaperChoice,
} from '@/stores/wallpaper'
import { prepareWallpaper } from './wallpaperUpload'

const wallpaper = useWallpaper()
const workspace = useWorkspace()
const ui = useUi()
const categories = [
  { id: 'preset', name: '内置壁纸', icon: 'pic' },
  { id: 'color', name: '纯色', icon: 'layers' },
  { id: 'local', name: '本地上传', icon: 'share' },
  { id: 'gallery', name: '我的图库', icon: 'image' },
] as const
const colors = [
  { name: '墨青', value: defaultWallpaper.color },
  { name: '深海蓝', value: '#213c61' },
  { name: '暮紫', value: '#4a355f' },
  { name: '苔绿', value: '#425345' },
  { name: '暖棕', value: '#6a473c' },
  { name: '石墨灰', value: '#343941' },
]
const category = ref<(typeof categories)[number]['id']>(
  wallpaper.choice.kind,
)
const draft = shallowRef<{ choice: WallpaperChoice; name: string; src?: string; color?: string }>()
const selected = computed(() => draft.value?.choice ?? wallpaper.choice)
const preview = computed(() => draft.value ?? wallpaper.view)
const previewFilter = computed(() => draft.value ? undefined : wallpaper.view.filter)
const loading = ref(false)
const applying = ref(false)
const error = ref('')
let request = 0

const canApply = computed(() => {
  if (!draft.value || loading.value || applying.value) return false
  if (wallpaper.restoring) return true
  const current = wallpaper.choice
  const next = draft.value.choice
  if (next.kind === 'preset' && current.kind === 'preset') return next.id !== current.id
  if (next.kind === 'color' && current.kind === 'color') return next.color !== current.color
  if (next.kind === 'gallery' && current.kind === 'gallery') return next.assetId !== current.assetId
  return true
})

function clearDraft() {
  const old = draft.value
  if ((old?.choice.kind === 'local' || old?.choice.kind === 'gallery') && old.src) {
    URL.revokeObjectURL(old.src)
  }
  draft.value = undefined
}

onBeforeUnmount(() => {
  request++
  clearDraft()
})

// 只接收最后一次预览请求的结果，慢图或关闭弹窗都不会覆盖后来选择。
async function pickPreset(preset: (typeof presets)[number]) {
  const ticket = ++request
  loading.value = true
  error.value = ''
  try {
    await loadWallpaperImage(preset.src)
    if (ticket !== request) return
    clearDraft()
    draft.value = { choice: { kind: 'preset', id: preset.id }, name: preset.name, src: preset.src }
  } catch {
    if (ticket === request) error.value = '高清壁纸加载失败，请重新选择。'
  } finally {
    if (ticket === request) loading.value = false
  }
}

function pickColor(color: string, name: string) {
  request++
  loading.value = false
  error.value = ''
  clearDraft()
  draft.value = { choice: { kind: 'color', color }, name, color }
}

async function pickFile(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  const ticket = ++request
  loading.value = true
  error.value = ''
  try {
    const image = await prepareWallpaper(file)
    if (ticket !== request) return
    clearDraft()
    draft.value = {
      choice: { kind: 'local', name: file.name, image },
      name: file.name,
      src: URL.createObjectURL(image),
    }
  } catch (cause) {
    if (ticket === request) {
      error.value = cause instanceof Error && cause.name === 'Error'
        ? cause.message
        : '无法读取这张图片，请选择其他文件。'
    }
  } finally {
    if (ticket === request) loading.value = false
  }
}

function previewDefault() {
  category.value = 'color'
  pickColor(defaultWallpaper.color, '墨青')
}

// 从「我的图库」挑选壁纸：需登录后读取素材内容，选择结果作为壁纸副本保存在本地。
async function pickFromGallery() {
  if (!workspace.isAccount) {
    error.value = '登录后可从我的图库选择壁纸。'
    return
  }
  error.value = ''
  const [asset] = await openGalleryPicker({ title: '选择壁纸', category: 'space' })
  if (!asset) return
  const ticket = ++request
  loading.value = true
  let objectUrl = ''
  try {
    const image = await galleryApi.contentBlob(asset.id)
    if (ticket !== request) return
    objectUrl = URL.createObjectURL(image)
    await loadWallpaperImage(objectUrl)
    if (ticket !== request) {
      URL.revokeObjectURL(objectUrl)
      return
    }
    clearDraft()
    draft.value = {
      choice: { kind: 'gallery', assetId: asset.id, name: asset.name, image },
      name: asset.name,
      src: objectUrl,
    }
  } catch (cause) {
    if (objectUrl) URL.revokeObjectURL(objectUrl)
    if (ticket === request) {
      error.value = cause instanceof Error && cause.name === 'Error'
        ? cause.message
        : '无法读取图库图片，请重新选择。'
    }
  } finally {
    if (ticket === request) loading.value = false
  }
}

async function apply() {
  if (!canApply.value || !draft.value) return
  applying.value = true
  error.value = ''
  const previous = wallpaper.choice
  const next = draft.value.choice
  try {
    await wallpaper.apply(next)
    ui.close()
    ui.toast('壁纸已应用')
    // 应用成功后再同步图库引用：登记失败不影响壁纸本身，下次应用会重新登记。
    try {
      if (next.kind === 'gallery') {
        await galleryApi.bindReference({
          assetId: next.assetId,
          businessType: 'space',
          businessId: 'wallpaper',
          businessObjectId: 'home',
          usageNote: '我的空间：壁纸',
        })
      } else if (previous.kind === 'gallery') {
        await galleryApi.unbindReference({
          businessType: 'space',
          businessId: 'wallpaper',
          businessObjectId: 'home',
        })
      }
    } catch {
      // 引用登记属于辅助信息，网络或登录态异常时保持壁纸可用。
    }
  } catch {
    error.value = '壁纸保存失败，请检查浏览器存储空间后重试。'
  } finally {
    applying.value = false
  }
}
</script>

<template>
  <AppDialog title="壁纸库" wide :busy="applying" class="wallpaper-library">
    <div class="library-layout">
      <nav class="library-categories" aria-label="壁纸分类">
        <button
          v-for="item in categories"
          :key="item.id"
          type="button"
          :aria-pressed="category === item.id"
          :disabled="applying"
          @click="category = item.id"
        >
          <Icon :name="item.icon" :size="16" /> {{ item.name }}
        </button>
      </nav>
      <div class="library-content">
        <div
          class="library-preview"
          :class="{ 'wallpaper-shaded': selected.kind === 'preset' }"
          :style="{ backgroundColor: preview.color }"
          aria-label="壁纸预览"
          role="img"
        >
          <img v-if="preview.src" :src="preview.src" :style="{ filter: previewFilter }" alt="" />
        </div>
        <div class="preview-caption">
          <strong>{{ preview.name }}</strong>
          <span v-if="loading" role="status">正在准备预览…</span>
          <span v-else>{{ draft ? '预览' : '当前壁纸' }}</span>
        </div>
        <p v-if="error" class="library-error" role="alert">{{ error }}</p>

        <div v-if="category === 'preset'" class="library-grid">
          <button
            v-for="preset in presets"
            :key="preset.id"
            type="button"
            class="library-tile"
            :aria-pressed="selected.kind === 'preset' && selected.id === preset.id"
            :disabled="applying"
            @click="pickPreset(preset)"
          >
            <img :src="preset.thumbnail" alt="" loading="lazy" />
            <span>{{ preset.name }}</span>
          </button>
        </div>
        <div v-else-if="category === 'color'" class="library-grid">
          <button
            v-for="color in colors"
            :key="color.value"
            type="button"
            class="library-tile"
            :aria-pressed="selected.kind === 'color' && selected.color === color.value"
            :disabled="applying"
            @click="pickColor(color.value, color.name)"
          >
            <span class="swatch" :style="{ backgroundColor: color.value }" />
            <span>{{ color.name }}</span>
          </button>
          <label class="custom-color">
            <input
              type="color"
              :value="selected.kind === 'color' ? selected.color : colors[0].value"
              :disabled="applying"
              @input="pickColor(($event.target as HTMLInputElement).value, '自定义颜色')"
            />
            自定义颜色
          </label>
        </div>
        <div v-else-if="category === 'local'" class="library-upload">
          <label class="upload-button">
            <Icon name="share" :size="17" /> 选择图片
            <input
              type="file"
              accept="image/jpeg,image/png,image/webp,image/avif"
              :disabled="applying"
              @change="pickFile"
            />
          </label>
          <small>支持 JPG、PNG、WebP 和 AVIF，最大 20 MiB。图片保存在当前浏览器。</small>
        </div>
        <div v-else class="library-upload">
          <button
            type="button"
            class="upload-button"
            :disabled="applying || loading"
            @click="pickFromGallery"
          >
            <Icon name="image" :size="17" />
            {{ selected.kind === 'gallery' ? '更换图库图片' : '从我的图库选择' }}
          </button>
          <small>{{ workspace.isAccount ? '从我的图库挑选壁纸，使用位置会被记录。' : '登录后可访问我的图库。' }}</small>
        </div>
      </div>
    </div>
    <footer class="library-footer">
      <button type="button" class="btn" :disabled="applying" @click="previewDefault">恢复默认</button>
      <button type="button" class="btn btn-primary" :disabled="!canApply" @click="apply">
        {{ applying ? '正在应用…' : '应用壁纸' }}
      </button>
    </footer>
  </AppDialog>
</template>

<style scoped lang="scss">
.wallpaper-library {
  width: min(820px, calc(100% - 24px));
  --wall-accent: var(--ui-accent);
  --wall-control: var(--ui-control);
  --wall-control-hover: var(--ui-control-hover);
  --wall-border: var(--ui-border);
  --wall-ink: var(--ui-ink);
  --wall-muted: var(--ui-muted);
  --wall-focus: var(--ui-focus);
}

.library-layout {
  display: grid;
  grid-template-columns: 142px minmax(0, 1fr);
  border: 1px solid var(--wall-border);
  border-radius: var(--ui-control-radius);
}

.library-categories {
  display: grid;
  align-content: start;
  gap: 5px;
  padding: 12px;
  border-inline-end: 1px solid var(--wall-border);

  button {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 8px 10px;
    border: 1px solid transparent;
    border-radius: var(--ui-control-radius);
    color: var(--wall-muted);
    text-align: start;
    white-space: nowrap;
  }

  button:hover,
  button[aria-pressed='true'] {
    background: var(--wall-control-hover);
    color: var(--wall-ink);
  }

  button[aria-pressed='true'] {
    border-color: var(--wall-border);
    color: var(--ui-accent);
    font-weight: 600;
  }
}

.library-content {
  min-width: 0;
  padding: 14px;
}

// 预览沿用桌面的暗化规则，让上传照片以原有亮度显示。
.library-preview {
  position: relative;
  overflow: hidden;
  aspect-ratio: 16 / 7;
  border-radius: 10px;
  background: #253638;

  img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: cover;
    object-position: center 47%;
  }

  &.wallpaper-shaded:has(img)::after {
    position: absolute;
    inset: 0;
    background: linear-gradient(180deg, rgb(8 15 17 / 40%), transparent 45%, rgb(7 16 18 / 30%));
    content: '';
  }
}

.preview-caption {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 12px;
  margin: 8px 0 12px;
  font-size: 13px;

  strong {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  span {
    flex: none;
    color: var(--ink2);
    font-size: 12px;
  }
}

.library-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 9px;
}

.library-tile {
  display: grid;
  gap: 5px;
  min-width: 0;
  padding: 4px 4px 6px;
  border: 1px solid var(--wall-border);
  border-radius: var(--ui-control-radius);
  color: var(--wall-ink);
  font-size: 12px;

  &:hover,
  &[aria-pressed='true'] {
    background: var(--wall-control-hover);
  }

  &[aria-pressed='true'] {
    border-color: var(--wall-focus);
    box-shadow: inset 0 0 0 1px var(--wall-focus);
    color: var(--ui-accent);
    font-weight: 700;
  }

  img,
  .swatch {
    display: block;
    width: 100%;
    aspect-ratio: 16 / 9;
    object-fit: cover;
    border-radius: 5px;
  }

  .swatch {
    aspect-ratio: 3 / 1;
  }
}

.custom-color,
.library-upload {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 9px;
  color: var(--ink2);
  font-size: 12px;
}

.custom-color {
  grid-column: 1 / -1;

  input {
    width: 38px;
    height: 30px;
    cursor: pointer;
  }
}

.upload-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: var(--ui-control-height);
  padding: 6px 12px;
  border: 1px solid var(--wall-border);
  border-radius: var(--ui-control-radius);
  background: var(--wall-control);
  color: var(--wall-ink);
  font-size: 13px;
  font-weight: 600;
}

.upload-button {
  position: relative;
  cursor: pointer;

  &:hover,
  &:focus-within {
    border-color: var(--wall-focus);
    background: var(--wall-control-hover);
    color: var(--ui-accent);
  }

  input {
    position: absolute;
    inset: 0;
    width: 100%;
    opacity: 0;
    cursor: pointer;
  }
}

.library-error {
  margin: 0 0 10px;
  color: var(--ui-danger);
  font-size: 13px;
}

.library-footer {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
}

.reset-button:hover:not(:disabled) {
  border-color: var(--wall-focus);
  background: var(--wall-control-hover);
  color: var(--ui-accent);
}


.apply-button:not(:disabled):hover {
  background: var(--ui-action-hover);
  color: var(--ui-on-action);
}

@media (max-width: 620px) {
  .library-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .library-categories {
    display: flex;
    flex-wrap: wrap;
    padding: 6px;
    border-inline-end: 0;
    border-bottom: 1px solid var(--line);
  }

  .library-content {
    padding: 10px;
  }
}

@media (max-width: 370px) {
  .library-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
