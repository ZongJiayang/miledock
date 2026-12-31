<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import {
  appDataApi,
  type AppDataEndpoint,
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
const versions = ref<AppDataEndpointVersion[]>([])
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
    const [endpointList, tableList] = await Promise.all([
      appDataApi.endpointList(props.centerCode),
      appDataApi.tableList(props.centerCode),
    ])
    endpoints.value = endpointList
    tables.value = tableList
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

async function selectEndpoint(code: string) {
  const endpoint = await appDataApi.endpointGet(props.centerCode, code)
  const index = endpoints.value.findIndex((item) => item.endpointCode === code)
  if (index >= 0) endpoints.value[index] = endpoint
  selectedCode.value = code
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

function statusLabel(status: AppDataEndpoint['status']) {
  return status === 'PUBLISHED' ? '已发布' : status === 'DISABLED' ? '已禁用' : '草稿'
}

onMounted(load)
</script>

<template>
  <section class="endpoint-panel" aria-label="接口配置">
    <div class="panel-top">
      <h4>声明式接口</h4>
      <div class="panel-actions">
        <button type="button" class="btn" :disabled="busy" @click="load">刷新</button>
        <button type="button" class="btn btn-primary" :disabled="busy" @click="startCreate">新建接口</button>
      </div>
    </div>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="busy" role="status">处理中…</p>

    <div v-if="endpoints.length" class="endpoint-list">
      <button
        v-for="endpoint in endpoints"
        :key="endpoint.endpointCode"
        type="button"
        class="endpoint-chip"
        :aria-pressed="selectedCode === endpoint.endpointCode"
        @click="selectEndpoint(endpoint.endpointCode)"
      >
        {{ endpoint.name }} · {{ endpoint.endpointCode }}
        <span class="badge">{{ statusLabel(endpoint.status) }}</span>
      </button>
    </div>

    <div v-if="creating || selected" class="endpoint-form">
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
      <div class="panel-actions">
        <button
          type="button"
          class="btn btn-primary"
          :disabled="busy || !form.endpointCode || !form.name"
          @click="save"
        >
          保存草稿
        </button>
        <button type="button" class="btn" :disabled="busy" @click="copyExample">复制 HTML 调用示例</button>
      </div>
    </div>

    <template v-if="selected && !creating">
      <div class="status-row">
        <span>状态：<b>{{ statusLabel(selected.status) }}</b></span>
        <span>当前版本：<b>{{ selected.publishedVersion ? `v${selected.publishedVersion}` : '未发布' }}</b></span>
        <button type="button" class="btn btn-primary" :disabled="busy || dirty" @click="publish">
          发布正式版本
        </button>
        <button type="button" class="btn" :disabled="busy || selected.status === 'DISABLED'" @click="disable">
          禁用接口
        </button>
      </div>

      <div class="test-block">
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

      <div class="versions-block">
        <h5>发布历史</h5>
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
  </section>
</template>

<style scoped>
.panel-top,
.panel-actions,
.endpoint-list,
.status-row,
.mode-switch,
.filter-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.panel-top {
  justify-content: space-between;
}
.endpoint-list {
  margin-top: 12px;
}
.endpoint-chip {
  padding: 5px 10px;
  font-size: 13px;
  color: var(--ink2);
  border: 1px solid var(--center-line);
  border-radius: 8px;
  background: var(--glass-input);
}
.endpoint-chip[aria-pressed='true'] {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: transparent;
}
.badge {
  margin-left: 4px;
  padding: 1px 6px;
  font-size: 11px;
  border-radius: 999px;
  background: var(--glass-input);
  color: var(--ink2);
}
.endpoint-form,
.test-block,
.versions-block {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--center-line);
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 10px;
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
  white-space: nowrap;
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
.status-row {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--center-line);
  font-size: 13px;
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
</style>
