<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import Icon from '@/components/Icon.vue'
import type { DeskTag } from '@/api/types'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import { tagColors } from './sitePlaceholders'
import { BOOKMARK_IMPORT_TAG_LIMIT, buildImportPlan, parseBookmarksFile } from './bookmarkImport'

const props = defineProps<{ active: boolean }>()
const store = useWorkspace()
const ui = useUi()
const view = ref<'form' | 'list'>('form')
const editingId = ref('')
const fromList = ref(false)
const query = ref('')
const error = ref('')
const busy = ref(false)
const iconBroken = ref(false)
const urlInput = ref<HTMLInputElement>()
const searchInput = ref<HTMLInputElement>()
const fileInput = ref<HTMLInputElement>()
const importInput = ref<HTMLInputElement>()
const importing = ref(false)
const body = ref<HTMLElement>()
const form = reactive({ url: '', name: '', text: '', color: tagColors[0].value, icon: '' })
const previewText = computed(() =>
  Array.from(form.text.trim() || form.name.trim() || hostname(normalizeUrl(form.url)) || 'A')
    .slice(0, form.text.trim() ? 2 : 1)
    .join('')
    .toUpperCase(),
)
const bookmarks = computed(() => {
  const key = query.value.trim().toLowerCase()
  return store.tags.filter((tag) => (tag.name + ' ' + tag.url).toLowerCase().includes(key))
})
// 浏览器沙箱不允许网页直接读取书签数据，只能引导用户导出文件后导入。
const browserExportHint = computed(() => {
  const ua = navigator.userAgent
  if (/Edg\//.test(ua)) {
    return '当前是 Edge：菜单 书签 → 管理书签器，点击工具栏「导出书签」，保存 HTML 文件后在此导入。'
  }
  if (/Firefox\//.test(ua)) {
    return '当前是 Firefox：书签 → 管理所有书签 → 导入和备份 → 导出书签到文件，保存 JSON 文件后在此导入。'
  }
  if (/Chrome\//.test(ua)) {
    return '当前是 Chrome：菜单 书签 → 书签管理器，右上角 ⋮ → 导出书签，保存 HTML 文件后在此导入。'
  }
  if (/Safari\//.test(ua)) {
    return '当前是 Safari：菜单栏 文件 → 导出 → 书签，保存 HTML 文件后在此导入。'
  }
  return '在浏览器的书签管理中导出书签文件（HTML 或 JSON），再在此导入。'
})
let uploadRequest = 0

/** 沿用桌面标签规则，支持裸域名及无网址的名称图标。 */
function normalizeUrl(raw: string) {
  const value = raw.trim()
  if (!value) return ''
  const webUrl = /^https?:\/\//i.test(value)
  const hostWithPort = /^[^/:?#\s]+:\d+(?:[/?#]|$)/.test(value)
  if (/^[a-z][a-z0-9+.-]*:/i.test(value) && !webUrl && !hostWithPort) return ''
  try {
    const parsed = new URL(webUrl ? value : 'https://' + value)
    return parsed.hostname ? parsed.href : ''
  } catch {
    return ''
  }
}

function hostname(url: string) {
  return url ? new URL(url).hostname.replace(/^www\./, '') : ''
}

async function focusView() {
  await nextTick()
  if (!props.active) return
  if (body.value) body.value.scrollTop = 0
  const input = view.value === 'form' ? urlInput.value : searchInput.value
  input?.focus({ preventScroll: true })
}

function edit(tag?: DeskTag, fromManagement = false) {
  uploadRequest++
  editingId.value = tag?.id ?? ''
  fromList.value = fromManagement
  Object.assign(form, {
    url: tag?.url ?? '',
    name: tag?.name ?? '',
    text: tag?.text ?? '',
    color: tag?.color ?? tagColors[0].value,
    icon: tag?.icon ?? '',
  })
  view.value = 'form'
  error.value = ''
  busy.value = false
  iconBroken.value = false
  void focusView()
}

function manage() {
  view.value = 'list'
  error.value = ''
  void focusView()
}

function useText() {
  uploadRequest++
  busy.value = false
  form.icon = ''
  iconBroken.value = false
}

function fetchIcon() {
  const url = normalizeUrl(form.url)
  if (!url) {
    error.value = '请输入有效的网址，例如 https://example.com'
    urlInput.value?.focus()
    return
  }
  useText()
  error.value = ''
  form.icon = new URL('/favicon.ico', url).href
  if (!form.name.trim()) form.name = hostname(url).slice(0, 40)
}

async function uploadIcon(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!file.type.startsWith('image/') || file.size > 2 * 1024 * 1024) {
    error.value = '请选择不超过 2 MB 的图片'
    return
  }
  const request = ++uploadRequest
  const source = URL.createObjectURL(file)
  busy.value = true
  error.value = ''
  try {
    const image = new Image()
    image.src = source
    await image.decode()
    if (request !== uploadRequest) return
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 64
    const context = canvas.getContext('2d')
    if (!context) throw new Error()
    const side = Math.min(image.naturalWidth, image.naturalHeight)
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
    form.icon = canvas.toDataURL('image/png')
    iconBroken.value = false
  } catch {
    if (request === uploadRequest) error.value = '图片无法读取，请换一张试试'
  } finally {
    URL.revokeObjectURL(source)
    if (request === uploadRequest) busy.value = false
  }
}

