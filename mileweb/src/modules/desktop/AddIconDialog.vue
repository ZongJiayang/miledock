<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import { tagColors } from './sitePlaceholders'
import type { DeskTag } from '@/api/types'

// 桌面图标按来源分为自建应用、标签类应用与应用库新增应用；标签类复用「自定义图标」面板交互。
type Tab = 'self' | 'tag' | 'library'
const tabs: { id: Tab; label: string; icon: string }[] = [
  { id: 'self', label: '我的自建应用', icon: 'sparkles' },
  { id: 'tag', label: '标签类应用', icon: 'edit' },
  { id: 'library', label: '应用库新增的应用', icon: 'layers' },
]
const store = useWorkspace()
const ui = useUi()
const router = useRouter()
const dialog = ref<HTMLDialogElement>()
const panel = ref<HTMLDivElement>()
const urlInput = ref<HTMLInputElement>()
const tab = ref<Tab>('tag')
const editingId = ref('')
const editingToolId = ref(-1)
const iconBroken = ref(false)
const form = reactive({ url: '', name: '', text: '', color: tagColors[0].value, icon: '' })

const selfApps = computed(() => store.apps.filter((a) => a.mine && !a.deleted))
const libraryApps = computed(() => store.apps.filter((a) => !a.mine && !a.deleted))
const previewChar = computed(() => (form.text.trim() || form.name.trim() || 'A').slice(0, 1).toUpperCase())

function normalizeUrl(raw: string) {
  const value = raw.trim()
  if (!value) return ''
  const withScheme = /^https?:\/\//i.test(value) ? value : 'https://' + value
  try {
    const parsed = new URL(withScheme)
    return ['http:', 'https:'].includes(parsed.protocol) ? parsed.href : ''
  } catch {
    return ''
  }
}

/** 获取网站图标仅使用站点自带的 favicon；无法加载时自动回退到文字图标。 */
function fetchIcon() {
  const url = normalizeUrl(form.url)
  if (!url) return ui.toast('请输入有效的网址，例如 https://example.com')
  const origin = new URL(url).origin
  iconBroken.value = false
  form.icon = `${origin}/favicon.ico`
  if (!form.name.trim()) form.name = new URL(url).hostname.replace(/^www\./, '')
  if (!form.text.trim()) form.text = previewChar.value
  ui.toast('已尝试获取网站图标，加载失败时显示文字图标')
}

async function uploadIcon(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) return ui.toast('请选择图片文件')
  if (file.size > 2 * 1024 * 1024) return ui.toast('图片请小于 2 MB')
  try {
    const dataUrl = await new Promise<string>((resolve, reject) => {
      const reader = new FileReader()
      reader.onerror = () => reject(Error('read'))
      reader.onload = () => resolve(String(reader.result))
      reader.readAsDataURL(file)
    })
    const image = await new Promise<HTMLImageElement>((resolve, reject) => {
      const img = new Image()
      img.onerror = () => reject(Error('decode'))
      img.onload = () => resolve(img)
      img.src = dataUrl
    })
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 64
    const ctx = canvas.getContext('2d')
    if (!ctx) return ui.toast('当前浏览器不支持图片处理')
    const side = Math.min(image.width, image.height)
    ctx.drawImage(image, (image.width - side) / 2, (image.height - side) / 2, side, side, 0, 0, 64, 64)
    iconBroken.value = false
    form.icon = canvas.toDataURL('image/png')
    ui.toast('已上传自定义图标')
  } catch {
    ui.toast('图片无法读取，请换一张试试')
  }
}

function resetForm() {
  editingId.value = ''
  editingToolId.value = -1
  iconBroken.value = false
  form.url = ''
  form.name = ''
  form.text = ''
  form.color = tagColors[0].value
  form.icon = ''
}

