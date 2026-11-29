import axios, { type AxiosError, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { clearAuth, getToken, setStoredUser, setToken } from './token'

export class ApiError extends Error {
  code: number
  traceId?: string
  constructor(code: number, message: string, traceId?: string) {
    super(message)
    this.code = code
    this.traceId = traceId
  }
}

export const http = axios.create({
  baseURL: '/api',
  withCredentials: true,
  timeout: 60000
})

let refreshPromise: Promise<string> | null = null

async function refreshToken(): Promise<string> {
  if (!refreshPromise) {
    refreshPromise = axios
      .post('/api/auth/refresh', null, { withCredentials: true })
      .then((res) => {
        const body = res.data
        if (body.code !== 0 || !body.data?.accessToken) {
          throw new Error(body.message || '登录已过期')
        }
        setToken(body.data.accessToken)
        if (body.data.user) setStoredUser(body.data.user)
        return body.data.accessToken as string
      })
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
}

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers = config.headers || {}
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

const rawTypes = ['arraybuffer', 'blob']

http.interceptors.response.use(
  (response: AxiosResponse) => {
    const config = response.config as AxiosRequestConfig
    if (config.responseType && rawTypes.includes(config.responseType)) {
      return response.data
    }
    if (response.data && typeof response.data === 'object' && 'code' in response.data) {
      const body = response.data
      if (body.code !== 0) {
        return Promise.reject(new ApiError(body.code, body.message || '请求失败', body.traceId))
      }
      return body.data
    }
    return response.data
  },
  async (error: AxiosError) => {
    const status = error.response?.status
    const config = error.config as (AxiosRequestConfig & { _retried?: boolean }) | undefined
    const body: any = error.response?.data
    const apiCode = body?.code ?? (status ? status * 100 : 50000)
    const message = body?.message || error.message || '网络错误'

    const isAuthPath = config?.url?.includes('/auth/login') || config?.url?.includes('/auth/refresh')
    if ((status === 401 || apiCode === 40100) && config && !config._retried && !isAuthPath) {
      config._retried = true
      try {
        const token = await refreshToken()
        config.headers = config.headers || {}
        config.headers.Authorization = `Bearer ${token}`
        return http.request(config)
      } catch {
        clearAuth()
        if (location.pathname !== '/login') {
          location.href = '/login'
        }
      }
    }
    return Promise.reject(new ApiError(apiCode, message, body?.traceId))
  }
)

export async function downloadFile(url: string, filename: string) {
  const blob = await http.get<Blob>(url, { responseType: 'blob' })
  const link = document.createElement('a')
  const objectUrl = URL.createObjectURL(blob)
  link.href = objectUrl
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(objectUrl), 1000)
}
