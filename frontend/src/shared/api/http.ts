import axios, { CanceledError, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { apiBaseUrl, mockApiEnabled } from './config'
import type { ApiResponse } from '@/shared/types/http'

declare module 'axios' {
  interface AxiosRequestConfig {
    mylifeGeneration?: number
    quiet?: boolean
  }
}

const http = axios.create({
  baseURL: apiBaseUrl,
  withCredentials: true,
  timeout: 20000,
})

let generation = 0
let session = new AbortController()
let csrfPending: Promise<string> | null = null
let requestUserId: string | undefined
let onUnauthorized: (reason: 'expired' | 'changed') => void = () => {}
const safeMethods = new Set(['get', 'head', 'options'])

export function cancelRequestsForPreviousSession() {
  generation++
  session.abort()
  session = new AbortController()
  csrfPending = null
}

export function setRequestUser(userId?: string) {
  requestUserId = userId
}

export function setUnauthorizedHandler(handler: typeof onUnauthorized) {
  onUnauthorized = handler
}

function readXsrfCookie() {
  const cookie = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/)?.[1]
  return cookie ? decodeURIComponent(cookie) : null
}

function ensureCsrfToken() {
  const cookie = readXsrfCookie()
  if (cookie) return Promise.resolve(cookie)
  if (csrfPending) return csrfPending
  const activeSession = session
  const pending = axios.get<ApiResponse<{ token: string }>>(`${http.defaults.baseURL}/auth/csrf`, {
    withCredentials: true, timeout: 15000, signal: activeSession.signal,
  }).then(({ data }) => {
    const token = data?.data?.token
    if (data?.code !== 0 || typeof token !== 'string' || !token.trim()) {
      throw new Error('安全令牌响应无效')
    }
    return token
  })
    .finally(() => { if (csrfPending === pending) csrfPending = null })
  csrfPending = pending
  return pending
}

http.interceptors.request.use(async (config) => {
  config.mylifeGeneration = generation
  // 浏览器 Cookie 跨标签共享；让服务端在业务处理前核对当前页面所属账号。
  if (requestUserId) config.headers.set('X-MyLife-User-Id', requestUserId)
  config.signal = config.signal ? AbortSignal.any([config.signal as AbortSignal, session.signal]) : session.signal
  if (!mockApiEnabled && !safeMethods.has((config.method ?? 'get').toLowerCase())) {
    try {
      const token = await ensureCsrfToken()
      config.headers.set('X-XSRF-TOKEN', token)
    } catch (error) {
      if (axios.isCancel(error)) throw error
      const serviceUnavailable = axios.isAxiosError(error) && (!error.response || error.response.status >= 500)
      rejectResponseFromPreviousSession(config)
      const message = serviceUnavailable ? '暂时无法连接服务，请稍后重试' : '安全验证未完成，请刷新页面后重试'
      if (!config.quiet) ElMessage.error(message)
      throw new ApiError(40302, message)
    }
  }
  return config
})

function rejectResponseFromPreviousSession(config?: AxiosRequestConfig) {
  if (config?.mylifeGeneration !== undefined && config.mylifeGeneration !== generation) {
    throw new CanceledError('会话已切换')
  }
}

http.interceptors.response.use(
  (response) => {
    rejectResponseFromPreviousSession(response.config)
    if (response.config.responseType === 'blob' && response.data instanceof Blob) return response.data as never
    const payload = response.data as ApiResponse<unknown> | null
    if (!payload || !Number.isInteger(payload.code) || (payload.code === 0 && !Object.hasOwn(payload, 'data'))) {
      throw invalidResponse(response.config)
    }
    if (payload.code === 0) return payload.data as never
    if (!response.config.quiet) ElMessage.error(payload.message || '操作失败')
    throw new ApiError(payload.code, payload.message)
  },
  async (error) => {
    if (axios.isCancel(error)) throw error
    if (error instanceof ApiError) throw error
    const config: AxiosRequestConfig | undefined = error?.config
    rejectResponseFromPreviousSession(config)
    const status: number | undefined = error?.response?.status
    let body = error?.response?.data
    if (body instanceof Blob && body.type.includes('json')) {
      try { body = JSON.parse(await body.text()) } catch { body = null }
      rejectResponseFromPreviousSession(config)
    }
    const message = body?.message || (status === 401 ? '登录已失效，请重新登录'
      : status === 403 ? '没有访问权限' : '请求失败，请稍后重试')
    const isMe = config?.url === '/auth/me'
    const isLogin = config?.url === '/auth/login'
    if (!config?.quiet && !isMe) ElMessage.error(message)
    if (status === 401 && !isMe && !isLogin) onUnauthorized('expired')
    if (status === 409 && body?.code === 40909) onUnauthorized('changed')
    throw new ApiError(body?.code ?? status ?? -1, message, status)
  },
)

export class ApiError extends Error {
  constructor(readonly code: number, message: string, readonly status?: number) {
    super(message)
  }
  get writeUncertain() {
    return this.code === -1 || (this.status !== undefined && this.status >= 500)
  }
}

// 网关可能返回 2xx HTML 或不完整的 JSON。无法据此判断写入结果，必须保留重试凭据。
function invalidResponse(config?: AxiosRequestConfig) {
  const message = '服务返回的结果不完整，请核对后重试。'
  if (!config?.quiet) ElMessage.error(message)
  return new ApiError(-1, message)
}

export async function postForId(url: string, data: unknown, config?: AxiosRequestConfig) {
  const result = await post<{ id: string }>(url, data, config)
  if (typeof result?.id !== 'string' || !/^[1-9]\d{0,18}$/.test(result.id)) throw invalidResponse(config)
  return result
}

export function get<T>(url: string, params?: object, config?: AxiosRequestConfig): Promise<T> {
  return http.get(url, { params, ...config }) as Promise<T>
}
export function post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return http.post(url, data, config) as Promise<T>
}
export function put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  return http.put(url, data, config) as Promise<T>
}
export function del<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  return http.delete(url, config) as Promise<T>
}

export default http
