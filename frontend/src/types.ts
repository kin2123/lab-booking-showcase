export interface UserInfo {
  id: number
  username: string
  real_name: string
  role: 'student' | 'teacher' | 'admin'
  student_no?: string
  phone?: string
  email?: string
  avatar?: string
  status: string
  created_at?: string
}

export interface Lab {
  id: number
  name: string
  code: string
  building: string
  room: string
  capacity: number
  open_time: string
  close_time: string
  description?: string
  status: string
  equipment_count: number
}

export interface Category {
  id: number
  name: string
  description?: string
  sort_order: number
  equipment_count: number
}

export interface Equipment {
  id: number
  code: string
  name: string
  category_id: number
  category_name: string
  lab_id: number
  lab_name: string
  lab_room: string
  brand?: string
  model?: string
  description?: string
  specs?: string
  image_url?: string
  status: 'available' | 'maintenance' | 'disabled'
  max_hours: number
  advance_days: number
  requires_approval: boolean
  custodian?: string
  purchase_date?: string
  booking_count: number
}

export interface Booking {
  id: number
  booking_no: string
  user_id: number
  user_name: string
  user_role: string
  equipment_id: number
  equipment_name: string
  equipment_code: string
  lab_id: number
  lab_name: string
  start_time: string
  end_time: string
  purpose: string
  attendees: number
  status: 'pending' | 'approved' | 'rejected' | 'cancelled' | 'checked_in' | 'completed' | 'expired'
  approver_name?: string
  approved_at?: string
  approve_remark?: string
  reject_reason?: string
  checkin_at?: string
  checkout_at?: string
  created_at?: string
}

export interface NotificationItem {
  id: number
  title: string
  content: string
  notify_type: string
  related_id?: number
  is_read: boolean
  created_at: string
}

export interface WaitlistItem {
  id: number
  user_id: number
  user_name: string
  equipment_id: number
  equipment_name: string
  equipment_code: string
  lab_id: number
  lab_name: string
  start_time: string
  end_time: string
  purpose: string
  attendees: number
  status: 'waiting' | 'converted' | 'cancelled' | 'expired'
  promoted_booking_id?: number
  promoted_booking_no?: string
  notified_at?: string
  created_at?: string
}

export interface KbDocument {
  id: number
  title: string
  category: string
  file_name?: string
  file_type: string
  status: string
  chunk_count: number
  char_count: number
  content?: string
  uploader_name: string
  created_at?: string
  updated_at?: string
  chunks?: KbChunk[]
}

export interface KbChunk {
  id: number
  chunk_index: number
  section: string
  content: string
  tokens: number
}

export interface Citation {
  index: number
  chunk_id?: number
  document_id: number
  document_title: string
  section: string
  content: string
  score: number
}

export interface ChatAnswer {
  session_id: number
  answer: string
  citations: Citation[]
  latency_ms: number
  mode: string
  model: string
}

export interface ChatSession {
  id: number
  title: string
  created_at?: string
  updated_at?: string
  message_count: number
}

export interface ChatMessage {
  id: number
  role: 'user' | 'assistant'
  content: string
  citations?: string
  latency_ms?: number
  model?: string
  created_at?: string
}
