<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/api/auth'
import { readAppAppearance, type CenterApp } from '@/api/appCenter'
import { htmlAppApi } from '@/api/htmlApp'
import AppTileIcon from '@/components/AppTileIcon.vue'
import Icon from '@/components/Icon.vue'
import { useHtmlApps } from '@/composables/useHtmlApps'
import HtmlRunner from '@/runtime/HtmlRunner.vue'
import { loadPanel } from '@/components/loadPanel'

// 进入对应功能后再加载页面，避免首次打开工作台下载整套管理界面。
const AppBackendPanel = loadPanel(() => import('./AppBackendPanel.vue'))
const AppDataAiImport = loadPanel(() => import('./data/AppDataAiImport.vue'))

const props = defineProps<{
  app?: CenterApp
  loading: boolean
  error: string
  theme: 'dark' | 'light'
}>()
const emit = defineEmits<{ reload: []; 'toggle-theme': [] }>()
const route = useRoute()
const router = useRouter()

// 每个功能区有独立地址，刷新和浏览器前进后退会恢复当前工作位置。
const navigation = [
  {
    items: [
      { id: 'overview', label: '概览', icon: 'grid' },
      { id: 'resources', label: '资料与文件', icon: 'folder' },
      { id: 'access', label: 'AI 连接', icon: 'sparkles' },
    ],
  },
  {
    label: '后端服务',
    items: [
      { id: 'endpoints', label: '接口配置', icon: 'code' },
      { id: 'tables', label: '数据表', icon: 'layers' },
      { id: 'preview', label: '数据预览', icon: 'list' },
      { id: 'functions', label: 'JavaScript 函数', icon: 'activity' },
    ],
  },
  { items: [{ id: 'settings', label: '应用设置', icon: 'gear' }] },
] as const
const sections = navigation.flatMap((group) => [...group.items])
type WorkspaceSection = (typeof sections)[number]['id']
const section = computed(() => sections.find((item) => item.id === route.query.section) ?? sections[0])
const backendSection = computed(() => {
  switch (section.value.id) {
    case 'endpoints':
    case 'tables':
    case 'preview':
    case 'functions':
      return section.value.id
    default:
      return null
  }
})
function sectionLink(id: WorkspaceSection) {
  return {
    name: 'appWorkspace',
    params: { appCode: route.params.appCode },
    query: id === 'overview' ? {} : { section: id },
  }
}

const scroll = ref<HTMLElement>()
const heading = ref<HTMLElement>()
watch(
  [() => props.app?.appCode, () => section.value.id],
  async () => {
    await nextTick()
    if (scroll.value) scroll.value.scrollTop = 0
    heading.value?.focus({ preventScroll: true })
  },
  { immediate: true },
)

const appDate = new Intl.DateTimeFormat('zh-CN', {
  dateStyle: 'medium',
  timeStyle: 'short',
})
function formatAppDate(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : appDate.format(date)
}

const {
  ownerId,
  htmlApps,
  loading: loadingHtml,
  loadError: htmlLoadError,
  load: loadHtml,
  appLabel,
} = useHtmlApps(true, () => section.value.id === 'overview' || section.value.id === 'resources')
const runner = ref<InstanceType<typeof HtmlRunner>>()
const uploadingHtml = ref(false)
const htmlBusy = computed(() => uploadingHtml.value || !!runner.value?.opening)
const htmlPicker = ref<HTMLInputElement>()
const folderPicker = ref<HTMLInputElement>()
const htmlError = ref('')
const detailFile = computed(
  () => props.app && htmlApps.value.find((app) => app.centerCode === props.app?.appCode),
)
watch(ownerId, () => {
  uploadingHtml.value = false
  htmlError.value = ''
})

