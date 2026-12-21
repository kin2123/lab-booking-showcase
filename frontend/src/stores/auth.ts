import { defineStore } from 'pinia'
import { authApi } from '@/api'
import type { UserInfo } from '@/types'

function readUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem('lab_user')
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('lab_token') || '',
    user: readUser(),
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    isAdmin: (state) => state.user?.role === 'admin',
    isTeacher: (state) => state.user?.role === 'teacher',
    displayName: (state) => state.user?.real_name || state.user?.username || '未登录',
    initials: (state) => (state.user?.real_name || state.user?.username || 'U').slice(0, 1),
  },
  actions: {
    setSession(token: string, user: UserInfo) {
      this.token = token
      this.user = user
      localStorage.setItem('lab_token', token)
      localStorage.setItem('lab_user', JSON.stringify(user))
    },
    updateToken(token: string) {
      this.token = token
      localStorage.setItem('lab_token', token)
    },
    async login(username: string, password: string) {
      const { data } = await authApi.login({ username, password })
      this.setSession(data.access_token, data.user)
      return data.user as UserInfo
    },
    async register(payload: Record<string, unknown>) {
      const { data } = await authApi.register(payload)
      this.setSession(data.access_token, data.user)
      return data.user as UserInfo
    },
    async fetchMe() {
      const { data } = await authApi.me()
      this.user = data
      localStorage.setItem('lab_user', JSON.stringify(data))
      return data
    },
    /** 仅清理本地会话，不请求后端（令牌已失效时使用，避免再次触发 401）。 */
    clearSession() {
      this.token = ''
      this.user = null
      localStorage.removeItem('lab_token')
      localStorage.removeItem('lab_user')
    },
    /**
     * 退出登录：先请后端作废旧令牌（失败也不阻塞用户退出），再清本地会话。
     */
    async logout() {
      try {
        if (this.token) {
          await authApi.logout()
        }
      } catch {
        // 网络异常或令牌已过期时忽略：本地清理照常进行。
      } finally {
        this.clearSession()
      }
    },
  },
})
