<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/api/auth'
import { readAppAppearance, type AppProfile, type CenterApp } from '@/api/appCenter'
import { htmlAppApi } from '@/api/htmlApp'
import { appDataApi, type AppDataEndpoint, type AppDataTable } from '@/api/appData'
import AppTileIcon from '@/components/AppTileIcon.vue'
import Icon from '@/components/Icon.vue'
import { useHtmlApps } from '@/composables/useHtmlApps'
import { useWorkspace } from '@/stores/workspace'
import HtmlRunner from '@/runtime/HtmlRunner.vue'
import { loadPanel } from '@/components/loadPanel'
import AppWorkspaceProfile from './AppWorkspaceProfile.vue'
import AppWorkspaceSettings from './AppWorkspaceSettings.vue'

// 进入对应功能后再加载页面，避免首次打开工作台下载整套管理界面。
const AppBackendPanel = loadPanel(() => import('./AppBackendPanel.vue'))
const AppDataAiImport = loadPanel(() => import('./data/AppDataAiImport.vue'))

const props = defineProps<{
  app?: CenterApp
  loading: boolean
  error: string
  theme: 'dark' | 'light'
  saveProfile: (appCode: string, profile: AppProfile) => Promise<void>
  /** 详情弹窗是否处于窗口模式：窗口模式下标题栏可拖动，并提供最大化/缩放控制。 */
  inWindow?: boolean
  /** 窗口模式下是否已最大化（标题栏按钮显示为还原）。 */
  maximized?: boolean
  /** 当前应用是否正在执行启停、发布或删除操作。 */
  operating: boolean
  toggleStatus: (app: CenterApp) => void
  togglePublish: (app: CenterApp) => void
  removeApp: (app: CenterApp) => void
}>()
const emit = defineEmits<{
  reload: []
  'drag-start': [event: PointerEvent]
  'toggle-max': []
  'close-detail': []
}>()

// 按钮内的图标是 SVG 元素，按 Element 判断，避免点击图标被当成拖拽标题栏。
function isHeaderControl(target: EventTarget | null) {
  return target instanceof Element && Boolean(target.closest('button, a, input, select, textarea'))
}

function onHeaderPointerDown(event: PointerEvent) {
  if (!props.inWindow || event.button !== 0 || isHeaderControl(event.target)) return
  emit('drag-start', event)
}

function onHeaderDblclick(event: MouseEvent) {
  if (!props.inWindow || isHeaderControl(event.target)) return
  emit('toggle-max')
}
const route = useRoute()
const router = useRouter()
const workspaceStore = useWorkspace()