function save(continueAdding: boolean) {
  const name = form.name.trim()
  if (!name) return ui.toast('请填写图标名称')
  const url = normalizeUrl(form.url)
  if (form.url.trim() && !url) return ui.toast('请输入有效的网址，例如 https://example.com')
  const payload: Omit<DeskTag, 'id'> = {
    name,
    url,
    text: (form.text.trim() || name.slice(0, 1)).slice(0, 2).toUpperCase(),
    color: form.color,
    icon: iconBroken.value ? '' : form.icon,
  }
  if (editingId.value) {
    store.updateTag(editingId.value, payload)
    ui.toast('标签图标已更新')
  } else {
    store.addTag(payload)
    ui.toast('已添加标签类应用')
  }
  if (continueAdding) {
    resetForm()
    void nextTick(() => urlInput.value?.focus())
  } else {
    ui.close()
  }
}

function gotoCatalog() {
  ui.close()
  void router.push(tab.value === 'self' ? '/appcenter' : '/games')
}

onMounted(() => {
  dialog.value?.showModal()
  const tag = ui.tagId ? store.tags.find((t) => t.id === ui.tagId) : undefined
  const tool = ui.editToolId >= 0 ? store.apps[ui.editToolId] : undefined
  tab.value = 'tag'
  if (tag) {
    editingId.value = tag.id
    form.url = tag.url
    form.name = tag.name
    form.text = tag.text
    form.color = tag.color
    form.icon = tag.icon
  } else if (tool && !tool.deleted) {
    editingToolId.value = tool.id
    tab.value = tool.mine ? 'self' : 'library'
  } else {
    resetForm()
  }
  void nextTick(() => {
    if (editingToolId.value >= 0) {
      panel.value?.querySelector('.app-row.current')?.scrollIntoView({ block: 'nearest' })
    } else {
      urlInput.value?.focus({ preventScroll: true })
    }
  })
})
onBeforeUnmount(() => dialog.value?.close())
</script>

