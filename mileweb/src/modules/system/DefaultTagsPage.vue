<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ApiError } from '@/api/auth'
import { defaultTagApi, type DefaultTag } from '@/api/defaultTags'
import { tagColors } from '@/api/deskTags'
import Icon from '@/components/Icon.vue'
import TablePagination from '@/components/TablePagination.vue'
import TableRowActions, { type RowAction } from '@/components/TableRowActions.vue'
import { usePagination } from '@/composables/usePagination'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import SystemPanel from './SystemPanel.vue'
import { useSystemPanel } from './useSystemPanel'
import {
  cleanDefaultTagGroupName,
  cleanDefaultTagName,
  defaultTagHostname,
  defaultTagIconCandidates,
  normalizeDefaultTagUrl,
  parseDefaultTagJson,
  type DefaultTagParseResult,
} from './defaultTagImport'

const ui = useUi()
const menu = useMenu()
const { panel, openPanel, closePanel } =
  useSystemPanel<'defaultTagEditor' | 'defaultTagImport' | 'defaultTagStatus' | 'defaultTagDelete'>()

const tags = ref<DefaultTag[]>([])
const loading = ref(false)
const loaded = ref(false)
const error = ref('')
const needsLogin = ref(false)
const saving = ref(false)
const formError = ref('')
const query = ref('')

const canCreate = computed(() => menu.canWrite('app:default-tag:create', true))
const canUpdate = computed(() => menu.canWrite('app:default-tag:update', true))
const canDelete = computed(() => menu.canWrite('app:default-tag:delete', true))

const filtered = computed(() => {
  const key = query.value.trim().toLowerCase()
  if (!key) return tags.value
  return tags.value.filter((tag) =>
    (tag.name + ' ' + tag.url + ' ' + (tag.groupName ?? '')).toLowerCase().includes(key),
  )
})
const { page, pageSize } = usePagination(() => filtered.value.length)
const paged = computed(() =>
  filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize),
)
const groupOptions = computed(() => [
  ...new Set(tags.value.map((tag) => tag.groupName).filter((name): name is string => !!name)),
])
const missingCount = computed(
  () => tags.value.filter((tag) => !tag.icon && tag.status === 'ENABLED').length,
)
watch(query, () => {
  page.value = 1
})

const brokenIcons = ref<Record<number, boolean>>({})
function markBroken(id: number) {
  brokenIcons.value[id] = true
}

const dateFormat = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
function timeLabel(value: string | null | undefined) {
  return value ? dateFormat.format(new Date(value)) : '—'
}
/** 标签底色较浅时使用深色文字，与桌面标签的文字对比规则一致。 */
function inkFor(color: string) {
  const hex = color.replace('#', '')
  if (!/^[0-9a-f]{6}$/i.test(hex)) return '#fff'
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
  return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.6 ? '#202d27' : '#fff'
}

async function load() {
  if (loading.value) return
  loading.value = true
  error.value = ''
  needsLogin.value = false
  try {
    tags.value = await defaultTagApi.list()
    loaded.value = true
    brokenIcons.value = {}
  } catch (cause) {
    loaded.value = false
    needsLogin.value = cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value = cause instanceof ApiError ? cause.message : '无法加载默认标签，请稍后重试'
  } finally {
    loading.value = false
  }
}

// ---------- 图标：按网址探测 + 本地上传裁剪 ----------

const ICON_PROBE_TIMEOUT = 4000

/** 探测图片地址是否可加载：只有真正解码成功的候选图标才会被保存。 */
function probeIcon(url: string): Promise<boolean> {
  return new Promise((resolve) => {
    const image = new Image()
    let settled = false
    let timer = 0
    const finish = (ok: boolean) => {
      if (settled) return
      settled = true
      window.clearTimeout(timer)
      image.onload = null
      image.onerror = null
      resolve(ok)
    }
    image.onload = () => finish(true)
    image.onerror = () => finish(false)
    timer = window.setTimeout(() => finish(false), ICON_PROBE_TIMEOUT)
    image.src = url
  })
}

/** 依次探测站点 favicon 与公共图标服务，返回首个可加载的图标地址。 */
async function fetchIconFor(url: string): Promise<string> {
  for (const candidate of defaultTagIconCandidates(url)) {
    if (await probeIcon(candidate)) return candidate
  }
  return ''
}

