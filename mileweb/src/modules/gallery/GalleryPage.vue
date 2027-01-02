<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppDialog from '@/components/AppDialog.vue'
import Icon from '@/components/Icon.vue'
import GalleryImage from '@/components/GalleryImage.vue'
import TablePagination from '@/components/TablePagination.vue'
import { DEFAULT_PAGE_SIZE } from '@/composables/usePagination'
import { ApiError } from '@/api/auth'
import {
  describeGalleryReference,
  galleryApi,
  type GalleryAsset,
  type GalleryFolder,
  type GalleryReference,
} from '@/api/gallery'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import {
  GALLERY_ASSIGNABLE_CATEGORIES,
  GALLERY_CATEGORIES,
  formatGalleryDate,
  formatGalleryDimensions,
  formatGallerySize,
  galleryCategoryName,
} from './galleryMeta'
import {
  GALLERY_ACCEPT,
  GALLERY_MAX_FILES,
  makeGalleryThumbnail,
  validateImageFile,
} from './imageTools'
import { invalidateGalleryBlob } from '@/composables/useGalleryBlobs'

const route = useRoute()
const router = useRouter()
const ui = useUi()
const store = useWorkspace()

const ownerId = computed(() => (store.isAccount ? store.accountId : null))
const loading = ref(false)
const loaded = ref(false)
const error = ref('')
const assets = ref<GalleryAsset[]>([])
const total = ref(0)
const folders = ref<GalleryFolder[]>([])
const query = ref('')
const category = ref('all')
const activeFolderId = ref<number | null>(null)
const fileType = ref('')
const sort = ref<'newest' | 'oldest' | 'name'>('newest')
const view = ref<'grid' | 'list'>('grid')
const pageNo = ref(1)
const pageSize = DEFAULT_PAGE_SIZE
const selected = ref(new Map<number, GalleryAsset>())
const uploading = ref(false)
const uploadLabel = ref('')
const dragging = ref(false)
const fileInput = ref<HTMLInputElement>()

const detailId = ref<number | null>(null)
const detail = ref<GalleryAsset | null>(null)
const references = ref<GalleryReference[]>([])
const referencesLoading = ref(false)
const detailLoading = ref(false)

const renameTarget = ref<GalleryAsset | null>(null)
const renameValue = ref('')
const renameError = ref('')
const moveTarget = ref<GalleryAsset | null>(null)
const moveCategories = ref<string[]>([])
const moveFolderId = ref<string>('')
const moveError = ref('')

const folderDialog = ref<{ mode: 'create' | 'edit'; folder?: GalleryFolder } | null>(null)
const folderName = ref('')
const folderCategory = ref('')
const folderParentId = ref('0')
const folderSort = ref(0)
const folderError = ref('')

const confirmState = ref<{
  title: string
  message: string
  button: string
  danger?: boolean
  action: () => Promise<void>
} | null>(null)
const blockedState = ref<{ title: string; message: string; references: { asset: string; position: string }[] } | null>(null)
const dialogBusy = ref(false)

let listTicket = 0
let searchTimer: ReturnType<typeof setTimeout> | undefined
let dragDepth = 0
let accountScope = 0

const selectedList = computed(() => [...selected.value.values()])
const selectedCount = computed(() => selected.value.size)
const allOnPageSelected = computed(() =>
  assets.value.length > 0 && assets.value.every((asset) => selected.value.has(asset.id)),
)
const activeFolder = computed(() => folders.value.find((folder) => folder.id === activeFolderId.value) ?? null)
const hasFilters = computed(() =>
  !!query.value.trim() || category.value !== 'all' || activeFolderId.value !== null || !!fileType.value,
)
const detailCategoryNames = computed(() =>
  (detail.value?.categoryCodes ?? []).map((code) => galleryCategoryName(code)),
)
// 模板中箭头回调内无法沿用 detail 的非空收窄，这里提前算出所在文件夹名称
const detailFolderName = computed(() => {
  const folderId = detail.value?.folderId ?? null
  if (folderId === null) return '未放入文件夹'
  return folders.value.find((folder) => folder.id === folderId)?.name ?? '未放入文件夹'
})
const fileTypes = ['PNG', 'JPEG', 'WEBP', 'GIF', 'SVG']

async function loadAssets() {
  if (ownerId.value === null) return
  const ticket = ++listTicket
  loading.value = true
  error.value = ''
  try {
    const result = await galleryApi.list({
      keyword: query.value.trim() || undefined,
      category: activeFolderId.value !== null ? 'all' : category.value,
      folderId: activeFolderId.value ?? undefined,
      fileType: fileType.value || undefined,
      sort: sort.value,
      pageNo: pageNo.value,
      pageSize,
    })
    if (ticket !== listTicket) return
    assets.value = result.list
    total.value = result.total
    loaded.value = true
    if (!result.list.length && result.total > 0 && pageNo.value > 1) {
      pageNo.value = Math.max(1, Math.ceil(result.total / pageSize))
    }
  } catch (cause) {
    if (ticket !== listTicket) return
    error.value = cause instanceof ApiError ? cause.message : '加载图库失败，请稍后重试'
    loaded.value = false
  } finally {
    if (ticket === listTicket) loading.value = false
  }
}

