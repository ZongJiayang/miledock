import { getToken } from './storage'

/**
 * 后端用户端和管理端客户端。所有接口返回统一信封 { code, msg, data }，code 为零表示成功。
 * 同域部署：BASE 留空，接口走相对路径 /clientApi、/adminApi，由同域 Nginx 反向代理到后端（10088），
 * 无需设置 VITE_API_BASE，也无跨域问题。仅开发环境无 Nginx 时，才通过 VITE_API_BASE 指定后端完整地址。
 */
interface ApiResponse<T> {
  code: number
  msg: string
  data: T
}

/** 业务错误同时保留 HTTP 状态码与后端业务码，便于界面按码区分处理。 */
export class ApiError extends Error {
  readonly code: number
  readonly status: number

  constructor(code: number, message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
  }
}

/** 未登录或登录失效时的业务码，调用方据此清理本地会话。 */
export const UNAUTHORIZED = 401

const BASE = (import.meta.env.VITE_API_BASE ?? '').replace(/\/+$/, '')

interface RequestOptions {
  scope?: 'clientApi' | 'adminApi'
  path: string
  method?: 'GET' | 'POST'
  body?: unknown
  query?: Record<string, string | number>
}

/** 拼接用户端或管理端接口地址，供音视频/图片等需要自行发起请求的场景复用。 */
export function apiUrl(
  scope: 'clientApi' | 'adminApi',
  path: string,
  query?: Record<string, string | number>,
): URL {
  const url = new URL(`${BASE}/${scope}${path}`, location.origin)
  for (const [key, value] of Object.entries(query ?? {})) url.searchParams.set(key, String(value))
  return url
}

export async function request<T>({
  scope = 'clientApi',
  path,
  method = 'GET',
  body,
  query,
}: RequestOptions): Promise<T> {
  const url = apiUrl(scope, path, query)
  const token = getToken()
  // 上传文件时由浏览器为 FormData 生成含分隔符的 Content-Type。
  const requestBody = body instanceof FormData ? body : JSON.stringify(body)
  const response = await fetch(url, {
    method,
    headers: {
      accept: '*/*',
      ...(typeof requestBody === 'string' ? { 'content-type': 'application/json' } : {}),
      ...(token ? { 'miledock-token': token } : {}),
    },
    body: requestBody,
  })
  // 非 2xx 时后端同样返回 JSON 信封，解析出业务码与提示；解析失败再退回 HTTP 状态码。
  const payload = (await response.json().catch(() => null)) as ApiResponse<T> | null
  if (!response.ok || !payload || payload.code !== 0) {
    throw new ApiError(
      payload?.code ?? response.status,
      payload?.msg || `请求失败（HTTP ${response.status}）`,
      response.status,
    )
  }
  return payload.data
}

// ---------- 认证中心 ----------

export interface LoginResult {
  token: string
  expiresIn: number
  refreshToken: string
  refreshExpiresIn: number
}

export interface UserInfo {
  accountId: number
  accountSubjectId: number
  subjectSource: string
  subjectScope: string
  subjectType: string
  subjectId: string
}

/** 登录用户名规则与统一登录请求的校验规则保持一致。 */
export const USERNAME_PATTERN = /^[a-zA-Z0-9_.-]{3,64}$/
export const PASSWORD_MAX = 128

export interface RegisterResult {
  userId: number
}

export const authApi = {
  register: (username: string, password: string, displayName?: string) =>
    request<RegisterResult>({
      method: 'POST',
      path: '/auth/register',
      body: { username, password, displayName },
    }),
  login: (username: string, password: string) =>
    request<LoginResult>({
      method: 'POST',
      path: '/auth/login',
      body: { username, password, policyCode: 'PASSWORD' },
    }),
  refresh: (refreshToken: string) =>
    request<LoginResult>({
      method: 'POST',
      path: '/auth/refresh',
      body: { refreshToken },
    }),
  logout: () => request<boolean>({ method: 'POST', path: '/auth/logout' }),
  userInfo: () => request<UserInfo>({ path: '/auth/getUserInfo' }),
}
