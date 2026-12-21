import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({
  baseURL: '/api',
  timeout: 180000,
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('lab_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    const detail = error.response?.data?.detail
    const silent = error.config?.headers?.['X-Silent'] === 'true'
    if (status === 401) {
      localStorage.removeItem('lab_token')
      localStorage.removeItem('lab_user')
      if (!location.pathname.startsWith('/login')) {
        location.href = '/login'
      }
    }
    if (!silent) {
      const message =
        typeof detail === 'string'
          ? detail
          : Array.isArray(detail) && detail.length
            ? detail.map((item) => item?.msg).filter(Boolean).join('；')
            : '请求失败，请稍后重试'
      ElMessage.error(message || '请求失败，请稍后重试')
    }
    return Promise.reject(error)
  },
)

export default http
