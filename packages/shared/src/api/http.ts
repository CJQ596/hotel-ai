import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import type { ApiResponse, LoginResult } from '@/types'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/gateway',
  timeout: 15000
})

export class ApiError extends Error {
  constructor(public code: number, message: string) {
    super(message)
  }
}

let refreshing: Promise<void> | undefined

async function rotate() {
  const auth = useAuthStore()
  const refreshToken = auth.refreshToken
  const { data } = await http.post<ApiResponse<LoginResult>>(
    '/api/token/refresh', new URLSearchParams({ refreshToken })
  )
  if (auth.refreshToken !== refreshToken) throw new Error('会话已切换')
  if (data.code !== 200) throw new ApiError(401, '请重新登录')
  auth.setLogin(data.data)
}

async function send<T>(config: AxiosRequestConfig, retry = true): Promise<T> {
  const auth = useAuthStore()
  const token = auth.token
  const userId = auth.user?.id
  const { data } = await http.request<ApiResponse<T>>({
    ...config, headers: token ? { Authorization: 'Bearer ' + token } : {}
  })
  if (data.code === 200) return data.data
  if (data.code === 40101 && retry && auth.refreshToken && auth.user?.id === userId) {
    if (auth.token === token) {
      refreshing ??= rotate().finally(() => { refreshing = undefined })
      await refreshing
    }
    return send<T>(config, false)
  }
  throw new ApiError(data.code, data.message || '请求失败')
}

async function request<T>(config: AxiosRequestConfig): Promise<T> {
  try {
    return await send<T>(config)
  } catch (error) {
    if (error instanceof ApiError && [401, 40101].includes(error.code)) {
      useAuthStore().clear()
      if (location.pathname !== '/login') {
        location.assign('/login?redirect=' + encodeURIComponent(location.pathname + location.search))
      }
    }
    ElMessage.error(error instanceof ApiError ? error.message : '暂时无法连接服务，请稍后重试')
    throw error
  }
}

export const api = {
  get: <T>(url: string, params?: Record<string, unknown>) => request<T>({ url, params }),
  post: <T>(url: string, params?: Record<string, unknown>, data?: unknown) =>
    request<T>({ method: 'POST', url, params, data }),
  put: <T>(url: string, data: unknown) => request<T>({ method: 'PUT', url, data }),
  delete: <T>(url: string, params?: Record<string, unknown>) =>
    request<T>({ method: 'DELETE', url, params })
}