async function loadFolders() {
  if (ownerId.value === null) return
  try {
    folders.value = await galleryApi.folderList()
  } catch {
    folders.value = []
  }
}

function reloadAll() {
  void loadAssets()
  void loadFolders()
}

watch(ownerId, (owner, _previous, onCleanup) => {
  assets.value = []
  folders.value = []
  total.value = 0
  loaded.value = false
  error.value = ''
  selected.value = new Map()
  detailId.value = null
  detail.value = null
  references.value = []
  pageNo.value = 1
  activeFolderId.value = null
  category.value = 'all'
  query.value = ''
  fileType.value = ''
  if (owner !== null) reloadAll()
  onCleanup(() => {
    listTicket++
    accountScope++
  })
}, { immediate: true, flush: 'sync' })

watch(query, () => {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    pageNo.value = 1
    selected.value = new Map()
    void loadAssets()
  }, 220)
})
watch([category, fileType, sort], () => {
  pageNo.value = 1
  selected.value = new Map()
  void loadAssets()
})
watch(pageNo, () => {
  selected.value = new Map()
  void loadAssets()
})

function pickCategory(code: string) {
  activeFolderId.value = null
  category.value = code
}

function pickFolder(folder: GalleryFolder) {
  activeFolderId.value = folder.id
  category.value = 'all'
}

function clearFilters() {
  query.value = ''
  category.value = 'all'
  activeFolderId.value = null
  fileType.value = ''
}

// ---------- 上传 ----------

function openFilePicker() {
  if (uploading.value) return
  fileInput.value?.click()
}

async function handleFiles(fileList: File[]) {
  if (!fileList.length || uploading.value) return
  const errors = fileList.map(validateImageFile).filter(Boolean)
  if (errors.length) {
    ui.toast(errors[0])
    return
  }
  if (fileList.length > GALLERY_MAX_FILES) {
    ui.toast(`单次最多上传 ${GALLERY_MAX_FILES} 张图片`)
    return
  }
  const scope = accountScope
  uploading.value = true
  uploadLabel.value = `正在上传 ${fileList.length} 张图片…`
  try {
    const thumbnails = await Promise.all(fileList.map((file) => makeGalleryThumbnail(file)))
    const categoryCode = activeFolderId.value === null
      && category.value !== 'all'
      && category.value !== 'uncategorized'
      ? [category.value]
      : []
    const uploaded = await galleryApi.upload(fileList, thumbnails, {
      categoryCodes: categoryCode,
      folderId: activeFolderId.value,
    })
    if (scope !== accountScope) return
    ui.toast(`已上传 ${uploaded.length} 张图片`)
    pageNo.value = 1
    reloadAll()
  } catch (cause) {
    if (scope === accountScope) {
      ui.toast(cause instanceof ApiError ? cause.message : '上传失败，请稍后重试')
    }
  } finally {
    if (scope === accountScope) {
      uploading.value = false
      uploadLabel.value = ''
    }
  }
}

function onFileChange(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const files = [...(input.files ?? [])]
  input.value = ''
  void handleFiles(files)
}

function onDragEnter(event: DragEvent) {
  if (!event.dataTransfer?.types.includes('Files')) return
  dragDepth++
  dragging.value = true
}

function onDragLeave() {
  dragDepth = Math.max(0, dragDepth - 1)
  if (dragDepth === 0) dragging.value = false
}

function onDrop(event: DragEvent) {
  dragDepth = 0
  dragging.value = false
  const files = [...(event.dataTransfer?.files ?? [])]
  if (files.length) void handleFiles(files)
}

// ---------- 选择 ----------

function toggleSelect(asset: GalleryAsset) {
  const next = new Map(selected.value)
  if (next.has(asset.id)) next.delete(asset.id)
  else next.set(asset.id, asset)
  selected.value = next
}

function toggleSelectAll() {
  if (allOnPageSelected.value) {
    const next = new Map(selected.value)
    for (const asset of assets.value) next.delete(asset.id)
    selected.value = next
    return
  }
  const next = new Map(selected.value)
  for (const asset of assets.value) next.set(asset.id, asset)
  selected.value = next
}

function clearSelection() {
  selected.value = new Map()
}

// ---------- 详情与引用 ----------

async function loadReferences(assetId: number) {
  referencesLoading.value = true
  try {
    const list = await galleryApi.references(assetId)
    if (detailId.value === assetId) references.value = list
  } catch {
    if (detailId.value === assetId) references.value = []
  } finally {
    if (detailId.value === assetId) referencesLoading.value = false
  }
}

async function openDetail(asset: GalleryAsset) {
  detailId.value = asset.id
  detail.value = asset
  references.value = []
  void loadReferences(asset.id)
}

