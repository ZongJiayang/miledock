import type {
  AppDataEndpoint,
  AppDataFieldDef,
  AppDataTable,
} from '@/api/appData'

export interface EndpointDocInput {
  appName: string
  centerCode: string
  globalEnabled: boolean
  endpoints: AppDataEndpoint[]
  tables: AppDataTable[]
  /** 已发布快照配置（按接口标识索引）；未加载时回退到草稿配置。 */
  publishedConfigs?: Record<string, Record<string, unknown>>
}

const OP_LABELS: Record<string, string> = {
  INSERT_MANY: '批量新增',
  FIND: '分页查询',
  UPDATE: '批量更新',
  DELETE: '批量删除',
  AGGREGATE: '统计汇总',
}

const FIELD_TYPE_LABELS: Record<string, string> = {
  STRING: '字符串',
  INTEGER: '整数',
  NUMBER: '数值',
  BOOLEAN: '布尔',
  DATETIME: '时间（ISO 8601 字符串）',
  TEXT: '字符串',
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return !!value && typeof value === 'object' && !Array.isArray(value)
}

function stringList(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((item): item is string => typeof item === 'string') : []
}

function fieldTypeLabel(field?: AppDataFieldDef | string): string {
  if (!field) return '—'
  return typeof field === 'string'
    ? (FIELD_TYPE_LABELS[field] ?? field)
    : (FIELD_TYPE_LABELS[field.type] ?? field.type)
}

function cell(value: unknown): string {
  const text = value === undefined || value === null || value === '' ? '—' : String(value)
  return text.replace(/\s*\n\s*/g, ' ').replace(/\|/g, '\\|')
}

