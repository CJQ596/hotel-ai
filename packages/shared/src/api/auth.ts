import { api } from './http'
import type { LoginResult } from '@/types'

export function login(phone: string, code: string) {
  return api.post<LoginResult>('/api/user/login', undefined, new URLSearchParams({ phone, code }))
}

export function logout() {
  return api.post<void>('/api/logout')
}