<template>
  <dialog
    ref="dialog"
    class="custom-icon-dialog"
    aria-label="自定义图标"
    @cancel.prevent="ui.close"
    @click.self="ui.close"
  >
    <header class="icon-dialog-head">
      <div>
        <h2>
          {{ editingId ? '编辑标签类应用' : editingToolId >= 0 ? '编辑应用图标' : '自定义图标' }}
        </h2>
        <p>按来源管理个人空间图标，或创建自己的网址标签</p>
      </div>
      <div class="head-right">
        <span class="lights" aria-hidden="true"><i class="green"></i><i class="red"></i></span>
        <button type="button" class="icon-close" aria-label="关闭" @click="ui.close">
          <Icon name="x" :size="16" />
        </button>
      </div>
    </header>

    <div class="icon-dialog-body">
      <nav class="icon-cats" aria-label="图标分类">
        <button
          v-for="item in tabs"
          :key="item.id"
          type="button"
          :class="{ active: tab === item.id }"
          :aria-pressed="tab === item.id"
          @click="tab = item.id"
        >
          <Icon :name="item.icon" :size="16" />
          <span>{{ item.label }}</span>
        </button>
        <div class="cat-foot">提交网址</div>
      </nav>

      <div class="icon-panel" ref="panel">
        <template v-if="tab === 'tag'">
          <section class="icon-card">
            <label class="field-label" for="tagUrl">网址</label>
            <div class="url-row">
              <span class="input-box url-box">
                <Icon name="compass" :size="15" />
                <input
                  id="tagUrl"
                  ref="urlInput"
                  v-model="form.url"
                  type="url"
                  placeholder="https://"
                  @keydown.enter.prevent="fetchIcon"
                />
              </span>
              <button type="button" class="fetch-btn" @click="fetchIcon">获取图标</button>
            </div>
            <label class="field-label" for="tagName">名称</label>
            <span class="input-box name-box">
              <b>T</b>
              <input id="tagName" v-model="form.name" placeholder="网站名称" maxlength="40" />
            </span>
          </section>

          <section class="icon-card">
            <div class="icon-picker">
              <div class="preview-wrap">
                <span class="icon-preview" :style="{ background: form.color }">
                  <img
                    v-if="form.icon && !iconBroken"
                    :src="form.icon"
                    alt=""
                    @error="iconBroken = true"
                  />
                  <b v-else>{{ previewChar }}</b>
                  <i class="edit-badge"><Icon name="edit" :size="11" /></i>
                </span>
                <span class="picker-caption">文字图标</span>
              </div>
              <label class="upload-wrap" title="上传图片作为图标">
                <span class="upload-preview"><Icon name="plus" :size="20" /></span>
                <input type="file" accept="image/*" @change="uploadIcon" />
                <span class="picker-caption">上传</span>
              </label>
            </div>

            <label class="field-label" for="tagText">图标文字</label>
            <span class="input-box text-box">
              <b>Tt</b>
              <input
                id="tagText"
                v-model="form.text"
                placeholder="A"
                maxlength="2"
                @input="iconBroken = false; form.icon = ''"
              />
            </span>

            <div class="field-label">图标颜色</div>
            <div class="swatches" role="group" aria-label="图标颜色">
              <button
                v-for="swatch in tagColors"
                :key="swatch.value"
                type="button"
                class="swatch"
                :style="{ background: swatch.value }"
                :title="swatch.name"
                :aria-label="swatch.name"
                :aria-pressed="form.color === swatch.value"
                @click="form.color = swatch.value; iconBroken = false; form.icon = ''"
              />
            </div>
          </section>

          <div class="icon-actions">
            <button type="button" class="save-btn" @click="save(false)">保存</button>
            <button type="button" class="continue-btn" @click="save(true)">保存并继续</button>
            <button v-if="editingId" type="button" class="cancel-edit" @click="resetForm">
              取消编辑
            </button>
          </div>
        </template>

        <template v-else>
          <section class="icon-card app-list-card">
            <div class="list-head">
              <h3>{{ tab === 'self' ? '我的自建应用' : '应用库新增的应用' }}</h3>
              <p>
                {{
                  tab === 'self'
                    ? '从应用中心创建或归属于我的小应用，可直接固定到个人空间。'
                    : '从应用库挑选并加入到个人空间的工具。'
                }}
              </p>
            </div>
            <div class="app-list">
              <div
                v-for="app in tab === 'self' ? selfApps : libraryApps"
                :key="app.id"
                class="app-row"
                :class="{ current: editingToolId === app.id }"
                :data-tool-id="app.id"
              >
                <span class="app-badge"><Icon :name="app.icon" :size="18" /></span>
                <span class="app-info"><b>{{ app.name }}</b><small>{{ app.desc }}</small></span>
                <button
                  type="button"
                  class="row-btn"
                  :class="{ added: app.owned }"
                  @click="app.owned ? store.removeFromDesk(app.id) : store.addToDesk(app.id)"
                >
                  {{ app.owned ? '已在桌面' : '加到桌面' }}
                </button>
              </div>
            </div>
          </section>
          <div class="icon-actions">
            <button type="button" class="continue-btn" @click="gotoCatalog">
              {{ tab === 'self' ? '前往应用中心创建应用' : '前往应用库浏览更多' }}
            </button>
          </div>
        </template>
      </div>
    </div>
  </dialog>
</template>

