<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { appDataApi, type AppDataFieldDef, type AppDataPreview, type AppDataTable, type AppDataTableSchema } from '@/api/appData'
import Icon from '@/components/Icon.vue'

const props = defineProps<{ centerCode: string; appName: string }>()

type DetailTab = 'fields' | 'data' | 'schema'

const tables = ref<AppDataTable[]>([])
const selectedCode = ref('')
const schemaText = ref('')
const search = ref('')
const detailTab = ref<DetailTab>('fields')
const busy = ref(false)
const error = ref('')
const notice = ref('')

// 数据页签状态：原「数据预览」区的分页、环境与记录编辑一并迁入。
const env = ref<'TEST' | 'PROD'>('TEST')
const page = ref(1)
const pageSize = ref(20)
const preview = ref<AppDataPreview>()
const selectedIds = ref<string[]>([])
const formOpen = ref(false)
const editingId = ref('')
const formValues = ref<Record<string, unknown>>({})
const formError = ref('')

const selected = computed(() => tables.value.find((table) => table.tableCode === selectedCode.value))
const fields = computed<AppDataFieldDef[]>(() => selected.value?.schema.fields ?? [])
const columns = computed(() => fields.value.map((field) => field.name))
const totalPages = computed(() =>
  preview.value ? Math.max(1, Math.ceil(preview.value.total / preview.value.pageSize)) : 1,
)
const allChecked = computed(
  () =>
    !!preview.value?.list.length &&
    preview.value.list.every((item) => selectedIds.value.includes(item.id)),
)
const visibleTables = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  if (!keyword) return tables.value
  return tables.value.filter((table) =>
    [table.name, table.tableCode].some((text) => text.toLowerCase().includes(keyword)),
  )
})
const dirty = computed(() => {
  if (!selected.value) return false
  try {
    return schemaText.value.trim() !== JSON.stringify(selected.value.schema, null, 2)
  } catch {
    return true
  }
})

const TEMPLATE: AppDataTableSchema = {
  tableCode: 'orders',
  name: '订单',
  fields: [
    { name: 'quantity', label: '数量', type: 'INTEGER', required: true, min: 1, max: 999999 },
    { name: 'unitPriceCents', label: '单价（分）', type: 'INTEGER', required: true, min: 0 },
    { name: 'totalCents', label: '金额（分）', type: 'INTEGER' },
    { name: 'status', label: '状态', type: 'STRING', required: true, defaultValue: 'NEW', enumValues: ['NEW', 'DONE'] },
    { name: 'note', label: '备注', type: 'STRING', maxLength: 500 },
  ],
  indexes: [
    { code: 'byStatus', field: 'status', type: 'TEXT' },
    { code: 'byTotal', field: 'totalCents', type: 'NUMBER' },
  ],
}

function formatSchema(schema: unknown) {
  return JSON.stringify(schema, null, 2)
}

