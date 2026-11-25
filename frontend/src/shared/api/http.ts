import axios, { CanceledError, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResponse } from '@/shared/types/http'

declare module 'axios' {
  interface AxiosRequestConfig {
    mylifeGeneration?: number
    quiet?: boolean
  }
}

const useMock = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK === 'true'
const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api/v1',
  withCredentials: true,
  timeout: 20000,
})

let generation = 0
let session = new AbortController()
let csrfPending: Promise<string> | null = null
let onUnauthorized = () => {}
const safeMethods = new Set(['get', 'head', 'options'])

export function cancelRequestsForPreviousSession() {
  generation++
  session.abort()
  session = new AbortController()
  csrfPending = null
}

export function setUnauthorizedHandler(handler: () => void) {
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
  config.signal = config.signal ? AbortSignal.any([config.signal as AbortSignal, session.signal]) : session.signal
  if (!useMock && !safeMethods.has((config.method ?? 'get').toLowerCase())) {
    try {
      const token = await ensureCsrfToken()
      config.headers.set('X-XSRF-TOKEN', token)
    } catch (error) {
      if (axios.isCancel(error)) throw error
      const serviceUnavailable = axios.isAxiosError(error) && (!error.response || error.response.status >= 500)
      throw new ApiError(40302, serviceUnavailable
        ? '暂时无法连接服务，请稍后重试'
        : '安全验证未完成，请刷新页面后重试')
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
    const payload = response.data as ApiResponse<unknown>
    if (payload && typeof payload.code === 'number') {
      if (payload.code === 0) return payload.data as never
      if (!response.config.quiet) ElMessage.error(payload.message || '操作失败')
      throw new ApiError(payload.code, payload.message)
    }
    return response.data
  },
  async (error) => {
    if (axios.isCancel(error)) throw error
    if (error instanceof ApiError) {
      ElMessage.error(error.message)
      throw error
    }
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
    if (status === 401 && !isMe && !isLogin) onUnauthorized()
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
