<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { appDataApi, type AppDataEndpoint, type AppDataEndpointsState, type AppDataTable } from '@/api/appData'
import { ApiError } from '@/api/auth'
import Icon from '@/components/Icon.vue'
import { appDataImportExample, appDataImportRules } from './appDataImportRules'
import { buildEndpointDocumentation } from './appDataEndpointDoc'

const props = defineProps<{ centerCode: string; appName: string }>()
const bundleText = ref('')
const tables = ref<AppDataTable[]>([])
const rulesOpen = ref(false)
const error = ref('')
const notice = ref('')
const imported = ref<{ tableCodes: string[]; endpointCodes: string[] }>()
const busy = ref(false)
const activeTab = ref<'generate' | 'frontend'>('generate')
const aiTabs = [
  { id: 'generate' as const, label: '快速生成表与接口', hint: '复制规则 → 粘贴导入' },
  { id: 'frontend' as const, label: '提供给前端页面', hint: '选接口 → 复制代码 → 测试' },
]
const frontendEndpoints = ref<AppDataEndpoint[]>([])
const endpointsState = ref<AppDataEndpointsState>()
const frontendCode = ref('')
const frontendEnv = ref<'sandbox' | 'local'>('sandbox')
const demoDataText = ref('{"page":1,"pageSize":20}')
const invokeBusy = ref(false)
const invokeResult = ref('')
const invokeError = ref('')
const frontendBusy = ref(false)
const frontendNotice = ref('')
const enableError = ref('')
const docBusy = ref(false)
const docText = ref('')
const docNotice = ref('')
const docError = ref('')
const publishedEndpoints = computed(() => frontendEndpoints.value.filter((item) => item.status === 'PUBLISHED'))
const selectedFrontend = computed(() => frontendEndpoints.value.find((item) => item.endpointCode === frontendCode.value))
const globalEnabled = computed(() => endpointsState.value?.endpointsEnabled === true)
const allReady = computed(() => globalEnabled.value
  && (endpointsState.value?.draftCount ?? 0) === 0 && publishedEndpoints.value.length > 0)
const enableAllText = computed(() => frontendBusy.value ? '处理中…' : allReady.value ? '已全部发布并启用' : '一键发布并启用')
const readyKind = computed(() => !endpointsState.value ? 'unknown'
  : allReady.value ? 'ready' : publishedEndpoints.value.length ? 'attention' : 'empty')
