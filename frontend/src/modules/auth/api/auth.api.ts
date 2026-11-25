import { get, post, put, del } from '@/shared/api/http'
import type { User } from '@/shared/types/entities'

export interface RegisterPayload {
  username: string
  password: string
  nickname?: string
}

export interface LoginPayload {
  username: string
  password: string
}

export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

export const authApi = {
  csrf: () => get<{ token: string }>('/auth/csrf'),
  registrationStatus: () => get<{ enabled: boolean }>('/auth/registration', undefined, { quiet: true }),
  register: (payload: RegisterPayload) => post<User>('/auth/register', payload),
  login: (payload: LoginPayload) => post<User>('/auth/login', payload),
  logout: () => post<null>('/auth/logout'),
  me: () => get<User>('/auth/me'),
  changePassword: (payload: ChangePasswordPayload) => put<null>('/auth/password', payload),
  updateNickname: (nickname: string) => put<User>('/account/nickname', { nickname }),
  deleteAccount: () => del<null>('/account'),
}