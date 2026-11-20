import axios from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResponse } from '@/types'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  timeout: 15000
})

function clearAuthStorage() {
  localStorage.removeItem('accessToken')
  localStorage.removeItem('refreshToken')
  localStorage.removeItem('user')
}

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('accessToken')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResponse<unknown>
    if (body && typeof body === 'object' && typeof body.code === 'number') {
      if (body.code === 200) {
        return body.data as never
      }
      if (body.code === 401 || body.code === 40101) {
        clearAuthStorage()
        if (!location.pathname.startsWith('/login')) {
          const redirect = encodeURIComponent(location.pathname + location.search)
          location.assign(`/login?redirect=${redirect}`)
        }
        ElMessage.error(body.message || '登录已失效，请重新登录')
        return Promise.reject(new Error(body.message))
      }
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message))
    }
    return response.data
  },
  (error) => {
    const message =
      error?.response?.data?.message || error?.message || '网络异常，请检查后端是否启动'
    ElMessage.error(message)
    return Promise.reject(error)
  }
)

export const api = {
  get: <T>(url: string, params?: Record<string, unknown>) =>
    http.get(url, { params }) as unknown as Promise<T>,
  post: <T>(url: string, params?: Record<string, unknown>, data?: unknown) =>
    http.post(url, data, { params }) as unknown as Promise<T>,
  delete: <T>(url: string, params?: Record<string, unknown>) =>
    http.delete(url, { params }) as unknown as Promise<T>
}
