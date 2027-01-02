<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import Icon from '@/components/Icon.vue'
import GalleryImage from '@/components/GalleryImage.vue'
import TablePagination from '@/components/TablePagination.vue'
import { ApiError } from '@/api/auth'
import { galleryApi, type GalleryAsset } from '@/api/gallery'
import { finishGalleryPicker, useGalleryPickerState } from '@/composables/useGalleryPicker'
import { GALLERY_CATEGORIES, formatGalleryDimensions, galleryCategoryName } from './galleryMeta'
import { GALLERY_ACCEPT, GALLERY_MAX_FILES, makeGalleryThumbnail, validateImageFile } from './imageTools'

const state = useGalleryPickerState()
const dialog = ref<HTMLDialogElement>()
const fileInput = ref<HTMLInputElement>()
const assets = ref<GalleryAsset[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const uploading = ref(false)
const uploadMessage = ref('')
const query = ref('')
const category = ref('all')
const pageNo = ref(1)
const pageSize = 10
const selected = ref(new Map<number, GalleryAsset>())
const preview = ref(false)
const filterTypes = [
  { value: '', name: '全部格式' },
  { value: 'PNG', name: 'PNG' },
  { value: 'JPEG', name: 'JPG' },
  { value: 'WEBP', name: 'WEBP' },
  { value: 'GIF', name: 'GIF' },
  { value: 'SVG', name: 'SVG' },
]
const fileType = ref('')
let requestId = 0
let searchTimer: ReturnType<typeof setTimeout> | undefined

const selectedList = computed(() => [...selected.value.values()])
const previewAsset = computed(() =>
  selectedList.value.length === 1 && preview.value ? selectedList.value[0] : null,
)

async function load() {
  const current = ++requestId
  loading.value = true
  error.value = ''
  try {
    const result = await galleryApi.list({
      keyword: query.value.trim() || undefined,
      category: category.value,
      fileType: fileType.value || undefined,
      sort: 'newest',
      pageNo: pageNo.value,
      pageSize,
    })
    if (current !== requestId) return
    assets.value = result.list
    total.value = result.total
    // 已删除的素材不再保留在选择结果中。
    let changed = false
    for (const id of [...selected.value.keys()]) {
      if (!result.list.some((asset) => asset.id === id)) {
        // 当前页未出现不代表被删除，仅在显式校验失败时移除；此处保留跨页已选素材。
      }
    }
    if (changed) selected.value = new Map(selected.value)
  } catch (cause) {
    if (current === requestId) {
      error.value = cause instanceof ApiError ? cause.message : '加载素材失败，请稍后重试'
      assets.value = []
      total.value = 0
    }
  } finally {
    if (current === requestId) loading.value = false
  }
}

function resetAndLoad() {
  pageNo.value = 1
  void load()
}

watch(
  () => state.open,
  async (open) => {
    if (!open) {
      dialog.value?.close()
      return
    }
    query.value = ''
    category.value = state.category
    fileType.value = ''
    pageNo.value = 1
    preview.value = false
    error.value = ''
    uploadMessage.value = ''
    selected.value = new Map()
    const initial = state.initialIds
    if (initial.length) {
      for (const id of initial) {
        void galleryApi.get(id).then((asset) => {
          if (state.open && state.initialIds.includes(id)) {
            if (!state.multiple) selected.value = new Map([[asset.id, asset]])
            else selected.value.set(asset.id, asset)
          }
        }).catch(() => {})
      }
    }
    await nextTick()
    dialog.value?.showModal()
    void load()
  },
)

watch(category, () => resetAndLoad())
watch(fileType, () => resetAndLoad())
watch(query, () => {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(resetAndLoad, 220)
})
watch(pageNo, () => void load())

onBeforeUnmount(() => {
  clearTimeout(searchTimer)
  requestId++
})

function close() {
  finishGalleryPicker([])
}

function backdrop(event: MouseEvent) {
  if (event.target === dialog.value) close()
}

function toggleSelect(asset: GalleryAsset) {
  if (!state.multiple) {
    selected.value = new Map([[asset.id, asset]])
    preview.value = false
    return
  }
  const next = new Map(selected.value)
  if (next.has(asset.id)) next.delete(asset.id)
  else next.set(asset.id, asset)
  selected.value = next
}

function isSelected(id: number) {
  return selected.value.has(id)
}

function togglePreview(asset: GalleryAsset) {
  // 通过临时单选状态预览当前素材，返回列表时保留原选择。
  if (!isSelected(asset.id) && !state.multiple) selected.value = new Map([[asset.id, asset]])
  preview.value = !preview.value
  if (preview.value) {
    if (!selected.value.has(asset.id)) selected.value = new Map([[asset.id, asset]])
    else if (selectedList.value.length > 1) selected.value = new Map([[asset.id, asset]])
  }
}

function openPreview(asset: GalleryAsset) {
  if (!state.multiple) selected.value = new Map([[asset.id, asset]])
  else if (!selected.value.has(asset.id)) {
    const next = new Map(selected.value)
    next.set(asset.id, asset)
    selected.value = next
  }
  preview.value = true
}

async function uploadFiles(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const files = [...(input.files ?? [])]
  input.value = ''
  if (!files.length || uploading.value) return
  uploadMessage.value = ''
  if (files.length > GALLERY_MAX_FILES) {
    error.value = `单次最多上传 ${GALLERY_MAX_FILES} 张图片`
    return
  }
  const errors = files.map(validateImageFile).filter(Boolean)
  if (errors.length) {
    error.value = errors[0]
    return
  }
  uploading.value = true
  error.value = ''
  try {
    const thumbnails = await Promise.all(files.map((file) => makeGalleryThumbnail(file)))
    const categoryCode = category.value !== 'all' && category.value !== 'uncategorized' ? [category.value] : []
    const uploaded = await galleryApi.upload(files, thumbnails, { categoryCodes: categoryCode })
    uploadMessage.value = `已上传 ${uploaded.length} 张图片`
    await load()
    if (uploaded.length) {
      if (!state.multiple) selected.value = new Map([[uploaded[0].id, uploaded[0]]])
      else {
        const next = new Map(selected.value)
        for (const asset of uploaded) next.set(asset.id, asset)
        selected.value = next
      }
    }
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '上传失败，请稍后重试'
  } finally {
    uploading.value = false
  }
}

function confirm() {
  if (!selectedList.value.length) return
  finishGalleryPicker(selectedList.value)
}
</script>

<template>
  <dialog
    ref="dialog"
    class="gallery-picker"
    aria-label="素材选择器"
    @cancel.prevent="close"
    @click="backdrop"
  >
    <div class="picker-shell">
      <header class="picker-head">
        <div>
          <h2>{{ state.title }}</h2>
          <p>从我的图库选择素材，确认后返回素材 ID。</p>
        </div>
        <button type="button" class="ui-icon-button" aria-label="关闭素材选择器" @click="close">
          <Icon name="x" :size="18" />
        </button>
      </header>

      <div class="picker-toolbar">
        <label class="picker-search">
          <Icon name="search" :size="15" />
          <input v-model="query" type="search" aria-label="搜索图库素材" placeholder="搜索素材名称…" />
        </label>
        <select v-model="fileType" class="picker-select" aria-label="按格式筛选">
          <option v-for="item in filterTypes" :key="item.value" :value="item.value">{{ item.name }}</option>
        </select>
        <input
          ref="fileInput"
          type="file"
          hidden
          multiple
          :accept="GALLERY_ACCEPT"
          aria-label="上传新图片到图库"
          @change="uploadFiles"
        />
        <button type="button" class="btn" :disabled="uploading" @click="fileInput?.click()">
          <Icon name="plus" :size="15" />{{ uploading ? '正在上传…' : '上传新图片' }}
        </button>
      </div>

      <div class="picker-layout">
        <nav class="picker-cats" aria-label="素材分类">
          <button
            v-for="item in GALLERY_CATEGORIES"
            :key="item.code"
            type="button"
            :aria-pressed="category === item.code"
            @click="category = item.code"
          >
            <Icon :name="item.icon" :size="15" />{{ item.name }}
          </button>
        </nav>

        <section class="picker-main" aria-label="素材列表">
          <p v-if="error" class="picker-error" role="alert">{{ error }}</p>
          <p v-else-if="uploadMessage" class="picker-hint" role="status">{{ uploadMessage }}</p>

          <div v-if="previewAsset" class="picker-preview">
            <div class="picker-preview-image">
              <GalleryImage :key="previewAsset.id" :asset-id="previewAsset.id" variant="full" :alt="previewAsset.name" />
            </div>
            <div class="picker-preview-meta">
              <strong>{{ previewAsset.name }}</strong>
              <span>{{ previewAsset.fileType }} · {{ formatGalleryDimensions(previewAsset) }}</span>
            </div>
            <button type="button" class="btn" @click="preview = false">返回列表</button>
          </div>

          <template v-else>
            <div v-if="loading && !assets.length" class="picker-empty" role="status">正在加载素材…</div>
            <div v-else-if="!assets.length" class="picker-empty">
              <strong>没有找到素材</strong>
              <span>可以调整搜索条件，或直接上传新图片。</span>
            </div>
            <div v-else class="picker-grid" role="listbox" :aria-multiselectable="state.multiple" aria-label="图库素材">
              <article
                v-for="asset in assets"
                :key="asset.id"
                class="picker-card"
                :class="{ selected: isSelected(asset.id) }"
                role="option"
                :aria-selected="isSelected(asset.id)"
                :data-id="asset.id"
                :data-name="asset.name"
              >
                <button
                  type="button"
                  class="picker-card-main"
                  :aria-label="`${state.multiple ? (isSelected(asset.id) ? '取消选择' : '选择') : '选择'} ${asset.name}`"
                  @click="toggleSelect(asset)"
                >
                  <span class="picker-thumb">
                    <GalleryImage :asset-id="asset.id" :alt="asset.name" />
                  </span>
                  <span class="picker-name">{{ asset.name }}</span>
                  <span class="picker-meta">{{ asset.fileType }} · {{ formatGalleryDimensions(asset) }}</span>
                </button>
                <button
                  type="button"
                  class="picker-preview-btn"
                  :aria-label="`预览 ${asset.name}`"
                  title="预览图片"
                  @click="openPreview(asset)"
                >
                  <Icon name="search" :size="14" />
                </button>
                <span v-if="isSelected(asset.id)" class="picker-check" aria-hidden="true">
                  <Icon name="check" :size="13" />
                </span>
              </article>
            </div>
            <div class="picker-footer">
              <span>共 {{ total }} 个素材</span>
              <TablePagination v-model:page="pageNo" :total="total" :page-size="pageSize" label="素材选择器分页" />
            </div>
          </template>
        </section>
      </div>

      <footer class="picker-actions">
        <span class="picker-count" role="status">
          {{ selectedList.length
            ? `已选择 ${selectedList.length} 张${state.multiple ? '' : `：${selectedList[0].name}`}`
            : state.multiple ? '可同时选择多张素材' : '请选择一张素材' }}
        </span>
        <div class="picker-buttons">
          <button type="button" class="btn" @click="close">取消</button>
          <button type="button" class="btn btn-primary" :disabled="!selectedList.length" @click="confirm">
            确认选择
          </button>
        </div>
      </footer>
    </div>
  </dialog>
</template>

<style scoped lang="scss">
.gallery-picker {
  width: min(940px, calc(100% - 24px));
  max-height: min(760px, calc(100% - 32px));
  padding: 0;
  border: 1px solid var(--ui-border);
  border-radius: 16px;
  background: var(--ui-dialog);
  color: var(--ui-ink);
  box-shadow: var(--ui-dialog-shadow);
  overflow: hidden;

  &::backdrop {
    background: rgb(6 16 14 / 46%);
  }
}

.picker-shell {
  display: flex;
  flex-direction: column;
  max-height: min(760px, calc(100vh - 32px));
}

.picker-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 18px 20px 10px;

  h2 {
    margin: 0;
    font-size: 18px;
  }

  p {
    margin: 4px 0 0;
    color: var(--ui-muted);
    font-size: 12px;
  }
}

