import { request } from './auth'

export interface AppFunction {
  functionCode: string
  name: string
  updateTime: string
  source?: string
}

export interface FunctionTestResult {
  success: boolean
  result: unknown
  error: string | null
  elapsedMs: number
}

export const appFunctionApi = {
  list: (centerCode: string) =>
    request<AppFunction[]>({ path: '/appFunction/list', query: { centerCode } }),
  get: (centerCode: string, functionCode: string) =>
    request<AppFunction>({ path: '/appFunction/get', query: { centerCode, functionCode } }),
  create: (body: { centerCode: string; appName: string; functionCode: string; name: string }) =>
    request<AppFunction>({ path: '/appFunction/create', method: 'POST', body }),
  save: (body: { centerCode: string; functionCode: string; source: string }) =>
    request<AppFunction>({ path: '/appFunction/save', method: 'POST', body }),
  test: (body: { centerCode: string; functionCode: string; event: Record<string, unknown> }) =>
    request<FunctionTestResult>({ path: '/appFunction/test', method: 'POST', body }),
}