async function uploadDetailFile(event: Event) {
  const input = event.currentTarget as HTMLInputElement
  const app = props.app
  const owner = ownerId.value
  const files = Array.from(input.files ?? [])
  if (!files.length || app?.status !== 'ENABLED' || owner === null || htmlBusy.value) return
  input.value = ''
  htmlError.value = ''
  const folder = !!files[0].webkitRelativePath
  if (!folder && !/\.(?:html?|zip)$/i.test(files[0].name)) {
    htmlError.value = '请选择 HTML 或 ZIP 文件'
    return
  }
  if (!folder && !files[0].size) {
    htmlError.value = '请选择非空的文件'
    return
  }
  if (files.length > 40 || files.reduce((bytes, file) => bytes + file.size, 0) > 1024 * 1024) {
    htmlError.value = '应用包最多包含 40 个文件，大小不得超过 1 MiB'
    return
  }
  const activeRunner = runner.value
  uploadingHtml.value = true
  try {
    const uploaded = await htmlAppApi.upload(files, {
      centerCode: app.appCode,
      name: app.name,
    })
    if (runner.value !== activeRunner || ownerId.value !== owner) return
    activeRunner?.stopApp(uploaded.appCode)
    htmlApps.value = [uploaded, ...htmlApps.value.filter((item) => item.appCode !== uploaded.appCode)]
    emit('reload')
  } catch (cause) {
    if (
      runner.value === activeRunner &&
      ownerId.value === owner &&
      props.app?.appCode === app.appCode
    ) {
      htmlError.value = cause instanceof ApiError ? cause.message : '上传失败，请重试'
    }
  } finally {
    if (ownerId.value === owner) uploadingHtml.value = false
  }
}
function runDetail(appCode: string) {
  htmlError.value = ''
  void runner.value?.openApp(appCode)
}
</script>

