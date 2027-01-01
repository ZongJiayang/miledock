<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { ApiError } from '@/api/auth'
import {
  appDataApi,
  type AppDataEndpoint,
  type AppDataEndpointsState,
  type AppDataEndpointVersion,
  type AppDataTable,
  type EndpointOp,
} from '@/api/appData'

const props = defineProps<{ centerCode: string; appName: string }>()

// 接口标识与保存接口的校验规则一致。
const endpointCodePattern = /^[a-z][A-Za-z0-9]{0,47}$/

const endpoints = ref<AppDataEndpoint[]>([])
const tables = ref<AppDataTable[]>([])
const selectedCode = ref('')
const search = ref('')
const inspector = ref<'config' | 'test' | 'versions'>('config')
const inspectorTabs = [
  { id: 'config', label: '草稿配置' },
  { id: 'test', label: '接口调试' },
  { id: 'versions', label: '发布管理' },
] as const
const operationLabels: Record<EndpointOp, string> = {
  INSERT_MANY: '新增', FIND: '查询', UPDATE: '更新', DELETE: '删除', AGGREGATE: '统计',
}

const versions = ref<AppDataEndpointVersion[]>([])
const endpointsState = ref<AppDataEndpointsState>()
const globalBusy = ref(false)
const globalEnabled = computed(() => endpointsState.value?.endpointsEnabled === true)
const globalDraftCount = computed(() => endpointsState.value?.draftCount ?? endpoints.value.filter((e) => e.status === 'DRAFT').length)
const globalPublishedCount = computed(() => endpointsState.value?.publishedCount ?? endpoints.value.filter((e) => e.status === 'PUBLISHED').length)
const globalDisabledCount = computed(() => endpointsState.value?.disabledCount ?? endpoints.value.filter((e) => e.status === 'DISABLED').length)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const creating = ref(false)
const mode = ref<'visual' | 'json'>('visual')
const testInput = ref('{}')
const testResult = ref<{ success: boolean; result: unknown; error: string | null; elapsedMs: number }>()

const form = ref({
  endpointCode: '',
  name: '',
  tableCode: '',
  op: 'INSERT_MANY' as EndpointOp,
  configText: '{}',
})

const selected = computed(() => endpoints.value.find((item) => item.endpointCode === selectedCode.value))
const table = computed(() => tables.value.find((item) => item.tableCode === form.value.tableCode))
const fields = computed(() => table.value?.schema.fields ?? [])
const numericFields = computed(() => fields.value.filter((f) => f.type === 'INTEGER' || f.type === 'NUMBER'))
// 接口目录按数据表归组，搜索同时匹配名称、编码和所属表。
const endpointGroups = computed(() => {
  const groups = new Map<string, { code: string; label: string; items: AppDataEndpoint[] }>()
  const keyword = search.value.trim().toLowerCase()
  for (const endpoint of endpoints.value) {
    const code = endpoint.tableCode
    const label = tables.value.find((item) => item.tableCode === code)?.name ?? code
    if (![endpoint.name, endpoint.endpointCode, label, code].some((text) => text.toLowerCase().includes(keyword))) continue
    const group = groups.get(code)
    if (group) group.items.push(endpoint)
    else groups.set(code, { code, label, items: [endpoint] })
  }
  return Array.from(groups.values())
})
const dirty = computed(() => {
  if (creating.value) return true
  const current = selected.value
  if (!current) return false
  return (
    form.value.name !== current.name ||
    form.value.tableCode !== current.tableCode ||
    form.value.op !== current.op ||
    form.value.configText !== JSON.stringify(current.draftConfig, null, 2)
  )
})

// 配置对象代理：可视化表单修改后同步回 JSON 文本，高级模式看到同一份配置。
const config = computed<Record<string, any>>({
  get() {
    try {
      const parsed = JSON.parse(form.value.configText || '{}')
      return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {}
    } catch {
      return {}
    }
  },
  set(value) {
    form.value.configText = JSON.stringify(value, null, 2)
  },
})

function patch(mutate: (draft: Record<string, any>) => void) {
  const next = JSON.parse(JSON.stringify(config.value || {}))
  mutate(next)
  config.value = next
}

function toggleList(key: string, value: string, checked: boolean) {
  patch((draft) => {
    const set = new Set<string>(draft[key] ?? [])
    if (checked) set.add(value)
    else set.delete(value)
    draft[key] = Array.from(set)
  })
}

function opTemplate(op: EndpointOp) {
  const all = fields.value
  const firstIndex = table.value?.indexes[0]
  const filter = firstIndex
    ? [{ param: firstIndex.field, index: firstIndex.code, operator: 'EQ', required: false }]
    : []
  switch (op) {
    case 'INSERT_MANY':
      return {
        inputField: 'rows',
        maxRows: 50,
        allowFields: all.map((f) => f.name),
        defaults: {},
        computed: {},
      }
    case 'FIND':
      return { select: all.map((f) => f.name), filters: filter, defaultPageSize: 20, maxPageSize: 100, sort: 'ID_DESC' }
    case 'UPDATE':
      return { allowFields: all.map((f) => f.name) }
    case 'DELETE':
      return {}
    case 'AGGREGATE':
      return {
        filters: filter,
        metrics: [
          { alias: 'count', func: 'COUNT' },
          ...(numericFields.value[0] ? [{ alias: 'total', func: 'SUM', field: numericFields.value[0].name }] : []),
        ],
      }
  }
}

function applyTemplate() {
  config.value = opTemplate(form.value.op)
  mode.value = 'visual'
}