function constraintText(field: AppDataFieldDef) {
  const parts: string[] = []
  if (field.min !== undefined || field.max !== undefined) {
    parts.push(`范围 ${field.min ?? '-∞'} ~ ${field.max ?? '+∞'}`)
  }
  if (field.minLength !== undefined || field.maxLength !== undefined) {
    parts.push(`长度 ${field.minLength ?? 0} ~ ${field.maxLength ?? '∞'}`)
  }
  if (field.enumValues?.length) {
    parts.push(`枚举 ${field.enumValues.join(' / ')}`)
  }
  return parts.length ? parts.join('；') : '-'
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

function resetPreview() {
  preview.value = undefined
  selectedIds.value = []
  page.value = 1
  closeForm()
}

async function load() {
  await operate(async () => {
    tables.value = await appDataApi.tableList(props.centerCode)
    if (!tables.value.length) {
      selectedCode.value = ''
      schemaText.value = formatSchema(TEMPLATE)
      resetPreview()
      return
    }
    if (!tables.value.some((table) => table.tableCode === selectedCode.value)) {
      selectedCode.value = tables.value[0].tableCode
      resetPreview()
    }
    const current = await appDataApi.tableGet(props.centerCode, selectedCode.value)
    replaceTable(current)
    schemaText.value = formatSchema(current.schema)
    if (detailTab.value === 'data') await fetchPage()
  })
}

function replaceTable(table: AppDataTable) {
  const index = tables.value.findIndex((item) => item.tableCode === table.tableCode)
  if (index >= 0) tables.value[index] = table
  else tables.value.push(table)
}

async function fetchPage() {
  if (!selectedCode.value) return
  preview.value = await appDataApi.preview({
    centerCode: props.centerCode,
    tableCode: selectedCode.value,
    env: env.value,
    page: page.value,
    pageSize: pageSize.value,
  })
  // 预览总数即当前环境记录数，同步回目录计数，避免切换表后显示旧值。
  const table = selected.value
  if (table) {
    if (env.value === 'TEST') table.testCount = preview.value.total
    else table.prodCount = preview.value.total
  }
  selectedIds.value = selectedIds.value.filter((id) =>
    preview.value?.list.some((item) => item.id === id),
  )
}

function showTab(tab: DetailTab) {
  detailTab.value = tab
  if (tab === 'data' && selected.value) void operate(fetchPage)
}

async function chooseTable(table: AppDataTable) {
  if (table.tableCode === selectedCode.value) return
  if (dirty.value && !window.confirm('当前 Schema 有未保存的修改，确定要离开吗？')) return
  selectedCode.value = table.tableCode
  schemaText.value = formatSchema(table.schema)
  error.value = ''
  notice.value = ''
  resetPreview()
  if (detailTab.value === 'data') await operate(fetchPage)
}

function newSchema() {
  if (dirty.value && !window.confirm('当前 Schema 有未保存的修改，确定要新建吗？')) return
  selectedCode.value = ''
  schemaText.value = formatSchema(TEMPLATE)
  detailTab.value = 'schema'
  error.value = ''
  notice.value = '已填入示例 Schema，可修改后导入'
  resetPreview()
}

async function copySchema() {
  try {
    await navigator.clipboard.writeText(schemaText.value)
    notice.value = 'Schema 已复制'
  } catch {
    error.value = '复制失败，请手动选择文本复制'
  }
}

async function importSchema() {
  let parsed: unknown
  try {
    parsed = JSON.parse(schemaText.value)
  } catch {
    error.value = 'Schema 不是有效的 JSON'
    return
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    error.value = 'Schema 必须是 JSON 对象'
    return
  }
  await operate(async () => {
    const saved = await appDataApi.importSchema({
      centerCode: props.centerCode,
      appName: props.appName,
      schema: parsed as AppDataTableSchema,
    })
    replaceTable(saved)
    selectedCode.value = saved.tableCode
    schemaText.value = formatSchema(saved.schema)
    detailTab.value = 'fields'
    resetPreview()
    notice.value = 'Schema 已导入'
  })
}

async function clearTest() {
  const table = selected.value
  if (!table) return
  if (!window.confirm(`确认清空数据表「${table.name}」的全部 TEST 数据？该操作不可恢复。`)) return
  await operate(async () => {
    const result = await appDataApi.clearTest({
      centerCode: props.centerCode,
      tableCode: table.tableCode,
    })
    replaceTable(await appDataApi.tableGet(props.centerCode, table.tableCode))
    resetPreview()
    if (detailTab.value === 'data') await fetchPage()
    notice.value = `已清空 TEST 数据 ${result.clearedCount} 条`
  })
}

async function changeEnv() {
  page.value = 1
  selectedIds.value = []
  closeForm()
  await operate(fetchPage)
}

async function turn(target: number) {
  if (target < 1 || target > totalPages.value) return
  page.value = target
  selectedIds.value = []
  await operate(fetchPage)
}

function display(value: unknown) {
  if (value === undefined || value === null) return '-'
  if (typeof value === 'object') return JSON.stringify(value)
  return String(value)
}

function toggleRow(id: string, checked: boolean) {
  if (checked) {
    if (!selectedIds.value.includes(id)) selectedIds.value = [...selectedIds.value, id]
  } else {
    selectedIds.value = selectedIds.value.filter((item) => item !== id)
  }
}

function toggleAll(checked: boolean) {
  selectedIds.value = checked ? (preview.value?.list.map((item) => item.id) ?? []) : []
}

function fieldDefault(field: AppDataFieldDef) {
  if (field.type === 'BOOLEAN') return false
  if (field.type === 'INTEGER' || field.type === 'NUMBER') return ''
  if (field.type === 'DATETIME') return ''
  return field.defaultValue !== undefined && field.defaultValue !== null
    ? String(field.defaultValue)
    : ''
}

function openCreate() {
  editingId.value = ''
  formError.value = ''
  const values: Record<string, unknown> = {}
  for (const field of fields.value) {
    values[field.name] = fieldDefault(field)
  }
  formValues.value = values
  formOpen.value = true
}

function openEdit(item: AppDataPreview['list'][number]) {
  editingId.value = item.id
  formError.value = ''
  const values: Record<string, unknown> = {}
  for (const field of fields.value) {
    const raw = item.data[field.name]
    if (raw === undefined || raw === null) {
      values[field.name] = fieldDefault(field)
    } else if (field.type === 'BOOLEAN') {
      values[field.name] = Boolean(raw)
    } else {
      values[field.name] = String(raw)
    }
  }
  formValues.value = values
  formOpen.value = true
}

function closeForm() {
  formOpen.value = false
  editingId.value = ''
  formError.value = ''
}

function buildPayload(): Record<string, unknown> | null {
  const payload: Record<string, unknown> = {}
  for (const field of fields.value) {
    const raw = formValues.value[field.name]
    const text = raw === undefined || raw === null ? '' : String(raw).trim()
    if (field.type === 'STRING') {
      if (text === '') {
        if (field.required) {
          formError.value = `${field.label ?? field.name} 不能为空`
          return null
        }
        continue
      }
      if (field.enumValues?.length && !field.enumValues.includes(text)) {
        formError.value = `${field.label ?? field.name} 须为枚举值之一`
        return null
      }
      payload[field.name] = text
    } else if (field.type === 'BOOLEAN') {
      payload[field.name] = Boolean(raw)
    } else if (field.type === 'INTEGER' || field.type === 'NUMBER') {
      if (text === '') {
        if (field.required) {
          formError.value = `${field.label ?? field.name} 不能为空`
          return null
        }
        continue
      }
      const num = Number(text)
      if (!Number.isFinite(num)) {
        formError.value = `${field.label ?? field.name} 必须是数字`
        return null
      }
      if (field.type === 'INTEGER' && !Number.isInteger(num)) {
        formError.value = `${field.label ?? field.name} 必须是整数`
        return null
      }
      payload[field.name] = num
    } else if (field.type === 'DATETIME') {
      if (text === '') {
        if (field.required) {
          formError.value = `${field.label ?? field.name} 不能为空`
          return null
        }
        continue
      }
      payload[field.name] = text
    }
  }
  return payload
}

async function submitForm() {
  formError.value = ''
  const payload = buildPayload()
  if (!payload || !selected.value) return
  await operate(async () => {
    if (editingId.value) {
      const result = await appDataApi.recordUpdate({
        centerCode: props.centerCode,
        tableCode: selected.value!.tableCode,
        env: env.value,
        id: editingId.value,
        data: payload,
      })
      notice.value = `已更新记录（${result.affectedCount} 条）`
    } else {
      const result = await appDataApi.recordCreate({
        centerCode: props.centerCode,
        tableCode: selected.value!.tableCode,
        env: env.value,
        data: payload,
      })
      notice.value = `已新增记录 ${result.id}`
    }
    closeForm()
    await fetchPage()
  })
}

async function removeRecord(id: string) {
  if (!selected.value) return
  if (!window.confirm(`确认删除记录 ${id}？该操作会逻辑删除记录并同步清理索引。`)) return
  await operate(async () => {
    const result = await appDataApi.recordDelete({
      centerCode: props.centerCode,
      tableCode: selected.value!.tableCode,
      env: env.value,
      ids: [id],
    })
    notice.value = `已删除 ${result.affectedCount} 条记录`
    await fetchPage()
  })
}

async function removeSelected() {
  if (!selected.value || !selectedIds.value.length) return
  if (!window.confirm(`确认删除选中的 ${selectedIds.value.length} 条记录？`)) return
  await operate(async () => {
    const result = await appDataApi.recordDelete({
      centerCode: props.centerCode,
      tableCode: selected.value!.tableCode,
      env: env.value,
      ids: selectedIds.value,
    })
    notice.value = `已删除 ${result.affectedCount} 条记录`
    selectedIds.value = []
    await fetchPage()
  })
}

onMounted(load)
</script>

<template>
  <section class="data-panel" aria-label="数据表">
    <aside class="table-catalog" aria-label="数据表目录">
      <header class="catalog-header">
        <h3>虚拟数据表 <span>{{ tables.length }}</span></h3>
        <div class="panel-actions">
          <button type="button" class="btn" aria-label="刷新数据表" :disabled="busy" @click="load">刷新</button>
          <button type="button" class="btn btn-primary" :disabled="busy" @click="newSchema">新建 Schema</button>
        </div>
      </header>
      <label class="catalog-search">
        <Icon name="search" :size="16" />
        <input v-model="search" type="search" aria-label="搜索数据表" placeholder="搜索名称或表标识" />
      </label>
      <div class="catalog-list">
        <p v-if="!visibleTables.length" class="catalog-empty">
          {{ search.trim() ? '没有匹配的数据表' : '暂无数据表' }}
        </p>
        <button
          v-for="table in visibleTables"
          :key="table.tableCode"
          type="button"
          class="table-link"
          :aria-pressed="selectedCode === table.tableCode"
          :disabled="busy"
          @click="chooseTable(table)"
        >
          <span class="table-link-label">
            <strong>{{ table.name }}</strong>
            <code>{{ table.tableCode }}</code>
          </span>
          <span class="table-link-meta">
            v{{ table.schemaVersion ?? 1 }} · {{ table.schema.fields?.length ?? 0 }} 字段 ·
            TEST {{ table.testCount ?? 0 }} · PROD {{ table.prodCount ?? 0 }}
          </span>
        </button>
      </div>
    </aside>

    <div class="table-detail">
      <template v-if="selected">
        <header class="detail-heading">
          <div class="detail-heading-copy">
            <h3>{{ selected.name }}</h3>
            <div class="detail-meta">
              <code>{{ selected.tableCode }}</code>
              <span>Schema v{{ selected.schemaVersion }}</span>
              <span>TEST 数据：{{ selected.testCount ?? 0 }} 条</span>
              <span>PROD 数据：{{ selected.prodCount ?? 0 }} 条</span>
            </div>
          </div>
          <div class="panel-actions">
            <button type="button" class="btn" :disabled="busy" @click="copySchema">复制 Schema</button>
            <button type="button" class="btn btn-danger" :disabled="busy" @click="clearTest">清空 TEST 数据</button>
          </div>
        </header>

        <div v-if="error || notice" class="detail-feedback">
          <p v-if="error" role="alert">{{ error }}</p>
          <p v-if="notice" role="status">{{ notice }}</p>
        </div>

        <div class="detail-tabs" role="group" aria-label="数据表内容">
          <button type="button" :aria-pressed="detailTab === 'fields'" @click="detailTab = 'fields'">字段</button>
          <button type="button" :aria-pressed="detailTab === 'data'" @click="showTab('data')">数据</button>
          <button type="button" :aria-pressed="detailTab === 'schema'" @click="detailTab = 'schema'">Schema</button>
          <!-- 处理中提示不占文档流，避免切页签时页签栏上下跳动；短请求延迟淡入不闪烁。 -->
          <span v-if="busy" class="busy-pill" role="status"><span class="busy-dot" aria-hidden="true" />处理中…</span>
        </div>

        <div v-show="detailTab === 'fields'" class="fields-block">
          <div class="field-table-wrap">
            <table class="field-table">
              <thead>
                <tr>
                  <th>字段名</th>
                  <th>类型</th>
                  <th>必填</th>
                  <th>标签</th>
                  <th>默认值</th>
                  <th>约束</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="field in fields" :key="field.name">
                  <td>{{ field.name }}</td>
                  <td>{{ field.type }}</td>
                  <td>{{ field.required ? '是' : '否' }}</td>
                  <td>{{ field.label ?? '-' }}</td>
                  <td>{{ field.defaultValue === undefined ? '-' : JSON.stringify(field.defaultValue) }}</td>
                  <td class="constraint">{{ constraintText(field) }}</td>
                </tr>
                <tr v-if="!fields.length">
                  <td colspan="6" class="hint">暂无字段。</td>
                </tr>
              </tbody>
            </table>
          </div>
          <h5>索引</h5>
          <p v-if="!selected.indexes?.length" class="hint">暂无标量索引，过滤接口无法使用索引过滤。</p>
          <ul v-else class="index-list">
            <li v-for="index in selected.indexes" :key="index.code">
              <b>{{ index.code }}</b> → {{ index.field }}（{{ index.type }}）
            </li>
          </ul>
        </div>

        <div v-show="detailTab === 'data'" class="data-block">
          <div class="data-toolbar">
            <label>
              环境
              <select v-model="env" :disabled="busy" @change="changeEnv">
                <option value="TEST">TEST 测试数据</option>
                <option value="PROD">PROD 正式数据</option>
              </select>
            </label>
            <label>
              每页条数
              <select v-model.number="pageSize" :disabled="busy" @change="changeEnv">
                <option :value="10">10</option>
                <option :value="20">20</option>
                <option :value="50">50</option>
                <option :value="100">100</option>
              </select>
            </label>
            <span class="toolbar-spacer" />
            <button type="button" class="btn" :disabled="busy || !selectedIds.length" @click="removeSelected">
              删除选中（{{ selectedIds.length }}）
            </button>
            <button type="button" class="btn btn-primary" :disabled="busy" @click="openCreate">新增记录</button>
          </div>

          <form v-if="formOpen" class="record-form" @submit.prevent="submitForm">
            <h5>{{ editingId ? `编辑记录 ${editingId}` : '新增记录' }}</h5>
            <p v-if="formError" role="alert">{{ formError }}</p>
            <div class="record-form-grid">
              <label v-for="field in fields" :key="field.name">
                {{ field.label ?? field.name }}
                <span class="field-meta">{{ field.name }} · {{ field.type }}{{ field.required ? ' *' : '' }}</span>
                <select
                  v-if="field.type === 'BOOLEAN'"
                  v-model="formValues[field.name]"
                  :disabled="busy"
                >
                  <option :value="true">true</option>
                  <option :value="false">false</option>
                </select>
                <input
                  v-else-if="field.type === 'INTEGER' || field.type === 'NUMBER'"
                  v-model="formValues[field.name]"
                  type="number"
                  :step="field.type === 'INTEGER' ? 1 : 'any'"
                  :min="field.min"
                  :max="field.max"
                  :required="field.required"
                  :disabled="busy"
                />
                <input
                  v-else-if="field.type === 'DATETIME'"
                  v-model="formValues[field.name]"
                  type="text"
                  placeholder="ISO-8601 时间，如 2026-12-31T10:00:00+08:00"
                  :required="field.required"
                  :disabled="busy"
                />
                <select
                  v-else-if="field.enumValues?.length"
                  v-model="formValues[field.name]"
                  :required="field.required"
                  :disabled="busy"
                >
                  <option value="">请选择</option>
                  <option v-for="option in field.enumValues" :key="option" :value="option">
                    {{ option }}
                  </option>
                </select>
                <input
                  v-else
                  v-model="formValues[field.name]"
                  type="text"
                  :maxlength="field.maxLength ?? 4000"
                  :required="field.required"
                  :disabled="busy"
                />
              </label>
            </div>
            <div class="panel-actions">
              <button type="submit" class="btn btn-primary" :disabled="busy">
                {{ editingId ? '保存修改' : '确认新增' }}
              </button>
              <button type="button" class="btn" :disabled="busy" @click="closeForm">取消</button>
            </div>
          </form>

          <div v-if="preview" class="preview-table-wrap">
            <p class="summary">共 {{ preview.total }} 条记录 · 第 {{ preview.page }} / {{ totalPages }} 页</p>
            <table v-if="preview.list.length" class="preview-table">
              <thead>
                <tr>
                  <th class="check-col">
                    <input
                      type="checkbox"
                      aria-label="全选当前页记录"
                      :checked="allChecked"
                      :disabled="busy"
                      @change="toggleAll(($event.target as HTMLInputElement).checked)"
                    />
                  </th>
                  <th>记录 ID</th>
                  <th v-for="column in columns" :key="column">{{ column }}</th>
                  <th>创建时间</th>
                  <th>更新时间</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in preview.list" :key="item.id">
                  <td class="check-col">
                    <input
                      type="checkbox"
                      :aria-label="`选择记录 ${item.id}`"
                      :checked="selectedIds.includes(item.id)"
                      :disabled="busy"
                      @change="toggleRow(item.id, ($event.target as HTMLInputElement).checked)"
                    />
                  </td>
                  <td>{{ item.id }}</td>
                  <td v-for="column in columns" :key="column">{{ display(item.data[column]) }}</td>
                  <td>{{ new Date(item.createTime).toLocaleString() }}</td>
                  <td>{{ new Date(item.updateTime).toLocaleString() }}</td>
                  <td class="row-actions">
                    <button type="button" class="btn btn-small" :disabled="busy" @click="openEdit(item)">编辑</button>
                    <button type="button" class="btn btn-small" :disabled="busy" @click="removeRecord(item.id)">删除</button>
                  </td>
                </tr>
              </tbody>
            </table>
            <p v-else class="hint">当前环境暂无数据。</p>
            <div class="pager">
              <button type="button" class="btn" :disabled="busy || page <= 1" @click="turn(page - 1)">上一页</button>
              <button type="button" class="btn" :disabled="busy || page >= totalPages" @click="turn(page + 1)">下一页</button>
            </div>
          </div>
          <p v-else class="hint">{{ busy ? '正在加载记录…' : '暂无数据，点击上方「数据」页签加载记录。' }}</p>
        </div>

        <div v-show="detailTab === 'schema'" class="schema-block">
          <label class="schema-editor">
            JSON Schema
            <textarea v-model="schemaText" rows="18" spellcheck="false" :disabled="busy" />
          </label>
          <p v-if="dirty" class="hint">有未保存的 Schema 修改，点击「导入 / 更新 Schema」后生效。</p>
          <div class="panel-actions">
            <button type="button" class="btn btn-primary" :disabled="busy" @click="importSchema">
              导入 / 更新 Schema
            </button>
            <button
              v-if="dirty"
              type="button"
              class="btn"
              :disabled="busy"
              @click="schemaText = formatSchema(selected.schema)"
            >
              放弃修改
            </button>
          </div>
        </div>
      </template>

      <template v-else>
        <div v-if="error || notice" class="detail-feedback">
          <p v-if="error" role="alert">{{ error }}</p>
          <p v-if="notice" role="status">{{ notice }}</p>
        </div>
        <span v-if="busy" class="busy-pill busy-pill--corner" role="status"><span class="busy-dot" aria-hidden="true" />处理中…</span>
        <h3>新建 Schema</h3>
        <p class="hint">填写 JSON Schema 后导入，即可创建数据表。</p>
        <label class="schema-editor">
          JSON Schema
          <textarea v-model="schemaText" rows="18" spellcheck="false" :disabled="busy" />
        </label>
        <div class="panel-actions">
          <button type="button" class="btn btn-primary" :disabled="busy" @click="importSchema">
            导入 / 更新 Schema
          </button>
        </div>
      </template>
    </div>
  </section>
</template>

<style scoped>
/* 目录独立滚动，表多时右侧详情仍从同一位置开始，与接口配置页保持一致。 */
.data-panel {
  display: grid;
  grid-template-columns: minmax(220px, 285px) minmax(0, 1fr);
  align-items: start;
  gap: 16px;
}
table-catalog,
.table-detail {
  min-width: 0;
  border: 1px solid var(--center-line);
  border-radius: var(--center-radius);
  background: var(--workspace-panel);
  box-shadow: var(--glass-shadow);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
}
.table-catalog {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  max-height: calc(100dvh - 110px);
  overflow: hidden;
}
.catalog-header,
.detail-heading,
.panel-actions,
.detail-tabs,
.data-toolbar,
.pager {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.catalog-header,
.detail-heading {
  justify-content: space-between;
}
.catalog-header {
  padding: 14px;
}
.catalog-header h3,
.detail-heading h3 {
  margin: 0;
  color: var(--center-text);
  font-size: 14px;
}
.catalog-header h3 span {
  margin-left: 4px;
  color: var(--center-muted);
  font-size: 12px;
  font-weight: 500;
}
.catalog-header .btn,
.detail-heading .btn {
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
.table-link {
  display: grid;
  gap: 2px;
  width: 100%;
  padding: 9px;
  color: var(--center-text);
  text-align: left;
}
.table-link:hover,
.table-link[aria-pressed='true'] {
  background: var(--center-soft);
}
.table-link[aria-pressed='true'] {
  box-shadow: inset 3px 0 var(--center-accent);
}
.table-link-label {
  display: grid;
  min-width: 0;
}
.table-link-label strong,
.table-link-label code {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.table-link-label strong {
  font-size: 13px;
}
.table-link-label code,
.table-link-meta,
.catalog-empty {
  color: var(--center-muted);
  font-size: 12px;
}
.detail-heading,
.detail-feedback,
.fields-block,
.data-block,
.schema-block {
  padding: clamp(14px, 2vw, 20px);
}
.table-detail > template {
  display: block;
}
.detail-heading {
  border-bottom: 1px solid var(--center-line);
}
.detail-heading-copy {
  min-width: 0;
}
.detail-heading h3 {
  font-size: clamp(16px, 2vw, 21px);
  overflow-wrap: anywhere;
}
.detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 5px;
  color: var(--center-muted);
  font-size: 12px;
}
.detail-feedback {
  padding-block: 10px;
  border-bottom: 1px solid var(--center-line);
}
.detail-feedback p {
  margin: 0;
}
.table-detail {
  position: relative;
}
.detail-tabs {
  position: relative;
  gap: 6px;
  padding: 0 clamp(10px, 2vw, 24px);
  border-bottom: 1px solid var(--center-line);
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
.detail-tabs button {
  padding: 11px 10px;
  border-bottom: 2px solid transparent;
  border-radius: 0;
  color: var(--center-muted);
}
.detail-tabs button[aria-pressed='true'] {
  border-color: var(--center-accent);
  background: transparent;
  color: var(--center-accent);
}
.btn-danger {
  color: var(--workspace-red);
}
.fields-block h5 {
  margin: 16px 0 6px;
}
.field-table-wrap,
.preview-table-wrap {
  overflow-x: auto;
}
.field-table,
.preview-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.field-table th,
.field-table td,
.preview-table th,
.preview-table td {
  padding: 6px 8px;
  text-align: left;
  border-bottom: 1px solid var(--center-line);
  white-space: nowrap;
}
.field-table .constraint {
  color: var(--ink2);
  white-space: normal;
}
.preview-table th,
.preview-table td {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
}
.preview-table .check-col {
  width: 34px;
  max-width: 34px;
}
.index-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  color: var(--ink2);
}
.data-toolbar {
  margin-bottom: 12px;
  font-size: 13px;
}
.data-toolbar label {
  display: flex;
  align-items: center;
  gap: 6px;
}
.toolbar-spacer {
  flex: 1;
}
.record-form {
  margin-bottom: 12px;
  padding: 12px;
  border: 1px solid var(--center-line);
  border-radius: 10px;
  background: var(--glass-input);
}
.record-form h5 {
  margin: 0 0 8px;
}
.record-form-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: 10px;
}
.record-form-grid label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}
.field-meta {
  font-size: 11px;
  color: var(--ink2);
}
.record-form-grid input,
.record-form-grid select {
  padding: 5px 8px;
  border: 1px solid var(--center-line);
  border-radius: 6px;
  background: var(--glass-input);
  color: inherit;
}
.summary {
  font-size: 13px;
  color: var(--ink2);
}
.row-actions {
  display: flex;
  gap: 6px;
}
.btn-small {
  padding: 2px 8px;
  font-size: 12px;
}
.pager {
  margin-top: 10px;
}
.schema-editor textarea,
.schema-editor {
  font-family: ui-monospace, Consolas, monospace;
}
.schema-editor {
  display: block;
  font-size: 13px;
}
.schema-editor textarea {
  width: 100%;
  margin-top: 6px;
  box-sizing: border-box;
}
.hint {
  font-size: 12px;
  color: var(--ink2);
}
.data-panel p[role='alert'] {
  color: var(--danger);
}
@media (max-width: 900px) {
  .data-panel { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .table-catalog { position: static; max-height: 290px; }
}
</style>