<template>
  <div class="app-workspace" :data-theme="theme">
    <header class="workspace-header">
      <RouterLink class="workspace-back" to="/appcenter">
        <Icon name="arrowLeft" :size="16" /> 返回我的应用
      </RouterLink>
      <div class="workspace-identity" v-if="app">
        <AppTileIcon
          id="detailLogo"
          class="workspace-logo"
          :appearance="readAppAppearance(app.appearanceJson)"
          :size="22"
        />
        <div class="workspace-app-name">
          <h1 id="detailName">{{ app.name }}</h1>
          <code>{{ app.appCode }}</code>
        </div>
        <span class="status" :class="app.status === 'ENABLED' ? 'on' : 'off'">
          {{ app.status === 'ENABLED' ? '已启用' : '已停用' }}
        </span>
      </div>
      <h1 v-else class="workspace-fallback-title">应用详情</h1>
      <button
        type="button"
        class="btn workspace-theme"
        @click="emit('toggle-theme')"
        :aria-label="theme === 'dark' ? '切换到浅色主题' : '切换到深色主题'"
      >
        <Icon :name="theme === 'dark' ? 'sun' : 'moon'" :size="17" />
      </button>
    </header>

    <div class="workspace-body" :class="{ 'is-loading': !app }">
      <nav v-if="app" class="workspace-nav" aria-label="应用功能">
        <div v-for="group in navigation" :key="group.items[0].id" class="workspace-nav-group">
          <div v-if="'label' in group" class="workspace-nav-label">
            {{ group.label }}
          </div>
          <RouterLink
            v-for="item in group.items"
            :key="item.id"
            class="workspace-nav-link"
            :to="sectionLink(item.id)"
            :aria-current-value="section.id === item.id ? 'page' : 'false'"
          >
            <Icon :name="item.icon" :size="17" /> {{ item.label }}
          </RouterLink>
        </div>
      </nav>
      <main ref="scroll" class="workspace-main" aria-label="应用工作台">
        <div v-if="app" class="workspace-content">
          <div class="workspace-page-heading">
            <h2 ref="heading" tabindex="-1">{{ section.label }}</h2>
          </div>

          <div
            v-if="section.id === 'overview' || section.id === 'resources'"
            :class="{ 'detail-grid workspace-overview': section.id === 'overview' }"
          >
            <section v-if="section.id === 'overview'" class="detail-card">
              <h3>应用信息</h3>
              <dl class="workspace-facts">
                <dt>应用名称</dt>
                <dd>{{ app.name }}</dd>
                <dt>应用编码</dt>
                <dd>
                  <code>{{ app.appCode }}</code>
                </dd>
                <dt>创建时间</dt>
                <dd>{{ formatAppDate(app.createdAt) }}</dd>
                <dt>应用描述</dt>
                <dd>{{ app.description || '暂无描述' }}</dd>
              </dl>
            </section>

            <section class="detail-card html-file-card" aria-label="HTML 入口文件">
              <h3>HTML 入口文件</h3>
              <p v-if="app.status !== 'ENABLED'">应用已停用，暂时无法上传网页。</p>
              <p v-else-if="ownerId === null || loadingHtml" role="status">正在加载文件…</p>
              <template v-else-if="htmlLoadError">
                <p role="alert">{{ htmlLoadError }}</p>
                <button type="button" class="btn" @click="loadHtml">重新加载</button>
              </template>
              <template v-else>
                <div v-if="detailFile" class="html-file-info">
                  <Icon name="code" :size="20" />
                  <div>
                    <b>{{ detailFile.fileName }}</b>
                    <small>{{ Math.ceil(detailFile.size / 1024) }} KiB · 仅自己可见</small>
                  </div>
                </div>
                <p v-if="detailFile" role="status">已添加到「我的空间」。</p>
                <p v-else>上传后，「我的空间」会显示名为「{{ app.name }}」的应用，仅自己可见。</p>
                <input
                  ref="htmlPicker"
                  type="file"
                  hidden
                  accept=".html,.htm,.zip"
                  aria-label="选择应用 HTML 文件"
                  @change="uploadDetailFile"
                />
                <input
                  ref="folderPicker"
                  type="file"
                  hidden
                  webkitdirectory
                  aria-label="选择应用文件夹"
                  @change="uploadDetailFile"
                />
                <p v-if="htmlError" role="alert">{{ htmlError }}</p>
                <div class="detail-actions">
                  <button
                    type="button"
                    class="btn"
                    :class="{ 'btn-primary': !detailFile }"
                    :disabled="htmlBusy"
                    @click="htmlPicker?.click()"
                  >
                    <Icon name="share" :size="15" />
                    {{
                      uploadingHtml ? '上传中…' : detailFile ? '替换 HTML 或 ZIP' : '上传 HTML 或 ZIP'
                    }}
                  </button>
                  <button type="button" class="btn" :disabled="htmlBusy" @click="folderPicker?.click()">
                    {{ detailFile ? '用文件夹替换' : '上传文件夹' }}
                  </button>
                  <template v-if="detailFile">
                    <button
                      type="button"
                      class="btn"
                      :disabled="htmlBusy"
                      @click="runDetail(detailFile.appCode)"
                    >
                      运行
                    </button>
                    <button
                      type="button"
                      class="btn btn-primary"
                      :disabled="uploadingHtml"
                      @click="router.push('/home')"
                    >
                      去我的空间 <Icon name="chevronRight" :size="15" />
                    </button>
                  </template>
                </div>
                <p class="file-help">
                  {{ detailFile ? '替换会覆盖当前网页。' : '' }}支持 HTML、文件夹或 ZIP。应用包需包含
                  index.html，最多 40 个文件，解压后最大 1 MiB。
                </p>
              </template>
            </section>
          </div>
          <AppBackendPanel
            v-else-if="backendSection && ownerId !== null && app.status === 'ENABLED'"
            :key="ownerId"
            :section="backendSection"
            :center-code="app.appCode"
            :app-name="app.name"
          />
          <AppDataAiImport
            v-else-if="section.id === 'access' && ownerId !== null && app.status === 'ENABLED'"
            :key="ownerId"
            :center-code="app.appCode"
            :app-name="app.name"
          />
          <p v-else-if="section.id === 'settings'" class="workspace-empty">暂无可编辑的应用设置。</p>
          <p v-else class="workspace-empty" role="status">
            {{ app.status !== 'ENABLED' ? '应用已停用。' : '正在验证账号…' }}
          </p>
        </div>
        <div v-else class="workspace-content workspace-empty">
          <p v-if="loading" role="status">正在加载应用…</p>
          <template v-else-if="error">
            <p role="alert">{{ error }}</p>
            <button type="button" class="btn" @click="emit('reload')">重新加载</button>
          </template>
          <p v-else>应用不存在或当前账号无权访问。</p>
        </div>
      </main>
    </div>
    <HtmlRunner
      v-if="ownerId !== null"
      :key="ownerId"
      ref="runner"
      :owner-id="ownerId"
      :apps="htmlApps"
      :app-label="appLabel"
      @error="htmlError = $event"
    />
  </div>
</template>
