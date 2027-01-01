import { request } from './auth'

export type DataFieldType = 'STRING' | 'INTEGER' | 'NUMBER' | 'BOOLEAN' | 'DATETIME'
export type IndexValueType = 'TEXT' | 'NUMBER' | 'BOOLEAN' | 'DATETIME'
export type EndpointOp = 'INSERT_MANY' | 'FIND' | 'UPDATE' | 'DELETE' | 'AGGREGATE'

export interface AppDataFieldDef {
  name: string
  type: DataFieldType
  required?: boolean
  label?: string
  defaultValue?: unknown
  min?: number
  max?: number
  minLength?: number
  maxLength?: number
  enumValues?: string[]
}

export interface AppDataIndexDef {
  code: string
  field: string
  type: IndexValueType
}

export interface AppDataTableSchema {
  tableCode: string
  name?: string
  fields: AppDataFieldDef[]
  indexes?: AppDataIndexDef[]
}

export interface AppDataTable {
  tableCode: string
  name: string
  schemaVersion: number
  status: number
  schema: AppDataTableSchema
  indexes: AppDataIndexDef[]
  testCount: number
  prodCount: number
  updateTime: string
}

export interface AppDataEndpoint {
  endpointCode: string
  name: string
  tableCode: string
  op: EndpointOp
  draftConfig: Record<string, unknown>
  publishedVersion: number | null
  status: 'DRAFT' | 'PUBLISHED' | 'DISABLED'
  updateTime: string
}

export interface AppDataEndpointVersion {
  version: number
  schemaVersion: number
  config: Record<string, unknown>
  publishBy: number | null
  publishTime: string
}

/** 接口调用总开关状态；publishedNow 为本次一键发布实际发布的接口数。 */
export interface AppDataEndpointsState {
  endpointsEnabled: boolean
  publishedCount: number
  draftCount: number
  disabledCount: number
  totalCount: number
  publishedNow: number
}

export interface AppDataTestResult {
  success: boolean
  result: unknown
  error: string | null
  elapsedMs: number
}

export interface AppDataPreview {
  list: {
    id: string
    data: Record<string, unknown>
    createTime: string
    updateTime: string
  }[]
  total: number
  page: number
  pageSize: number
}

export interface AppDataRecordAffect {
  affectedCount: number
}

export interface AppDataClearResult {
  clearedCount: number
}

/** AI 配置导入后可查看的数据表和接口草稿。 */
export interface AppDataBundleImportResult {
  tableCodes: string[]
  endpointCodes: string[]
}

export const appDataApi = {
  importBundle: (body: { centerCode: string; appName?: string; bundleJson: string }) =>
    request<AppDataBundleImportResult>({ path: '/appData/bundle/import', method: 'POST', body }),
  tableList: (centerCode: string) =>
    request<AppDataTable[]>({ path: '/appData/table/list', query: { centerCode } }),
  tableGet: (centerCode: string, tableCode: string) =>
    request<AppDataTable>({ path: '/appData/table/get', query: { centerCode, tableCode } }),
  importSchema: (body: {
    centerCode: string
    appName?: string
    schema: AppDataTableSchema
  }) => request<AppDataTable>({ path: '/appData/table/importSchema', method: 'POST', body }),
  clearTest: (body: { centerCode: string; tableCode: string }) =>
    request<AppDataClearResult>({ path: '/appData/table/clearTest', method: 'POST', body }),
  preview: (query: {
    centerCode: string
    tableCode: string
    env?: 'TEST' | 'PROD'
    page?: number
    pageSize?: number
  }) => request<AppDataPreview>({ path: '/appData/record/preview', query }),
  recordCreate: (body: {
    centerCode: string
    tableCode: string
    env?: 'TEST' | 'PROD'
    data: Record<string, unknown>
  }) => request<{ id: string }>({ path: '/appData/record/create', method: 'POST', body }),
  recordUpdate: (body: {
    centerCode: string
    tableCode: string
    env?: 'TEST' | 'PROD'
    id: string
    data: Record<string, unknown>
  }) => request<AppDataRecordAffect>({ path: '/appData/record/update', method: 'POST', body }),
  recordDelete: (body: {
    centerCode: string
    tableCode: string
    env?: 'TEST' | 'PROD'
    ids: string[]
  }) => request<AppDataRecordAffect>({ path: '/appData/record/delete', method: 'POST', body }),
  endpointList: (centerCode: string) =>
    request<AppDataEndpoint[]>({ path: '/appData/endpoint/list', query: { centerCode } }),
  endpointGet: (centerCode: string, endpointCode: string) =>
    request<AppDataEndpoint>({ path: '/appData/endpoint/get', query: { centerCode, endpointCode } }),
  endpointSave: (body: {
    centerCode: string
    appName?: string
    endpointCode: string
    name: string
    tableCode: string
    op: EndpointOp
    config: Record<string, unknown>
  }) => request<AppDataEndpoint>({ path: '/appData/endpoint/save', method: 'POST', body }),
  endpointTest: (body: { centerCode: string; endpointCode: string; data: Record<string, unknown> }) =>
    request<AppDataTestResult>({ path: '/appData/endpoint/test', method: 'POST', body }),
  endpointPublish: (body: { centerCode: string; endpointCode: string }) =>
    request<AppDataEndpoint>({ path: '/appData/endpoint/publish', method: 'POST', body }),
  endpointVersions: (centerCode: string, endpointCode: string) =>
    request<AppDataEndpointVersion[]>({
      path: '/appData/endpoint/versions',
      query: { centerCode, endpointCode },
    }),
  endpointRollback: (body: { centerCode: string; endpointCode: string; version: number }) =>
    request<AppDataEndpoint>({ path: '/appData/endpoint/rollback', method: 'POST', body }),
  endpointDisable: (body: { centerCode: string; endpointCode: string }) =>
    request<AppDataEndpoint>({ path: '/appData/endpoint/disable', method: 'POST', body }),
  endpointState: (centerCode: string) =>
    request<AppDataEndpointsState>({ path: '/appData/endpoint/state', query: { centerCode } }),
  endpointEnableAll: (body: { centerCode: string }) =>
    request<AppDataEndpointsState>({ path: '/appData/endpoint/enableAll', method: 'POST', body }),
  endpointToggleAll: (body: { centerCode: string; enabled: boolean }) =>
    request<AppDataEndpointsState>({ path: '/appData/endpoint/toggleAll', method: 'POST', body }),
  invoke: (body: { appCode: string; endpointCode: string; data: Record<string, unknown> }) =>
    request<unknown>({ path: '/appData/invoke', method: 'POST', body }),
}