function statusLabel(status: string) {
  return status === 'PUBLISHED' ? '已发布' : status === 'DISABLED' ? '已禁用' : '草稿'
}
const demoDataValid = computed(() => {
  try { const v: unknown = JSON.parse(demoDataText.value || '{}'); return !!v && typeof v === 'object' && !Array.isArray(v) } catch { return false }
})
function sampleFor(endpoint?: AppDataEndpoint) {
  switch (endpoint?.op) {
    case 'INSERT_MANY': return { rows: [] }
    case 'UPDATE': return { ids: [], patch: {} }
    case 'DELETE': return { ids: [] }
    case 'AGGREGATE': return {}
    default: return { page: 1, pageSize: 20 }
  }
}
watch(selectedFrontend, (endpoint) => { if (endpoint) demoDataText.value = JSON.stringify(sampleFor(endpoint), null, 2) }, { immediate: true })
const sandboxSnippet = computed(() => {
  const code = frontendCode.value || 'listOrders'
  const data = demoDataValid.value ? demoDataText.value.trim() : '{}'
  return `// 在 MileDock 内打开的 HTML 页面中直接调用（沙箱已注入，无需 Token）\nconst result = await window.MileDock.invoke('${code}', ${data})\nconsole.log('接口返回', result)`
})
const localSnippet = computed(() => {
  const code = frontendCode.value || 'listOrders'
  const data = demoDataValid.value ? demoDataText.value.trim() : '{}'
  return `// 本地开发 HTML：先在 MileDock 登录后从浏览器存储取 Token，不要把 Token 写进代码仓库\nconst token = localStorage.getItem('miledock.web.token')\nconst response = await fetch('/clientApi/appData/invoke', {\n  method: 'POST',\n  headers: { 'Content-Type': 'application/json', 'miledock-token': token },\n  body: JSON.stringify({ appCode: '${props.centerCode}', endpointCode: '${code}', data: ${data} }),\n})\nconst payload = await response.json()\nif (!response.ok || payload.code !== 0) throw new Error(payload.msg || '调用失败')\nconst result = payload.data\nconsole.log('接口返回', result)`
})
const currentSnippet = computed(() => frontendEnv.value === 'sandbox' ? sandboxSnippet.value : localSnippet.value)
async function loadFrontendData() {
  try {
    const [list, state, tableList] = await Promise.all([
      appDataApi.endpointList(props.centerCode),
      appDataApi.endpointState(props.centerCode).catch(() => undefined),
      appDataApi.tableList(props.centerCode).catch(() => [] as AppDataTable[]),
    ])
    frontendEndpoints.value = Array.isArray(list) ? list : []
    if (state && typeof state === 'object' && !Array.isArray(state)) endpointsState.value = state
    if (Array.isArray(tableList) && tableList.length) tables.value = tableList.filter((table) => table.status === 1)
    const firstPublished = frontendEndpoints.value.find((item) => item.status === 'PUBLISHED') ?? frontendEndpoints.value[0]
    if (firstPublished && !frontendEndpoints.value.some((item) => item.endpointCode === frontendCode.value)) frontendCode.value = firstPublished.endpointCode
  } catch {}
}
async function enableAllFromGuide() {
  if (frontendBusy.value) return
  frontendBusy.value = true; enableError.value = ''; frontendNotice.value = ''
  try {
    endpointsState.value = await appDataApi.endpointEnableAll({ centerCode: props.centerCode })
    await loadFrontendData()
    frontendNotice.value = '草稿已发布、总开关已启用，现在可以选择已发布接口复制代码或测试。'
  } catch (cause) { enableError.value = cause instanceof ApiError ? cause.message : '一键发布失败，请稍后重试' } finally { frontendBusy.value = false }
}
async function buildDoc() {
  const published = publishedEndpoints.value
  const entries = await Promise.all(published.map(async (endpoint) => {
    try {
      const versions = await appDataApi.endpointVersions(props.centerCode, endpoint.endpointCode)
      const current = versions.find((item) => item.version === endpoint.publishedVersion)
        ?? [...versions].sort((a, b) => b.version - a.version)[0]
      return [endpoint.endpointCode, current ? current.config : endpoint.draftConfig] as const
    } catch {
      return [endpoint.endpointCode, endpoint.draftConfig] as const
    }
  }))
  docText.value = buildEndpointDocumentation({
    appName: props.appName,
    centerCode: props.centerCode,
    globalEnabled: globalEnabled.value,
    endpoints: frontendEndpoints.value,
    tables: tables.value,
    publishedConfigs: Object.fromEntries(entries),
  })
  return docText.value
}

async function copyDoc() {
  if (docBusy.value || !publishedEndpoints.value.length) return
  docBusy.value = true; docError.value = ''; docNotice.value = ''
  try {
    await navigator.clipboard.writeText(await buildDoc())
    docNotice.value = `接口文档已复制，共 ${publishedEndpoints.value.length} 个已发布接口，可直接粘贴给前端或 AI。`
  } catch {
    docError.value = '接口文档生成或复制失败，请展开下方预览后手动复制。'
  } finally { docBusy.value = false }
}