async function openDetailById(id: number) {
  detailId.value = id
  detail.value = assets.value.find((asset) => asset.id === id) ?? null
  detailLoading.value = true
  references.value = []
  try {
    const asset = await galleryApi.get(id)
    if (detailId.value === id) {
      detail.value = asset
      void loadReferences(id)
    }
  } catch (cause) {
    if (detailId.value === id) {
      detail.value = null
      ui.toast(cause instanceof ApiError ? cause.message : '素材不存在或已被删除')
      closeDetail()
    }
  } finally {
    if (detailId.value === id) detailLoading.value = false
  }
}

function closeDetail() {
  detailId.value = null
  detail.value = null
  references.value = []
  referencesLoading.value = false
  if (typeof route.query.asset === 'string') {
    const nextQuery = { ...route.query }
    delete nextQuery.asset
    void router.replace({ path: '/gallery', query: nextQuery })
  }
}

function isDetailOpen(asset: GalleryAsset) {
  return detailId.value === asset.id
}

function refreshDetailAndList(updated: GalleryAsset) {
  detail.value = updated
  assets.value = assets.value.map((item) => (item.id === updated.id ? updated : item))
  invalidateGalleryBlob(updated.id)
}

// ---------- 重命名 / 移动分类 ----------

function askRename(asset: GalleryAsset) {
  renameTarget.value = asset
  renameValue.value = asset.name
  renameError.value = ''
}

async function submitRename() {
  const target = renameTarget.value
  const name = renameValue.value.trim()
  if (!target) return
  if (!name) {
    renameError.value = '请填写素材名称'
    return
  }
  dialogBusy.value = true
  renameError.value = ''
  try {
    const updated = await galleryApi.update({
      id: target.id,
      name,
      categoryCodes: target.categoryCodes,
      folderId: target.folderId,
    })
    refreshDetailAndList(updated)
    if (selected.value.has(updated.id)) {
      const next = new Map(selected.value)
      next.set(updated.id, updated)
      selected.value = next
    }
    renameTarget.value = null
    ui.toast('素材名称已更新')
  } catch (cause) {
    renameError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    dialogBusy.value = false
  }
}

function askMove(asset: GalleryAsset) {
  moveTarget.value = asset
  moveCategories.value = [...asset.categoryCodes]
  moveFolderId.value = asset.folderId == null ? '' : String(asset.folderId)
  moveError.value = ''
}

function toggleMoveCategory(code: string) {
  moveCategories.value = moveCategories.value.includes(code)
    ? moveCategories.value.filter((item) => item !== code)
    : [...moveCategories.value, code]
}

async function submitMove() {
  const target = moveTarget.value
  if (!target) return
  dialogBusy.value = true
  moveError.value = ''
  try {
    const updated = await galleryApi.update({
      id: target.id,
      name: target.name,
      categoryCodes: moveCategories.value,
      folderId: moveFolderId.value ? Number(moveFolderId.value) : null,
    })
    refreshDetailAndList(updated)
    moveTarget.value = null
    void loadFolders()
    ui.toast('素材分类已更新')
  } catch (cause) {
    moveError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    dialogBusy.value = false
  }
}

// ---------- 文件夹管理 ----------

function askCreateFolder() {
  folderDialog.value = { mode: 'create' }
  folderName.value = ''
  folderCategory.value = category.value !== 'all' && category.value !== 'uncategorized' ? category.value : ''
  folderParentId.value = '0'
  folderSort.value = folders.value.length * 10
  folderError.value = ''
}

function askEditFolder(folder: GalleryFolder) {
  folderDialog.value = { mode: 'edit', folder }
  folderName.value = folder.name
  folderCategory.value = folder.categoryCode ?? ''
  folderParentId.value = String(folder.parentId ?? 0)
  folderSort.value = folder.sort
  folderError.value = ''
}

async function submitFolder() {
  const dialog = folderDialog.value
  const name = folderName.value.trim()
  if (!dialog) return
  if (!name) {
    folderError.value = '请填写文件夹名称'
    return
  }
  dialogBusy.value = true
  folderError.value = ''
  try {
    const parentId = Number(folderParentId.value) || 0
    if (dialog.mode === 'create') {
      const created = await galleryApi.folderCreate({
        name,
        parentId,
        categoryCode: folderCategory.value || null,
        sort: folderSort.value,
      })
      folders.value = [...folders.value, created]
      ui.toast(`已创建文件夹「${created.name}」`)
    } else if (dialog.folder) {
      await galleryApi.folderUpdate({
        id: dialog.folder.id,
        name,
        parentId,
        categoryCode: folderCategory.value || null,
        sort: folderSort.value,
      })
      ui.toast(`已保存文件夹「${name}」`)
    }
    folderDialog.value = null
    reloadAll()
  } catch (cause) {
    folderError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    dialogBusy.value = false
  }
}

function askDeleteFolder(folder: GalleryFolder) {
  confirmState.value = {
    title: '删除文件夹？',
    message: `将删除文件夹「${folder.name}」，文件夹内的 ${folder.assetCount} 张素材不会被删除，只会移出文件夹。`,
    button: '删除文件夹',
    danger: true,
    action: async () => {
      await galleryApi.folderRemove(folder.id)
      if (activeFolderId.value === folder.id) activeFolderId.value = null
      selected.value = new Map()
      ui.toast(`已删除文件夹「${folder.name}」`)
      reloadAll()
    },
  }
}