.picker-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 20px 12px;
}

.picker-search {
  display: flex;
  align-items: center;
  gap: 7px;
  flex: 1 1 220px;
  min-height: 36px;
  padding: 0 10px;
  border: 1px solid var(--ui-border);
  border-radius: 8px;
  background: var(--ui-field);
  color: var(--ui-muted);

  input {
    flex: 1;
    min-width: 0;
    border: 0;
    background: transparent;
    color: var(--ui-ink);
    outline: none;
    font: inherit;
  }
}

.picker-select {
  min-height: 36px;
  padding: 0 8px;
  border: 1px solid var(--ui-border);
  border-radius: 8px;
  background: var(--ui-control);
  color: var(--ui-ink);
  font: inherit;
}

.picker-layout {
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr);
  flex: 1;
  min-height: 0;
  border-top: 1px solid var(--ui-border);
}

.picker-cats {
  display: grid;
  align-content: start;
  gap: 4px;
  padding: 12px 10px;
  border-inline-end: 1px solid var(--ui-border);
  overflow: auto;

  button {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 8px 10px;
    border: 1px solid transparent;
    border-radius: 8px;
    background: transparent;
    color: var(--ui-muted);
    font: inherit;
    font-size: 13px;
    text-align: start;
    cursor: pointer;

    &:hover {
      background: var(--ui-control-hover);
      color: var(--ui-ink);
    }

    &[aria-pressed='true'] {
      border-color: var(--ui-border);
      background: var(--ui-control);
      color: var(--ui-accent);
      font-weight: 650;
    }
  }
}