async function downloadDoc() {
  if (docBusy.value || !publishedEndpoints.value.length) return
  docBusy.value = true; docError.value = ''; docNotice.value = ''
  try {
    const text = await buildDoc()
    const name = (props.appName || props.centerCode).replace(/[\\/:*?"<>|]/g, '_') + '-接口文档.md'
    const url = URL.createObjectURL(new Blob([text], { type: 'text/markdown;charset=utf-8' }))
    const link = document.createElement('a')
    link.href = url
    link.download = name
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
    docNotice.value = `接口文档已导出为 ${name}，共 ${publishedEndpoints.value.length} 个已发布接口。`
  } catch {
    docError.value = '接口文档导出失败，请展开下方预览后手动复制保存。'
  } finally { docBusy.value = false }
}

async function testInvoke() {
  if (invokeBusy.value || !frontendCode.value) return
  if (!demoDataValid.value) { invokeError.value = '测试参数必须是 JSON 对象'; return }
  if (selectedFrontend.value && selectedFrontend.value.status !== 'PUBLISHED') { invokeError.value = '该接口尚未发布，请先在「接口配置」发布或点上方一键启用。'; return }
  invokeBusy.value = true; invokeError.value = ''; invokeResult.value = ''
  try {
    const data = JSON.parse(demoDataText.value || '{}') as Record<string, unknown>
    const result = await appDataApi.invoke({ appCode: props.centerCode, endpointCode: frontendCode.value, data })
    invokeResult.value = JSON.stringify(result, null, 2)
  } catch (cause) { invokeError.value = cause instanceof ApiError ? cause.message : '调用失败，请稍后重试' } finally { invokeBusy.value = false }
}


// 只附上表、字段和索引标识，让 AI 能给现有表生成接口。
const rules = computed(() => {
  if (!tables.value.length) return appDataImportRules
  const context = tables.value.map(({ tableCode, schema, indexes }) => ({
    tableCode,
    fields: schema.fields.map(({ name, type, required }) => ({ name, type, required })),
    indexes,
  }))
  return appDataImportRules + '\n\n当前应用已有表（只用于匹配标识；引用已有表时不要将它重新放入 tables）：\n'
    + JSON.stringify(context, null, 2)
})

const steps = [
  { title: '复制规则', text: '把生成规则发给任意 AI 对话' },
  { title: '描述需求', text: '告诉 AI 要保存什么数据、提供哪些操作' },
  { title: '粘贴导入', text: '把 AI 返回的 JSON 粘贴回来导入' },
] as const

function stripFence(text: string) {
  const trimmed = text.trim()
  // 允许整段粘贴 AI 输出的 JSON 代码块，保留配置原文中的数字精度。
  return /^```(?:json)?[ \t]*\r?\n([\s\S]*?)\r?\n```$/i.exec(trimmed)?.[1] ?? trimmed
}

// 粘贴后实时校验 JSON，并提前告知将导入的表与接口数量，避免点导入才发现错误。
const parsed = computed(() => {
  const text = bundleText.value.trim()
  if (!text) return { state: 'empty' as const, tables: 0, endpoints: 0 }
  try {
    const value: unknown = JSON.parse(stripFence(text))
    if (!value || typeof value !== 'object' || Array.isArray(value)) {
      return { state: 'invalid' as const, tables: 0, endpoints: 0 }
    }
    const bundle = value as { tables?: unknown; endpoints?: unknown }
    return {
      state: 'valid' as const,
      tables: Array.isArray(bundle.tables) ? bundle.tables.length : 0,
      endpoints: Array.isArray(bundle.endpoints) ? bundle.endpoints.length : 0,
    }
  } catch {
    return { state: 'invalid' as const, tables: 0, endpoints: 0 }
  }
})
const canImport = computed(() => parsed.value.state === 'valid')

const jsonStateText = computed(() => {
  if (parsed.value.state === 'empty') return '尚未粘贴配置。请从 AI 对话复制返回的 JSON 后粘贴到这里。'
  if (parsed.value.state === 'invalid') return 'JSON 解析失败，请检查是否粘贴完整，或重新让 AI 只输出一个 JSON 对象。'
  return `JSON 格式正确：将新建 ${parsed.value.tables} 张数据表、生成 ${parsed.value.endpoints} 个接口草稿（已有表直接引用，不重复创建）。`
})

onMounted(async () => { await loadFrontendData() })

async function copyText(text: string, success: string, fallback: string) {
  error.value = ''
  notice.value = ''
  try {
    await navigator.clipboard.writeText(text)
    notice.value = success
  } catch {
    error.value = fallback
  }
}

function copyRules() {
  return copyText(rules.value, '生成规则已复制，去 AI 对话里粘贴它并描述你的需求', '无法复制，请展开并手动复制生成规则')
}

function copyExampleRequest() {
  const example = `请按上面的规则，为我的应用「${props.appName}」生成一份可以直接导入的 JSON 配置。`
    + '我要保存每次练习的题目、用时和正确率，需要新增记录和分页查询的接口。只输出一个 JSON 对象，不要解释。'
  return copyText(example, '示例需求已复制，粘贴到 AI 对话并替换成你的真实需求', '无法复制，请手动描述需求')
}

function insertExample() {
  bundleText.value = JSON.stringify(appDataImportExample, null, 2)
  error.value = ''
  notice.value = ''
  imported.value = undefined
}

function clearBundle() {
  bundleText.value = ''
  error.value = ''
  notice.value = ''
  imported.value = undefined
}

async function importBundle() {
  if (busy.value) return
  error.value = ''
  notice.value = ''
  const bundleJson = stripFence(bundleText.value)
  try {
    JSON.parse(bundleJson)
  } catch {
    error.value = '请粘贴有效的配置 JSON 或一个完整的 JSON 代码块'
    return
  }
  busy.value = true
  try {
    const result = await appDataApi.importBundle({
      centerCode: props.centerCode,
      appName: props.appName,
      bundleJson,
    })
    imported.value = result
    notice.value = '导入完成，数据表 ' + result.tableCodes.length + ' 张，接口草稿 '
      + result.endpointCodes.length + ' 个。接口仍是草稿，请到「接口配置」确认并发布后，HTML 应用才可调用。'
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '导入失败，请稍后重试'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="detail-card ai-import" aria-labelledby="ai-import-title">
    <header class="ai-head">
      <span class="ai-head-icon"><Icon name="sparkles" :size="20" /></span>
      <div>
        <h3 id="ai-import-title">用 AI 生成数据配置</h3>
        <p class="sub">先用 AI 生成表与接口草稿，再把已发布接口接入前端页面。本页不调用任何 AI。</p>
      </div>
    </header>

    <div class="ai-tabs" role="tablist" aria-label="AI 连接方式">
      <button v-for="tab in aiTabs" :key="tab.id" type="button" role="tab" :aria-selected="activeTab === tab.id" :data-active="activeTab === tab.id" @click="activeTab = tab.id">
        <strong>{{ tab.label }}</strong><small>{{ tab.hint }}</small>
      </button>
    </div>
    <div v-show="activeTab === 'generate'">
    <section class="ai-block first" aria-label="步骤 1：复制规则并描述需求">
      <h4><span class="step-num small">1</span> 把规则发给 AI，并描述你的需求</h4>
      <p class="sub">
        规则里写明了数据表与接口的格式、标识命名和已有表清单。把规则发给任意 AI 后，在同一对话里说明要保存的数据和操作，并要求它「只输出一个 JSON 对象」。
      </p>
      <div v-if="tables.length" class="existing-tables">
        <span class="existing-label">当前应用已有 {{ tables.length }} 张表，AI 会据此复用而不是重建：</span>
        <span v-for="table in tables" :key="table.tableCode" class="table-chip">
          {{ table.name }} · {{ table.tableCode }} · {{ table.schema.fields?.length ?? 0 }} 字段
        </span>
      </div>
      <div class="detail-actions">
        <button type="button" class="btn btn-primary" :disabled="busy" @click="copyRules">
          <Icon name="copy" :size="15" /> 复制生成规则
        </button>
        <button type="button" class="btn" :disabled="busy" @click="copyExampleRequest">
          复制示例需求
        </button>
        <button type="button" class="btn" :aria-expanded="rulesOpen" @click="rulesOpen = !rulesOpen">
          {{ rulesOpen ? '收起生成规则' : '查看生成规则' }}
        </button>
      </div>
      <p class="ai-note">已有表直接用其标识引用，不要让 AI 把已有表重新放进 tables；也不要把业务记录或测试数据写进配置。</p>
      <pre v-if="rulesOpen" class="import-rules">{{ rules }}</pre>
    </section>

    <form class="ai-block import-form" @submit.prevent="importBundle" aria-label="步骤 2：粘贴并导入">
      <h4><span class="step-num small">2</span> 粘贴 AI 返回的 JSON 并导入</h4>
      <label for="ai-bundle-json">AI 生成的配置 JSON</label>
      <textarea id="ai-bundle-json" v-model="bundleText" rows="12" spellcheck="false"
        :disabled="busy" placeholder="把 AI 返回的 JSON（或整段 JSON 代码块）粘贴到这里" />
      <p class="json-state" :data-state="parsed.state" role="status">{{ jsonStateText }}</p>
      <p class="sub">
        导入会创建新的数据表和接口草稿（接口需再发布才可调用）。同名且相同的配置可复用，遇到同名不同配置时整批导入失败。
      </p>
      <div class="detail-actions">
        <button type="submit" class="btn btn-primary" :disabled="busy || !canImport">
          {{ busy ? '正在导入…' : '导入数据表和接口草稿' }}
          <span v-if="parsed.state === 'valid'">（{{ parsed.tables }} 张表 · {{ parsed.endpoints }} 个接口）</span>
        </button>
        <button type="button" class="btn" :disabled="busy || !!bundleText.trim()" @click="insertExample">
          填入 JSON 示例看效果
        </button>
        <button v-if="bundleText.trim()" type="button" class="btn" :disabled="busy" @click="clearBundle">
          清空重粘贴
        </button>
      </div>
      <p v-if="error" role="alert">{{ error }}</p>
      <template v-if="notice">
        <p role="status">{{ notice }}</p>
        <div v-if="imported" class="import-links">
          <RouterLink :to="{ name: 'appWorkspace', params: { appCode: centerCode }, query: { section: 'tables' } }">
            查看数据表 <Icon name="chevronRight" :size="14" />
          </RouterLink>
          <RouterLink :to="{ name: 'appWorkspace', params: { appCode: centerCode }, query: { section: 'endpoints' } }">
            去发布接口草稿 <Icon name="chevronRight" :size="14" />
          </RouterLink>
        </div>
      </template>
    </form>
    </div>
    <div v-show="activeTab === 'frontend'" class="frontend-guide">
      <div class="ready-bar" :data-kind="readyKind">
        <span class="ready-dot" aria-hidden="true" />
        <span class="ready-text">
          <template v-if="endpointsState">
            <template v-if="publishedEndpoints.length">
              当前有 {{ publishedEndpoints.length }} 个已发布接口<template v-if="globalEnabled">，总开关已启用，可直接接入。</template><template v-else>，但总开关未启用，调用会被拒绝。</template>
            </template>
            <template v-else>还没有已发布接口，先一键发布草稿，或到「接口配置」发布。</template>
          </template>
          <template v-else>接口状态未获取到，可刷新重试。</template>
        </span>
        <span v-if="endpointsState" class="ready-meta">
          已发布 {{ endpointsState.publishedCount }} · 待发布 {{ endpointsState.draftCount }} · 已禁用 {{ endpointsState.disabledCount }} · 总开关{{ globalEnabled ? '开' : '关' }}
        </span>
        <div class="ready-actions">
          <button type="button" class="btn btn-primary" :disabled="frontendBusy || allReady" @click="enableAllFromGuide">{{ enableAllText }}</button>
          <button type="button" class="btn" :disabled="docBusy || !publishedEndpoints.length" @click="copyDoc"><Icon name="copy" :size="15" /> {{ docBusy ? '生成中…' : '复制接口文档' }}</button>
          <button type="button" class="btn" :disabled="docBusy || !publishedEndpoints.length" @click="downloadDoc"><Icon name="download" :size="15" /> 导出文档</button>
          <button type="button" class="btn" :disabled="frontendBusy" @click="loadFrontendData">刷新</button>
          <RouterLink class="btn" :to="{ name: 'appWorkspace', params: { appCode: centerCode }, query: { section: 'endpoints' } }">去接口配置</RouterLink>
        </div>
      </div>
      <p v-if="frontendNotice" class="ready-notice" role="status">{{ frontendNotice }}</p>
      <p v-if="enableError" class="ready-error" role="alert">{{ enableError }}</p>
      <p v-if="docNotice" class="ready-notice" role="status">{{ docNotice }}</p>
      <p v-if="docError" class="ready-error" role="alert">{{ docError }}</p>
      <details v-if="docText" class="doc-preview" open>
        <summary>接口文档预览（{{ publishedEndpoints.length }} 个已发布接口）</summary>
        <pre class="import-rules doc-preview-text">{{ docText }}</pre>
      </details>

      <div v-if="!frontendEndpoints.length" class="frontend-empty">
        <strong>暂无接口</strong>
        <span>先导入一份配置生成接口草稿，或在「接口配置」新建接口，再回来发布并接入。</span>
        <div class="detail-actions">
          <button type="button" class="btn btn-primary" @click="activeTab = 'generate'">去快速生成</button>
          <RouterLink class="btn" :to="{ name: 'appWorkspace', params: { appCode: centerCode }, query: { section: 'endpoints' } }">去接口配置新建</RouterLink>
        </div>
      </div>

      <div v-else class="frontend-layout">
        <aside class="endpoint-rail" aria-label="全部接口">
          <div class="rail-head">接口 <span>{{ frontendEndpoints.length }}</span></div>
          <button v-for="endpoint in frontendEndpoints" :key="endpoint.endpointCode" type="button"
            class="rail-item" :data-active="frontendCode === endpoint.endpointCode"
            :aria-pressed="frontendCode === endpoint.endpointCode" @click="frontendCode = endpoint.endpointCode">
            <span class="rail-name">{{ endpoint.name }}</span>
            <span class="rail-code">{{ endpoint.endpointCode }}</span>
            <span class="status-pill" :data-status="endpoint.status">{{ statusLabel(endpoint.status) }}</span>
          </button>
          <RouterLink class="rail-link" :to="{ name: 'appWorkspace', params: { appCode: centerCode }, query: { section: 'endpoints' } }">
            在接口配置中编辑 <Icon name="chevronRight" :size="14" />
          </RouterLink>
        </aside>

        <div class="frontend-main">
          <section class="ai-block first panel" aria-label="复制调用代码">
            <div class="panel-head">
              <div>
                <h4>复制调用代码</h4>
                <p v-if="selectedFrontend" class="panel-sub">{{ selectedFrontend.name }} · <code>{{ selectedFrontend.endpointCode }}</code></p>
              </div>
              <div class="env-switch" role="group" aria-label="前端运行环境">
                <button type="button" :aria-pressed="frontendEnv === 'sandbox'" @click="frontendEnv = 'sandbox'">站内沙箱页面</button>
                <button type="button" :aria-pressed="frontendEnv === 'local'" @click="frontendEnv = 'local'">本地开发 HTML</button>
              </div>
            </div>
            <p class="sub" v-if="frontendEnv === 'sandbox'">在 MileDock 内打开的 HTML 已注入 <code>window.MileDock.invoke</code>，直接调用，不要带 Token 或写死 appCode。</p>
            <p class="sub" v-else>本地 HTML 用当前应用编码请求 <code>POST /clientApi/appData/invoke</code>，并携带登录 Token（<code>miledock-token</code>）；仅用 Vite 打开本地页面时会自动代理。</p>
            <pre class="import-rules frontend-code">{{ currentSnippet }}</pre>
            <div class="detail-actions">
              <button type="button" class="btn btn-primary" :disabled="!frontendCode" @click="copyText(currentSnippet, '调用代码已复制，按当前运行环境粘贴到页面中', '复制失败，请手动选中代码复制')"><Icon name="copy" :size="15" /> 复制调用代码</button>
              <span v-if="selectedFrontend && selectedFrontend.status !== 'PUBLISHED'" class="ai-warning">
                当前是{{ statusLabel(selectedFrontend.status) }}，发布并启用后才能真正调用
              </span>
            </div>
          </section>

          <section class="ai-block panel" aria-label="真实调用测试">
            <div class="panel-head">
              <div>
                <h4>真实调用测试</h4>
                <p class="panel-sub">调用已发布接口的正式数据，请用查询参数验证；新增类接口请慎用真实数据。</p>
              </div>
              <button type="button" class="btn btn-primary"
                :disabled="invokeBusy || !frontendCode || !demoDataValid || (selectedFrontend !== undefined && selectedFrontend.status !== 'PUBLISHED')"
                @click="testInvoke">{{ invokeBusy ? '正在调用…' : '调用已发布接口验证' }}</button>
            </div>
            <label for="ai-demo-data">接口参数（JSON）</label>
            <textarea id="ai-demo-data" v-model="demoDataText" rows="5" spellcheck="false" placeholder='{"page":1,"pageSize":20}' />
            <p class="json-state" :data-state="demoDataValid ? 'valid' : 'invalid'" role="status">{{ demoDataValid ? '参数格式正确，可以发起调用。' : '参数必须是 JSON 对象，请检查括号与引号。' }}</p>
            <p v-if="invokeError" role="alert">{{ invokeError }}</p>
            <pre v-if="invokeResult" class="import-rules frontend-result">{{ invokeResult }}</pre>
            <details class="frontend-help"><summary>调用失败怎么排查？</summary>
              <ul>
                <li><strong>提示接口已暂停：</strong>点上方「一键发布并启用」，或到「接口配置」打开总开关。</li>
                <li><strong>提示未发布 / 已禁用：</strong>先在「接口配置」保存并发布该接口，禁用状态需重新发布；草稿测试请用「接口配置 → 接口调试」。</li>
                <li><strong>本地调用 401：</strong>Token 缺失或过期，重新登录 MileDock 后再从浏览器存储读取最新 <code>miledock.web.token</code>。</li>
                <li><strong>站内页面提示 MileDock 不存在：</strong>确认页面是在 MileDock 内打开运行的，本地浏览器直接打开要用第二种本地写法。</li>
                <li><strong>参数错误：</strong>按接口配置里的输入参数检查字段名，新增接口通常传 <code>rows</code> 数组，查询接口传页码与每页条数。</li>
              </ul>
            </details>
          </section>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.ai-import {
  display: grid;
  gap: 16px;
}

.ai-head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.ai-head h3 {
  margin: 0;
}

.ai-head-icon {
  display: grid;
  flex: none;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: var(--center-soft);
  color: var(--center-accent);
}

.ai-tabs { display: grid; grid-template-columns: repeat(2, minmax(0,1fr)); gap: 10px; }
.ai-tabs button { display: grid; gap: 2px; padding: 12px 14px; border: 1px solid var(--center-line); border-radius: 10px; background: var(--glass-chip); color: var(--center-text); text-align: left; }
.ai-tabs button small { color: var(--ink2); font-size: 12px; font-weight: 400; }
.ai-tabs button[data-active='true'] { border-color: var(--center-accent); background: var(--center-soft); color: var(--center-accent); }
.frontend-guide { display: grid; gap: 14px; }
.frontend-guide textarea { box-sizing: border-box; width: 100%; padding: 10px 12px; border: 1px solid var(--glass-border); border-radius: 8px; background: var(--glass-input); color: inherit; font: inherit; font-family: ui-monospace, Consolas, monospace; resize: vertical; }
.ready-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 14px; padding: 12px 14px; border: 1px solid var(--center-line); border-radius: 10px; background: var(--glass-chip); }
.ready-dot { flex: none; width: 9px; height: 9px; border-radius: 50%; background: var(--ink2); }
.ready-bar[data-kind='ready'] .ready-dot { background: var(--center-accent); }
.ready-bar[data-kind='attention'] .ready-dot, .ready-bar[data-kind='empty'] .ready-dot { background: var(--workspace-amber, #b7791f); }
.ready-text { font-weight: 650; }
.ready-meta { color: var(--ink2); font-size: 12px; }
.ready-actions { display: flex; flex-wrap: wrap; gap: 8px; margin-left: auto; }
.ready-notice { margin: 0; color: var(--center-accent); font-size: 13px; }
.ready-error { margin: 0; color: var(--danger); font-size: 13px; }
.doc-preview summary { cursor: pointer; font-weight: 650; }
.doc-preview-text { max-height: 420px; margin-top: 10px; font-size: 12px; line-height: 1.6; }
.frontend-empty { display: grid; gap: 8px; justify-items: start; padding: 22px; border: 1px dashed var(--center-line); border-radius: 10px; color: var(--ink2); }
.frontend-empty strong { color: var(--center-text); }
.frontend-layout { display: grid; grid-template-columns: 238px minmax(0, 1fr); gap: 14px; align-items: start; }
.endpoint-rail { display: grid; gap: 6px; padding: 10px; border: 1px solid var(--center-line); border-radius: 10px; background: var(--glass-chip); }
.rail-head { padding: 2px 6px 6px; font-size: 12px; font-weight: 700; color: var(--ink2); }
.rail-head span { font-weight: 400; }
.rail-item { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 1px 8px; padding: 9px 10px; border: 1px solid transparent; border-radius: 8px; background: transparent; color: inherit; text-align: left; cursor: pointer; font: inherit; }
.rail-item:hover { background: var(--glass-input); }
.rail-item[data-active='true'] { border-color: var(--center-accent); background: var(--center-soft); }
.rail-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-weight: 650; font-size: 13px; }
.rail-code { grid-column: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--ink2); font-family: ui-monospace, Consolas, monospace; font-size: 11px; }
.status-pill { grid-row: 1 / span 2; align-self: center; padding: 2px 8px; border-radius: 999px; font-size: 11px; font-weight: 650; background: var(--glass-input); color: var(--ink2); }
.status-pill[data-status='PUBLISHED'] { background: var(--center-soft); color: var(--center-accent); }
.status-pill[data-status='DISABLED'] { background: var(--workspace-red-soft); color: var(--workspace-red); }
.rail-link { display: inline-flex; align-items: center; gap: 2px; padding: 6px; color: var(--center-accent); font-size: 12px; font-weight: 600; text-decoration: none; }
.rail-link:hover { text-decoration: underline; }
.frontend-main { display: grid; min-width: 0; gap: 14px; }
.panel-head { display: flex; flex-wrap: wrap; align-items: flex-start; justify-content: space-between; gap: 10px; }
.panel-sub { margin: 2px 0 0; color: var(--ink2); font-size: 12px; }
.panel label { display: block; margin: 12px 0 6px; font-size: 13px; font-weight: 650; }
.env-switch { display: inline-flex; gap: 6px; padding: 4px; border: 1px solid var(--center-line); border-radius: 999px; background: var(--glass-chip); }
.env-switch button { padding: 7px 12px; border-radius: 999px; color: var(--ink2); font-weight: 650; }
.env-switch button[aria-pressed='true'] { background: var(--center-accent-solid); color: var(--center-accent-ink); }
.frontend-code, .frontend-result { margin-top: 10px; }
.ai-warning { align-self: center; color: var(--workspace-amber, #b7791f); font-size: 12px; }
.frontend-help { margin-top: 12px; }
.frontend-help summary { cursor: pointer; font-weight: 650; }
.frontend-help ul { margin: 8px 0 0; padding-left: 20px; color: var(--ink2); font-size: 13px; display: grid; gap: 6px; }
.step-num {
  display: grid;
  flex: none;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--center-accent-solid);
  color: var(--center-accent-ink);
  font-size: 13px;
  font-weight: 700;
}

.step-num.small {
  display: inline-grid;
  width: 22px;
  height: 22px;
  font-size: 12px;
  vertical-align: -5px;
}

.ai-block {
  padding-top: 16px;
  border-top: 1px solid var(--center-line);
}

.ai-block.first {
  padding-top: 0;
  border-top: none;
}

.ai-block h4 {
  margin: 0 0 8px;
  font-size: 15px;
}

.ai-block .sub {
  margin: 0 0 10px;
}

.ai-note {
  margin: 0;
}

.existing-tables {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 10px;
  font-size: 12px;
  color: var(--ink2);
}

.table-chip {
  padding: 3px 9px;
  border: 1px solid var(--center-line);
  border-radius: 999px;
  background: var(--glass-input);
  color: var(--center-text);
  font-size: 12px;
}

.import-form {
  display: grid;
  gap: 10px;
}

.import-form textarea,
.import-rules {
  box-sizing: border-box;
  width: 100%;
  padding: 12px;
  border: 1px solid var(--glass-border);
  border-radius: 8px;
  background: var(--glass-input);
  color: inherit;
  font: inherit;
}

.import-form textarea {
  resize: vertical;
  font-family: ui-monospace, Consolas, monospace;
}

.import-rules {
  max-height: 340px;
  overflow: auto;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  margin-top: 10px;
}

.json-state {
  margin: 0;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--glass-chip);
  color: var(--ink2);
  font-size: 12px;
}

.json-state[data-state='valid'] {
  background: var(--center-soft);
  color: var(--center-accent);
}

.json-state[data-state='invalid'] {
  background: var(--workspace-red-soft);
  color: var(--workspace-red);
}

.import-links {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
}

.import-links a {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  color: var(--center-accent);
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}

.import-links a:hover {
  text-decoration: underline;
}

.ai-import p[role='alert'] {
  color: var(--danger);
}

@media (max-width: 900px) {
  .frontend-layout { grid-template-columns: minmax(0, 1fr); }
  .endpoint-rail { display: flex; overflow-x: auto; }
  .rail-head { flex: none; align-self: center; padding: 0 4px; }
  .rail-item { flex: 0 0 176px; }
  .rail-link { flex: none; align-self: center; }
  .ready-actions { margin-left: 0; }
}

@media (max-width: 760px) {
  .ai-tabs { grid-template-columns: minmax(0, 1fr); }
}
</style>