<style scoped lang="scss">
.custom-icon-dialog {
  width: min(980px, 94vw);
  max-width: 94vw;
  max-height: min(680px, 90vh);
  padding: 0;
  overflow: hidden;
  border: 1px solid rgb(255 255 255 / 18%);
  border-radius: 20px;
  background: rgb(24 32 30 / 86%);
  color: #f1f5f9;
  box-shadow: 0 28px 90px rgb(0 0 0 / 45%);
  backdrop-filter: blur(28px);
  -webkit-backdrop-filter: blur(28px);
}
.custom-icon-dialog::backdrop {
  background: rgb(8 12 14 / 44%);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
}
.icon-dialog-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 22px 24px 12px;
  h2 {
    font-size: 19px;
    font-weight: 650;
  }
  p {
    margin-top: 3px;
    color: rgb(241 245 249 / 62%);
    font-size: 12px;
  }
}
.head-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.lights {
  display: flex;
  gap: 7px;
  i {
    width: 10px;
    height: 10px;
    border-radius: 50%;
    display: block;
  }
  .green {
    background: #4ade80;
  }
  .red {
    background: #f87171;
  }
}
.icon-close {
  width: 28px;
  height: 28px;
  padding: 0;
  border-radius: 8px;
  color: rgb(241 245 249 / 70%);
}
.icon-close:hover {
  background: rgb(255 255 255 / 12%);
  color: #fff;
}
.icon-dialog-body {
  display: grid;
  grid-template-columns: 190px minmax(0, 1fr);
  height: min(580px, calc(90vh - 84px));
}
.icon-cats {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 12px;
  border-top: 1px solid rgb(255 255 255 / 10%);
  button {
    position: relative;
    justify-content: flex-start;
    gap: 10px;
    padding: 10px 12px;
    border-radius: 10px;
    color: rgb(241 245 249 / 72%);
    font-size: 13px;
    text-align: left;
    white-space: normal;
  }
  button:hover {
    background: rgb(255 255 255 / 8%);
    color: #fff;
  }
  button.active {
    background: rgb(255 255 255 / 12%);
    color: #fff;
    font-weight: 600;
  }
  button.active::before {
    content: '';
    position: absolute;
    left: 0;
    top: 20%;
    bottom: 20%;
    width: 3px;
    border-radius: 3px;
    background: #38bdf8;
  }
}
.cat-foot {
  margin-top: auto;
  padding: 8px 12px;
  color: rgb(241 245 249 / 48%);
  font-size: 11px;
}
.icon-panel {
  display: grid;
  align-content: start;
  gap: 10px;
  padding: 4px 24px 18px;
  overflow: auto;
  overscroll-behavior: contain;
  border-top: 1px solid rgb(255 255 255 / 10%);
}
.icon-card {
  display: grid;
  gap: 8px;
  padding: 13px 18px;
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 15px;
  background: rgb(255 255 255 / 7%);
}
.custom-icon-dialog :focus-visible {
  outline: 2px solid #38bdf8;
  outline-offset: 1px;
}
.field-label {
  color: rgb(241 245 249 / 88%);
  font-size: 12px;
  font-weight: 550;
}
.url-row {
  display: flex;
  gap: 10px;
}
.input-box {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 38px;
  padding: 0 12px;
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 9px;
  background: rgb(12 18 20 / 38%);
  color: rgb(241 245 249 / 60%);
  b {
    font-size: 12px;
    font-weight: 600;
  }
  input {
    flex: 1;
    min-width: 0;
    height: 100%;
    margin: 0;
    padding: 0;
    border: 0;
    background: transparent;
    color: #f1f5f9;
    font-size: 13px;
  }
  input::placeholder {
    color: rgb(241 245 249 / 42%);
  }
  &:focus-within {
    border-color: rgb(56 189 248 / 70%);
  }
}
.url-box {
  flex: 1;
}
.name-box,
.text-box {
  max-width: 420px;
}
.fetch-btn {
  flex: none;
  padding: 0 16px;
  border-radius: 9px;
  background: rgb(255 255 255 / 12%);
  color: #f1f5f9;
  font-size: 12px;
}
.fetch-btn:hover {
  background: rgb(255 255 255 / 20%);
}
.icon-picker {
  display: flex;
  gap: 14px;
}
.preview-wrap,
.upload-wrap {
  display: grid;
  justify-items: center;
  gap: 6px;
  font-size: 12px;
  color: rgb(241 245 249 / 75%);
}
.icon-preview,
.upload-preview {
  position: relative;
  display: grid;
  place-items: center;
  width: 64px;
  height: 64px;
  border-radius: 15px;
}
.icon-preview {
  border: 1px solid rgb(255 255 255 / 55%);
  color: #fff;
  overflow: visible;
  img {
    width: 100%;
    height: 100%;
    border-radius: inherit;
    object-fit: cover;
    background: rgb(255 255 255 / 85%);
  }
  b {
    font-size: 32px;
    font-weight: 550;
    text-shadow: 0 1px 4px rgb(0 0 0 / 25%);
  }
}
.edit-badge {
  position: absolute;
  right: -5px;
  bottom: -5px;
  display: grid;
  place-items: center;
  width: 22px;
  height: 22px;
  border: 2px solid rgb(24 32 30 / 95%);
  border-radius: 50%;
  background: #0a84ff;
  color: #fff;
}
.upload-preview {
  border: 1px dashed rgb(255 255 255 / 28%);
  color: rgb(241 245 249 / 65%);
  cursor: pointer;
}
.upload-wrap:hover .upload-preview {
  border-color: rgb(255 255 255 / 60%);
  color: #fff;
}
.upload-wrap input {
  display: none;
}
.swatches {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.swatch {
  width: 22px;
  height: 22px;
  padding: 0;
  border: 1px solid rgb(255 255 255 / 30%);
  border-radius: 50%;
}
.swatch[aria-pressed='true'] {
  outline: 2px solid #38bdf8;
  outline-offset: 2px;
}
.icon-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.save-btn,
.continue-btn,
.cancel-edit {
  height: 38px;
  padding: 0 20px;
  border-radius: 9px;
  font-size: 13px;
  font-weight: 600;
}
.save-btn {
  background: #0a84ff;
  color: #fff;
}
.save-btn:hover {
  background: #2c9aff;
}
.continue-btn {
  background: rgb(24 42 68 / 92%);
  color: #9dd4ff;
  border: 1px solid rgb(56 189 248 / 30%);
}
.continue-btn:hover {
  background: rgb(32 56 90 / 92%);
}
.cancel-edit {
  background: rgb(255 255 255 / 10%);
  color: rgb(241 245 249 / 80%);
}
.list-head h3 {
  font-size: 15px;
}
.list-head p {
  margin-top: 3px;
  color: rgb(241 245 249 / 60%);
  font-size: 12px;
}
.app-list {
  display: grid;
  gap: 8px;
  max-height: 340px;
  overflow: auto;
  scrollbar-width: thin;
}
.app-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  border: 1px solid rgb(255 255 255 / 10%);
  border-radius: 10px;
  background: rgb(12 18 20 / 30%);
}
.app-row.current {
  border-color: rgb(56 189 248 / 70%);
  background: rgb(56 189 248 / 12%);
}
.app-badge {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 9px;
  background: rgb(255 255 255 / 12%);
  color: #9dd4ff;
}
.app-info {
  display: grid;
  flex: 1;
  min-width: 0;
  gap: 2px;
  b {
    font-size: 13px;
    font-weight: 600;
  }
  small {
    overflow: hidden;
    color: rgb(241 245 249 / 55%);
    font-size: 11px;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.row-btn {
  flex: none;
  padding: 6px 11px;
  border-radius: 8px;
  background: #0a84ff;
  color: #fff;
  font-size: 12px;
}
.row-btn.added {
  background: rgb(255 255 255 / 12%);
  color: rgb(241 245 249 / 72%);
}
@media (max-width: 700px) {
  .custom-icon-dialog {
    width: 96vw;
    max-height: 94vh;
  }
  .icon-dialog-body {
    grid-template-columns: 1fr;
    height: auto;
    max-height: calc(94vh - 84px);
    overflow: auto;
  }
  .icon-cats {
    flex-direction: row;
    flex-wrap: wrap;
    border-top: 0;
    border-bottom: 1px solid rgb(255 255 255 / 10%);
  }
  .icon-cats button.active::before {
    top: auto;
    bottom: 0;
    left: 20%;
    right: 20%;
    width: auto;
    height: 3px;
  }
  .cat-foot {
    display: none;
  }
  .icon-panel {
    border-top: 0;
    padding: 14px;
  }
}
</style>
