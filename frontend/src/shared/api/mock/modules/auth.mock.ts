import type { ChangePasswordRequest, LoginRequest, RegisterRequest, ResetPasswordRequest } from '@/modules/auth/api/auth.api'
import type { InternalAxiosRequestConfig } from 'axios'
import { registerMock, ok, mockFail } from '@/shared/api/mock/registry'
import { clearDeletedRecords } from './trash.mock'
import { mockDb, nextId } from '@/shared/api/mock/db'
import { mockExpireUserSession, mockLogin, mockLogout, mockCurrentUserId, requireMockUser } from '@/shared/api/mock/session'
import type { User } from '@/shared/types/entities'

function toUserVO(user: User) {
  return { id: user.id, username: user.username, nickname: user.nickname, createdAt: user.createdAt }
}

export function registerAuthMock(): void {
  const recoveryCodes = new Map<string, string>()
  registerMock('GET', '/auth/csrf', () => ok({ token: 'mock-csrf-token' }))

  registerMock('GET', '/auth/registration', () => ok({ enabled: true, inviteRequired: false }))
  registerMock('GET', '/trial/templates', () => ok({ enabled: false, templates: [] }))
  registerMock('POST', '/trial/session', (_p, _b, _q, cfg) => {
    throw mockFail(cfg, 403, 40301, '体验功能未开放')
  })

  registerMock('POST', '/auth/register', (_, body) => {
    const { username, password, nickname } = (body ?? {}) as Partial<RegisterRequest>
    if (!username || !password) {
      return { status: 400, body: { code: 40001, message: '参数校验失败', data: null } }
    }
    if (mockDb.users.some((u) => u.username === username)) {
      return { status: 409, body: { code: 40901, message: '用户名已被注册', data: null } }
    }
    const user: User = { id: nextId(), username, nickname: nickname || username, createdAt: new Date().toISOString() }
    mockDb.users.push(user)
    mockDb.userPasswords[username] = password
    return { status: 201, body: { code: 0, message: '注册成功', data: toUserVO(user) } }
  })

  registerMock('POST', '/auth/login', (_, body, _q, cfg) => {
    const { username, password } = (body ?? {}) as Partial<LoginRequest>
    if (!username || mockDb.userPasswords[username] !== password) {
      throw mockFail(cfg as unknown as InternalAxiosRequestConfig, 401, 40101, '用户名或密码错误')
    }
    mockLogin(mockDb.users.find((u) => u.username === username)!.id)
    const user = mockDb.users.find((u) => u.username === username)!
    return ok(toUserVO(user), 200)
  })

  registerMock('POST', '/auth/logout', () => {
    mockLogout()
    return ok(null)
  })

  registerMock('GET', '/auth/me', (_p, _b, _q, cfg) => {
    const id = requireMockUser(cfg as unknown as InternalAxiosRequestConfig)
    const user = mockDb.users.find((u) => u.id === id)
    return ok(user ? toUserVO(user) : null)
  })

  registerMock('PUT', '/auth/password', (_, body) => {
    const { oldPassword, newPassword } = (body ?? {}) as Partial<ChangePasswordRequest>
    const id = mockCurrentUserId()
    const user = mockDb.users.find((u) => u.id === id)
    if (!user || mockDb.userPasswords[user.username] !== oldPassword) {
      return { status: 400, body: { code: 40001, message: '原密码错误', data: null } }
    }
    mockDb.userPasswords[user.username] = newPassword!
    recoveryCodes.delete(user.id)
    mockLogout()
    return ok(null)
  })

  registerMock('POST', '/account/recovery-code', (_, body, _q, cfg) => {
    const id = requireMockUser(cfg)
    const { password } = (body ?? {}) as { password?: string }
    const user = mockDb.users.find(row => row.id === id)
    if (!user || !password || mockDb.userPasswords[user.username] !== password) {
      throw mockFail(cfg, 400, 40001, '无法生成恢复码，请核对当前密码')
    }
    const bytes = crypto.getRandomValues(new Uint8Array(32))
    const recoveryCode = btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/, '')
    recoveryCodes.set(id, recoveryCode)
    return ok({ recoveryCode })
  })

  registerMock('POST', '/auth/password/reset', (_, body, _q, cfg) => {
    const { username, recoveryCode, newPassword } = (body ?? {}) as Partial<ResetPasswordRequest>
    const user = mockDb.users.find(row => row.username.toLowerCase() === username?.toLowerCase())
    if (!user || !recoveryCode || !newPassword || recoveryCodes.get(user.id) !== recoveryCode) {
      throw mockFail(cfg, 400, 40001, '用户名或恢复码无效')
    }
    mockDb.userPasswords[user.username] = newPassword
    recoveryCodes.delete(user.id)
    mockExpireUserSession(user.id)
    return ok(null)
  })

  registerMock('PUT', '/account/nickname', (_, body, _q, cfg) => {
    const id = requireMockUser(cfg as InternalAxiosRequestConfig)
    const user = mockDb.users.find(row => row.id === id)
    const value = (body as { nickname?: unknown })?.nickname
    if (!user || typeof value !== 'string' || !value.trim() || value.length > 64) {
      return { status: 400, body: { code: 40001, message: '请输入 1 至 64 字的昵称', data: null } }
    }
    user.nickname = value.trim()
    return ok(toUserVO(user))
  })

  registerMock('DELETE', '/account', () => {
    const id = mockCurrentUserId()
    if (id) {
      clearDeletedRecords(id)
      recoveryCodes.delete(id)
    }
    mockDb.users = mockDb.users.filter((u) => u.id !== id)
    mockDb.diaries = mockDb.diaries.filter((d) => d.stageId !== 'stale')
    mockLogout()
    return ok(null)
  })
}