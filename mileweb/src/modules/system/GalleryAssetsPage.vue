<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { describeGalleryReference, type GalleryReference } from '@/api/gallery'
import { galleryAdminApi, type AdminGalleryAsset, type AdminGalleryOwner } from '@/api/galleryAdmin'
import GalleryImage from '@/components/GalleryImage.vue'
import Icon from '@/components/Icon.vue'
import TablePagination from '@/components/TablePagination.vue'
import TableRowActions, { type RowAction } from '@/components/TableRowActions.vue'
import { DEFAULT_PAGE_SIZE } from '@/composables/usePagination'
import { invalidateGalleryBlob } from '@/composables/useGalleryBlobs'
import {
  GALLERY_CATEGORIES,
  GALLERY_FILE_TYPES,
  formatGalleryDate,
  formatGalleryDimensions,
  formatGallerySize,
  galleryCategoryName,
} from '@/modules/gallery/galleryMeta'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import SystemPanel from './SystemPanel.vue'
import { useSystemPanel } from './useSystemPanel'

const ui = useUi()
const menu = useMenu()
const { panel, openPanel, closePanel } =
  useSystemPanel<'assetDetail' | 'assetDelete'>()

const assets = ref<AdminGalleryAsset[]>([])
const owners = ref<AdminGalleryOwner[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = DEFAULT_PAGE_SIZE

const keyword = ref('')
const ownerId = ref<number | ''>('')
const category = ref('all')
const fileType = ref('')
const sort = ref<'newest' | 'oldest' | 'name'>('newest')

const loading = ref(false)
const loaded = ref(false)
const error = ref('')
const needsLogin = ref(false)
const saving = ref(false)
const downloadingId = ref<number | null>(null)

const selected = ref<AdminGalleryAsset | null>(null)
const references = ref<GalleryReference[]>([])
const refsLoading = ref(false)
const refsError = ref('')
const deleteReferences = ref<GalleryReference[]>([])
const deleteError = ref('')
let listTicket = 0
let refsTicket = 0

const canDelete = computed(() => menu.canWrite('gallery:asset:delete', true))
const categoryOptions = computed(() => GALLERY_CATEGORIES.filter((item) => item.code !== 'all'))
const hasFilters = computed(
  () =>
    !!keyword.value.trim() ||
    ownerId.value !== '' ||
    category.value !== 'all' ||
    !!fileType.value ||
    sort.value !== 'newest',
)
const blockedDelete = computed(
  () => (selected.value?.referenceCount ?? 0) > 0 || deleteReferences.value.length > 0,
)

function ownerLabel(owner: AdminGalleryOwner): string {
  const name = owner.ownerName || `账号 #${owner.ownerId}`
  const code = owner.ownerCode ? ` (${owner.ownerCode})` : ''
  return `${name}${code} · ${owner.assetCount}`
}

function assetOwnerLabel(asset: AdminGalleryAsset): string {
  return asset.ownerName || `账号 #${asset.ownerId}`
}

function assetCategories(asset: AdminGalleryAsset): string[] {
  return asset.categoryCodes.length ? asset.categoryCodes : ['uncategorized']
}

function formatDims(asset: AdminGalleryAsset): string {
  return formatGalleryDimensions({ width: asset.width, height: asset.height, fileType: asset.fileType })
}

async function load(targetPage = page.value) {
  const ticket = ++listTicket
  loading.value = true
  error.value = ''
  needsLogin.value = false
  try {
    const data = await galleryAdminApi.page({
      keyword: keyword.value.trim() || undefined,
      ownerId: ownerId.value === '' ? undefined : ownerId.value,
      category: category.value,
      fileType: fileType.value || undefined,
      sort: sort.value,
      pageNo: targetPage,
      pageSize,
    })
    if (ticket !== listTicket) return
    assets.value = data.list
    total.value = data.total
    page.value = targetPage
    loaded.value = true
  } catch (cause) {
    if (ticket !== listTicket) return
    loaded.value = false
    needsLogin.value = cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value = cause instanceof ApiError ? cause.message : '无法加载素材列表，请稍后重试'
  } finally {
    if (ticket === listTicket) loading.value = false
  }
}

async function loadOwners() {
  try {
    owners.value = await galleryAdminApi.owners()
  } catch {
    owners.value = []
  }
}

function refresh() {
  void load(page.value)
  void loadOwners()
}

function search() {
  void load(1)
}

function resetFilters() {
  keyword.value = ''
  ownerId.value = ''
  category.value = 'all'
  fileType.value = ''
  sort.value = 'newest'
  void load(1)
}

function changePage(next: number) {
  void load(next)
}

async function loadAssetReferences(asset: AdminGalleryAsset, target: 'detail' | 'delete') {
  const ticket = ++refsTicket
  if (target === 'detail') {
    references.value = []
    refsLoading.value = true
    refsError.value = ''
  } else {
    deleteReferences.value = []
  }
  try {
    const list = await galleryAdminApi.references(asset.id)
    if (ticket !== refsTicket) return
    if (target === 'detail') references.value = list
    else deleteReferences.value = list
  } catch (cause) {
    if (ticket !== refsTicket) return
    if (target === 'detail') refsError.value = cause instanceof ApiError ? cause.message : '无法加载使用位置'
  } finally {
    if (ticket === refsTicket && target === 'detail') refsLoading.value = false
  }
}

function openDetail(asset: AdminGalleryAsset) {
  selected.value = asset
  openPanel('assetDetail')
  void loadAssetReferences(asset, 'detail')
}

function askDelete(asset: AdminGalleryAsset) {
  selected.value = asset
  deleteError.value = ''
  deleteReferences.value = []
  openPanel('assetDelete')
  if (asset.referenceCount > 0) void loadAssetReferences(asset, 'delete')
}

async function confirmDelete() {
  const asset = selected.value
  if (!asset || saving.value) return
  saving.value = true
  deleteError.value = ''
  try {
    await galleryAdminApi.remove([asset.id])
    invalidateGalleryBlob(asset.id)
    ui.toast('素材已删除')
    const nextPage = assets.value.length === 1 && page.value > 1 ? page.value - 1 : page.value
    closePanel()
    await load(nextPage)
    void loadOwners()
  } catch (cause) {
    deleteError.value = cause instanceof ApiError ? cause.message : '删除失败，请稍后重试'
    // 引用保护返回 409 时补充展示具体使用位置。
    if (cause instanceof ApiError && cause.code === 409) void loadAssetReferences(asset, 'delete')
  } finally {
    saving.value = false
  }
}

async function download(asset: AdminGalleryAsset) {
  if (downloadingId.value !== null) return
  downloadingId.value = asset.id
  try {
    const url = await galleryAdminApi.downloadUrl(asset.id)
    const link = document.createElement('a')
    link.href = url
    link.download = asset.originalFileName || asset.name
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
  } catch (cause) {
    ui.toast(cause instanceof ApiError ? cause.message : '下载失败，请稍后重试')
  } finally {
    downloadingId.value = null
  }
}

function rowActions(asset: AdminGalleryAsset): RowAction[] {
  return [
    { key: 'detail', label: '详情', onClick: () => openDetail(asset) },
    { key: 'download', label: '下载', onClick: () => void download(asset) },
    {
      key: 'delete',
      label: '删除',
      danger: true,
      disabled: !canDelete.value,
      title: canDelete.value ? '' : '需要 super_admin 角色与 gallery:asset:delete 权限',
      onClick: () => askDelete(asset),
    },
  ]
}

onMounted(() => {
  void load(1)
  void loadOwners()
})
</script>

<template>
  <div class="sys-page">
    <div v-show="!panel" class="sys-page-list">
      <form class="bar-row" @submit.prevent="search">
        <div class="bar-filters">
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input
              v-model="keyword"
              type="search"
              placeholder="按素材名称或文件名搜索…"
              aria-label="搜索图库素材"
            />
          </label>
          <select v-model="ownerId" class="filter" aria-label="所属账号" @change="search">
            <option value="">全部账号</option>
            <option v-for="owner in owners" :key="owner.ownerId" :value="owner.ownerId">
              {{ ownerLabel(owner) }}
            </option>
          </select>
          <select v-model="category" class="filter" aria-label="空间分类" @change="search">
            <option value="all">全部分类</option>
            <option v-for="item in categoryOptions" :key="item.code" :value="item.code">
              {{ item.name }}
            </option>
          </select>
          <select v-model="fileType" class="filter" aria-label="图片格式" @change="search">
            <option value="">全部格式</option>
            <option v-for="type in GALLERY_FILE_TYPES" :key="type" :value="type">
              {{ type === 'JPEG' ? 'JPG' : type }}
            </option>
          </select>
          <select v-model="sort" class="filter" aria-label="素材排序" @change="search">
            <option value="newest">最新上传</option>
            <option value="oldest">最早上传</option>
            <option value="name">按名称</option>
          </select>
          <button type="submit" class="btn" :disabled="loading">查询</button>
          <button type="button" class="btn" :disabled="loading" @click="resetFilters">重置</button>
        </div>
        <div class="bar-actions">
          <button type="button" class="btn" :disabled="loading || saving" @click="refresh">刷新</button>
        </div>
      </form>

      <section class="apps-panel" aria-label="素材列表" :aria-busy="loading">
        <div v-if="menu.permissionsLoaded && !menu.isSuperAdmin" class="sys-notice">
          <Icon name="shield" :size="15" />
          <span>当前账号非超级管理员，素材删除仅对超级管理员开放；仍可查看全部账号的素材与引用信息。</span>
        </div>

        <p v-if="loading && !loaded" class="empty" role="status">正在加载素材…</p>
        <div v-else-if="error" class="empty sys-error-state">
          <p role="alert">{{ error }}</p>
          <button v-if="needsLogin" class="btn" @click="ui.open('login')">重新登录</button>
        </div>
        <p v-else-if="!assets.length" class="empty">
          {{ hasFilters ? '没有符合条件的素材' : '暂无素材' }}
        </p>

        <div v-else class="sys-table-wrap">
          <table class="sys-table sys-table--gallery">
            <colgroup>
              <col class="col-thumb" />
              <col class="col-name" />
              <col class="col-owner" />
              <col class="col-category" />
              <col class="col-folder" />
              <col class="col-meta" />
              <col class="col-size" />
              <col class="col-ref" />
              <col class="col-time" />
              <col class="col-actions" />
            </colgroup>
            <thead>
              <tr>
                <th>预览</th>
                <th>素材名称</th>
                <th>所属账号</th>
                <th>空间分类</th>
                <th>文件夹</th>
                <th>格式 / 尺寸</th>
                <th>大小</th>
                <th>引用</th>
                <th>上传时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="asset in assets" :key="asset.id" :data-id="asset.id">
                <td>
                  <span class="admin-asset-thumb">
                    <GalleryImage :asset-id="asset.id" scope="admin" :alt="asset.name" />
                  </span>
                </td>
                <td>
                  <div class="sys-tree-name" :title="asset.name"><span>{{ asset.name }}</span></div>
                  <span class="sys-muted admin-asset-file" :title="asset.originalFileName">
                    {{ asset.originalFileName }}
                  </span>
                </td>
                <td>
                  <div class="admin-owner">
                    <strong>{{ assetOwnerLabel(asset) }}</strong>
                    <span class="sys-muted">
                      <template v-if="asset.ownerCode">{{ asset.ownerCode }} · </template>#{{ asset.ownerId }}
                    </span>
                  </div>
                </td>
                <td>
                  <span class="sys-badges">
                    <span v-for="code in assetCategories(asset)" :key="code" class="sys-badge">
                      {{ galleryCategoryName(code) }}
                    </span>
                  </span>
                </td>
                <td :title="asset.folderName || ''">{{ asset.folderName || '—' }}</td>
                <td>{{ asset.fileType }}<span class="sys-muted"> · {{ formatDims(asset) }}</span></td>
                <td>{{ formatGallerySize(asset.fileSize) }}</td>
                <td>
                  <span class="status" :class="asset.referenceCount > 0 ? 'on' : 'off'">
                    {{ asset.referenceCount }} 处
                  </span>
                </td>
                <td class="sys-muted">{{ formatGalleryDate(asset.createTime) }}</td>
                <td>
                  <TableRowActions :actions="rowActions(asset)" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="loaded" class="app-footer">
          <span aria-live="polite">共 {{ total }} 个素材</span>
          <TablePagination
            :page="page"
            :total="total"
            :page-size="pageSize"
            :disabled="loading"
            label="素材管理分页"
            @update:page="changePage"
          />
        </div>
      </section>
    </div>

    <SystemPanel
      v-if="panel === 'assetDetail' && selected"
      :title="`素材详情 · ${selected.name}`"
      @back="closePanel"
    >
      <div class="admin-asset-detail">
        <div class="admin-asset-preview">
          <GalleryImage :asset-id="selected.id" variant="full" scope="admin" :alt="selected.name" />
        </div>
        <dl class="admin-asset-meta">
          <dt>素材名称</dt>
          <dd>{{ selected.name }}</dd>
          <dt>原始文件</dt>
          <dd>{{ selected.originalFileName }}</dd>
          <dt>所属账号</dt>
          <dd>
            {{ assetOwnerLabel(selected) }}
            <span class="sys-muted">
              <template v-if="selected.ownerCode">{{ selected.ownerCode }} · </template>#{{ selected.ownerId }}
            </span>
          </dd>
          <dt>空间分类</dt>
          <dd>
            <span class="sys-badges">
              <span v-for="code in assetCategories(selected)" :key="code" class="sys-badge">
                {{ galleryCategoryName(code) }}
              </span>
            </span>
          </dd>
          <dt>所在文件夹</dt>
          <dd>{{ selected.folderName || '未放入文件夹' }}</dd>
          <dt>格式</dt>
          <dd>{{ selected.fileType }}</dd>
          <dt>尺寸</dt>
          <dd>{{ formatDims(selected) }}</dd>
          <dt>大小</dt>
          <dd>{{ formatGallerySize(selected.fileSize) }}</dd>
          <dt>上传时间</dt>
          <dd>{{ formatGalleryDate(selected.createTime) }}</dd>
          <dt>更新时间</dt>
          <dd>{{ formatGalleryDate(selected.updateTime) }}</dd>
          <template v-if="selected.sourceAssetId">
            <dt>来源素材</dt>
            <dd>#{{ selected.sourceAssetId }}</dd>
          </template>
        </dl>
      </div>

      <section class="admin-asset-refs" aria-label="使用位置">
        <h3>
          使用位置
          <span class="sys-muted">（{{ references.length }} 处）</span>
        </h3>
        <p v-if="refsLoading" class="sys-muted" role="status">正在加载使用位置…</p>
        <p v-else-if="refsError" class="access-error" role="alert">{{ refsError }}</p>
        <p v-else-if="!references.length" class="sys-muted">暂未被任何业务引用。</p>
        <ul v-else class="admin-asset-ref-list">
          <li v-for="ref in references" :key="ref.id">
            <span class="sys-badge">{{ ref.businessType }}</span>
            <span>{{ describeGalleryReference(ref) }}</span>
          </li>
        </ul>
      </section>

      <div class="sys-panel-actions">
        <button
          type="button"
          class="btn"
          :disabled="downloadingId === selected.id"
          @click="download(selected)"
        >
          <Icon name="download" :size="15" />{{ downloadingId === selected.id ? '正在准备下载…' : '下载原图' }}
        </button>
        <button
          type="button"
          class="btn btn-danger"
          :disabled="!canDelete"
          :title="canDelete ? '' : '需要 super_admin 角色与 gallery:asset:delete 权限'"
          @click="askDelete(selected)"
        >
          <Icon name="trash" :size="15" />删除素材
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      v-if="panel === 'assetDelete' && selected"
      title="删除素材？"
      :busy="saving"
      @back="closePanel"
    >
      <template v-if="blockedDelete">
        <p>素材「{{ selected.name }}」正在被使用，无法直接删除，请先在对应业务中解除引用或替换引用后再删除。</p>
        <ul v-if="deleteReferences.length" class="admin-asset-ref-list" aria-label="使用位置">
          <li v-for="ref in deleteReferences" :key="ref.id">
            <span class="sys-badge">{{ ref.businessType }}</span>
            <span>{{ describeGalleryReference(ref) }}</span>
          </li>
        </ul>
        <p v-else class="sys-muted" role="status">正在加载使用位置…</p>
      </template>
      <p v-else>
        确认删除素材「{{ selected.name }}」（所属账号：{{ assetOwnerLabel(selected) }}）？删除后无法恢复。
      </p>
      <p v-if="deleteError" class="access-error" role="alert">{{ deleteError }}</p>
      <div class="sys-panel-actions">
        <button type="button" class="btn" :disabled="saving" @click="closePanel()">
          {{ blockedDelete ? '关闭' : '取消' }}
        </button>
        <button
          v-if="!blockedDelete"
          type="button"
          class="btn btn-danger"
          :disabled="saving || !canDelete"
          @click="confirmDelete"
        >
          {{ saving ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </SystemPanel>
  </div>
</template>
