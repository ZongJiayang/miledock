<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import {
  appDataApi,
  type AppDataFieldDef,
  type AppDataPreview,
  type AppDataTable,
} from '@/api/appData'

const props = defineProps<{ centerCode: string }>()

const tables = ref<AppDataTable[]>([])
const tableCode = ref('')
const env = ref<'TEST' | 'PROD'>('TEST')
const page = ref(1)
const pageSize = ref(20)
const preview = ref<AppDataPreview>()
const busy = ref(false)
const error = ref('')
const notice = ref('')
const selectedIds = ref<string[]>([])

// 新增 / 编辑表单状态：editingId 为空表示新增，否则为编辑对应记录。
const formOpen = ref(false)
const editingId = ref('')
const formValues = ref<Record<string, unknown>>({})
const formError = ref('')

const table = computed(() => tables.value.find((item) => item.tableCode === tableCode.value))
const fields = computed<AppDataFieldDef[]>(() => table.value?.schema.fields ?? [])
const columns = computed(() => fields.value.map((field) => field.name))
const totalPages = computed(() =>
  preview.value ? Math.max(1, Math.ceil(preview.value.total / preview.value.pageSize)) : 1,
)
const allChecked = computed(
  () =>
    !!preview.value?.list.length &&
    preview.value.list.every((item) => selectedIds.value.includes(item.id)),
)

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
    tables.value = await appDataApi.tableList(props.centerCode)
    if (!tables.value.length) {
      preview.value = undefined
      selectedIds.value = []
      return
    }
    if (!tableCode.value || !tables.value.some((item) => item.tableCode === tableCode.value)) {
      tableCode.value = tables.value[0].tableCode
    }
    page.value = 1
    selectedIds.value = []
    await fetchPage()
  })
}

async function fetchPage() {
  if (!tableCode.value) return
  preview.value = await appDataApi.preview({
    centerCode: props.centerCode,
    tableCode: tableCode.value,
    env: env.value,
    page: page.value,
    pageSize: pageSize.value,
  })
  selectedIds.value = selectedIds.value.filter((id) =>
    preview.value?.list.some((item) => item.id === id),
  )
}

async function changeTable() {
  page.value = 1
  selectedIds.value = []
  closeForm()
  await operate(fetchPage)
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

function defaultValue(field: AppDataFieldDef) {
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
    values[field.name] = defaultValue(field)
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
      values[field.name] = defaultValue(field)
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
  if (!payload) return
  await operate(async () => {
    if (editingId.value) {
      const result = await appDataApi.recordUpdate({
        centerCode: props.centerCode,
        tableCode: tableCode.value,
        env: env.value,
        id: editingId.value,
        data: payload,
      })
      notice.value = `已更新记录（${result.affectedCount} 条）`
    } else {
      const result = await appDataApi.recordCreate({
        centerCode: props.centerCode,
        tableCode: tableCode.value,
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
  if (!window.confirm(`确认删除记录 ${id}？该操作会逻辑删除记录并同步清理索引。`)) return
  await operate(async () => {
    const result = await appDataApi.recordDelete({
      centerCode: props.centerCode,
      tableCode: tableCode.value,
      env: env.value,
      ids: [id],
    })
    notice.value = `已删除 ${result.affectedCount} 条记录`
    await fetchPage()
  })
}

async function removeSelected() {
  if (!selectedIds.value.length) return
  if (!window.confirm(`确认删除选中的 ${selectedIds.value.length} 条记录？`)) return
  await operate(async () => {
    const result = await appDataApi.recordDelete({
      centerCode: props.centerCode,
      tableCode: tableCode.value,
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
  <section class="preview-panel" aria-label="数据预览">
    <div class="panel-top">
      <h4>数据预览</h4>
      <div class="panel-actions">
        <button type="button" class="btn btn-primary" :disabled="busy || !tables.length" @click="openCreate">
          新增记录
        </button>
        <button
          type="button"
          class="btn"
          :disabled="busy || !selectedIds.length"
          @click="removeSelected"
        >
          删除选中（{{ selectedIds.length }}）
        </button>
        <button type="button" class="btn" :disabled="busy" @click="load">刷新</button>
      </div>
    </div>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="busy" role="status">加载中…</p>
    <p v-if="!tables.length && !busy && !error" class="hint">还没有数据表，请先在「数据表」中导入 Schema。</p>

    <template v-if="tables.length">
      <div class="filters">
        <label>
          数据表
          <select v-model="tableCode" :disabled="busy" @change="changeTable">
            <option v-for="item in tables" :key="item.tableCode" :value="item.tableCode">
              {{ item.name }} · {{ item.tableCode }}
            </option>
          </select>
        </label>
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
                <button type="button" class="btn btn-small" :disabled="busy" @click="openEdit(item)">
                  编辑
                </button>
                <button type="button" class="btn btn-small" :disabled="busy" @click="removeRecord(item.id)">
                  删除
                </button>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-else class="hint">当前环境暂无数据。</p>
        <div class="pager">
          <button type="button" class="btn" :disabled="busy || page <= 1" @click="turn(page - 1)">
            上一页
          </button>
          <button type="button" class="btn" :disabled="busy || page >= totalPages" @click="turn(page + 1)">
            下一页
          </button>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.panel-top,
.panel-actions,
.filters,
.pager {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.panel-top {
  justify-content: space-between;
}
.filters {
  margin-top: 12px;
  font-size: 13px;
}
.filters label {
  display: flex;
  align-items: center;
  gap: 6px;
}
.record-form {
  margin-top: 12px;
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
.preview-table-wrap {
  margin-top: 12px;
  overflow-x: auto;
}
.summary {
  font-size: 13px;
  color: var(--ink2);
}
.preview-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.preview-table th,
.preview-table td {
  padding: 6px 8px;
  text-align: left;
  border-bottom: 1px solid var(--center-line);
  white-space: nowrap;
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
}
.preview-table .check-col {
  width: 34px;
  max-width: 34px;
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
.hint {
  font-size: 12px;
  color: var(--ink2);
}
.preview-panel p[role='alert'] {
  color: var(--danger);
}
</style>
