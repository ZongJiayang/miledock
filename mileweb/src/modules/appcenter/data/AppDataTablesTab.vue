<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { appDataApi, type AppDataTable, type AppDataTableSchema } from '@/api/appData'

const props = defineProps<{ centerCode: string; appName: string }>()

const tables = ref<AppDataTable[]>([])
const selectedCode = ref('')
const schemaText = ref('')
const busy = ref(false)
const error = ref('')
const notice = ref('')

const selected = computed(() => tables.value.find((table) => table.tableCode === selectedCode.value))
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
      selectedCode.value = ''
      schemaText.value = formatSchema(TEMPLATE)
      return
    }
    if (!tables.value.some((table) => table.tableCode === selectedCode.value)) {
      selectedCode.value = tables.value[0].tableCode
    }
    const current = await appDataApi.tableGet(props.centerCode, selectedCode.value)
    replaceTable(current)
    schemaText.value = formatSchema(current.schema)
  })
}

function replaceTable(table: AppDataTable) {
  const index = tables.value.findIndex((item) => item.tableCode === table.tableCode)
  if (index >= 0) tables.value[index] = table
  else tables.value.push(table)
}

function select(table: AppDataTable) {
  selectedCode.value = table.tableCode
  schemaText.value = formatSchema(table.schema)
  error.value = ''
  notice.value = ''
}

function newSchema() {
  selectedCode.value = ''
  schemaText.value = formatSchema(TEMPLATE)
  error.value = ''
  notice.value = '已填入示例 Schema，可修改后导入'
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
    notice.value = `已清空 TEST 数据 ${result.clearedCount} 条`
  })
}

onMounted(load)
</script>

<template>
  <section class="data-panel" aria-label="数据表">
    <div class="panel-top">
      <h4>虚拟数据表</h4>
      <div class="panel-actions">
        <button type="button" class="btn" :disabled="busy" @click="newSchema">新建 Schema</button>
        <button type="button" class="btn" :disabled="busy" @click="load">刷新</button>
      </div>
    </div>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="busy" role="status">处理中…</p>

    <div v-if="tables.length" class="table-list">
      <button
        v-for="table in tables"
        :key="table.tableCode"
        type="button"
        class="table-chip"
        :aria-pressed="selectedCode === table.tableCode"
        @click="select(table)"
      >
        {{ table.name }} · {{ table.tableCode }}
      </button>
    </div>

    <div v-if="selected" class="table-summary">
      <div class="summary-grid">
        <span>表标识：<b>{{ selected.tableCode }}</b></span>
        <span>Schema 版本：<b>v{{ selected.schemaVersion }}</b></span>
        <span>TEST 数据：<b>{{ selected.testCount }}</b> 条</span>
        <span>PROD 数据：<b>{{ selected.prodCount }}</b> 条</span>
      </div>
      <h5>字段</h5>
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
            <tr v-for="field in selected.schema.fields" :key="field.name">
              <td>{{ field.name }}</td>
              <td>{{ field.type }}</td>
              <td>{{ field.required ? '是' : '否' }}</td>
              <td>{{ field.label ?? '-' }}</td>
              <td>{{ field.defaultValue === undefined ? '-' : JSON.stringify(field.defaultValue) }}</td>
              <td class="constraint">
                <template v-if="field.min !== undefined || field.max !== undefined">
                  范围 {{ field.min ?? '-∞' }} ~ {{ field.max ?? '+∞' }}
                </template>
                <template v-if="field.minLength !== undefined || field.maxLength !== undefined">
                  长度 {{ field.minLength ?? 0 }} ~ {{ field.maxLength ?? '∞' }}
                </template>
                <template v-if="field.enumValues?.length">
                  枚举 {{ field.enumValues.join(' / ') }}
                </template>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <h5>索引</h5>
      <p v-if="!selected.indexes.length" class="hint">暂无标量索引，过滤接口无法使用索引过滤。</p>
      <ul v-else class="index-list">
        <li v-for="index in selected.indexes" :key="index.code">
          <b>{{ index.code }}</b> → {{ index.field }}（{{ index.type }}）
        </li>
      </ul>
      <div class="panel-actions">
        <button type="button" class="btn" :disabled="busy" @click="copySchema">复制 Schema</button>
        <button type="button" class="btn" :disabled="busy" @click="clearTest">清空 TEST 数据</button>
      </div>
    </div>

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
        v-if="selected && dirty"
        type="button"
        class="btn"
        :disabled="busy"
        @click="schemaText = formatSchema(selected.schema)"
      >
        放弃修改
      </button>
    </div>
  </section>
</template>

<style scoped>
.panel-top,
.panel-actions,
.table-list {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.panel-top {
  justify-content: space-between;
}
.table-list {
  margin-top: 12px;
}
.table-chip {
  padding: 5px 10px;
  font-size: 13px;
  color: var(--ink2);
  border: 1px solid var(--center-line);
  border-radius: 8px;
  background: var(--glass-input);
}
.table-chip[aria-pressed='true'] {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: transparent;
}
.table-summary {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--center-line);
}
.summary-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 18px;
  font-size: 13px;
  color: var(--ink2);
}
.field-table-wrap {
  overflow-x: auto;
}
.field-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.field-table th,
.field-table td {
  padding: 6px 8px;
  text-align: left;
  border-bottom: 1px solid var(--center-line);
  white-space: nowrap;
}
.field-table .constraint {
  color: var(--ink2);
  white-space: normal;
}
.index-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  color: var(--ink2);
}
.schema-editor textarea,
.schema-editor {
  font-family: ui-monospace, Consolas, monospace;
}
.schema-editor {
  display: block;
  margin-top: 14px;
  font-size: 13px;
}
.schema-editor textarea {
  width: 100%;
  margin-top: 6px;
  box-sizing: border-box;
}
.panel-actions {
  margin-top: 10px;
}
.data-panel p[role='alert'] {
  color: var(--danger);
}
.hint {
  font-size: 12px;
  color: var(--ink2);
}
</style>