// ---------- 删除与引用保护 ----------

function positionOf(reference: GalleryReference) {
  return describeGalleryReference(reference)
}

async function showBlocked(assetNames: string[], positions: { asset: string; position: string }[]) {
  blockedState.value = {
    title: '素材正在被使用，无法删除',
    message: '以下素材正在被其他功能引用，请先解除引用或替换引用后再删除。',
    references: positions.length
      ? positions
      : assetNames.map((name) => ({ asset: name, position: '仍存在未解除的引用' })),
  }
  // 主动刷新引用详情，确保列出最新的使用位置。
  for (const asset of selectedList.value) {
    if (assetNames.includes(asset.name)) void loadReferences(asset.id)
  }
  if (detail.value && assetNames.includes(detail.value.name)) void loadReferences(detail.value.id)
}

async function gatherReferences(assetsToCheck: GalleryAsset[]) {
  const positions: { asset: string; position: string }[] = []
  for (const asset of assetsToCheck) {
    try {
      const list = await galleryApi.references(asset.id)
      for (const reference of list) positions.push({ asset: asset.name, position: positionOf(reference) })
    } catch {
      positions.push({ asset: asset.name, position: '仍存在未解除的引用' })
    }
  }
  return positions
}

async function askDelete(assetsToDelete: GalleryAsset[]) {
  if (!assetsToDelete.length) return
  const used = assetsToDelete.filter((asset) => asset.referenceCount > 0)
  if (used.length) {
    const positions = await gatherReferences(used)
    await showBlocked(used.map((asset) => asset.name), positions)
    return
  }
  const single = assetsToDelete.length === 1
  confirmState.value = {
    title: single ? '删除素材？' : `删除选中的 ${assetsToDelete.length} 张素材？`,
    message: single
      ? `将删除素材「${assetsToDelete[0].name}」及其原图与缩略图，删除后无法恢复。`
      : `将删除选中的 ${assetsToDelete.length} 张素材及其原图与缩略图，删除后无法恢复。`,
    button: '确认删除',
    danger: true,
    action: async () => {
      const ids = assetsToDelete.map((asset) => asset.id)
      try {
        await galleryApi.remove(ids)
      } catch (cause) {
        // 引用关系可能在列表加载后发生变化，按最新引用展示使用位置。
        const positions = await gatherReferences(assetsToDelete)
        blockedState.value = {
          title: '素材正在被使用，无法删除',
          message: cause instanceof ApiError ? cause.message : '删除失败，请先解除引用或替换引用。',
          references: positions,
        }
        void loadAssets()
        return
      }
      for (const id of ids) {
        invalidateGalleryBlob(id)
        selected.value.delete(id)
      }
      selected.value = new Map(selected.value)
      if (detail.value && ids.includes(detail.value.id)) closeDetail()
      ui.toast(single ? '素材已删除' : `已删除 ${ids.length} 张素材`)
      if (assets.value.length === ids.length && pageNo.value > 1) pageNo.value -= 1
      reloadAll()
    },
  }
}

function askDeleteSelection() {
  const list = [...selected.value.values()]
  if (!list.length) return
  void askDelete(list)
}

function deleteDetail() {
  if (detail.value) void askDelete([detail.value])
}

async function runConfirm() {
  const state = confirmState.value
  if (!state || dialogBusy.value) return
  dialogBusy.value = true
  try {
    await state.action()
    confirmState.value = null
  } catch (cause) {
    ui.toast(cause instanceof ApiError ? cause.message : '操作失败，请稍后重试')
  } finally {
    dialogBusy.value = false
  }
}

// ---------- 地址复制与下载 ----------

async function copyText(text: string) {
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // 浏览器未授予剪贴板权限时退回文本选区复制。
  }
  try {
    const area = document.createElement('textarea')
    area.value = text
    area.setAttribute('readonly', '')
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    const copied = document.execCommand('copy')
    area.remove()
    return copied
  } catch {
    return false
  }
}

async function copyAssetAddress(asset: GalleryAsset) {
  const base = `${location.origin}${location.pathname}`
  const address = `${base}#/gallery?asset=${asset.id}`
  const copied = await copyText(address)
  ui.toast(copied ? '已复制素材地址' : `素材地址：${address}`)
}

async function downloadAsset(asset: GalleryAsset) {
  try {
    const url = await galleryApi.downloadUrl(asset.id)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = asset.originalFileName || asset.name
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
    ui.toast(`已开始下载「${asset.name}」`)
  } catch (cause) {
    ui.toast(cause instanceof ApiError ? cause.message : '下载失败，请稍后重试')
  }
}

function resetSearch() {
  clearFilters()
}

function applyAssetQuery() {
  const value = route.query.asset
  if (typeof value === 'string' && /^\d+$/.test(value)) {
    void openDetailById(Number(value))
  } else if (detailId.value !== null && typeof value !== 'string') {
    detailId.value = null
    detail.value = null
    references.value = []
  }
}