/** 将上传图片居中裁剪为 64×64 PNG Data URL，与桌面标签上传逻辑一致。 */
async function readIconFile(file: File): Promise<string> {
  if (!file.type.startsWith('image/') || file.size > 2 * 1024 * 1024) {
    throw new Error('请选择不超过 2 MB 的图片')
  }
  const source = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = source
    try {
      await image.decode()
    } catch {
      throw new Error('图片无法读取，请换一张试试')
    }
    const side = Math.min(image.naturalWidth, image.naturalHeight)
    if (!side) throw new Error('图片无法读取，请换一张试试')
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 64
    const context = canvas.getContext('2d')
    if (!context) throw new Error('当前浏览器不支持图片处理')
    context.drawImage(
      image,
      (image.naturalWidth - side) / 2,
      (image.naturalHeight - side) / 2,
      side,
      side,
      0,
      0,
      64,
      64,
    )
    return canvas.toDataURL('image/png')
  } finally {
    URL.revokeObjectURL(source)
  }
}

// ---------- 新增 / 编辑 ----------

const selected = ref<DefaultTag>()
const iconBroken = ref(false)
const editorIconBusy = ref(false)
const editorIconInput = ref<HTMLInputElement>()
const form = ref({ name: '', url: '', icon: '', color: '', groupName: '', sort: 0, visible: true })

function nextSort() {
  return tags.value.reduce((max, tag) => Math.max(max, tag.sort), 0) + 10
}

function openEditor(tag?: DefaultTag) {
  selected.value = tag
  form.value = {
    name: tag?.name ?? '',
    url: tag?.url ?? '',
    icon: tag?.icon ?? '',
    color: tag?.color ?? '',
    groupName: tag?.groupName ?? '',
    sort: tag?.sort ?? nextSort(),
    visible: tag?.visible ?? true,
  }
  formError.value = ''
  iconBroken.value = false
  editorIconBusy.value = false
  openPanel('defaultTagEditor')
}

async function pickEditorIcon() {
  if (editorIconBusy.value) return
  const url = normalizeDefaultTagUrl(form.value.url)
  if (!url) {
    formError.value = '请先填写有效的网址，例如 https://example.com'
    return
  }
  editorIconBusy.value = true
  formError.value = ''
  try {
    const icon = await fetchIconFor(url)
    if (!icon) {
      formError.value = '未获取到网站图标，可上传图片自定义'
      return
    }
    form.value.icon = icon
    iconBroken.value = false
    if (!form.value.name.trim()) form.value.name = defaultTagHostname(url)
  } finally {
    editorIconBusy.value = false
  }
}

function clearEditorIcon() {
  form.value.icon = ''
  iconBroken.value = false
}

async function handleEditorIconFile(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  editorIconBusy.value = true
  formError.value = ''
  try {
    form.value.icon = await readIconFile(file)
    iconBroken.value = false
  } catch (cause) {
    formError.value = cause instanceof Error ? cause.message : '图片无法读取，请换一张试试'
  } finally {
    editorIconBusy.value = false
  }
}

