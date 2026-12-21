import dayjs from 'dayjs'

export const ROLE_LABELS: Record<string, string> = {
  student: '学生',
  teacher: '教师',
  admin: '管理员',
}

export const BOOKING_STATUS: Record<string, { label: string; type: string; color: string }> = {
  pending: { label: '待审批', type: 'warning', color: '#f59e0b' },
  approved: { label: '已批准', type: 'primary', color: '#2563eb' },
  rejected: { label: '已驳回', type: 'danger', color: '#ef4444' },
  cancelled: { label: '已取消', type: 'info', color: '#94a3b8' },
  checked_in: { label: '使用中', type: 'success', color: '#10b981' },
  completed: { label: '已完成', type: 'success', color: '#0f766e' },
  expired: { label: '已过期', type: 'info', color: '#94a3b8' },
}

export const EQUIPMENT_STATUS: Record<string, { label: string; type: string; color: string }> = {
  available: { label: '可预约', type: 'success', color: '#10b981' },
  maintenance: { label: '维护中', type: 'warning', color: '#f59e0b' },
  disabled: { label: '已停用', type: 'info', color: '#94a3b8' },
}

export function bookingStatus(status: string) {
  return BOOKING_STATUS[status] || { label: status, type: 'info', color: '#94a3b8' }
}

export function equipmentStatus(status: string) {
  return EQUIPMENT_STATUS[status] || { label: status, type: 'info', color: '#94a3b8' }
}

export function formatDate(value?: string) {
  return value ? dayjs(value).format('YYYY-MM-DD') : '-'
}

export function formatDateTime(value?: string) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-'
}

export function formatTime(value?: string) {
  return value ? dayjs(value).format('HH:mm') : '-'
}

export function formatRange(start?: string, end?: string) {
  if (!start || !end) return '-'
  return `${dayjs(start).format('MM-DD HH:mm')} - ${dayjs(end).format('HH:mm')}`
}

export function formatNumber(value?: number) {
  return new Intl.NumberFormat('zh-CN').format(value || 0)
}

export function categoryIcon(name?: string) {
  if (!name) return 'Cpu'
  if (name.includes('计算机')) return 'Monitor'
  if (name.includes('网络')) return 'Connection'
  if (name.includes('机械')) return 'Tools'
  if (name.includes('增材')) return 'Printer'
  if (name.includes('光学')) return 'Camera'
  if (name.includes('分析')) return 'DataAnalysis'
  if (name.includes('生物')) return 'FirstAidKit'
  if (name.includes('测量')) return 'ScaleToOriginal'
  if (name.includes('通用')) return 'Box'
  return 'Cpu'
}

export function categoryGradient(name?: string) {
  if (!name) return 'linear-gradient(135deg,#2563eb,#38bdf8)'
  if (name.includes('计算机')) return 'linear-gradient(135deg,#1d4ed8,#60a5fa)'
  if (name.includes('网络')) return 'linear-gradient(135deg,#0f766e,#2dd4bf)'
  if (name.includes('机械')) return 'linear-gradient(135deg,#b45309,#f59e0b)'
  if (name.includes('增材')) return 'linear-gradient(135deg,#be185d,#f472b6)'
  if (name.includes('光学')) return 'linear-gradient(135deg,#7c3aed,#a78bfa)'
  if (name.includes('分析')) return 'linear-gradient(135deg,#0891b2,#22d3ee)'
  if (name.includes('生物')) return 'linear-gradient(135deg,#059669,#34d399)'
  if (name.includes('测量')) return 'linear-gradient(135deg,#d97706,#fbbf24)'
  return 'linear-gradient(135deg,#475569,#94a3b8)'
}

export function relativeTime(value?: string) {
  if (!value) return ''
  const diff = dayjs().diff(dayjs(value), 'minute')
  if (diff < 1) return '刚刚'
  if (diff < 60) return `${diff} 分钟前`
  if (diff < 1440) return `${Math.floor(diff / 60)} 小时前`
  return `${Math.floor(diff / 1440)} 天前`
}