watch(() => route.query.asset, applyAssetQuery)

onMounted(() => {
  applyAssetQuery()
})
onBeforeUnmount(() => {
  clearTimeout(searchTimer)
  listTicket++
  accountScope++
})

// 供模板使用的格式化函数直接引用元数据工具。
const formatSize = formatGallerySize
const formatDate = formatGalleryDate
const formatDims = formatGalleryDimensions
</script>

<template>
  <div
    class="gallery-page"
    @dragenter.prevent="onDragEnter"
    @dragover.prevent
    @dragleave="onDragLeave"
    @drop.prevent="onDrop"
  >
    <div v-if="dragging" class="gallery-drop" role="status">松开即可上传图片到我的图库</div>

    <header class="gallery-head">
      <div class="gallery-heading">
        <h2>我的图库</h2>
        <p>管理你的图片素材，在不同应用和场景中重复使用。</p>
      </div>
      <div class="gallery-head-actions">
        <input
          ref="fileInput"
          type="file"
          hidden
          multiple
          :accept="GALLERY_ACCEPT"
          aria-label="选择要上传的图片"
          @change="onFileChange"
        />
        <button type="button" class="btn" :disabled="!ownerId || uploading" @click="openFilePicker">
          <Icon name="share" :size="15" />{{ uploading ? uploadLabel : '上传图片' }}
        </button>
        <button type="button" class="btn btn-primary" :disabled="!ownerId" @click="askCreateFolder">
          <Icon name="plus" :size="15" />新建文件夹
        </button>
      </div>
    </header>

    <section v-if="!ownerId" class="gallery-empty">
      <strong>登录后管理我的图库</strong>
      <span>图库属于账号数据，登录后可上传图片并在不同应用中重复使用。</span>
    </section>

    <div v-else class="gallery-body" :class="{ 'has-detail': detailId !== null }">
      <nav class="gallery-cats" aria-label="图库分类">
        <div class="gallery-cats-title">分类</div>
        <button
          v-for="item in GALLERY_CATEGORIES"
          :key="item.code"
          type="button"
          class="gallery-cat"
          :aria-pressed="activeFolderId === null && category === item.code"
          @click="pickCategory(item.code)"
        >
          <Icon :name="item.icon" :size="16" />
          <span>{{ item.name }}</span>
        </button>

        <div class="gallery-cats-title folder-title">
          <span>文件夹</span>
          <button type="button" class="folder-add" aria-label="新建文件夹" title="新建文件夹" @click="askCreateFolder">
            <Icon name="plus" :size="14" />
          </button>
        </div>
        <p v-if="!folders.length" class="gallery-folder-empty">还没有文件夹</p>
        <div v-for="folder in folders" :key="folder.id" class="gallery-folder-row">
          <button
            type="button"
            class="gallery-cat folder-cat"
            :aria-pressed="activeFolderId === folder.id"
            :data-folder-id="folder.id"
            @click="pickFolder(folder)"
          >
            <Icon name="folder" :size="16" />
            <span class="folder-name">{{ folder.name }}</span>
            <span class="folder-count">{{ folder.assetCount }}</span>
          </button>
          <span class="folder-actions">
            <button type="button" :aria-label="`编辑文件夹 ${folder.name}`" title="编辑文件夹" @click="askEditFolder(folder)">
              <Icon name="edit" :size="13" />
            </button>
            <button type="button" :aria-label="`删除文件夹 ${folder.name}`" title="删除文件夹" @click="askDeleteFolder(folder)">
              <Icon name="trash" :size="13" />
            </button>
          </span>
        </div>
      </nav>

      <section class="gallery-main" aria-label="素材列表">
        <div class="gallery-toolbar">
          <label class="gallery-search">
            <Icon name="search" :size="15" />
            <input v-model="query" type="search" aria-label="搜索图库素材" placeholder="搜索图片名称…" />
          </label>
          <select v-model="fileType" class="gallery-filter" aria-label="按文件类型筛选">
            <option value="">全部格式</option>
            <option v-for="type in fileTypes" :key="type" :value="type">{{ type === 'JPEG' ? 'JPG' : type }}</option>
          </select>
          <select v-model="sort" class="gallery-filter" aria-label="素材排序">
            <option value="newest">最新上传</option>
            <option value="oldest">最早上传</option>
            <option value="name">按名称</option>
          </select>
          <div class="gallery-view-toggle" role="group" aria-label="布局切换">
            <button
              type="button"
              :aria-pressed="view === 'grid'"
              aria-label="网格视图"
              title="网格视图"
              @click="view = 'grid'"
            >
              <Icon name="grid" :size="15" />
            </button>
            <button
              type="button"
              :aria-pressed="view === 'list'"
              aria-label="列表视图"
              title="列表视图"
              @click="view = 'list'"
            >
              <Icon name="list" :size="15" />
            </button>
          </div>
        </div>

        <div v-if="assets.length || selectedCount" class="gallery-batchbar">
          <label class="gallery-select-all">
            <input type="checkbox" :checked="allOnPageSelected" aria-label="全选当前页素材" @change="toggleSelectAll" />
            <span>全选本页</span>
          </label>
          <span v-if="activeFolder" class="gallery-scope">
            当前文件夹：<strong>{{ activeFolder.name }}</strong>
            <button type="button" class="link-btn" @click="activeFolderId = null">查看全部</button>
          </span>
          <span v-else-if="category !== 'all'" class="gallery-scope">
            当前分类：<strong>{{ galleryCategoryName(category) }}</strong>
          </span>
          <span class="gallery-batch-actions">
            <template v-if="selectedCount">
              <span class="selected-count">已选 {{ selectedCount }} 张</span>
              <button type="button" class="btn btn-danger small" @click="askDeleteSelection">
                <Icon name="trash" :size="14" />批量删除
              </button>
              <button type="button" class="btn small" @click="clearSelection">取消选择</button>
            </template>
          </span>
        </div>

        <div v-if="loading && !loaded" class="gallery-empty" role="status">正在加载素材…</div>
        <div v-else-if="error && !assets.length" class="gallery-empty">
          <p role="alert">{{ error }}</p>
          <button type="button" class="btn" @click="loadAssets">重新加载</button>
        </div>
        <div v-else-if="loaded && !assets.length" class="gallery-empty">
          <template v-if="hasFilters || activeFolderId !== null">
            <strong>没有找到匹配的素材</strong>
            <span>试试更换关键词或筛选条件。</span>
            <button type="button" class="btn" @click="resetSearch">显示全部</button>
          </template>
          <template v-else>
            <strong>图库还没有素材</strong>
            <span>点击「上传图片」或把图片拖到这里，开始建立你的素材库。</span>
            <button type="button" class="btn btn-primary" @click="openFilePicker">
              <Icon name="share" :size="15" />上传第一张图片
            </button>
          </template>
        </div>

        <div v-else-if="view === 'grid'" class="gallery-grid" :class="{ loading }">
          <article
            v-for="asset in assets"
            :key="asset.id"
            class="gallery-card"
            :class="{ selected: selected.has(asset.id), active: isDetailOpen(asset) }"
            :data-id="asset.id"
            :data-name="asset.name"
          >
            <label class="gallery-check" @click.stop>
              <input
                type="checkbox"
                :checked="selected.has(asset.id)"
                :aria-label="`选择素材 ${asset.name}`"
                @change="toggleSelect(asset)"
              />
            </label>
            <button type="button" class="gallery-card-open" @click="openDetail(asset)">
              <span class="gallery-thumb">
                <GalleryImage :asset-id="asset.id" :alt="asset.name" />
              </span>
              <span class="gallery-card-info">
                <strong class="gallery-card-name">{{ asset.name }}</strong>
                <span class="gallery-card-meta">{{ asset.fileType }} · {{ formatDims(asset) }}</span>
                <span class="gallery-card-time">{{ formatDate(asset.createTime) }}</span>
              </span>
            </button>
            <div class="gallery-quick" @click.stop>
              <button type="button" :aria-label="`预览 ${asset.name}`" title="预览" @click="openDetail(asset)">
                <Icon name="search" :size="14" />
              </button>
              <button type="button" :aria-label="`复制 ${asset.name} 的地址`" title="复制图片地址" @click="copyAssetAddress(asset)">
                <Icon name="copy" :size="14" />
              </button>
              <button type="button" :aria-label="`重命名 ${asset.name}`" title="编辑名称" @click="askRename(asset)">
                <Icon name="edit" :size="14" />
              </button>
              <button type="button" class="danger" :aria-label="`删除 ${asset.name}`" title="删除" @click="askDelete([asset])">
                <Icon name="trash" :size="14" />
              </button>
            </div>
            <span v-if="asset.referenceCount > 0" class="gallery-ref-badge" :title="`被引用 ${asset.referenceCount} 处`">
              <Icon name="layers" :size="12" />{{ asset.referenceCount }}
            </span>
          </article>
        </div>

        <div v-else class="gallery-list" role="table" aria-label="素材列表">
          <div class="gallery-list-row head" role="row">
            <span role="columnheader" class="col-check"><input type="checkbox" :checked="allOnPageSelected" aria-label="全选当前页素材" @change="toggleSelectAll" /></span>
            <span role="columnheader" class="col-name">名称</span>
            <span role="columnheader" class="col-meta">格式</span>
            <span role="columnheader" class="col-meta">尺寸</span>
            <span role="columnheader" class="col-size">大小</span>
            <span role="columnheader" class="col-time">上传时间</span>
            <span role="columnheader" class="col-actions">操作</span>
          </div>
          <div
            v-for="asset in assets"
            :key="asset.id"
            class="gallery-list-row"
            :class="{ selected: selected.has(asset.id), active: isDetailOpen(asset) }"
            role="row"
            :data-id="asset.id"
            :data-name="asset.name"
          >
            <span class="col-check"><input type="checkbox" :checked="selected.has(asset.id)" :aria-label="`选择素材 ${asset.name}`" @change="toggleSelect(asset)" /></span>
            <button type="button" class="col-name list-open" @click="openDetail(asset)">
              <span class="list-thumb"><GalleryImage :asset-id="asset.id" :alt="asset.name" /></span>
              <span class="list-name">{{ asset.name }}</span>
              <span v-if="asset.referenceCount > 0" class="list-ref">引用 {{ asset.referenceCount }}</span>
            </button>
            <span class="col-meta">{{ asset.fileType }}</span>
            <span class="col-meta">{{ formatDims(asset) }}</span>
            <span class="col-size">{{ formatSize(asset.fileSize) }}</span>
            <span class="col-time">{{ formatDate(asset.createTime) }}</span>
            <span class="col-actions">
              <button type="button" :aria-label="`预览 ${asset.name}`" title="预览" @click="openDetail(asset)"><Icon name="search" :size="14" /></button>
              <button type="button" :aria-label="`复制 ${asset.name} 的地址`" title="复制素材地址" @click="copyAssetAddress(asset)"><Icon name="copy" :size="14" /></button>
              <button type="button" :aria-label="`重命名 ${asset.name}`" title="编辑名称" @click="askRename(asset)"><Icon name="edit" :size="14" /></button>
              <button type="button" class="danger" :aria-label="`删除 ${asset.name}`" title="删除" @click="askDelete([asset])"><Icon name="trash" :size="14" /></button>
            </span>
          </div>
        </div>

        <footer v-if="total > 0" class="gallery-footer">
          <span>共 {{ total }} 个素材</span>
          <TablePagination v-model:page="pageNo" :total="total" :page-size="pageSize" label="图库素材分页" />
        </footer>
      </section>

      <aside v-if="detailId !== null" class="gallery-detail" aria-label="素材详情">
        <template v-if="detail">
          <div class="detail-head">
            <strong>素材详情</strong>
            <button type="button" class="ui-icon-button" aria-label="关闭素材详情" @click="closeDetail">
              <Icon name="x" :size="16" />
            </button>
          </div>
          <div class="detail-preview" :class="{ tall: detail.height > detail.width }">
            <GalleryImage :key="`full-${detail.id}`" :asset-id="detail.id" variant="full" :alt="detail.name" />
          </div>
          <h3 class="detail-name">{{ detail.name }}</h3>
          <dl class="detail-facts">
            <dt>文件格式</dt>
            <dd>{{ detail.fileType }}</dd>
            <dt>文件大小</dt>
            <dd>{{ formatSize(detail.fileSize) }}</dd>
            <dt>图片尺寸</dt>
            <dd>{{ formatDims(detail) }}</dd>
            <dt>上传时间</dt>
            <dd>{{ formatDate(detail.createTime) }}</dd>
            <dt>所属分类</dt>
            <dd class="detail-tags">
              <span v-for="name in detailCategoryNames" :key="name" class="gallery-tag">{{ name }}</span>
              <span v-if="!detailCategoryNames.length" class="detail-muted">未分类</span>
            </dd>
            <dt>所在文件夹</dt>
            <dd>{{ detailFolderName }}</dd>
            <dt>使用位置</dt>
            <dd class="detail-usage">
              <span v-if="referencesLoading" class="detail-muted">正在读取使用位置…</span>
              <template v-else-if="references.length">
                <span v-for="reference in references" :key="reference.id" class="usage-item">
                  <Icon name="layers" :size="13" />{{ positionOf(reference) }}
                </span>
              </template>
              <span v-else class="detail-muted">暂未被引用</span>
            </dd>
          </dl>
          <div class="detail-actions">
            <button type="button" class="btn" @click="askRename(detail)">
              <Icon name="edit" :size="14" />修改名称
            </button>
            <button type="button" class="btn" @click="askMove(detail)">
              <Icon name="folder" :size="14" />移动分类
            </button>
            <button type="button" class="btn" @click="copyAssetAddress(detail)">
              <Icon name="copy" :size="14" />复制素材地址
            </button>
            <button type="button" class="btn" @click="downloadAsset(detail)">
              <Icon name="download" :size="14" />下载原图
            </button>
            <button type="button" class="btn btn-danger" @click="deleteDetail">
              <Icon name="trash" :size="14" />删除素材
            </button>
          </div>
        </template>
        <div v-else-if="detailLoading" class="gallery-empty" role="status">正在加载素材详情…</div>
      </aside>
    </div>

    <!-- 重命名素材 -->
    <AppDialog v-if="renameTarget" title="修改素材名称" :busy="dialogBusy" :close-action="() => (renameTarget = null)">
      <form class="gallery-dialog-form" @submit.prevent="submitRename">
        <label>
          素材名称
          <input v-model="renameValue" maxlength="128" required autofocus aria-label="素材名称" />
        </label>
        <p v-if="renameError" class="gallery-dialog-error" role="alert">{{ renameError }}</p>
        <div class="gallery-dialog-actions">
          <button type="button" class="btn" :disabled="dialogBusy" @click="renameTarget = null">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="dialogBusy || !renameValue.trim()">
            {{ dialogBusy ? '正在保存…' : '保存' }}
          </button>
        </div>
      </form>
    </AppDialog>

    <!-- 移动分类与文件夹 -->
    <AppDialog v-if="moveTarget" title="移动分类与文件夹" :busy="dialogBusy" :close-action="() => (moveTarget = null)">
      <form class="gallery-dialog-form" @submit.prevent="submitMove">
        <div class="gallery-move-cats">
          <span class="gallery-field-title">所属分类（可多选）</span>
          <label v-for="item in GALLERY_ASSIGNABLE_CATEGORIES" :key="item.code" class="gallery-check-chip">
            <input
              type="checkbox"
              :checked="moveCategories.includes(item.code)"
              @change="toggleMoveCategory(item.code)"
            />
            <span>{{ item.name }}</span>
          </label>
        </div>
        <label>
          所在文件夹
          <select v-model="moveFolderId" aria-label="所在文件夹">
            <option value="">不放入文件夹</option>
            <option v-for="folder in folders" :key="folder.id" :value="String(folder.id)">{{ folder.name }}</option>
          </select>
        </label>
        <p v-if="moveError" class="gallery-dialog-error" role="alert">{{ moveError }}</p>
        <div class="gallery-dialog-actions">
          <button type="button" class="btn" :disabled="dialogBusy" @click="moveTarget = null">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="dialogBusy">{{ dialogBusy ? '正在保存…' : '保存' }}</button>
        </div>
      </form>
    </AppDialog>

    <!-- 新建 / 编辑文件夹 -->
    <AppDialog
      v-if="folderDialog"
      :title="folderDialog.mode === 'create' ? '新建文件夹' : '编辑文件夹'"
      :busy="dialogBusy"
      :close-action="() => (folderDialog = null)"
    >
      <form class="gallery-dialog-form" @submit.prevent="submitFolder">
        <label>
          文件夹名称
          <input v-model="folderName" maxlength="32" required autofocus aria-label="文件夹名称" placeholder="例如：壁纸、安静书封面" />
        </label>
        <label>
          默认分类
          <select v-model="folderCategory" aria-label="文件夹默认分类">
            <option value="">不指定</option>
            <option v-for="item in GALLERY_ASSIGNABLE_CATEGORIES" :key="item.code" :value="item.code">{{ item.name }}</option>
          </select>
        </label>
        <label>
          上级文件夹
          <select v-model="folderParentId" aria-label="上级文件夹">
            <option value="0">根目录</option>
            <option
              v-for="folder in folders"
              :key="folder.id"
              :value="String(folder.id)"
              :disabled="folderDialog.mode === 'edit' && folder.id === folderDialog.folder?.id"
            >{{ folder.name }}</option>
          </select>
        </label>
        <label>
          排序值
          <input v-model.number="folderSort" type="number" min="0" max="9999" step="1" aria-label="文件夹排序值" />
        </label>
        <p v-if="folderError" class="gallery-dialog-error" role="alert">{{ folderError }}</p>
        <div class="gallery-dialog-actions">
          <button type="button" class="btn" :disabled="dialogBusy" @click="folderDialog = null">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="dialogBusy || !folderName.trim()">
            {{ dialogBusy ? '正在保存…' : '保存' }}
          </button>
        </div>
      </form>
    </AppDialog>

    <!-- 删除确认 -->
    <AppDialog
      v-if="confirmState"
      :title="confirmState.title"
      :busy="dialogBusy"
      :close-action="() => (confirmState = null)"
    >
      <div class="gallery-confirm">
        <p>{{ confirmState.message }}</p>
        <div class="gallery-dialog-actions">
          <button type="button" class="btn" :disabled="dialogBusy" @click="confirmState = null">取消</button>
          <button
            type="button"
            class="btn"
            :class="confirmState.danger ? 'btn-danger' : 'btn-primary'"
            :disabled="dialogBusy"
            @click="runConfirm"
          >
            {{ dialogBusy ? '正在处理…' : confirmState.button }}
          </button>
        </div>
      </div>
    </AppDialog>

    <!-- 引用保护提示 -->
    <AppDialog
      v-if="blockedState"
      :title="blockedState.title"
      :close-action="() => (blockedState = null)"
    >
      <div class="gallery-blocked">
        <p>{{ blockedState.message }}</p>
        <ul class="gallery-blocked-list" aria-label="素材使用位置">
          <li v-for="(item, index) in blockedState.references" :key="`${item.asset}-${index}`">
            <strong>{{ item.asset }}</strong>
            <span>{{ item.position }}</span>
          </li>
        </ul>
        <div class="gallery-dialog-actions">
          <button type="button" class="btn btn-primary" @click="blockedState = null">我知道了</button>
        </div>
      </div>
    </AppDialog>
  </div>
</template>

<style scoped lang="scss">
// 详细样式集中在全局 _gallery.scss，统一图库页面、选择器与交互场景的视觉规则。
</style>
