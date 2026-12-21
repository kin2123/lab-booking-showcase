import http from './http'
import type {
  Booking,
  Category,
  ChatAnswer,
  ChatSession,
  Citation,
  Equipment,
  KbDocument,
  Lab,
  NotificationItem,
  UserInfo,
  WaitlistItem,
} from '@/types'

export const authApi = {
  login: (data: { username: string; password: string }) => http.post('/auth/login', data),
  register: (data: Record<string, unknown>) => http.post('/auth/register', data),
  me: () => http.get<UserInfo>('/auth/me'),
  updateProfile: (data: Record<string, unknown>) => http.put('/auth/me', data),
  changePassword: (data: { old_password: string; new_password: string }) =>
    http.post('/auth/change-password', data),
  /** 让后端把当前令牌作废（tokenVersion 自增），避免退出后令牌仍可用满 24 小时。 */
  logout: () => http.post('/auth/logout', null, { headers: { 'X-Silent': '1' } }),
}

export const userApi = {
  list: (params: Record<string, unknown>) => http.get('/users', { params }),
  create: (data: Record<string, unknown>) => http.post('/users', data),
  setStatus: (id: number, status: string) => http.patch(`/users/${id}/status`, null, { params: { status } }),
  setRole: (id: number, role: string) => http.patch(`/users/${id}/role`, null, { params: { role } }),
  resetPassword: (id: number, new_password: string) =>
    http.post(`/users/${id}/reset-password`, { new_password }),
}

export const labApi = {
  list: () => http.get<Lab[]>('/labs'),
  create: (data: Record<string, unknown>) => http.post('/labs', data),
  update: (id: number, data: Record<string, unknown>) => http.put(`/labs/${id}`, data),
  remove: (id: number) => http.delete(`/labs/${id}`),
}

export const categoryApi = {
  list: () => http.get<Category[]>('/categories'),
  create: (data: Record<string, unknown>) => http.post('/categories', data),
  update: (id: number, data: Record<string, unknown>) => http.put(`/categories/${id}`, data),
  remove: (id: number) => http.delete(`/categories/${id}`),
}

export const equipmentApi = {
  list: (params: Record<string, unknown>) => http.get('/equipment', { params }),
  get: (id: number) => http.get<Equipment>(`/equipment/${id}`),
  create: (data: Record<string, unknown>) => http.post('/equipment', data),
  update: (id: number, data: Record<string, unknown>) => http.put(`/equipment/${id}`, data),
  setStatus: (id: number, status: string) => http.patch(`/equipment/${id}/status`, null, { params: { status } }),
  remove: (id: number) => http.delete(`/equipment/${id}`),
  availability: (id: number, day: string) => http.get(`/equipment/${id}/availability`, { params: { date: day } }),
  maintenance: (id: number) => http.get(`/equipment/${id}/maintenance`),
  addMaintenance: (id: number, data: Record<string, unknown>) => http.post(`/equipment/${id}/maintenance`, data),
}

export const bookingApi = {
  create: (data: Record<string, unknown>) => http.post<Booking>('/bookings', data),
  my: (params: Record<string, unknown>) => http.get('/bookings/my', { params }),
  list: (params: Record<string, unknown>) => http.get('/bookings', { params }),
  pendingCount: () => http.get('/bookings/pending-count'),
  upcoming: () => http.get<Booking[]>('/bookings/upcoming'),
  calendar: (month: string) => http.get<Booking[]>('/bookings/calendar', { params: { month } }),
  approve: (id: number, remark?: string) => http.post(`/bookings/${id}/approve`, { remark }),
  reject: (id: number, reason: string) => http.post(`/bookings/${id}/reject`, { reason }),
  cancel: (id: number) => http.post(`/bookings/${id}/cancel`),
  checkin: (id: number) => http.post(`/bookings/${id}/checkin`),
  checkout: (id: number) => http.post(`/bookings/${id}/checkout`),
}

export const waitlistApi = {
  create: (data: Record<string, unknown>) => http.post<WaitlistItem>('/waitlist', data),
  my: () => http.get<WaitlistItem[]>('/waitlist/my'),
  cancel: (id: number) => http.delete(`/waitlist/${id}`),
}

