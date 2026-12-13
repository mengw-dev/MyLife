import { get, post, put, del } from '@/shared/api/http'
import type { User } from '@/shared/types/entities'

export interface RegisterRequest {
  username: string
  password: string
  nickname?: string
  inviteCode?: string
}

export interface LoginRequest {
  username: string
  password: string
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}

export interface ResetPasswordRequest {
  username: string
  recoveryCode: string
  newPassword: string
}

export interface TrialTemplates {
  enabled: boolean
  templates: { key: string; name: string }[]
}

export interface DeviceSession {
  key: string
  lastActiveAt: string
  current: boolean
}

export const authApi = {
  csrf: () => get<{ token: string }>('/auth/csrf'),
  registrationStatus: () => get<{ enabled: boolean; inviteRequired: boolean }>('/auth/registration', undefined, { quiet: true }),
  register: (payload: RegisterRequest) => post<User>('/auth/register', payload),
  login: (payload: LoginRequest) => post<User>('/auth/login', payload),
  trialTemplates: () => get<TrialTemplates>('/trial/templates', undefined, { quiet: true }),
  startTrial: (templateKey?: string) => post<User>('/trial/session', { templateKey }),
  logout: () => post<null>('/auth/logout'),
  me: () => get<User>('/auth/me'),
  listDeviceSessions: () => get<DeviceSession[]>('/auth/sessions', undefined, { quiet: true }),
  revokeDeviceSession: (key: string) => del<null>('/auth/sessions/' + encodeURIComponent(key), { quiet: true }),
  changePassword: (payload: ChangePasswordRequest) => put<null>('/auth/password', payload),
  issueRecoveryCode: (password: string) => post<{ recoveryCode: string }>('/account/recovery-code', { password }),
  resetPassword: (payload: ResetPasswordRequest) => post<null>('/auth/password/reset', payload),
  updateNickname: (nickname: string) => put<User>('/account/nickname', { nickname }),
  deleteAccount: (password: string) => del<null>('/account', { data: { password } }),
}