.picker-main {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
  min-height: 260px;
  padding: 14px 16px;
  overflow: auto;
}

.picker-error {
  margin: 0;
  color: var(--ui-danger);
  font-size: 13px;
}

.picker-hint {
  margin: 0;
  color: var(--ui-muted);
  font-size: 12px;
}

.picker-empty {
  display: grid;
  flex: 1;
  place-content: center;
  gap: 4px;
  padding: 28px 12px;
  border: 1px dashed var(--ui-border);
  border-radius: 12px;
  color: var(--ui-muted);
  font-size: 13px;
  text-align: center;

  strong {
    color: var(--ui-ink);
  }
}

.picker-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  gap: 10px;
}

.picker-card {
  position: relative;
  border: 1px solid var(--ui-border);
  border-radius: 10px;
  background: var(--ui-control);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;

  &.selected {
    border-color: var(--ui-accent);
    box-shadow: 0 0 0 2px color-mix(in srgb, var(--ui-accent) 24%, transparent);
  }
}

.picker-card-main {
  display: grid;
  gap: 4px;
  width: 100%;
  padding: 8px;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: start;
  cursor: pointer;
}

.picker-thumb {
  display: block;
  overflow: hidden;
  aspect-ratio: 4 / 3;
  border-radius: 7px;
  background: var(--ui-field);

  :deep(.gallery-image) {
    display: flex;
    width: 100%;
    height: 100%;
  }

  :deep(img) {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.picker-name {
  overflow: hidden;
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.picker-meta {
  color: var(--ui-muted);
  font-size: 11px;
}

.picker-preview-btn {
  position: absolute;
  top: 6px;
  inset-inline-end: 6px;
  display: grid;
  width: 26px;
  height: 26px;
  padding: 0;
  place-items: center;
  border: 1px solid var(--ui-border);
  border-radius: 7px;
  background: color-mix(in srgb, var(--ui-dialog) 86%, transparent);
  color: var(--ui-ink);
  cursor: pointer;

  &:hover {
    color: var(--ui-accent);
  }
}

.picker-check {
  position: absolute;
  top: 6px;
  inset-inline-start: 6px;
  display: grid;
  width: 20px;
  height: 20px;
  place-items: center;
  border-radius: 50%;
  background: var(--ui-accent);
  color: var(--ui-dialog);
  pointer-events: none;
}

.picker-preview {
  display: grid;
  gap: 10px;
  justify-items: center;
}

.picker-preview-image {
  display: flex;
  width: 100%;
  max-height: 360px;
  padding: 12px;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  background: var(--ui-field);

  :deep(.gallery-image) {
    display: flex;
    max-width: 100%;
    max-height: 336px;
  }

  :deep(img) {
    max-width: 100%;
    max-height: 336px;
    object-fit: contain;
  }
}

.picker-preview-meta {
  display: grid;
  gap: 2px;
  justify-items: center;
  font-size: 12px;
  color: var(--ui-muted);

  strong {
    color: var(--ui-ink);
    font-size: 14px;
  }
}

.picker-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: auto;
  color: var(--ui-muted);
  font-size: 12px;
}

.picker-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  padding: 12px 20px;
  border-top: 1px solid var(--ui-border);
  background: var(--ui-field);
}

.picker-count {
  color: var(--ui-muted);
  font-size: 12px;
}

.picker-buttons {
  display: flex;
  gap: 8px;
}

@media (max-width: 640px) {
  .picker-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .picker-cats {
    display: flex;
    flex-wrap: wrap;
    border-inline-end: 0;
    border-bottom: 1px solid var(--ui-border);
  }
}
</style>