export const notificationApi = {
  list: (unreadOnly = false) => http.get<NotificationItem[]>('/notifications', { params: { unread_only: unreadOnly } }),
  unreadCount: () => http.get('/notifications/unread-count'),
  read: (id: number) => http.post(`/notifications/${id}/read`),
  readAll: () => http.post('/notifications/read-all'),
}

export const statsApi = {
  overview: () => http.get('/stats/overview'),
  trend: (days = 14) => http.get('/stats/booking-trend', { params: { days } }),
  usage: () => http.get('/stats/equipment-usage'),
  status: () => http.get('/stats/status-distribution'),
  category: () => http.get('/stats/category-distribution'),
  recent: () => http.get('/stats/recent-bookings'),
}

export const knowledgeApi = {
  list: () => http.get<KbDocument[]>('/knowledge/documents'),
  get: (id: number) => http.get<KbDocument>(`/knowledge/documents/${id}`),
  uploadFile: (data: FormData) =>
    http.post('/knowledge/documents', data, { headers: { 'Content-Type': 'multipart/form-data' } }),
  uploadText: (data: Record<string, unknown>) => http.post('/knowledge/documents/text', data),
  reindex: (id: number) => http.post(`/knowledge/documents/${id}/reindex`),
  update: (id: number, data: Record<string, unknown>) => http.put(`/knowledge/documents/${id}`, data),
  chunk: (id: number) => http.get(`/knowledge/chunks/${id}`),
  remove: (id: number) => http.delete(`/knowledge/documents/${id}`),
  search: (q: string, topK = 6, mode = 'hybrid') => http.get('/knowledge/search', { params: { q, top_k: topK, mode } }),
  stats: () => http.get('/knowledge/stats'),
}

export interface ChatStreamHandlers {
  onMeta?: (meta: { session_id: number; citations: Citation[] }) => void
  onDelta?: (content: string) => void
  onDone?: (answer: ChatAnswer) => void
}

async function streamChat(
  question: string,
  sessionId: number | null | undefined,
  topK: number,
  handlers: ChatStreamHandlers,
  signal?: AbortSignal,
) {
  const token = localStorage.getItem('lab_token')
  const response = await fetch('/api/chat/ask/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ question, session_id: sessionId ?? null, top_k: topK }),
    signal,
  })
  if (response.status === 401) {
    localStorage.removeItem('lab_token')
    localStorage.removeItem('lab_user')
    if (!location.pathname.startsWith('/login')) location.href = '/login'
    throw new Error('登录已过期，请重新登录')
  }
  if (!response.ok || !response.body) {
    let message = '请求失败，请稍后重试'
    try {
      const data = await response.json()
      if (typeof data?.detail === 'string') message = data.detail
    } catch {
      // ignore malformed error body
    }
    throw new Error(message)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let finished = false

  const handleBlock = (block: string) => {
    const data = block
      .split(/\r?\n/)
      .filter((line) => line.startsWith('data:'))
      .map((line) => line.slice(5).trim())
      .join('\n')
    if (!data) return
    const payload = JSON.parse(data)
    if (payload.type === 'meta') {
      handlers.onMeta?.(payload)
    } else if (payload.type === 'delta') {
      handlers.onDelta?.(payload.content || '')
    } else if (payload.type === 'done') {
      finished = true
      handlers.onDone?.(payload)
    } else if (payload.type === 'error') {
      throw new Error(payload.message || '回答生成失败，请稍后重试')
    }
  }

  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      let match = buffer.match(/\r?\n\r?\n/)
      while (match && match.index !== undefined) {
        handleBlock(buffer.slice(0, match.index))
        buffer = buffer.slice(match.index + match[0].length)
        match = buffer.match(/\r?\n\r?\n/)
      }
    }
    buffer += decoder.decode()
    if (buffer.trim()) handleBlock(buffer)
    if (!finished) throw new Error('连接中断，请重试')
  } finally {
    reader.releaseLock()
  }
}

export const chatApi = {
  suggestions: () => http.get('/chat/suggestions'),
  sessions: () => http.get<ChatSession[]>('/chat/sessions'),
  session: (id: number) => http.get(`/chat/sessions/${id}`),
  deleteSession: (id: number) => http.delete(`/chat/sessions/${id}`),
  ask: (question: string, sessionId?: number | null, topK = 6) =>
    http.post<ChatAnswer>('/chat/ask', { question, session_id: sessionId, top_k: topK }),
  stream: streamChat,
}