function inlineCode(value: unknown): string {
  return '`' + String(value ?? '—').replace(/`/g, '') + '`'
}

function fieldConstraints(field: AppDataFieldDef): string {
  const parts: string[] = []
  if (field.label) parts.push(field.label)
  if (field.type === 'STRING') {
    if (field.minLength !== undefined) parts.push(`最少 ${field.minLength} 字符`)
    if (field.maxLength !== undefined) parts.push(`最多 ${field.maxLength} 字符`)
    if (field.enumValues?.length) parts.push(`可选值：${field.enumValues.join('、')}`)
  }
  if (field.type === 'INTEGER' || field.type === 'NUMBER') {
    if (field.min !== undefined) parts.push(`≥ ${field.min}`)
    if (field.max !== undefined) parts.push(`≤ ${field.max}`)
  }
  if (field.defaultValue !== undefined) parts.push(`默认值：${JSON.stringify(field.defaultValue)}`)
  return parts.join('；')
}

function exampleValue(field?: AppDataFieldDef): unknown {
  if (!field) return null
  if (field.enumValues?.length) return field.enumValues[0]
  switch (field.type) {
    case 'STRING': return '示例文本'
    case 'BOOLEAN': return true
    case 'DATETIME': return '2026-01-01T00:00:00+08:00'
    case 'INTEGER':
    case 'NUMBER': {
      const min = field.min !== undefined ? Math.max(field.min, 1) : 1
      return field.max !== undefined && min > field.max ? field.max : min
    }
    default: return null
  }
}

interface TableContext {
  table: AppDataTable
  fields: Map<string, AppDataFieldDef>
  indexes: Map<string, { code: string; field: string; type: string }>
}

function tableContext(table?: AppDataTable): TableContext | undefined {
  if (!table) return undefined
  const indexes = table.indexes?.length ? table.indexes : (table.schema.indexes ?? [])
  return {
    table,
    fields: new Map((table.schema.fields ?? []).map((field) => [field.name, field])),
    indexes: new Map(indexes.map((index) => [index.code, index])),
  }
}

interface FilterDef {
  param: string
  index: string
  operator: string
  required: boolean
}

function filtersOf(config: Record<string, unknown>): FilterDef[] {
  if (!Array.isArray(config.filters)) return []
  return config.filters.filter(isRecord).map((filter) => ({
    param: String(filter.param ?? ''),
    index: String(filter.index ?? ''),
    operator: String(filter.operator ?? 'EQ'),
    required: filter.required === true,
  })).filter((filter) => filter.param)
}

function filterRows(config: Record<string, unknown>, ctx?: TableContext): Row[] {
  return filtersOf(config).map((filter): Row => {
    const index = ctx?.indexes.get(filter.index)
    const field = index ? ctx?.fields.get(index.field) : undefined
    return [
      inlineCode(filter.param),
      fieldTypeLabel(field ?? index?.type),
      filter.required ? '必填' : '选填',
      `按字段 ${inlineCode(index?.field ?? filter.index)} 筛选，操作符 ${inlineCode(filter.operator)}`,
    ]
  })
}

function requiredFiltersData(config: Record<string, unknown>, ctx?: TableContext): Record<string, unknown> {
  const data: Record<string, unknown> = {}
  for (const filter of filtersOf(config)) {
    if (!filter.required) continue
    const index = ctx?.indexes.get(filter.index)
    const field = index ? ctx?.fields.get(index.field) : undefined
    data[filter.param] = exampleValue(field)
  }
  return data
}

type Row = [string, string, string, string]

function requestRows(
  endpoint: AppDataEndpoint,
  config: Record<string, unknown>,
  ctx?: TableContext,
): Row[] {
  const fields = ctx?.fields
  const fieldRow = (name: string, desc?: string): Row => {
    const field = fields?.get(name)
    return [
      inlineCode(name),
      fieldTypeLabel(field),
      field?.required && field.defaultValue === undefined ? '必填' : '选填',
      desc ?? fieldConstraints(field ?? { name, type: 'STRING' }),
    ]
  }
  switch (endpoint.op) {
    case 'INSERT_MANY': {
      const inputField = typeof config.inputField === 'string' && config.inputField ? config.inputField : 'rows'
      const maxRows = config.maxRows !== undefined ? `，最多 ${String(config.maxRows)} 条` : ''
      const rows: Row[] = [[
        inlineCode(inputField), '对象数组', '必填',
        `待新增记录${maxRows}；每条记录只能包含“允许写入字段”，未知字段会被拒绝`,
      ]]
      for (const name of stringList(config.allowFields)) rows.push(fieldRow(name))
      const computed = isRecord(config.computed) ? config.computed : {}
      for (const [name, expr] of Object.entries(computed)) {
        const field = fields?.get(name)
        rows.push([
          inlineCode(name), fieldTypeLabel(field), '服务端计算',
          `不要传入，由计算规则生成：${JSON.stringify(expr)}`,
        ])
      }
      const defaults = isRecord(config.defaults) ? Object.keys(config.defaults) : []
      if (defaults.length) {
        rows.push([inlineCode('（默认值）'), '—', '—', `缺省时服务端使用默认值：${defaults.join('、')}`])
      }
      return rows
    }
    case 'FIND': {
      const defaultPageSize = config.defaultPageSize ?? 20
      const maxPageSize = config.maxPageSize ?? 100
      return [
        [inlineCode('page'), '整数', '选填', '页码，从 1 开始，默认 1'],
        [inlineCode('pageSize'), '整数', '选填', `每页条数，默认 ${String(defaultPageSize)}，范围 1–${String(maxPageSize)}`],
        ...filterRows(config, ctx),
      ]
    }
    case 'UPDATE': {
      const rows: Row[] = [
        [inlineCode('ids'), '字符串或整数数组', '必填', '待更新记录主键 ID（列表返回的 `id` 字段），1–50 个，不能重复；任一不存在整体报错「记录不存在」'],
        [inlineCode('patch'), '对象', '必填', '待更新字段，非空对象'],
      ]
      for (const name of stringList(config.allowFields)) rows.push(fieldRow(name, 'patch 中的可更新字段'))
      return rows
    }
    case 'DELETE':
      return [[inlineCode('ids'), '字符串或整数数组', '必填', '待删除记录主键 ID（列表返回的 `id` 字段），1–50 个，不能重复；任一不存在整体报错「记录不存在」']]
    case 'AGGREGATE':
      return filterRows(config, ctx)
    default:
      return []
  }
}

function responseRows(
  endpoint: AppDataEndpoint,
  config: Record<string, unknown>,
): Row[] {
  switch (endpoint.op) {
    case 'INSERT_MANY':
      return [
        [inlineCode('insertedCount'), '整数', '—', '实际新增条数'],
        [inlineCode('ids'), '字符串数组', '—', '新增记录 ID，与新增条数对应'],
      ]
    case 'FIND':
      return [
        [inlineCode('list'), '对象数组', '—', `当前页记录，每项固定包含记录主键 \`id\`（字符串，更新/删除时传此值），其余仅包含返回字段：${stringList(config.select).join('、') || '全部字段'}`],
        [inlineCode('total'), '整数', '—', '符合条件的记录总数'],
        [inlineCode('page'), '整数', '—', '当前页码'],
        [inlineCode('pageSize'), '整数', '—', '本页实际每页条数'],
      ]
    case 'UPDATE':
      return [[inlineCode('updatedCount'), '整数', '—', '实际更新条数']]
    case 'DELETE':
      return [[inlineCode('deletedCount'), '整数', '—', '实际删除条数']]
    case 'AGGREGATE': {
      const metrics = Array.isArray(config.metrics) ? config.metrics.filter(isRecord) : []
      return metrics.map((metric) => [
        inlineCode(String(metric.alias ?? 'value')),
        metric.func === 'COUNT' ? '整数' : '数值',
        '—',
        metric.field ? `${String(metric.func)}(${String(metric.field)})` : String(metric.func ?? '统计值'),
      ])
    }
    default:
      return []
  }
}

function exampleData(
  endpoint: AppDataEndpoint,
  config: Record<string, unknown>,
  ctx?: TableContext,
): Record<string, unknown> {
  const fields = ctx?.fields
  switch (endpoint.op) {
    case 'INSERT_MANY': {
      const inputField = typeof config.inputField === 'string' && config.inputField ? config.inputField : 'rows'
      const row: Record<string, unknown> = {}
      for (const name of stringList(config.allowFields)) {
        const field = fields?.get(name)
        if (field?.required) row[name] = exampleValue(field)
      }
      return { [inputField]: [row] }
    }
    case 'FIND':
      return {
        page: 1,
        pageSize: typeof config.defaultPageSize === 'number' ? config.defaultPageSize : 20,
        ...requiredFiltersData(config, ctx),
      }
    case 'UPDATE': {
      const patch: Record<string, unknown> = {}
      const first = stringList(config.allowFields)[0]
      if (first) patch[first] = exampleValue(fields?.get(first))
      return { ids: ['123'], patch }
    }
    case 'DELETE':
      return { ids: ['123'] }
    case 'AGGREGATE':
      return requiredFiltersData(config, ctx)
    default:
      return {}
  }
}

function tableOf(rows: Row[]): string {
  return [
    '| 参数 | 类型 | 必填 | 说明 |',
    '| --- | --- | --- | --- |',
    ...rows.map((row) => `| ${row.map(cell).join(' | ')} |`),
  ].join('\n')
}

function unwrapPublishedConfig(
  endpoint: AppDataEndpoint,
  publishedConfigs?: Record<string, Record<string, unknown>>,
): Record<string, unknown> {
  const candidate = publishedConfigs?.[endpoint.endpointCode]
  if (isRecord(candidate) && isRecord(candidate.config)) return candidate.config
  if (isRecord(candidate)) return candidate
  return isRecord(endpoint.draftConfig) ? endpoint.draftConfig : {}
}

/** 根据已发布接口与数据表生成可直接交付前端/AI 的 Markdown 接口文档。 */
export function buildEndpointDocumentation(input: EndpointDocInput): string {
  const tablesByCode = new Map(input.tables.map((table) => [table.tableCode, table]))
  const published = input.endpoints.filter((endpoint) => endpoint.status === 'PUBLISHED')
  const unpublished = input.endpoints.filter((endpoint) => endpoint.status !== 'PUBLISHED')
  const lines: string[] = []

  lines.push(`# ${cell(input.appName)} 接口文档`)
  lines.push('')
  lines.push(`> 由 MileDock 一键生成，共 ${published.length} 个已发布接口（仅已发布接口可调用）。`)
  lines.push('')
  lines.push(`- 应用编码（appCode）：${inlineCode(input.centerCode)}`)
  lines.push('- 统一调用地址：`POST /clientApi/appData/invoke`')
  lines.push('- 请求头：`Content-Type: application/json`；本地开发还需携带登录令牌 `miledock-token`（不要把 Token 写进代码仓库）')
  lines.push('- 统一响应信封：`{ "code": 0, "msg": "...", "data": ... }`，业务结果在 `data` 中，`code !== 0` 时看 `msg`')
  lines.push(`- 接口调用总开关：${input.globalEnabled ? '已启用' : '未启用（调用会被拒绝，请先在 MileDock 一键发布并启用）'}`)
  lines.push('- 站内调用：在 MileDock 内打开的 HTML 已注入 `window.MileDock.invoke(endpointCode, data)`，不要带 Token 或写死 appCode')

  lines.push('')
  lines.push('## 接口目录')
  const groups = new Map<string, AppDataEndpoint[]>()
  for (const endpoint of published) {
    const items = groups.get(endpoint.tableCode) ?? []
    items.push(endpoint)
    groups.set(endpoint.tableCode, items)
  }
  if (!groups.size) {
    lines.push('')
    lines.push('暂无已发布接口。')
  }
  for (const [tableCode, endpoints] of groups) {
    const table = tablesByCode.get(tableCode)
    lines.push('')
    lines.push(`### ${cell(table?.name ?? tableCode)}（${inlineCode(tableCode)}）`)
    for (const endpoint of endpoints) {
      lines.push(`- ${cell(endpoint.name)}（${inlineCode(endpoint.endpointCode)}）· ${OP_LABELS[endpoint.op] ?? endpoint.op}`)
    }
  }

  for (const endpoint of published) {
    const table = tablesByCode.get(endpoint.tableCode)
    const ctx = tableContext(table)
    const config = unwrapPublishedConfig(endpoint, input.publishedConfigs)
    const data = exampleData(endpoint, config, ctx)
    lines.push('')
    lines.push(`## ${cell(endpoint.name)}`)
    lines.push('')
    lines.push(`- 接口标识：${inlineCode(endpoint.endpointCode)}`)
    lines.push(`- 操作类型：${OP_LABELS[endpoint.op] ?? endpoint.op}（${inlineCode(endpoint.op)}）`)
    lines.push(`- 所属数据表：${cell(table?.name ?? endpoint.tableCode)}（${inlineCode(endpoint.tableCode)}）`)
    if (endpoint.publishedVersion) lines.push(`- 发布版本：v${endpoint.publishedVersion}`)
    lines.push('')
    lines.push('### 请求参数（data）')
    lines.push('')
    lines.push(tableOf(requestRows(endpoint, config, ctx)))
    if (endpoint.op === 'FIND') {
      const returned = stringList(config.select)
        .map((name) => ctx?.fields.get(name))
        .filter((field): field is AppDataFieldDef => !!field)
      if (returned.length) {
        lines.push('')
        lines.push('返回列表每项的字段：')
        lines.push('')
        lines.push(tableOf(returned.map((field): Row => [
          inlineCode(field.name), fieldTypeLabel(field), '—', fieldConstraints(field),
        ])))
      }
    }
    lines.push('')
    lines.push('### 返回结果（data）')
    lines.push('')
    lines.push(tableOf(responseRows(endpoint, config)))
    lines.push('')
    lines.push('### 调用示例')
    lines.push('')
    lines.push('站内 HTML（沙箱已注入，无需 Token）：')
    lines.push('')
    lines.push('```ts')
    lines.push(`const result = await window.MileDock.invoke('${endpoint.endpointCode}', ${JSON.stringify(data)})`)
    lines.push("console.log('接口返回', result)")
    lines.push('```')
    lines.push('')
    lines.push('本地开发 HTML：')
    lines.push('')
    lines.push('```ts')
    lines.push("const token = localStorage.getItem('miledock.web.token')")
    lines.push("const response = await fetch('/clientApi/appData/invoke', {")
    lines.push("  method: 'POST',")
    lines.push(`  headers: { 'Content-Type': 'application/json', 'miledock-token': token },`)
    lines.push(`  body: JSON.stringify({ appCode: '${input.centerCode}', endpointCode: '${endpoint.endpointCode}', data: ${JSON.stringify(data)} }),`)
    lines.push('})')
    lines.push('const payload = await response.json()')
    lines.push("if (!response.ok || payload.code !== 0) throw new Error(payload.msg || '调用失败')")
    lines.push('const result = payload.data')
    lines.push('```')
  }

  const usedTables = [...new Set(published.map((endpoint) => endpoint.tableCode))]
    .map((code) => tablesByCode.get(code))
    .filter((table): table is AppDataTable => !!table)
  if (usedTables.length) {
    lines.push('')
    lines.push('## 附录：数据表字段')
    for (const table of usedTables) {
      lines.push('')
      lines.push(`### ${cell(table.name)}（${inlineCode(table.tableCode)}）`)
      lines.push('')
      lines.push(tableOf((table.schema.fields ?? []).map((field): Row => [
        inlineCode(field.name),
        fieldTypeLabel(field),
        field.required ? '必填' : '选填',
        fieldConstraints(field),
      ])))
    }
  }

  if (unpublished.length) {
    lines.push('')
    lines.push('## 未包含的接口（尚未发布或已禁用，不可调用）')
    lines.push('')
    for (const endpoint of unpublished) {
      lines.push(`- ${cell(endpoint.name)}（${inlineCode(endpoint.endpointCode)}）· ${endpoint.status === 'DISABLED' ? '已禁用' : '草稿'}`)
    }
  }

  return lines.join('\n') + '\n'
}
