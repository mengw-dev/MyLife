/**
 * Mock 会话：所有模拟接口共享的登录态（与 Cookie 无关，纯内存）。
 */
import type { InternalAxiosRequestConfig } from 'axios'
import { mockFail, mockUnauthorized } from './registry'
import { selectMockRecords } from './db'

let currentUserId: string | null = null

export function mockLogin(userId: string): void {
  currentUserId = userId
  selectMockRecords(userId)
}

export function mockLogout(): void {
  currentUserId = null
  selectMockRecords(null)
}

export function mockExpireUserSession(userId: string): void {
  if (currentUserId === userId) mockLogout()
}

/** 要求已登录，否则抛出 401 错误 */
export function requireMockUser(config: InternalAxiosRequestConfig): string {
  if (!currentUserId) {
    throw mockUnauthorized(config)
  }
  const expected = config.headers.get('X-MyLife-User-Id')
  if (expected && expected !== currentUserId) {
    throw mockFail(config, 409, 40909, '登录账号已变化，请重新打开页面')
  }
  return currentUserId
}