function save(keepOpen = false) {
  if (busy.value) return
  const url = normalizeUrl(form.url)
  if (form.url.trim() && !url) {
    error.value = '请输入有效的网址，例如 https://example.com'
    urlInput.value?.focus()
    return
  }
  const name = form.name.trim() || hostname(url).slice(0, 40)
  if (!name) {
    error.value = '请填写网址或名称'
    urlInput.value?.focus()
    return
  }
  const payload: Omit<DeskTag, 'id'> = {
    url,
    name,
    text: previewText.value,
    color: form.color,
    icon: iconBroken.value ? '' : form.icon,
  }
  if (editingId.value) {
    store.updateTag(editingId.value, payload)
    ui.toast('书签已更新')
  } else {
    store.addTag(payload)
    ui.toast('书签已添加到桌面')
  }
  if (keepOpen) edit()
  else if (fromList.value) manage()
  else ui.close()
}

function cancel() {
  if (fromList.value) manage()
  else ui.close()
}

function remove(tag: DeskTag) {
  // 删除后留在书签列表，便于继续管理其他书签。
  if (window.confirm('从桌面移除书签「' + tag.name + '」？')) {
    store.removeTag(tag.id)
    ui.toast('书签已移除')
  }
}

/**
 * 导入浏览器导出的书签文件（Netscape HTML、Chrome/Edge 原生 JSON 或 Firefox JSON，按内容自动识别）。
 * 文件夹生成桌面文件夹，书签生成标签图标；重复网址与超出容量上限的条目跳过，结果通过提示反馈。
 */
async function importBookmarks(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || importing.value) return
  if (!/\.(html?|json)$/i.test(file.name)) {
    error.value = '请选择浏览器导出的书签文件（HTML 或 JSON）'
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    error.value = '书签文件超过 10 MB，请检查是否选错文件'
    return
  }
  importing.value = true
  try {
    const parsed = parseBookmarksFile(await file.text())
    const board = store.desktop.board
    const plan = buildImportPlan(parsed, {
      existingUrls: store.tags.map((tag) => tag.url),
      existingFolders: board?.folders.map((folder) => folder.name) ?? [],
      capacity: Math.max(0, BOOKMARK_IMPORT_TAG_LIMIT - store.tags.length),
    })
    // 文件夹在首个书签写入时创建，避免全被跳过后留下空文件夹。
    const folderIds = new Map<string, string>()
    for (const { tag, folder } of plan.tags) {
      const id = store.addTag(tag)
      const folderId = folder ? folderIds.get(folder) : undefined
      if (folder && board && !folderId && board.folders.length < 100) {
        const created = 'folder-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 8)
        board.folders.push({ id: created, name: folder })
        folderIds.set(folder, created)
      }
      if (folder && board) {
        const target = folderIds.get(folder)
        if (target) board.membership['tag:' + id] = target
      }
    }
    if (!plan.tags.length) {
      error.value = plan.skipped ? '没有可导入的新书签，可能都已存在' : '未在文件中找到书签'
      return
    }
    const suffix = plan.skipped ? '，跳过 ' + plan.skipped + ' 个' : ''
    ui.toast('已导入 ' + plan.tags.length + ' 个书签'
      + (folderIds.size ? '、' + folderIds.size + ' 个文件夹' : '') + suffix)
    view.value = 'list'
    query.value = ''
  } catch {
    error.value = '书签文件解析失败，请确认是浏览器导出的书签文件（HTML 或 JSON）'
  } finally {
    importing.value = false
  }
}