async function saveTag() {
  if (saving.value) return
  const name = cleanDefaultTagName(form.value.name)
  if (!name) {
    formError.value = '请输入标签名称'
    return
  }
  const url = normalizeDefaultTagUrl(form.value.url)
  if (!url) {
    formError.value = '请输入有效的网址，例如 https://example.com'
    return
  }
  const sort = Number(form.value.sort)
  if (!Number.isInteger(sort) || sort < 0 || sort > 9999) {
    formError.value = '排序值需为 0 到 9999 的整数'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const payload = {
      name,
      url,
      icon: form.value.icon,
      color: form.value.color,
      groupName: cleanDefaultTagGroupName(form.value.groupName),
      sort,
      visible: form.value.visible,
    }
    if (selected.value) {
      await defaultTagApi.update({ id: selected.value.id, ...payload })
      ui.toast('默认标签已更新')
    } else {
      await defaultTagApi.create(payload)
      ui.toast('默认标签已创建')
    }
    await load()
    if (panel.value === 'defaultTagEditor') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

// ---------- 列表行图标操作 ----------

const rowBusyId = ref<number | null>(null)
const rowIconInput = ref<HTMLInputElement>()
const rowIconTarget = ref<DefaultTag>()
const batchBusy = ref(false)
const batchProgress = ref({ done: 0, total: 0 })

/** 更新单个标签图标，其余字段原样回写，避免覆盖管理端刚修改的内容。 */
async function saveRowIcon(tag: DefaultTag, icon: string) {
  await defaultTagApi.update({
    id: tag.id,
    name: tag.name,
    url: tag.url,
    icon,
    color: tag.color ?? '',
    groupName: tag.groupName ?? '',
    sort: tag.sort,
    visible: tag.visible !== false,
  })
  tag.icon = icon
  brokenIcons.value[tag.id] = false
}

function rowActionsDisabled() {
  return loading.value || saving.value || rowBusyId.value !== null || batchBusy.value
}

async function fetchRowIcon(tag: DefaultTag) {
  if (rowBusyId.value !== null || batchBusy.value) return
  rowBusyId.value = tag.id
  try {
    const icon = await fetchIconFor(tag.url)
    if (!icon) {
      ui.toast('未找到该网站的图标，可手动上传')
      return
    }
    await saveRowIcon(tag, icon)
    ui.toast('已获取图标')
  } catch (cause) {
    ui.toast(cause instanceof Error ? cause.message : '获取图标失败，请稍后重试')
  } finally {
    rowBusyId.value = null
  }
}

function pickRowIcon(tag: DefaultTag) {
  if (rowActionsDisabled() || !canUpdate.value) return
  rowIconTarget.value = tag
  rowIconInput.value?.click()
}

async function handleRowIconFile(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  const tag = rowIconTarget.value
  rowIconTarget.value = undefined
  if (!file || !tag) return
  rowBusyId.value = tag.id
  try {
    const icon = await readIconFile(file)
    await saveRowIcon(tag, icon)
    ui.toast('图标已更新')
  } catch (cause) {
    ui.toast(cause instanceof Error ? cause.message : '图标更新失败，请稍后重试')
  } finally {
    rowBusyId.value = null
  }
}

// ---------- 一键批量补全缺失图标 ----------

async function fetchMissingIcons() {
  if (batchBusy.value || rowBusyId.value !== null) return
  const targets = tags.value.filter((tag) => !tag.icon && tag.status === 'ENABLED')
  if (!targets.length) {
    ui.toast('当前没有缺少图标的标签')
    return
  }
  batchBusy.value = true
  batchProgress.value = { done: 0, total: targets.length }
  let succeeded = 0
  let failed = 0
  try {
    for (const tag of targets) {
      try {
        const icon = await fetchIconFor(tag.url)
        if (icon) {
          await saveRowIcon(tag, icon)
          succeeded++
        } else {
          failed++
        }
      } catch {
        failed++
      }
      batchProgress.value = { ...batchProgress.value, done: batchProgress.value.done + 1 }
    }
  } finally {
    batchBusy.value = false
  }
  ui.toast(`已补全 ${succeeded} 个图标${failed ? `，${failed} 个未找到可手动上传` : ''}`)
}

// ---------- 启用 / 停用 ----------

const nextStatus = computed<DefaultTag['status']>(() =>
  selected.value?.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
)
const statusAction = computed(() => (nextStatus.value === 'ENABLED' ? '启用' : '停用'))

function confirmStatus(tag: DefaultTag) {
  selected.value = tag
  formError.value = ''
  openPanel('defaultTagStatus')
}

async function changeStatus() {
  const tag = selected.value
  if (!tag || saving.value) return
  const target = nextStatus.value
  const action = statusAction.value
  saving.value = true
  formError.value = ''
  try {
    await defaultTagApi.updateStatus(tag.id, target)
    ui.toast(`默认标签已${action}`)
    await load()
    if (panel.value === 'defaultTagStatus') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : `${action}失败，请稍后重试`
  } finally {
    saving.value = false
  }
}

// ---------- 删除 ----------

function confirmDelete(tag: DefaultTag) {
  selected.value = tag
  formError.value = ''
  openPanel('defaultTagDelete')
}

async function deleteTag() {
  const tag = selected.value
  if (!tag || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await defaultTagApi.delete(tag.id)
    ui.toast('默认标签已删除')
    await load()
    if (panel.value === 'defaultTagDelete') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '删除失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

/** 行内操作：前 3 项直接展示，其余（图标获取、上传）折叠到「更多」菜单。 */
function rowActionItems(tag: DefaultTag): RowAction[] {
  const busy = loading.value || saving.value || batchBusy.value
  return [
    {
      key: 'edit',
      label: '编辑',
      disabled: busy || !canUpdate.value,
      onClick: () => openEditor(tag),
    },
    {
      key: 'status',
      label: tag.status === 'ENABLED' ? '停用' : '启用',
      disabled: rowActionsDisabled() || !canUpdate.value,
      onClick: () => confirmStatus(tag),
    },
    {
      key: 'delete',
      label: '删除',
      danger: true,
      disabled: busy || !canDelete.value,
      onClick: () => confirmDelete(tag),
    },
    {
      key: 'fetch-icon',
      label: rowBusyId.value === tag.id ? '获取中…' : '获取图标',
      disabled: rowActionsDisabled() || !canUpdate.value,
      onClick: () => void fetchRowIcon(tag),
    },
    {
      key: 'upload-icon',
      label: '上传图标',
      disabled: rowActionsDisabled() || !canUpdate.value,
      onClick: () => pickRowIcon(tag),
    },
  ]
}

// ---------- 批量导入 ----------

const importText = ref('')
const importInput = ref<HTMLInputElement>()
const importError = ref('')
const importBusy = ref(false)
const importResult = ref<{ created: number; skipped: number } | null>(null)
const autoFetchIcon = ref(true)
const parsedImport = ref<DefaultTagParseResult | null>(null)
let parseTimer: ReturnType<typeof setTimeout> | undefined

watch(importText, (value) => {
  importError.value = ''
  if (value.trim()) importResult.value = null
  clearTimeout(parseTimer)
  if (!value.trim()) {
    parsedImport.value = null
    return
  }
  parseTimer = setTimeout(() => {
    parsedImport.value = parseDefaultTagJson(value)
  }, 200)
})
onBeforeUnmount(() => clearTimeout(parseTimer))

function openImportPanel() {
  importText.value = ''
  parsedImport.value = null
  importError.value = ''
  importResult.value = null
  autoFetchIcon.value = true
  importBusy.value = false
  openPanel('defaultTagImport')
}

async function loadImportFile(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (file.size > 10 * 1024 * 1024) {
    importError.value = 'JSON 文件不能超过 10 MB'
    return
  }
  try {
    importText.value = await file.text()
    parsedImport.value = parseDefaultTagJson(importText.value)
    importError.value = ''
  } catch {
    importError.value = '无法读取所选文件，请确认文件为 UTF-8 编码的 JSON'
  }
}

async function runImport() {
  if (importBusy.value) return
  const result = parseDefaultTagJson(importText.value)
  parsedImport.value = result
  if (result.error || !result.tags.length) {
    importError.value = result.error || '没有可导入的有效标签，请检查数据格式'
    return
  }
  importBusy.value = true
  importError.value = ''
  importResult.value = null
  try {
    const response = await defaultTagApi.import(
      result.tags.map((item) => ({
        name: item.name,
        url: item.url,
        icon: item.icon,
        color: item.color,
        groupName: item.groupName,
        sort: item.sort,
      })),
    )
    importResult.value = response
    importText.value = ''
    parsedImport.value = null
    ui.toast(`已导入 ${response.created} 个默认标签${response.skipped ? `，跳过 ${response.skipped} 个重复` : ''}`)
    await load()
    if (autoFetchIcon.value && tags.value.some((tag) => !tag.icon)) void fetchMissingIcons()
  } catch (cause) {
    importError.value = cause instanceof ApiError ? cause.message : '导入失败，请稍后重试'
  } finally {
    importBusy.value = false
  }
}

onMounted(() => void load())
</script>

<template>
  <div class="sys-page">
    <div v-show="!panel" class="sys-page-list">
      <div class="bar-row">
        <div class="bar-filters">
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input v-model="query" type="search" placeholder="按名称或网址搜索…" aria-label="搜索默认标签" />
          </label>
        </div>
        <div class="bar-actions">
          <button type="button" class="btn" :disabled="loading || saving || batchBusy" @click="load()">刷新</button>
          <button
            type="button"
            class="btn"
            :disabled="!loaded || loading || batchBusy || rowBusyId !== null || !canUpdate || !missingCount"
            :title="missingCount ? '为缺少图标的标签按网址自动获取图标' : '没有缺少图标的标签'"
            @click="fetchMissingIcons"
          >
            <Icon name="sync" :size="15" />
            {{
              batchBusy
                ? `正在获取 ${batchProgress.done}/${batchProgress.total}`
                : `一键补全图标${missingCount ? ` (${missingCount})` : ''}`
            }}
          </button>
          <button
            type="button"
            class="btn"
            :disabled="!loaded || loading || importBusy || !canCreate"
            @click="openImportPanel"
          >
            <Icon name="download" :size="15" /> 批量导入
          </button>
          <button
            type="button"
            class="btn btn-primary"
            :disabled="!loaded || loading || saving || batchBusy || !canCreate"
            :title="canCreate ? '' : '需要 super_admin 角色与 app:default-tag:create 权限'"
            @click="openEditor()"
          >
            <Icon name="plus" :size="15" /> 新增标签
          </button>
        </div>
      </div>

      <section class="apps-panel" aria-label="默认标签列表" :aria-busy="loading || batchBusy">
        <div v-if="menu.permissionsLoaded && !menu.isSuperAdmin" class="sys-notice">
          <Icon name="shield" :size="15" />
          <span>当前账号非超级管理员，默认标签的新增、编辑、图标更新、导入与删除仅对超级管理员开放。</span>
        </div>

        <p v-if="loading && !loaded" class="empty" role="status">正在加载默认标签…</p>
        <div v-else-if="error" class="empty sys-error-state">
          <p role="alert">{{ error }}</p>
          <button v-if="needsLogin" class="btn" @click="ui.open('login')">重新登录</button>
        </div>
        <p v-else-if="!tags.length" class="empty">暂无默认标签，点击「新增标签」或「批量导入」添加</p>
        <p v-else-if="!filtered.length" class="empty">没有匹配的默认标签</p>

        <div v-else class="sys-table-wrap">
          <table class="sys-table sys-table--tags">
            <colgroup>
              <col class="col-icon" />
              <col class="col-name" />
              <col class="col-group" />
              <col />
              <col class="col-status" />
              <col class="col-show" />
              <col class="col-sort" />
              <col class="col-time" />
              <col class="col-actions" />
            </colgroup>
            <thead>
              <tr>
                <th>图标</th>
                <th>名称</th>
                <th>分组</th>
                <th>网址</th>
                <th>状态</th>
                <th>是否展示</th>
                <th>排序</th>
                <th>更新时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="tag in paged" :key="tag.id" :class="{ 'row-disabled': tag.status === 'DISABLED' }">
                <td>
                  <span
                    class="tag-tile"
                    :style="{ background: tag.color || 'var(--glass-chip)', color: inkFor(tag.color || '') }"
                  >
                    <img
                      v-if="tag.icon && !brokenIcons[tag.id]"
                      :src="tag.icon"
                      alt=""
                      @error="markBroken(tag.id)"
                    />
                    <template v-else>{{ tag.name.slice(0, 1).toUpperCase() }}</template>
                  </span>
                </td>
                <td>
                  <div class="sys-tree-name" :title="tag.name"><span>{{ tag.name }}</span></div>
                </td>
                <td>
                  <span v-if="tag.groupName" class="sys-badge">{{ tag.groupName }}</span>
                  <span v-else class="sys-muted">未分组</span>
                </td>
                <td class="sys-wrap-cell">
                  <a class="tag-link" :href="tag.url" :title="tag.url" target="_blank" rel="noopener noreferrer">
                    {{ tag.url }}
                  </a>
                </td>
                <td>
                  <span class="status" :class="tag.status === 'ENABLED' ? 'on' : 'off'">
                    {{ tag.status === 'ENABLED' ? '已启用' : '已停用' }}
                  </span>
                </td>
                <td>
                  <span class="status" :class="tag.visible !== false ? 'on' : 'off'">
                    {{ tag.visible !== false ? '展示' : '不展示' }}
                  </span>
                </td>
                <td>{{ tag.sort }}</td>
                <td class="sys-muted">{{ timeLabel(tag.updateTime || tag.createTime) }}</td>
                <td>
                  <TableRowActions :actions="rowActionItems(tag)" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="loaded" class="app-footer">
          <span aria-live="polite">
            共 {{ tags.length }} 个默认标签<template v-if="query.trim()">，当前筛选 {{ filtered.length }} 个</template
            ><template v-if="missingCount">，{{ missingCount }} 个缺少图标</template>
          </span>
          <TablePagination
            v-model:page="page"
            :total="filtered.length"
            :page-size="pageSize"
            :disabled="loading || saving || batchBusy"
            label="默认标签列表分页"
          />
        </div>
      </section>
      <input
        ref="rowIconInput"
        type="file"
        accept="image/*"
        aria-label="选择标签图标"
        hidden
        @change="handleRowIconFile"
      />
    </div>

    <SystemPanel
      v-if="panel === 'defaultTagEditor'"
      :title="selected ? '编辑默认标签' : '新增默认标签'"
      :busy="saving"
      @back="closePanel"
    >
      <form @submit.prevent="saveTag">
        <fieldset class="sys-form-grid" :disabled="saving">
          <label>
            名称
            <input
              v-model="form.name"
              required
              maxlength="40"
              placeholder="例如 GitHub"
              @input="formError = ''"
            />
          </label>
          <label>
            分组
            <input
              v-model="form.groupName"
              list="defaultTagGroups"
              maxlength="20"
              placeholder="选填，如 开发工具"
              @input="formError = ''"
            />
            <span class="tag-field-hint">无登录态或首次登录初始化我的空间时，分组会生成同名文件夹；留空则不放入文件夹。</span>
          </label>
          <label class="sys-span-2">
            网址
            <input
              v-model="form.url"
              required
              maxlength="500"
              placeholder="例如 https://github.com"
              spellcheck="false"
              @input="formError = ''"
            />
          </label>
          <label>
            排序值
            <input v-model.number="form.sort" type="number" min="0" max="9999" step="1" required />
          </label>
          <div class="sys-span-2 sys-checkbox-row">
            <label class="sys-checkbox-label">
              <input v-model="form.visible" type="checkbox" />
              <span>展示在我的空间</span>
            </label>
            <p class="tag-field-hint tag-show-hint">
              开启后，无登录态（未登录、游客）进入我的空间时会展示该标签；关闭后仅保留在默认标签库中，不会出现在我的空间。
            </p>
          </div>
          <datalist id="defaultTagGroups">
            <option v-for="name in groupOptions" :key="name" :value="name" />
          </datalist>
          <div class="sys-span-2 tag-icon-field">
            <span class="tag-field-label">图标</span>
            <div class="tag-icon-editor">
              <span
                class="tag-tile tag-tile-lg"
                :style="{ background: form.color || 'var(--glass-chip)', color: inkFor(form.color) }"
              >
                <img v-if="form.icon && !iconBroken" :src="form.icon" alt="" @error="iconBroken = true" />
                <template v-else>{{ form.name.trim().slice(0, 1).toUpperCase() || '?' }}</template>
              </span>
              <div class="tag-icon-actions">
                <button type="button" class="btn" :disabled="editorIconBusy" @click="pickEditorIcon">
                  {{ editorIconBusy ? '处理中…' : '根据网址自动获取' }}
                </button>
                <button type="button" class="btn" :disabled="editorIconBusy" @click="editorIconInput?.click()">
                  上传图片
                </button>
                <button
                  v-if="form.icon"
                  type="button"
                  class="btn"
                  :disabled="editorIconBusy"
                  @click="clearEditorIcon"
                >
                  清除图标
                </button>
              </div>
              <input
                ref="editorIconInput"
                type="file"
                accept="image/*"
                aria-label="上传标签图标"
                hidden
                @change="handleEditorIconFile"
              />
            </div>
            <p class="tag-field-hint">未设置图标时桌面使用名称首字展示；上传图片会自动居中裁剪为 64×64。</p>
          </div>
          <div class="sys-span-2 tag-icon-field">
            <span class="tag-field-label">图标底色</span>
            <div class="tag-swatches" role="group" aria-label="图标底色">
              <button
                type="button"
                class="tag-swatch tag-swatch-none"
                :aria-pressed="!form.color"
                title="无底色"
                aria-label="无底色"
                @click="form.color = ''"
              >
                无
              </button>
              <button
                v-for="swatch in tagColors"
                :key="swatch.value"
                type="button"
                class="tag-swatch"
                :style="{ background: swatch.value }"
                :title="swatch.name"
                :aria-label="swatch.name"
                :aria-pressed="form.color.toLowerCase() === swatch.value"
                @click="form.color = swatch.value"
              />
            </div>
          </div>
        </fieldset>
        <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
        <div class="sys-panel-actions">
          <button type="button" class="btn" :disabled="saving" @click="closePanel()">取消</button>
          <button class="btn btn-primary" :disabled="saving">{{ saving ? '正在保存…' : '保存' }}</button>
        </div>
      </form>
    </SystemPanel>

    <SystemPanel
      v-if="panel === 'defaultTagImport'"
      title="批量导入默认标签"
      :busy="importBusy"
      @back="closePanel"
    >
      <div class="tag-import">
        <p class="tag-field-hint">
          支持数组，或包含 <code>tags</code> / <code>bookmarks</code> / <code>items</code> 字段的 JSON；每条包含
          <code>name</code>（或 title）与 <code>url</code>（或 href），可选 <code>icon</code>、<code>color</code>、<code>group</code>、<code>sort</code>；书签文件夹名称会自动作为子书签的分组，重复网址会自动跳过。
        </p>
        <div class="tag-import-actions">
          <button type="button" class="btn" :disabled="importBusy" @click="importInput?.click()">
            <Icon name="download" :size="15" /> 选择 JSON 文件
          </button>
          <input
            ref="importInput"
            type="file"
            accept=".json,application/json"
            aria-label="选择标签 JSON 文件"
            hidden
            @change="loadImportFile"
          />
        </div>
        <label class="tag-import-label">
          JSON 数据
          <textarea
            v-model="importText"
            rows="10"
            spellcheck="false"
            aria-label="标签 JSON 数据"
            placeholder='[{ "name": "GitHub", "url": "https://github.com" }]'
          />
        </label>
        <p
          v-if="parsedImport"
          class="tag-import-summary"
          :class="{ 'tag-import-summary-error': !!parsedImport.error }"
          role="status"
        >
          <template v-if="parsedImport.error">{{ parsedImport.error }}</template>
          <template v-else>
            解析到 {{ parsedImport.tags.length }} 条有效标签<template v-if="parsedImport.duplicates"
              >，合并重复 {{ parsedImport.duplicates }} 条</template
            ><template v-if="parsedImport.invalid">，忽略无效 {{ parsedImport.invalid }} 条</template
            >。其中 {{ parsedImport.tags.filter((item) => !item.icon).length }} 条缺少图标。
          </template>
        </p>
        <div v-if="parsedImport && parsedImport.tags.length" class="tag-import-preview" aria-label="导入预览">
          <div v-for="item in parsedImport.tags.slice(0, 50)" :key="item.url" class="tag-import-row">
            <span
              class="tag-tile tag-tile-sm"
              :style="{ background: item.color || 'var(--glass-chip)', color: inkFor(item.color) }"
            >
              <img v-if="item.icon" :src="item.icon" alt="" />
              <template v-else>{{ item.name.slice(0, 1).toUpperCase() }}</template>
            </span>
            <span class="tag-import-name">{{ item.name }}</span>
            <span class="tag-import-url">{{ item.url }}</span>
            <span v-if="item.groupName" class="sys-badge">{{ item.groupName }}</span>
            <span v-if="!item.icon" class="sys-badge warn">缺图标</span>
          </div>
          <span v-if="parsedImport.tags.length > 50" class="sys-muted">
            仅预览前 50 条，其余 {{ parsedImport.tags.length - 50 }} 条将一并导入。
          </span>
        </div>
        <label class="sys-checkbox-label tag-import-check">
          <input v-model="autoFetchIcon" type="checkbox" :disabled="importBusy" />
          导入后自动为缺失图标按网址批量获取
        </label>
        <div v-if="importResult" class="sys-notice" role="status">
          <Icon name="activity" :size="15" />
          <span>导入完成：成功 {{ importResult.created }} 个，跳过重复 {{ importResult.skipped }} 个。</span>
        </div>
        <p v-if="importError" class="access-error" role="alert">{{ importError }}</p>
        <div class="sys-panel-actions">
          <button type="button" class="btn" :disabled="importBusy" @click="closePanel()">关闭</button>
          <button
            type="button"
            class="btn btn-primary"
            :disabled="importBusy || !importText.trim() || !canCreate"
            @click="runImport"
          >
            {{ importBusy ? '正在导入…' : '开始导入' }}
          </button>
        </div>
      </div>
    </SystemPanel>

    <SystemPanel
      v-if="panel === 'defaultTagStatus' && selected"
      :title="`${statusAction}默认标签？`"
      :busy="saving"
      @back="closePanel"
    >
      <p>
        确认{{ statusAction }}默认标签「{{ selected.name }}」（{{ selected.url }}）？
        <template v-if="nextStatus === 'DISABLED'">
          停用后该标签不再作为无登录态或首次登录时的初始标签。
        </template>
        <template v-else>启用后该标签会重新包含在无登录态或首次登录的初始标签中（仍需开启「展示在我的空间」）。</template>
      </p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button type="button" class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button type="button" class="btn btn-primary" :disabled="saving" @click="changeStatus">
          {{ saving ? '处理中…' : statusAction }}
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      v-if="panel === 'defaultTagDelete' && selected"
      title="删除默认标签？"
      :busy="saving"
      @back="closePanel"
    >
      <p>确认删除默认标签「{{ selected.name }}」（{{ selected.url }}）？已保存到本地桌面的标签不会自动移除。</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button type="button" class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button type="button" class="btn btn-danger" :disabled="saving" @click="deleteTag">
          {{ saving ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </SystemPanel>
  </div>
</template>

<style src="./system.scss" lang="scss"></style>

<style scoped lang="scss">
.tag-tile {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 32px;
  height: 32px;
  border-radius: 9px;
  overflow: hidden;
  font-size: 13px;
  font-weight: 700;
  line-height: 1;

  img {
    width: 68%;
    height: 68%;
    object-fit: contain;
  }
}

.tag-tile-lg {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  font-size: 20px;
}

.tag-tile-sm {
  width: 24px;
  height: 24px;
  border-radius: 7px;
  font-size: 11px;
}

.tag-link {
  color: var(--center-accent);
  text-decoration: none;

  &:hover {
    text-decoration: underline;
  }
}

.tag-field-label {
  color: var(--center-muted);
  font-size: 13px;
}

.tag-icon-field {
  display: grid;
  align-content: start;
  gap: 6px;
  min-width: 0;
}

.tag-icon-editor {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.tag-icon-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.tag-field-hint {
  margin: 0;
  color: var(--center-muted);
  font-size: 12px;
  line-height: 1.6;

  code {
    padding: 1px 4px;
    border-radius: 4px;
    background: var(--glass-chip);
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  }
}

.tag-swatches {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.tag-swatch {
  width: 26px;
  height: 26px;
  padding: 0;
  border: 1px solid var(--glass-border);
  border-radius: 8px;
  cursor: pointer;

  &[aria-pressed='true'] {
    outline: 2px solid var(--center-accent);
    outline-offset: 2px;
  }
}

.tag-swatch-none {
  width: auto;
  padding: 0 9px;
  background: var(--glass-chip);
  color: var(--center-muted);
  font-size: 11px;
}

.tag-import {
  display: grid;
  gap: 10px;
  min-width: 0;
}

.tag-import-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.tag-import-label {
  display: grid;
  gap: 6px;
  color: var(--center-muted);
  font-size: 13px;
}

.tag-import textarea {
  box-sizing: border-box;
  width: 100%;
  min-height: 180px;
  padding: 10px;
  border: 1px solid var(--glass-border);
  border-radius: 8px;
  background: var(--glass-input);
  color: var(--center-text);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  resize: vertical;

  &:focus-visible {
    outline: 1px solid var(--center-ring);
  }
}

.tag-import-summary {
  margin: 0;
  color: var(--center-muted);
  font-size: 12px;
}

.tag-import-summary-error {
  color: var(--ui-danger);
}

.tag-import-preview {
  display: grid;
  gap: 6px;
  max-height: 240px;
  padding: 8px;
  border: 1px solid var(--center-line);
  border-radius: 10px;
  overflow: auto;
}

.tag-import-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  font-size: 12px;
}

.tag-import-name {
  max-width: 160px;
  overflow: hidden;
  color: var(--center-text);
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-import-url {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  color: var(--center-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-import-check {
  justify-self: start;
}

// 停用状态只弱化数据列，操作列保持正常对比度便于直接操作。
.sys-table tbody tr.row-disabled td:not(:last-child) {
  opacity: 0.55;
}

.sys-checkbox-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 16px;
}

.tag-show-hint {
  flex: 1 1 260px;
}

.tag-link {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