function indexType(code: string) {
  return table.value?.indexes.find((item) => item.code === code)?.type ?? 'TEXT'
}

function addFilter() {
  patch((draft) => {
    draft.filters = draft.filters ?? []
    const first = draft.filters[0]?.index ?? table.value?.indexes[0]?.code
    if (!first) return
    draft.filters.push({ param: 'status', index: first, operator: 'EQ', required: false })
  })
}

function updateJsonText(value: string, assign: (parsed: unknown) => void) {
  try {
    assign(JSON.parse(value || '{}'))
  } catch {
    /* 非法 JSON 保持原配置 */
  }
}

async function operate(action: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await action()
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '请求失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

async function load() {
  await operate(async () => {
    const [endpointList, tableList, state] = await Promise.all([
      appDataApi.endpointList(props.centerCode),
      appDataApi.tableList(props.centerCode),
      appDataApi.endpointState(props.centerCode).catch(() => undefined),
    ])
    endpoints.value = endpointList
    tables.value = tableList
    if (state && typeof state === 'object' && !Array.isArray(state)) endpointsState.value = state
    if (!tableList.length) {
      error.value = '请先在「数据表」中导入 Schema'
      return
    }
    if (selectedCode.value && endpointList.some((e) => e.endpointCode === selectedCode.value)) {
      await selectEndpoint(selectedCode.value)
    } else if (endpointList.length) {
      await selectEndpoint(endpointList[0].endpointCode)
    } else {
      startCreate()
    }
  })
}

function canLeaveDraft() {
  return !dirty.value || (creating.value && !form.value.name.trim() && !form.value.endpointCode.trim())
    || window.confirm('当前草稿有未保存的修改，确定要离开吗？')
}

// 切换工作台页面或浏览器返回时，先确认是否放弃当前草稿。
onBeforeRouteLeave(canLeaveDraft)
onBeforeRouteUpdate((to, from) => to.fullPath === from.fullPath || canLeaveDraft())

function chooseEndpoint(code: string) {
  if (code === selectedCode.value || !canLeaveDraft()) return
  void operate(() => selectEndpoint(code))
}

function createEndpoint() {
  if (canLeaveDraft()) startCreate()
}

function refreshEndpoints() {
  if (canLeaveDraft()) void load()
}

async function selectEndpoint(code: string) {
  const endpoint = await appDataApi.endpointGet(props.centerCode, code)
  const index = endpoints.value.findIndex((item) => item.endpointCode === code)
  if (index >= 0) endpoints.value[index] = endpoint
  selectedCode.value = code
  inspector.value = 'config'
  creating.value = false
  form.value = {
    endpointCode: endpoint.endpointCode,
    name: endpoint.name,
    tableCode: endpoint.tableCode,
    op: endpoint.op,
    configText: JSON.stringify(endpoint.draftConfig ?? {}, null, 2),
  }
  testResult.value = undefined
  versions.value = await appDataApi.endpointVersions(props.centerCode, code)
}

function startCreate() {
  inspector.value = 'config'
  creating.value = true
  selectedCode.value = ''
  const op: EndpointOp = 'INSERT_MANY'
  form.value = {
    endpointCode: '',
    name: '',
    tableCode: tables.value[0]?.tableCode ?? '',
    op,
    configText: '{}',
  }
  // 先写入关联表，模板才能读取新表的字段和索引。
  applyTemplate()
  testResult.value = undefined
  versions.value = []
}

async function save() {
  notice.value = ''
  const endpointCode = form.value.endpointCode.trim()
  const name = form.value.name.trim()
  if (!endpointCodePattern.test(endpointCode)) {
    error.value = '接口标识须以小写英文字母开头，仅含英文字母和数字，最多 48 个字符'
    return
  }
  if (!name || name.length > 80) {
    error.value = '请输入接口名称，最多 80 个字符'
    return
  }
  if (!table.value) {
    error.value = '请选择关联数据表'
    return
  }

  let parsed: unknown
  try {
    parsed = JSON.parse(form.value.configText || '{}')
  } catch {
    error.value = '接口配置不是有效的 JSON'
    return
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    error.value = '接口配置必须是 JSON 对象'
    return
  }
  await operate(async () => {
    const saved = await appDataApi.endpointSave({
      centerCode: props.centerCode,
      appName: props.appName,
      endpointCode,
      name,
      tableCode: form.value.tableCode,
      op: form.value.op,
      config: parsed as Record<string, unknown>,
    })
    replaceEndpoint(saved)
    selectedCode.value = saved.endpointCode
    creating.value = false
    form.value = {
      endpointCode: saved.endpointCode,
      name: saved.name,
      tableCode: saved.tableCode,
      op: saved.op,
      configText: JSON.stringify(saved.draftConfig ?? {}, null, 2),
    }
    versions.value = await appDataApi.endpointVersions(props.centerCode, saved.endpointCode)
    notice.value = '草稿已保存'
  })
}

function replaceEndpoint(saved: AppDataEndpoint) {
  const index = endpoints.value.findIndex((item) => item.endpointCode === saved.endpointCode)
  if (index >= 0) endpoints.value[index] = saved
  else endpoints.value.push(saved)
}

function sampleRequest() {
  switch (form.value.op) {
    case 'INSERT_MANY':
      return { rows: [] }
    case 'FIND':
      return { page: 1, pageSize: 20 }
    case 'UPDATE':
      return { ids: [], patch: {} }
    case 'DELETE':
      return { ids: [] }
    default:
      return {}
  }
}

async function test() {
  if (!selected.value || dirty.value) return
  let input: unknown
  try {
    input = JSON.parse(testInput.value || '{}')
  } catch {
    error.value = '测试参数不是有效的 JSON'
    return
  }
  if (!input || typeof input !== 'object' || Array.isArray(input)) {
    error.value = '测试参数必须是 JSON 对象'
    return
  }
  await operate(async () => {
    testResult.value = await appDataApi.endpointTest({
      centerCode: props.centerCode,
      endpointCode: selected.value!.endpointCode,
      data: input as Record<string, unknown>,
    })
  })
}

async function publish() {
  if (!selected.value || dirty.value) return
  await operate(async () => {
    const saved = await appDataApi.endpointPublish({
      centerCode: props.centerCode,
      endpointCode: selected.value!.endpointCode,
    })
    replaceEndpoint(saved)
    versions.value = await appDataApi.endpointVersions(props.centerCode, saved.endpointCode)
    notice.value = `已发布版本 v${saved.publishedVersion}`
  })
}

async function rollback(version: number) {
  if (!selected.value) return
  if (!window.confirm(`确认回滚到版本 v${version}？将生成一个新的发布版本。`)) return
  await operate(async () => {
    const saved = await appDataApi.endpointRollback({
      centerCode: props.centerCode,
      endpointCode: selected.value!.endpointCode,
      version,
    })
    replaceEndpoint(saved)
    versions.value = await appDataApi.endpointVersions(props.centerCode, saved.endpointCode)
    notice.value = `已回滚并发布 v${saved.publishedVersion}`
  })
}

async function disable() {
  if (!selected.value) return
  if (!window.confirm('确认禁用该接口？禁用后 HTML 应用将无法调用。')) return
  await operate(async () => {
    const saved = await appDataApi.endpointDisable({
      centerCode: props.centerCode,
      endpointCode: selected.value!.endpointCode,
    })
    replaceEndpoint(saved)
    notice.value = '接口已禁用'
  })
}

async function copyExample() {
  const code = form.value.endpointCode || 'endpointCode'
  const example = `const result = await window.MileDock.invoke('${code}', ${JSON.stringify(sampleRequest(), null, 2)});\nconsole.log(result);`
  try {
    await navigator.clipboard.writeText(example)
    notice.value = 'HTML 调用示例已复制'
  } catch {
    error.value = '复制失败，请手动复制'
  }
}

async function enableAllEndpoints() {
  if (globalBusy.value || busy.value) return
  if (globalDraftCount.value > 0 && !window.confirm(`将发布 ${globalDraftCount.value} 个未发布草稿并启用全部接口调用，确认继续？任一草稿校验失败将整批回滚。`)) return
  globalBusy.value = true
  error.value = ''
  notice.value = ''
  try {
    const state = await appDataApi.endpointEnableAll({ centerCode: props.centerCode })
    endpointsState.value = state
    endpoints.value = await appDataApi.endpointList(props.centerCode)
    if (selectedCode.value && endpoints.value.some((e) => e.endpointCode === selectedCode.value)) {
      await selectEndpoint(selectedCode.value)
    }
    notice.value = state.publishedNow > 0 ? `已发布 ${state.publishedNow} 个草稿，接口调用已全局启用` : '接口调用已全局启用'
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '全局启用失败，请稍后重试'
  } finally {
    globalBusy.value = false
  }
}

async function toggleAllEndpoints() {
  if (globalBusy.value || busy.value) return
  const next = !globalEnabled.value
  if (!next && !window.confirm('确认暂停全部接口调用？HTML 页面与本地开发调用将立即被拒绝（已发布配置不会删除）。')) return
  globalBusy.value = true
  error.value = ''
  notice.value = ''
  try {
    endpointsState.value = await appDataApi.endpointToggleAll({ centerCode: props.centerCode, enabled: next })
    notice.value = next ? '接口调用已全局启用' : '接口调用已暂停，调用方将收到接口已暂停提示'
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '切换总开关失败，请稍后重试'
  } finally {
    globalBusy.value = false
  }
}

function statusLabel(status: AppDataEndpoint['status']) {
  return status === 'PUBLISHED' ? '已发布' : status === 'DISABLED' ? '已禁用' : '草稿'
}

onMounted(load)
</script>

<template>
  <div class="endpoint-page">
    <div class="global-bar" :data-enabled="globalEnabled">
      <div class="global-copy">
        <div class="global-title">
          <strong>接口调用总开关</strong>
          <span class="badge" :data-status="globalEnabled ? 'PUBLISHED' : 'DISABLED'">{{ globalEnabled ? '已启用' : '已暂停' }}</span>
        </div>
        <p v-if="globalEnabled">HTML 沙箱与本地开发均可调用已发布接口。</p>
        <p v-else>当前暂停：HTML 与本地调用会被立即拒绝，先启用后再调试发布接口。</p>
        <p class="global-counts">已发布 {{ globalPublishedCount }} · 草稿 {{ globalDraftCount }} · 已禁用 {{ globalDisabledCount }}</p>
      </div>
      <div class="global-actions">
        <button type="button" class="global-switch" role="switch" :aria-checked="globalEnabled"
          :aria-label="globalEnabled ? '暂停全部接口调用' : '启用全部接口调用'" :disabled="globalBusy || busy" @click="toggleAllEndpoints">
          <span class="switch-track"><span class="switch-thumb" /></span>
          <span>{{ globalEnabled ? '已启用' : '已暂停' }}</span>
        </button>
        <button type="button" class="btn btn-primary" :disabled="globalBusy || busy || endpoints.length === 0 || (globalEnabled && globalDraftCount === 0)" @click="enableAllEndpoints">
          {{ globalBusy ? '处理中…' : '一键发布待发布草稿并启用' }}
        </button>
      </div>
    </div>
  <section class="endpoint-panel" aria-label="接口配置">
    <aside class="endpoint-catalog" aria-label="接口目录">
      <header class="catalog-header">
        <h3>接口目录 <span>{{ endpoints.length }}</span></h3>
        <div class="panel-actions">
          <button type="button" class="btn" aria-label="刷新接口" :disabled="busy" @click="refreshEndpoints">
            刷新
          </button>
          <button type="button" class="btn btn-primary" :disabled="busy" @click="createEndpoint">新建接口</button>
        </div>
      </header>
      <label class="catalog-search">
        <Icon name="search" :size="16" />
        <input v-model="search" type="search" aria-label="搜索接口" placeholder="搜索名称、标识或数据表" />
      </label>
      <div class="catalog-list">
        <p v-if="!endpointGroups.length" class="catalog-empty">
          {{ search.trim() ? '没有匹配的接口' : '暂无接口' }}
        </p>
        <section v-for="group in endpointGroups" :key="group.code" class="catalog-group">
          <h4><Icon name="layers" :size="14" /> {{ group.label }}</h4>
          <button v-for="endpoint in group.items" :key="endpoint.endpointCode" type="button" class="endpoint-link"
            :aria-pressed="selectedCode === endpoint.endpointCode" :disabled="busy"
            @click="chooseEndpoint(endpoint.endpointCode)">
            <span class="endpoint-method" :data-op="endpoint.op">{{ operationLabels[endpoint.op] }}</span>
            <span class="endpoint-link-label">
              <strong>{{ endpoint.name }}</strong>
              <code>{{ endpoint.endpointCode }}</code>
            </span>
            <span class="endpoint-status-dot" :data-status="endpoint.status" :title="statusLabel(endpoint.status)">
              <span class="endpoint-sr-only">{{ statusLabel(endpoint.status) }}</span>
            </span>
          </button>
        </section>
      </div>
    </aside>

    <div class="endpoint-editor">
      <header v-if="creating || selected" class="endpoint-heading">
        <div class="endpoint-heading-copy">
          <div class="endpoint-title">
            <span class="endpoint-method" :data-op="form.op">{{ operationLabels[form.op] }}</span>
            <h3>{{ creating ? '新建接口' : selected?.name }}</h3>
          </div>
          <div v-if="selected && !creating" class="endpoint-meta">
            <code>{{ selected.endpointCode }}</code>
            <span class="badge" :data-status="selected.status">{{ statusLabel(selected.status) }}</span>
            <span>{{ selected.publishedVersion ? '当前版本 v' + selected.publishedVersion : '未发布' }}</span>
          </div>
        </div>
        <div class="panel-actions endpoint-save-actions">
          <button type="button" class="btn" :disabled="busy || !form.endpointCode" @click="copyExample">复制调用示例</button>
          <button type="button" class="btn btn-primary" :disabled="busy || !form.endpointCode || !form.name" @click="save">
            保存草稿
          </button>
        </div>
      </header>
      <div v-if="error || notice" class="endpoint-feedback">
        <p v-if="error" role="alert">{{ error }}</p>
        <p v-if="notice" role="status">{{ notice }}</p>
      </div>
      <span v-if="busy && !selected" class="busy-pill busy-pill--corner" role="status"><span class="busy-dot" aria-hidden="true" />处理中…</span>
      <div v-if="selected && !creating" class="inspector-tabs" role="group" aria-label="接口操作">
        <button v-for="item in inspectorTabs" :key="item.id" type="button"
          :aria-pressed="inspector === item.id" @click="inspector = item.id">{{ item.label }}</button>
                <span v-if="busy" class="busy-pill" role="status"><span class="busy-dot" aria-hidden="true" />处理中…</span>
      </div>
      <div v-if="creating || selected" v-show="inspector === 'config'" class="endpoint-form">
      <div class="form-grid">
        <label>
          接口标识
          <input
            v-model="form.endpointCode"
            :disabled="busy || !creating"
            maxlength="48"
            :pattern="endpointCodePattern.source"
            aria-describedby="endpoint-code-hint"
            placeholder="例如 saveOrders"
          />
          <span id="endpoint-code-hint" class="hint">小写英文字母开头，仅含英文字母和数字</span>
        </label>
        <label>
          接口名称
          <input v-model="form.name" :disabled="busy" maxlength="80" placeholder="例如 保存订单" />
        </label>
        <label>
          关联数据表
          <select v-model="form.tableCode" :disabled="busy">
            <option v-for="item in tables" :key="item.tableCode" :value="item.tableCode">
              {{ item.name }} · {{ item.tableCode }}
            </option>
          </select>
        </label>
        <label>
          操作类型
          <select v-model="form.op" :disabled="busy" @change="applyTemplate">
            <option value="INSERT_MANY">批量新增 INSERT_MANY</option>
            <option value="FIND">分页查询 FIND</option>
            <option value="UPDATE">更新 UPDATE</option>
            <option value="DELETE">删除 DELETE</option>
            <option value="AGGREGATE">统计 AGGREGATE</option>
          </select>
        </label>
      </div>

      <div class="mode-switch">
        <button type="button" class="btn" :aria-pressed="mode === 'visual'" @click="mode = 'visual'">
          可视化配置
        </button>
        <button type="button" class="btn" :aria-pressed="mode === 'json'" @click="mode = 'json'">
          高级 JSON
        </button>
        <button type="button" class="btn" :disabled="busy" @click="applyTemplate">生成当前操作模板</button>
      </div>

      <template v-if="mode === 'visual'">
        <div v-if="form.op === 'INSERT_MANY'" class="visual-block">
          <div class="form-grid">
            <label>
              入参数组字段
              <input
                :value="config.inputField ?? 'rows'"
                :disabled="busy"
                @input="patch((d) => (d.inputField = ($event.target as HTMLInputElement).value))"
              />
            </label>
            <label>
              最大批量条数（1-50）
              <input
                type="number"
                min="1"
                max="50"
                :value="config.maxRows ?? 50"
                :disabled="busy"
                @input="patch((d) => (d.maxRows = Number(($event.target as HTMLInputElement).value)))"
              />
            </label>
          </div>
          <fieldset class="field-picker">
            <legend>允许写入字段（allowFields）</legend>
            <label v-for="field in fields" :key="field.name" class="check">
              <input
                type="checkbox"
                :checked="(config.allowFields ?? []).includes(field.name)"
                :disabled="busy"
                @change="toggleList('allowFields', field.name, ($event.target as HTMLInputElement).checked)"
              />
              {{ field.label || field.name }}（{{ field.name }} · {{ field.type }}）
            </label>
          </fieldset>
          <div class="form-grid">
            <label>
              服务端默认值（JSON 对象）
              <textarea
                :value="JSON.stringify(config.defaults ?? {}, null, 2)"
                rows="3"
                :disabled="busy"
                @change="updateJsonText(($event.target as HTMLTextAreaElement).value, (v) => patch((d) => (d.defaults = v)))"
              />
            </label>
            <label>
              计算字段（JSON，如 {"totalCents":{"op":"MUL","fields":["quantity","unitPriceCents"]}}）
              <textarea
                :value="JSON.stringify(config.computed ?? {}, null, 2)"
                rows="3"
                :disabled="busy"
                @change="updateJsonText(($event.target as HTMLTextAreaElement).value, (v) => patch((d) => (d.computed = v)))"
              />
            </label>
          </div>
        </div>

        <div v-else-if="form.op === 'FIND'" class="visual-block">
          <fieldset class="field-picker">
            <legend>返回字段（select）</legend>
            <label v-for="field in fields" :key="field.name" class="check">
              <input
                type="checkbox"
                :checked="(config.select ?? []).includes(field.name)"
                :disabled="busy"
                @change="toggleList('select', field.name, ($event.target as HTMLInputElement).checked)"
              />
              {{ field.label || field.name }}（{{ field.name }}）
            </label>
          </fieldset>
          <div class="form-grid">
            <label>
              默认分页大小
              <input
                type="number"
                min="1"
                max="100"
                :value="config.defaultPageSize ?? 20"
                :disabled="busy"
                @input="patch((d) => (d.defaultPageSize = Number(($event.target as HTMLInputElement).value)))"
              />
            </label>
            <label>
              最大分页大小
              <input
                type="number"
                min="1"
                max="100"
                :value="config.maxPageSize ?? 100"
                :disabled="busy"
                @input="patch((d) => (d.maxPageSize = Number(($event.target as HTMLInputElement).value)))"
              />
            </label>
            <label>
              排序规则
              <select
                :value="config.sort ?? 'ID_DESC'"
                :disabled="busy"
                @change="patch((d) => (d.sort = ($event.target as HTMLSelectElement).value))"
              >
                <option value="ID_DESC">记录 ID 倒序</option>
                <option value="ID_ASC">记录 ID 正序</option>
              </select>
            </label>
          </div>
          <h5>过滤条件</h5>
          <p v-if="!(config.filters ?? []).length" class="hint">未配置过滤条件，接口不支持按条件筛选。</p>
          <div v-for="(filter, index) in config.filters ?? []" :key="index" class="filter-row">
            <input
              :value="filter.param"
              placeholder="参数名"
              :disabled="busy"
              @change="patch((d) => (d.filters[index].param = ($event.target as HTMLInputElement).value))"
            />
            <select
              :value="filter.index"
              :disabled="busy"
              @change="patch((d) => (d.filters[index].index = ($event.target as HTMLSelectElement).value))"
            >
              <option v-for="idx in table?.indexes ?? []" :key="idx.code" :value="idx.code">
                {{ idx.code }}（{{ idx.field }} · {{ idx.type }}）
              </option>
            </select>
            <select
              :value="filter.operator"
              :disabled="busy"
              @change="patch((d) => (d.filters[index].operator = ($event.target as HTMLSelectElement).value))"
            >
              <option value="EQ">EQ</option>
              <option value="NE">NE</option>
              <template v-if="indexType(filter.index) !== 'TEXT' && indexType(filter.index) !== 'BOOLEAN'">
                <option value="GT">GT</option>
                <option value="GTE">GTE</option>
                <option value="LT">LT</option>
                <option value="LTE">LTE</option>
              </template>
            </select>
            <label class="check">
              <input
                type="checkbox"
                :checked="filter.required === true"
                :disabled="busy"
                @change="patch((d) => (d.filters[index].required = ($event.target as HTMLInputElement).checked))"
              />
              必填
            </label>
            <button type="button" class="btn" :disabled="busy" @click="patch((d) => d.filters.splice(index, 1))">
              删除
            </button>
          </div>
          <button type="button" class="btn" :disabled="busy || !(table?.indexes.length)" @click="addFilter">
            添加过滤条件
          </button>
        </div>

        <div v-else-if="form.op === 'UPDATE'" class="visual-block">
          <fieldset class="field-picker">
            <legend>允许更新字段（allowFields）</legend>
            <label v-for="field in fields" :key="field.name" class="check">
              <input
                type="checkbox"
                :checked="(config.allowFields ?? []).includes(field.name)"
                :disabled="busy"
                @change="toggleList('allowFields', field.name, ($event.target as HTMLInputElement).checked)"
              />
              {{ field.label || field.name }}（{{ field.name }}）
            </label>
          </fieldset>
        </div>

        <div v-else-if="form.op === 'DELETE'" class="visual-block">
          <p class="hint">删除接口按记录 ID 列表逻辑删除，不接受其他配置。</p>
        </div>

        <div v-else class="visual-block">
          <h5>过滤条件</h5>
          <p v-if="!(config.filters ?? []).length" class="hint">未配置过滤条件，将统计全表数据。</p>
          <div v-for="(filter, index) in config.filters ?? []" :key="index" class="filter-row">
            <input
              :value="filter.param"
              placeholder="参数名"
              :disabled="busy"
              @change="patch((d) => (d.filters[index].param = ($event.target as HTMLInputElement).value))"
            />
            <select
              :value="filter.index"
              :disabled="busy"
              @change="patch((d) => (d.filters[index].index = ($event.target as HTMLSelectElement).value))"
            >
              <option v-for="idx in table?.indexes ?? []" :key="idx.code" :value="idx.code">
                {{ idx.code }}（{{ idx.field }} · {{ idx.type }}）
              </option>
            </select>
            <select
              :value="filter.operator"
              :disabled="busy"
              @change="patch((d) => (d.filters[index].operator = ($event.target as HTMLSelectElement).value))"
            >
              <option value="EQ">EQ</option>
              <option value="NE">NE</option>
              <template v-if="indexType(filter.index) !== 'TEXT' && indexType(filter.index) !== 'BOOLEAN'">
                <option value="GT">GT</option>
                <option value="GTE">GTE</option>
                <option value="LT">LT</option>
                <option value="LTE">LTE</option>
              </template>
            </select>
            <button type="button" class="btn" :disabled="busy" @click="patch((d) => d.filters.splice(index, 1))">
              删除
            </button>
          </div>
          <button type="button" class="btn" :disabled="busy || !(table?.indexes.length)" @click="addFilter">
            添加过滤条件
          </button>
          <h5>统计指标</h5>
          <div v-for="(metric, index) in config.metrics ?? []" :key="index" class="filter-row">
            <input
              :value="metric.alias"
              placeholder="别名"
              :disabled="busy"
              @change="patch((d) => (d.metrics[index].alias = ($event.target as HTMLInputElement).value))"
            />
            <select
              :value="metric.func"
              :disabled="busy"
              @change="patch((d) => (d.metrics[index].func = ($event.target as HTMLSelectElement).value))"
            >
              <option value="COUNT">COUNT</option>
              <option value="SUM">SUM</option>
              <option value="MIN">MIN</option>
              <option value="MAX">MAX</option>
            </select>
            <select
              v-if="metric.func !== 'COUNT'"
              :value="metric.field"
              :disabled="busy"
              @change="patch((d) => (d.metrics[index].field = ($event.target as HTMLSelectElement).value))"
            >
              <option v-for="field in numericFields" :key="field.name" :value="field.name">
                {{ field.name }}
              </option>
            </select>
            <button type="button" class="btn" :disabled="busy" @click="patch((d) => d.metrics.splice(index, 1))">
              删除
            </button>
          </div>
          <button
            type="button"
            class="btn"
            :disabled="busy"
            @click="patch((d) => (d.metrics = [...(d.metrics ?? []), { alias: 'count', func: 'COUNT' }]))"
          >
            添加指标
          </button>
        </div>
      </template>

      <label v-else class="config-json">
        接口配置（JSON）
        <textarea v-model="form.configText" rows="12" spellcheck="false" :disabled="busy" />
      </label>

        <p v-if="dirty" class="hint">有未保存的修改，保存草稿后可测试或发布。</p>
      </div>

      <template v-if="selected && !creating">
      <div v-show="inspector === 'test'" class="test-block">
        <p v-if="dirty" class="hint">保存草稿后即可测试运行。</p>
        <label>
          测试参数（JSON，TEST 环境执行草稿）
          <textarea v-model="testInput" rows="5" spellcheck="false" :disabled="busy" />
        </label>
        <div class="panel-actions">
          <button type="button" class="btn" :disabled="busy" @click="testInput = JSON.stringify(sampleRequest(), null, 2)">
            生成测试 JSON
          </button>
          <button type="button" class="btn" :disabled="busy || dirty" @click="test">测试运行</button>
        </div>
        <section v-if="testResult" class="result-block" aria-label="测试结果">
          <h5>{{ testResult.success ? '执行成功' : '执行失败' }} · {{ testResult.elapsedMs }} ms</h5>
          <pre>{{ testResult.success ? JSON.stringify(testResult.result, null, 2) : testResult.error }}</pre>
        </section>
      </div>

      <div v-show="inspector === 'versions'" class="versions-block">
        <div class="publish-header">
          <div>
            <h4>发布记录</h4>
            <p v-if="dirty" class="hint">保存草稿后即可发布。</p>
          </div>
          <div class="panel-actions">
            <button type="button" class="btn" :disabled="busy || selected.status === 'DISABLED'" @click="disable">禁用接口</button>
            <button type="button" class="btn btn-primary" :disabled="busy || dirty" @click="publish">发布正式版本</button>
          </div>
        </div>
        <p v-if="!versions.length" class="hint">尚未发布过正式版本。</p>
        <ul v-else class="version-list">
          <li v-for="version in versions" :key="version.version">
            <div>
              <b>v{{ version.version }}</b>
              <span class="hint">
                · Schema v{{ version.schemaVersion }} · {{ new Date(version.publishTime).toLocaleString() }}
              </span>
              <div class="version-config">{{ JSON.stringify(version.config) }}</div>
            </div>
            <button
              v-if="version.version !== selected.publishedVersion"
              type="button"
              class="btn"
              :disabled="busy"
              @click="rollback(version.version)"
            >
              回滚到此版本
            </button>
            <span v-else class="badge">当前生效</span>
          </li>
        </ul>
      </div>
      </template>
      <p v-if="!selected && !creating && !busy && !error" class="catalog-empty">请选择一个接口。</p>
    </div>
  </section>
  </div>
</template>

<style scoped>
/* 目录有独立滚动区，接口增多时编辑器仍从同一位置开始。 */
.endpoint-page { display: grid; gap: 16px; min-width: 0; }
.global-bar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; padding: 14px 16px; border: 1px solid var(--center-line); border-radius: var(--center-radius); background: var(--workspace-panel); box-shadow: var(--glass-shadow); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); }
.global-bar[data-enabled='false'] { border-color: var(--workspace-red); }
.global-copy { display: grid; gap: 3px; min-width: 0; }
.global-title { display: flex; align-items: center; gap: 8px; }
.global-copy p { margin: 0; color: var(--center-muted); font-size: 12px; }
.global-counts { font-weight: 600; }
.global-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.global-switch { display: inline-flex; align-items: center; gap: 8px; min-height: 36px; padding: 4px 10px 4px 4px; color: var(--center-text); font-weight: 650; }
.switch-track { display: inline-flex; align-items: center; width: 44px; height: 24px; padding: 3px; border-radius: 999px; background: var(--center-muted); transition: background .2s; }
.switch-thumb { width: 18px; height: 18px; border-radius: 50%; background: #fff; transition: transform .2s; }
.global-switch[aria-checked='true'] .switch-track { background: var(--center-accent); }
.global-switch[aria-checked='true'] .switch-thumb { transform: translateX(20px); }
.endpoint-panel {
  display: grid;
  grid-template-columns: minmax(220px, 285px) minmax(0, 1fr);
  align-items: start;
  gap: 16px;
}
endpoint-catalog,
.endpoint-editor {
  min-width: 0;
  border: 1px solid var(--center-line);
  border-radius: var(--center-radius);
  background: var(--workspace-panel);
  box-shadow: var(--glass-shadow);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
}
.endpoint-editor {
  container-type: inline-size;
}
.endpoint-catalog {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  max-height: calc(100dvh - 110px);
  overflow: hidden;
}
.catalog-header,
.endpoint-heading,
.publish-header,
.panel-actions,
.endpoint-title,
.endpoint-meta,
.mode-switch,
.filter-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.catalog-header,
.endpoint-heading,
.publish-header {
  justify-content: space-between;
}
.catalog-header {
  padding: 14px;
}
.catalog-header h3,
.endpoint-title h3,
.publish-header h4 {
  margin: 0;
  color: var(--center-text);
}
.catalog-header h3 {
  font-size: 14px;
}
.catalog-header h3 span {
  margin-left: 4px;
  color: var(--center-muted);
  font-size: 12px;
  font-weight: 500;
}
.catalog-header .btn {
  min-height: 32px;
  padding: 4px 9px;
  font-size: 12px;
}
.catalog-search {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 14px 10px;
  padding-inline: 10px;
  border: 1px solid var(--center-line);
  border-radius: 8px;
  background: var(--glass-input);
  color: var(--center-muted);
}
.catalog-search input {
  width: 100%;
  min-width: 0;
  height: 36px;
  border: 0;
  background: transparent;
  font-size: 12px;
}
.catalog-list {
  min-height: 0;
  overflow: auto;
  overscroll-behavior: contain;
  padding: 0 8px 10px;
}
.catalog-group h4 {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 12px 8px 5px;
  color: var(--center-muted);
  font-size: 12px;
  font-weight: 650;
  overflow-wrap: anywhere;
}
.endpoint-link {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 9px;
  color: var(--center-text);
  text-align: left;
}
.endpoint-link:hover,
.endpoint-link[aria-pressed='true'] {
  background: var(--center-soft);
}
.endpoint-link[aria-pressed='true'] {
  box-shadow: inset 3px 0 var(--center-accent);
}
.endpoint-link-label {
  display: grid;
  min-width: 0;
}
.endpoint-link-label strong,
.endpoint-link-label code {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.endpoint-link-label strong {
  font-size: 13px;
}
.endpoint-link-label code,
.endpoint-meta,
.catalog-empty {
  color: var(--center-muted);
  font-size: 12px;
}
.endpoint-method,
.badge {
  padding: 2px 7px;
  border-radius: 5px;
  background: var(--glass-chip);
  color: var(--center-muted);
  font-size: 11px;
  font-weight: 650;
  white-space: nowrap;
}
.endpoint-method[data-op='FIND'] { color: var(--workspace-blue); background: var(--workspace-blue-soft); }
.endpoint-method[data-op='INSERT_MANY'],
.badge[data-status='PUBLISHED'] { color: var(--center-accent); background: var(--center-soft); }
.endpoint-method[data-op='UPDATE'] { color: var(--workspace-amber); background: var(--workspace-amber-soft); }
.endpoint-method[data-op='DELETE'] { color: var(--workspace-red); background: var(--workspace-red-soft); }
.endpoint-method[data-op='AGGREGATE'] { color: var(--workspace-purple); background: var(--workspace-purple-soft); }
.endpoint-status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--center-muted);
}
.endpoint-status-dot[data-status='PUBLISHED'] { background: var(--center-accent); }
.endpoint-status-dot[data-status='DISABLED'] { background: var(--workspace-red); }
.endpoint-sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
}
.endpoint-heading,
.endpoint-feedback,
.endpoint-form,
.test-block,
.versions-block {
  padding: clamp(14px, 2vw, 20px);
}
.endpoint-heading {
  border-bottom: 1px solid var(--center-line);
}
.endpoint-heading-copy {
  min-width: 0;
  overflow-wrap: anywhere;
}
.endpoint-title h3 {
  font-size: clamp(16px, 2vw, 21px);
}
.endpoint-meta {
  margin-top: 5px;
}
.endpoint-feedback {
  padding-block: 10px;
  border-bottom: 1px solid var(--center-line);
}
.inspector-tabs {
  position: relative;
  display: flex;
  gap: 6px;
  padding: 0 clamp(10px, 2vw, 24px);
  border-bottom: 1px solid var(--center-line);
}
.endpoint-editor {
  position: relative;
}
/* 处理中浮层：绝对定位不改变布局高度，延迟淡入避免快速请求闪烁。 */
.busy-pill {
  position: absolute;
  top: 50%;
  right: clamp(10px, 2vw, 24px);
  z-index: 5;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 12px;
  border: 1px solid var(--center-line);
  border-radius: 999px;
  background: var(--workspace-panel);
  box-shadow: var(--glass-shadow);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  color: var(--center-muted);
  font-size: 12px;
  white-space: nowrap;
  pointer-events: none;
  transform: translateY(-50%);
  animation: busy-pill-in 0.25s ease 0.15s backwards;
}
.busy-pill--corner {
  top: 14px;
  right: 16px;
  transform: none;
}
.busy-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--center-accent);
  animation: busy-dot-pulse 1s ease-in-out infinite;
}
@keyframes busy-pill-in {
  from { opacity: 0; }
  to { opacity: 1; }
}
@keyframes busy-dot-pulse {
  0%, 100% { opacity: 0.3; }
  50% { opacity: 1; }
}
@media (prefers-reduced-motion: reduce) {
  .busy-pill { animation: none; }
  .busy-dot { animation: none; }
}
.inspector-tabs button {
  padding: 11px 10px;
  border-bottom: 2px solid transparent;
  border-radius: 0;
  color: var(--center-muted);
}
.inspector-tabs button[aria-pressed='true'] {
  border-color: var(--center-accent);
  background: transparent;
  color: var(--center-accent);
}
.catalog-empty {
  padding: 12px;
}
.publish-header {
  margin-bottom: 16px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(200px, 100%), 1fr));
  gap: 10px;
}
.endpoint-form > .form-grid:first-child {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}
@container (min-width: 850px) {
  .endpoint-form > .form-grid:first-child {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}
@container (max-width: 480px) {
  .endpoint-form > .form-grid:first-child {
    grid-template-columns: minmax(0, 1fr);
  }
}
.form-grid label,
.config-json,
.test-block label {
  display: block;
  font-size: 13px;
}
.form-grid input,
.form-grid select,
.filter-row input,
.filter-row select {
  display: block;
  width: 100%;
  margin-top: 4px;
  box-sizing: border-box;
}
.form-grid textarea,
.config-json textarea,
.test-block textarea {
  display: block;
  width: 100%;
  margin-top: 4px;
  box-sizing: border-box;
  font-family: ui-monospace, Consolas, monospace;
}
.mode-switch {
  margin: 12px 0 8px;
}
.mode-switch .btn[aria-pressed='true'] {
  color: var(--accent);
  background: var(--accent-soft);
}
.visual-block {
  margin-top: 10px;
}
.field-picker {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin: 8px 0;
  padding: 8px 10px;
  border: 1px solid var(--center-line);
  border-radius: 8px;
}
.field-picker legend {
  padding: 0 4px;
  font-size: 12px;
  color: var(--ink2);
}
.check {
  display: inline-flex !important;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  overflow-wrap: anywhere;
}
.check input {
  width: auto !important;
  margin: 0 !important;
}
.filter-row {
  margin-bottom: 8px;
}
.filter-row > input,
.filter-row > select {
  width: auto;
  flex: 1 1 120px;
}
.result-block pre {
  overflow: auto;
  max-height: 260px;
  margin: 6px 0 0;
  padding: 10px;
  border-radius: 8px;
  background: var(--glass-input);
  color: var(--text-primary);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.version-list {
  margin: 0;
  padding: 0;
  list-style: none;
}
.version-list li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px solid var(--center-line);
  font-size: 13px;
}
.version-config {
  margin-top: 4px;
  color: var(--ink2);
  font-family: ui-monospace, Consolas, monospace;
  font-size: 12px;
  overflow-wrap: anywhere;
}
.hint {
  font-size: 12px;
  color: var(--ink2);
}
.endpoint-panel p[role='alert'] {
  color: var(--danger);
}
@media (max-width: 900px) {
  .endpoint-panel { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .endpoint-catalog { position: static; max-height: 290px; }
}
</style>