if (ui.tagId) edit(store.tags.find((tag) => tag.id === ui.tagId))
watch(
  () => props.active,
  (active) => {
    if (active) void focusView()
  },
  { immediate: true },
)
onBeforeUnmount(() => {
  uploadRequest++
})
</script>

<template>
  <div class="bookmark-workspace">
    <header class="bookmark-header">
      <h2>{{ view === 'list' ? '已有书签' : editingId ? '编辑书签' : '新建书签' }}</h2>
      <button v-if="view === 'form'" class="bookmark-btn" type="button" @click="manage">
        管理书签 <span>{{ store.tags.length }}</span>
      </button>
      <template v-else>
        <button type="button" class="bookmark-btn" :disabled="importing" @click="importInput?.click()">
          {{ importing ? '导入中…' : '导入浏览器书签' }}
        </button>
        <button type="button" class="bookmark-btn primary" @click="edit()">新建书签</button>
        <input
          ref="importInput"
          type="file"
          accept=".html,.htm,.json,text/html,application/json"
          aria-label="选择浏览器导出的书签文件"
          hidden
          @change="importBookmarks"
        />
      </template>
    </header>

    <form v-if="view === 'form'" class="bookmark-layout" novalidate @submit.prevent="save()">
      <div ref="body" class="bookmark-body">
        <div class="bookmark-fields">
          <label for="tagUrl">网址</label>
          <input
            id="tagUrl"
            ref="urlInput"
            v-model="form.url"
            type="url"
            placeholder="例如 example.com"
            @input="error = ''"
          />
          <label for="tagName">名称 <small>可留空，默认使用网站域名</small></label>
          <input
            id="tagName"
            v-model="form.name"
            maxlength="40"
            placeholder="例如 我的常用网站"
            @input="error = ''"
          />

          <fieldset class="bookmark-appearance">
            <legend>图标</legend>
            <div class="bookmark-icon-actions">
              <button type="button" class="bookmark-btn" @click="useText">文字图标</button>
              <button type="button" class="bookmark-btn" @click="fetchIcon">获取图标</button>
              <button type="button" class="bookmark-btn" @click="fileInput?.click()">上传图片</button>
            </div>
            <input
              ref="fileInput"
              type="file"
              accept="image/*"
              aria-label="选择书签图标"
              hidden
              @change="uploadIcon"
            />
            <template v-if="!form.icon || iconBroken">
              <label for="tagText">图标文字</label>
              <input id="tagText" v-model="form.text" maxlength="2" :placeholder="previewText" />
              <div class="bookmark-swatches" role="group" aria-label="图标颜色">
                <button
                  v-for="swatch in tagColors"
                  :key="swatch.value"
                  type="button"
                  :style="{ background: swatch.value }"
                  :title="swatch.name"
                  :aria-label="swatch.name"
                  :aria-pressed="form.color === swatch.value"
                  @click="form.color = swatch.value"
                />
              </div>
            </template>
            <p v-if="iconBroken" class="bookmark-help">网站图标暂不可用，将使用文字图标。</p>
          </fieldset>
          <p v-if="error" role="alert" class="bookmark-error">{{ error }}</p>
        </div>
        <aside class="bookmark-preview" aria-label="桌面预览">
          <span>桌面预览</span>
          <div class="bookmark-tile" :style="{ background: form.color }">
            <img v-if="form.icon && !iconBroken" :src="form.icon" alt="" @error="iconBroken = true" />
            <strong v-else>{{ previewText }}</strong>
          </div>
          <b>{{ form.name.trim() || hostname(normalizeUrl(form.url)) || '未命名' }}</b>
        </aside>
      </div>
      <footer class="bookmark-footer">
        <button type="button" class="bookmark-btn" @click="cancel">取消</button>
        <button
          v-if="!editingId"
          type="button"
          class="bookmark-btn"
          :disabled="busy"
          @click="save(true)"
        >
          保存并继续
        </button>
        <button type="submit" class="bookmark-btn primary" :disabled="busy">
          {{ editingId ? '保存修改' : '保存' }}
        </button>
      </footer>
    </form>

    <div v-else class="bookmark-list-view">
      <label class="bookmark-search">
        <Icon name="search" :size="16" />
        <input
          ref="searchInput"
          v-model="query"
          type="search"
          aria-label="搜索书签"
          placeholder="搜索名称或网址"
        />
      </label>
      <p v-if="error" role="alert" class="bookmark-error bookmark-import-error">{{ error }}</p>
      <details class="bookmark-import-help">
        <summary>如何从当前浏览器导出书签</summary>
        <p>{{ browserExportHint }}</p>
      </details>
      <div ref="body" class="bookmark-list">
        <p v-if="!bookmarks.length" class="bookmark-help">
          {{ query.trim() ? '没有匹配的书签' : '暂无书签' }}
        </p>
        <div v-for="tag in bookmarks" :key="tag.id" class="bookmark-row">
          <span class="bookmark-row-icon">{{ tag.text || 'A' }}</span>
          <span class="bookmark-row-label"
            ><b>{{ tag.name }}</b
            ><small>{{ tag.url || '未设置网址' }}</small></span
          >
          <button
            type="button"
            class="bookmark-btn"
            :aria-label="'编辑 ' + tag.name"
            @click="edit(tag, true)"
          >
            编辑
          </button>
          <button
            type="button"
            class="bookmark-btn"
            :aria-label="'移除 ' + tag.name"
            @click="remove(tag)"
          >
            移除
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 页头和提交区固定，表单与书签列表各自使用中间滚动区。 */
.bookmark-workspace,
.bookmark-layout,
.bookmark-list-view {
  display: grid;
  min-height: 0;
  min-width: 0;
}
.bookmark-workspace {
  height: 100%;
  grid-template-rows: auto minmax(0, 1fr);
}
.bookmark-layout {
  grid-template-rows: minmax(0, 1fr) auto;
}
.bookmark-list-view {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
}
.bookmark-header,
.bookmark-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 12px clamp(12px, 3vw, 22px);
}
.bookmark-header {
  justify-content: space-between;
  border-bottom: 1px solid var(--ui-border);
}
.bookmark-header h2 {
  margin: 0;
  font-size: 17px;
  color: var(--ui-ink);
}
.bookmark-footer {
  justify-content: flex-end;
  border-top: 1px solid var(--ui-border);
}
.bookmark-btn {
  min-height: 34px;
  padding: 5px 10px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
  background: var(--ui-control);
  color: var(--ui-ink);
  font-size: 12px;
}
.bookmark-btn:hover {
  border-color: var(--ui-focus);
  background: var(--ui-control-hover);
  color: var(--ui-accent);
}
.bookmark-btn.primary {
  background: var(--ui-action);
  color: var(--ui-on-action);
  border-color: transparent;
}
.bookmark-btn.primary:hover {
  background: var(--ui-action-hover);
  color: var(--ui-on-action);
}
.bookmark-btn span,
.bookmark-help,
label small {
  color: var(--ui-muted);
}
.bookmark-body,
.bookmark-list {
  overflow: auto;
  overscroll-behavior: contain;
  padding: 14px clamp(12px, 3vw, 22px);
}
.bookmark-body {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(140px, 1fr);
  align-items: start;
  gap: 16px;
}
.bookmark-fields {
  display: grid;
  min-width: 0;
  gap: 7px;
}
.bookmark-fields label {
  margin: 0;
  color: var(--ui-ink);
  overflow-wrap: anywhere;
}
.bookmark-fields label small {
  margin-inline-start: 4px;
}
.bookmark-fields > label:not(:first-child) {
  margin-top: 9px;
}
.bookmark-fields input:not([type='file']),
.bookmark-search {
  width: 100%;
  min-height: 36px;
  margin: 0;
  padding: 6px 10px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
  background: var(--ui-field);
  color: var(--ui-ink);
}
.bookmark-appearance {
  display: grid;
  min-width: 0;
  gap: 8px;
  margin: 10px 0 0;
  padding: 10px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
}
.bookmark-icon-actions,
.bookmark-swatches {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.bookmark-swatches button {
  width: 21px;
  height: 21px;
  padding: 0;
  border: 1px solid var(--ui-border);
  border-radius: 50%;
}
.bookmark-swatches button[aria-pressed='true'] {
  outline: 2px solid var(--ui-focus);
  outline-offset: 1px;
}
.bookmark-preview {
  display: grid;
  justify-items: center;
  gap: 12px;
  min-width: 0;
  padding: 16px 10px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
  background: var(--ui-field);
  color: var(--ui-ink);
  text-align: center;
  overflow-wrap: anywhere;
}
.bookmark-preview > span {
  color: var(--ui-muted);
  font-size: 12px;
}
.bookmark-tile,
.bookmark-row-icon {
  display: grid;
  place-items: center;
  border-radius: 10px;
  overflow: hidden;
  color: #fff;
  text-shadow: 0 1px 3px rgb(0 0 0 / 70%);
}
.bookmark-tile {
  width: 53px;
  height: 53px;
  font-size: 24px;
}
.bookmark-tile img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.bookmark-error {
  margin: 4px 0;
  color: var(--ui-danger);
}
.bookmark-help {
  margin: 0;
  font-size: 12px;
}
.bookmark-search {
  display: flex;
  align-items: center;
  gap: 8px;
  width: auto;
  margin: 12px clamp(12px, 3vw, 22px) 0;
}
.bookmark-search input {
  flex: 1;
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--ui-ink);
}
.bookmark-import-error {
  margin: 8px clamp(12px, 3vw, 22px) 0;
}
.bookmark-import-help {
  margin: 8px clamp(12px, 3vw, 22px) 0;
  color: var(--ui-muted);
  font-size: 12px;
}
.bookmark-import-help summary {
  cursor: pointer;
  color: var(--ui-accent);
  width: fit-content;
}
.bookmark-import-help p {
  margin: 6px 0 0;
  line-height: 1.6;
}
.bookmark-search:focus-within,
.bookmark-fields input:not([type='file']):focus {
  border-color: var(--ui-focus);
}
.bookmark-workspace .bookmark-search input:focus-visible,
.bookmark-workspace .bookmark-fields input:focus-visible {
  outline: none;
  box-shadow: none;
}
.bookmark-list {
  display: grid;
  align-content: start;
  flex: 1;
  min-height: 0;
  gap: 7px;
}
.bookmark-row {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto auto;
  align-items: center;
  gap: 8px;
  padding: 8px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
  background: var(--ui-field);
}
.bookmark-row-icon {
  width: 34px;
  height: 34px;
  background: var(--ui-selection);
  color: var(--ui-accent);
  font-size: 13px;
}
.bookmark-row-label {
  display: grid;
  min-width: 0;
}
.bookmark-row-label > * {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.bookmark-row-label small {
  color: var(--ui-muted);
}
@media (max-width: 560px) {
  .bookmark-body {
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
  }
  .bookmark-preview {
    grid-template-columns: auto auto minmax(0, 1fr);
    align-items: center;
    justify-items: start;
    padding: 8px;
    text-align: left;
  }
  .bookmark-tile {
    width: 32px;
    height: 32px;
    font-size: 16px;
  }
}
</style>