// 每个功能区有独立地址，刷新和浏览器前进后退会恢复当前工作位置。
const navigation = [
  {
    items: [
      { id: 'guide', label: '新手引导', icon: 'compass' },
    ],
  },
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
    ],
  },
  { items: [{ id: 'settings', label: '应用设置', icon: 'gear' }] },
] as const
const sections = navigation.flatMap((group) => [...group.items])
type WorkspaceSection = (typeof sections)[number]['id']
// 旧「数据预览」地址已合并到数据表，访问时直接落到数据表。
const defaultSection = sections.find((item) => item.id === 'overview') ?? sections[0]
const section = computed(() => {
  // 旧「数据预览」已合并到数据表；旧「JavaScript 函数」已下线，落到接口配置。
  if (route.query.section === 'preview') {
    return sections.find((item) => item.id === 'tables') ?? defaultSection
  }
  if (route.query.section === 'functions') {
    return sections.find((item) => item.id === 'endpoints') ?? defaultSection
  }
  return sections.find((item) => item.id === route.query.section) ?? defaultSection
})
const backendSection = computed(() => {
  switch (section.value.id) {
    case 'endpoints':
    case 'tables':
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
// 切换分区时回到顶部即可，不再单独渲染占核心空间的页标题（入口由左侧导航表达）。
watch(
  [() => props.app?.appCode, () => section.value.id],
  async () => {
    await nextTick()
    if (scroll.value) scroll.value.scrollTop = 0
  },
  { immediate: true },
)

const {
  ownerId,
  htmlApps,
  hasSnapshot,
  loading: loadingHtml,
  loadError: htmlLoadError,
  load: loadHtml,
  recordUpload,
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

// 概览展示当前引用的后端资源，仅加载列表计数与状态，不拉取 Schema 详情。
const overviewTables = ref<AppDataTable[]>([])
const overviewEndpoints = ref<AppDataEndpoint[]>([])
const overviewLoading = ref(false)
const overviewError = ref('')
let overviewLoadedFor = ''

async function loadOverviewRefs() {
  const app = props.app
  if (!app || ownerId.value === null || app.status !== 'ENABLED') return
  if (overviewLoadedFor === app.appCode && (overviewTables.value.length || overviewEndpoints.value.length)) return
  overviewLoading.value = true
  overviewError.value = ''
  try {
    const [tableResult, endpointResult] = await Promise.allSettled([
      appDataApi.tableList(app.appCode),
      appDataApi.endpointList(app.appCode),
    ])
    if (props.app?.appCode !== app.appCode) return
    overviewTables.value = tableResult.status === 'fulfilled' ? tableResult.value : []
    overviewEndpoints.value = endpointResult.status === 'fulfilled' ? endpointResult.value : []
    if (tableResult.status === 'rejected' && endpointResult.status === 'rejected') {
      const cause = tableResult.reason
      overviewError.value = cause instanceof ApiError ? cause.message : '后端资源加载失败'
    } else {
      overviewLoadedFor = app.appCode
    }
  } finally {
    overviewLoading.value = false
  }
}

const enabledTables = computed(() => overviewTables.value.filter((t) => t.status === 1))
const publishedEndpoints = computed(() => overviewEndpoints.value.filter((e) => e.status === 'PUBLISHED'))
const draftEndpoints = computed(() => overviewEndpoints.value.filter((e) => e.status === 'DRAFT'))
// 概览只说普通人能懂的话：小本子（数据表）、传话窗口（接口）、页面文件，三项齐了应用才能用。
const publishedEndpointNames = computed(() =>
  publishedEndpoints.value.map((e) => e.name).join('、'),
)
const refRows = computed(() => [
  {
    key: 'tables',
    icon: 'layers',
    label: '你的小本子（用来记事）',
    value: enabledTables.value.length ? enabledTables.value.map((t) => t.name).join('、') : '还没有小本子',
    status: overviewLoading.value ? '正在看…' : `${enabledTables.value.length} 张表在用`,
    ok: enabledTables.value.length > 0,
    link: 'tables' as WorkspaceSection | undefined,
    linkLabel: '去准备小本子',
  },
  {
    key: 'endpoints',
    icon: 'activity',
    label: '传话窗口（页面靠它存取东西）',
    value: publishedEndpoints.value.length
      ? publishedEndpointNames.value
      : draftEndpoints.value.length
        ? `${draftEndpoints.value.length} 个已安排好、还没正式开通`
        : '还没有传话窗口',
    status: publishedEndpoints.value.length
      ? `${publishedEndpoints.value.length} 个已经能用 · ${draftEndpoints.value.length} 个还没开通`
      : '页面暂时存不进、取不到东西',
    ok: publishedEndpoints.value.length > 0,
    link: 'endpoints' as WorkspaceSection | undefined,
    linkLabel: '去安排传话窗口',
  },
  {
    key: 'html',
    icon: 'pic',
    label: '页面文件（用户看到的样子）',
    value: detailFile.value ? detailFile.value.fileName : '尚未上传页面',
    status: detailFile.value ? '已放好，可以打开试用' : '还没上传',
    ok: !!detailFile.value,
    link: undefined as WorkspaceSection | undefined,
    linkLabel: '',
  },
])

watch(
  [() => props.app?.appCode, () => section.value.id, ownerId],
  ([code, sectionId]) => {
    if (code && sectionId === 'overview') void loadOverviewRefs()
  },
  { immediate: true },
)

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
    if (ownerId.value !== owner) return
    // 上传完成时用户可能已回到桌面，仍需更新同一账号的列表缓存。
    recordUpload(uploaded)
    // 重新上传网页文件后恢复该应用与个人空间的关联，桌面上可直接看到入口。
    workspaceStore.restoreHtmlAppToSpace(uploaded.appCode)
    if (runner.value !== activeRunner) return
    activeRunner?.stopApp(uploaded.appCode)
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
    <header
      class="workspace-header"
      :class="{ 'is-window-drag': inWindow }"
      @pointerdown="onHeaderPointerDown"
      @dblclick="onHeaderDblclick"
    >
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
        <span class="publish-badge" :class="{ on: app.published }">
          {{ app.published ? '已发布' : '未发布' }}
        </span>
      </div>
      <h1 v-else class="workspace-fallback-title">应用详情</h1>
      <div class="workspace-actions">
        <button
          v-if="inWindow"
          type="button"
          class="workspace-window-act"
          :aria-label="maximized ? '还原窗口' : '最大化窗口'"
          :title="maximized ? '还原窗口' : '最大化窗口'"
          @click="emit('toggle-max')"
        >
          <Icon :name="maximized ? 'restore' : 'maximize'" :size="15" />
        </button>
        <button
          type="button"
          class="workspace-window-close"
          aria-label="关闭应用详情"
          title="关闭"
          @click="emit('close-detail')"
        >
          <Icon name="x" :size="16" />
        </button>
      </div>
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
      <main ref="scroll" class="workspace-main" :aria-label="section.label">
        <div v-if="app" class="workspace-content">
          <div
            v-if="section.id === 'overview' || section.id === 'resources'"
            :class="{ 'workspace-overview': section.id === 'overview' }"
          >
            <section class="detail-card html-file-card" aria-label="你的页面文件">
              <h3>你的页面文件</h3>
              <p v-if="app.status !== 'ENABLED'">应用已停用，暂时无法上传网页。</p>
              <p v-else-if="ownerId === null || (!hasSnapshot && loadingHtml)" role="status">正在加载文件…</p>
              <template v-else-if="!hasSnapshot && htmlLoadError">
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
                <p v-else>把做好的网页文件放上来，以后在「我的空间」点开就能用，別人看不到。</p>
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
                    v-if="detailFile"
                    type="button"
                    class="btn btn-primary"
                    :disabled="htmlBusy"
                    @click="runDetail(detailFile.appCode)"
                  >
                    运行
                  </button>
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

            <AppWorkspaceProfile
              v-if="section.id === 'overview'"
              :app="app"
              :save-profile="saveProfile"
            />

            <section v-if="section.id === 'overview'" class="detail-card overview-refs" aria-label="做到哪一步了">
              <div class="overview-refs-head">
                <h3>做到哪一步了</h3>
                <button
                  v-if="overviewError"
                  type="button"
                  class="btn btn-small"
                  :disabled="overviewLoading"
                  @click="overviewLoadedFor = ''; loadOverviewRefs()"
                >
                  重新加载
                </button>
              </div>
              <p v-if="overviewError" role="alert">{{ overviewError }}</p>
              <p v-else-if="overviewLoading && !overviewTables.length && !overviewEndpoints.length" role="status">
                正在加载后端资源…
              </p>
              <ul class="ref-list">
                <li v-for="row in refRows" :key="row.key" class="ref-row">
                  <span class="ref-icon"><Icon :name="row.icon" :size="17" /></span>
                  <span class="ref-copy">
                    <span class="ref-label">{{ row.label }}</span>
                    <span class="ref-value" :title="row.value">{{ row.value }}</span>
                  </span>
                  <span class="ref-status" :data-ok="row.ok">{{ row.status }}</span>
                  <RouterLink
                    v-if="row.link"
                    class="ref-link"
                    :to="sectionLink(row.link)"
                    :aria-label="`${row.linkLabel}${row.label}`"
                  >
                    {{ row.linkLabel }} <Icon name="chevronRight" :size="14" />
                  </RouterLink>
                </li>
              </ul>
              <p class="ref-hint">
                第一次做应用？<RouterLink class="guide-step-link" :to="sectionLink('guide')">去新手引导一步步跟着做 <Icon name="chevronRight" :size="14" /></RouterLink>
              </p>
            </section>
          </div>

          <section v-else-if="section.id === 'guide'" class="detail-card guide-card" aria-label="新手操作指南">
            <h3>从零做一个能用的小应用</h3>
            <p class="guide-intro">
              不用会写程序也能看明白。一个能记事的小应用，就像开一家小店，只需要三样东西：
            </p>
            <div class="guide-parts">
              <div class="guide-part">
                <span class="guide-part-icon"><Icon name="pic" :size="20" /></span>
                <b>门面就是页面</b>
                <span>顾客看到、点来点去的地方，比如一张订单登记表、一份收款清单。</span>
              </div>
              <div class="guide-part">
                <span class="guide-part-icon"><Icon name="layers" :size="20" /></span>
                <b>小本子就是数据表</b>
                <span>把要记的事情一笔一笔记下来，比如每位顾客的订单都记一行。</span>
              </div>
              <div class="guide-part">
                <span class="guide-part-icon"><Icon name="activity" :size="20" /></span>
                <b>传话窗口就是接口</b>
                <span>页面不能直接翻小本子，要通过窗口传话：存一条、查几条、改一条。</span>
              </div>
            </div>
            <p class="guide-intro">
              顺序就是：先准备小本子 → 再安排传话窗口 → 最后做页面连起来。一步一步来，每步做完去「概览」页就能看到进度。
            </p>

            <ol class="guide-steps">
              <li class="guide-step">
                <span class="guide-step-no">1</span>
                <div class="guide-step-body">
                  <h4>先想清楚你要记什么</h4>
                  <p>动笔之前，先用一句话说清这个应用是干什么的，例如「记顾客下了哪些订单、付没付款」。这句话就写在左侧「应用设置」的名字和简介里，以后自己回头看也一目了然。</p>
                  <p>再把要记的信息一项一项列出来。以订单为例：顾客姓名、买的东西、件数、金额、付没付款、下单日期。列清楚了，下一步照着列就能建表。</p>
                </div>
              </li>
              <li class="guide-step">
                <span class="guide-step-no">2</span>
                <div class="guide-step-body">
                  <h4>准备你的小本子：新建一张数据表</h4>
                  <p>去左侧「数据表」，点新建。取个一看就懂的名字，比如「订单表」。记住一个原则：<b>一类事情用一张表，不要把两类事情记在同一张表里</b>（订单和顾客最好分开记）——就像账本也要按用途分开，找起来才不乱。</p>
                  <p>然后照着第 1 步列的东西，一项一项往表里加。每加一项填三样：</p>
                  <ul class="guide-list">
                    <li><b>叫什么</b>：用日常说法取名，如「客户姓名」「金额」「下单日期」，不要取看不懂的简称。</li>
                    <li><b>是哪种内容</b>：在下面几种里选一个——</li>
                  </ul>
                  <table class="guide-type-table">
                    <tbody>
                      <tr><td>文字</td><td>姓名、商品名、备注这类话</td><td>订单表里的「客户姓名」「商品」</td></tr>
                      <tr><td>整数（没有小数）</td><td>件数、人数、年龄</td><td>订单表里的「件数」填 3 就填 3</td></tr>
                      <tr><td>小数</td><td>金额、单价、身高这类带小数的数</td><td>订单表里的「金额」填 12.5</td></tr>
                      <tr><td>是 / 否开关</td><td>只有两个答案的问题</td><td>订单表里的「是否付款」</td></tr>
                      <tr><td>日期时间</td><td>哪天、几点</td><td>订单表里的「下单日期」</td></tr>
                    </tbody>
                  </table>
                  <ul class="guide-list">
                    <li><b>是不是必须填</b>：离开它就说不清的填「必须」——比如订单没有客户姓名就不成立；备注可填可不填，就不要填「必须」。</li>
                  </ul>
                  <p>建好后先在数据表里录 2～3 条假数据试试，看看列对不对、看起来顺不顺手。不顺手就趁现在改——表一旦真正用起来，改列名、删列都要多想一步。</p>
                  <RouterLink class="guide-step-link" :to="sectionLink('tables')">去准备你的小本子 <Icon name="chevronRight" :size="14" /></RouterLink>
                </div>
              </li>
              <li class="guide-step">
                <span class="guide-step-no">3</span>
                <div class="guide-step-body">
                  <h4>安排传话窗口：把事情交给页面去办</h4>
                  <p>页面上的按钮自己动不了，必须通过窗口传话。小本子准备好后，去左侧「接口配置」，照着要办的事，一件一件安排，<b>一个窗口只办一件事</b>，名字取大家看得懂的话：</p>
                  <table class="guide-type-table">
                    <tbody>
                      <tr><td>保存</td><td>把一批新记录记进小本子</td><td>建一个「保存订单」</td></tr>
                      <tr><td>查看</td><td>把小本子里的记录翻出来给页面看</td><td>建一个「查看订单列表」</td></tr>
                      <tr><td>修改</td><td>改掉已有的一条或几条记录</td><td>建一个「修改订单」</td></tr>
                      <tr><td>删除</td><td>删掉不用的记录</td><td>建一个「删除订单」</td></tr>
                      <tr><td>统计</td><td>算个数，比如一共有多少钱</td><td>建一个「统计总金额」</td></tr>
                    </tbody>
                  </table>
                  <p>每个窗口安排时只需要定三件事：</p>
                  <ul class="guide-list">
                    <li><b>对哪本小本子说话</b>：选对表，订单的事就找订单表，别找错本子。</li>
                    <li><b>允许动哪些列</b>：只放确实要用的列。比如「修改订单」只允许改金额和是否付款，客户姓名不让改，就不放进去——能少给的权限就少给，填错了也伤不到大事。</li>
                    <li><b>给页面看哪些列</b>：查看列表时只给页面上真要展示的列，没必要把每一列都端出去。</li>
                  </ul>
                  <p>安排好先点「试运行」看看结果对不对，没问题再点发布。<b>没开通的窗口页面是叫不动的</b>，这是最常见的「按钮点了没反应」的原因。全部安排完发布后，记得在接口配置页顶部把总开关打开，页面才能开始传话。</p>
                  <RouterLink class="guide-step-link" :to="sectionLink('endpoints')">去安排传话窗口 <Icon name="chevronRight" :size="14" /></RouterLink>
                </div>
              </li>
              <li class="guide-step">
                <span class="guide-step-no">4</span>
                <div class="guide-step-body">
                  <h4>把页面做出来，再交给窗口</h4>
                  <p>页面就是用户打开后看到的样子：一张登记表、一个列表、一排按钮。不会写代码可以先用手边的工具（或让 AI）把页面样子做出来，存成一个网页文件；会写代码的就把文件写好。关键不在样子好不好看，而在每个按钮都接对窗口：</p>
                  <ul class="guide-list">
                    <li>点「保存」按钮 → 走「保存订单」窗口；</li>
                    <li>打开列表 → 走「查看订单列表」窗口；</li>
                    <li>点「修改」→ 走「修改订单」窗口；点「删除」→ 走「删除订单」窗口；</li>
                    <li>想显示总额 → 走「统计总金额」窗口。</li>
                  </ul>
                  <p>页面里要按名字叫对窗口，名字写错就传不了话。已经做好的页面，照左侧「AI 连接」里第二个页签「提供给前端页面」的说法把调用方式抄进页面就行，平台会替页面把话传过去，不用自己带任何口令。</p>
                  <p>最后把文件交上来：去「概览」或「资料与文件」页的「你的页面文件」卡片里点上传（支持一个网页文件、一个文件夹或压缩包），然后点「运行」当场试。以后要改页面，重新上传替换同一个文件即可，不用从头再建。</p>
                  <RouterLink class="guide-step-link" :to="sectionLink('access')">去看页面怎么和窗口接上 <Icon name="chevronRight" :size="14" /></RouterLink>
                </div>
              </li>
              <li class="guide-step">
                <span class="guide-step-no">5</span>
                <div class="guide-step-body">
                  <h4>从头到尾试一遍，再正式用</h4>
                  <p>去「概览」页看「做到哪一步了」三项是不是都齐了；齐了再去「我的空间」打开应用，完整走一遍：新增一条 → 在列表里看到它 → 修改一下 → 再删除一条。五步都顺利，这个应用就可以放心日常用了。</p>
                  <ul class="guide-list">
                    <li>页面打不开：先去「概览」看第三项页面文件在不在、应用是不是已启用。</li>
                    <li>按钮点了没反应：八成是窗口还没开通、总开关没打开，或页面里窗口名字写错了。</li>
                    <li>列表是空的：先去数据表看看有没有记录；没有就先用页面「保存」一条试试。</li>
                    <li>修改不成功：修改时要认准列表里每条记录自带的那串编号，别拿客户姓名或商品名冒充编号。</li>
                  </ul>
                </div>
              </li>
            </ol>

            <div class="guide-shortcut">
              <b><Icon name="sparkles" :size="16" /> 嫌一步步搭太慢？可以让 AI 先搭个架子</b>
              <p>去左侧「AI 连接」的第一个页签，把你的想法用普通话说清楚（比如「我要记客户订单，包含姓名、商品、件数、金额、是否付款、下单日期，还要能保存、查看、修改、删除和统计总金额」），AI 会先把小本子和传话窗口都安排好，你检查一遍、改改名字就能用，省去上面第 2、3 步的大部分手工活。搭完后照样要发布窗口、打开总开关，再做页面。</p>
              <RouterLink class="guide-step-link" :to="sectionLink('access')">让 AI 先搭一个架子 <Icon name="chevronRight" :size="14" /></RouterLink>
            </div>
          </section>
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
          <AppWorkspaceSettings
            v-else-if="section.id === 'settings'"
            :app="app"
            :save-profile="saveProfile"
            :busy="operating"
            :toggle-status="toggleStatus"
            :toggle-publish="togglePublish"
            :remove-app="removeApp"
          />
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
    <!-- 运行窗口挂在 body 下，避免被详情弹窗的层叠上下文与裁切范围限制。 -->
    <Teleport to="body">
      <HtmlRunner
        v-if="ownerId !== null"
        :key="ownerId"
        ref="runner"
        :owner-id="ownerId"
        :apps="htmlApps"
        :app-label="appLabel"
        @error="htmlError = $event"
      />
    </Teleport>
  </div>
</template>

<style scoped lang="scss">
.workspace-actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 8px;
  margin-inline-start: auto;
}

.workspace-window-act,
.workspace-window-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  padding: 0;
  border: 1px solid var(--center-line);
  border-radius: 8px;
  background: var(--glass-chip);
  color: var(--center-muted);
  cursor: pointer;
  transition:
    background-color 0.26s ease,
    color 0.26s ease;

  &:hover {
    background: var(--center-soft);
    color: var(--center-accent);
  }
}

// 窗口模式下标题栏作为拖动把手，标题栏内的按钮和链接仍然保持可点击。
.workspace-header.is-window-drag {
  cursor: grab;
  touch-action: none;
  user-select: none;

  button,
  a {
    cursor: pointer;
  }
}

@media (max-width: 560px) {
  .workspace-actions {
    gap: 4px;
  }

  .workspace-window-act,
  .workspace-window-close {
    width: 30px;
    height: 30px;
  }
}
</style>
