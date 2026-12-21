<template>
  <div class="layout">
    <aside class="sidebar" :class="{ collapsed }">
      <div class="logo" @click="router.push('/dashboard')">
        <div class="logo-mark"><el-icon><DataAnalysis /></el-icon></div>
        <div v-show="!collapsed" class="logo-text">
          <strong>智约实验室</strong>
          <span>LAB SHARING · RAG</span>
        </div>
      </div>

      <div v-show="!collapsed" class="menu-caption">工作空间</div>
      <el-menu
        :default-active="activePath"
        :collapse="collapsed"
        :collapse-transition="false"
        router
        class="side-menu"
      >
        <el-menu-item v-for="item in mainMenus" :key="item.path" :index="item.path">
          <el-icon><component :is="item.icon" /></el-icon>
          <template #title>{{ item.title }}</template>
        </el-menu-item>
      </el-menu>

      <template v-if="auth.isAdmin">
        <div v-show="!collapsed" class="menu-caption">管理控制台</div>
        <el-menu
          :default-active="activePath"
          :collapse="collapsed"
          :collapse-transition="false"
          router
          class="side-menu"
        >
          <el-menu-item v-for="item in adminMenus" :key="item.path" :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <template #title>
              <span class="menu-title">{{ item.title }}</span>
              <span v-if="item.path === '/approvals' && approval.pendingCount" class="menu-badge">{{ approval.pendingCount }}</span>
            </template>
          </el-menu-item>
        </el-menu>
      </template>

      <div class="sidebar-bottom">
        <div v-show="!collapsed" class="version">LabLink v1.0 · 2027</div>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" @click="collapsed = !collapsed">
            <el-icon><Fold v-if="!collapsed" /><Expand v-else /></el-icon>
          </button>
          <div class="crumb">
            <span>实验室共享平台</span>
            <el-icon><ArrowRight /></el-icon>
            <strong>{{ currentTitle }}</strong>
          </div>
        </div>
        <div class="topbar-right">
          <div class="today">{{ today }}</div>
          <el-popover placement="bottom-end" :width="370" trigger="click" @show="loadNotifications">
            <template #reference>
              <button class="icon-btn bell">
                <el-badge :value="unreadCount" :hidden="!unreadCount" :max="99">
                  <el-icon><Bell /></el-icon>
                </el-badge>
              </button>
            </template>
            <div class="notice-panel">
              <div class="notice-head">
                <strong>通知中心</strong>
                <el-button text size="small" @click="readAll">全部已读</el-button>
              </div>
              <div v-if="notifications.length" class="notice-list">
                <div
                  v-for="item in notifications"
                  :key="item.id"
                  class="notice-item"
                  :class="{ unread: !item.is_read }"
                  @click="openNotification(item)"
                >
                  <span class="notice-dot"></span>
                  <div class="notice-body">
                    <div class="notice-title">{{ item.title }}</div>
                    <div class="notice-text">{{ item.content }}</div>
                    <div class="notice-time">{{ relativeTime(item.created_at) }}</div>
                  </div>
                </div>
              </div>
              <div v-else class="notice-empty">暂无通知</div>
            </div>
          </el-popover>

          <el-dropdown trigger="click" @command="handleCommand">
            <div class="user-chip">
              <div class="avatar">{{ auth.initials }}</div>
              <div class="user-meta">
                <strong>{{ auth.displayName }}</strong>
                <span>{{ roleLabel }}</span>
              </div>
              <el-icon class="chev"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile"><el-icon><User /></el-icon>个人资料</el-dropdown-item>
                <el-dropdown-item command="password"><el-icon><Lock /></el-icon>修改密码</el-dropdown-item>
                <el-dropdown-item divided command="logout"><el-icon><SwitchButton /></el-icon>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="content">
        <router-view />
      </main>
    </div>

    <el-dialog v-model="profileVisible" title="个人资料" width="460px">
      <el-form :model="profileForm" label-position="top">
        <el-form-item label="真实姓名"><el-input v-model="profileForm.real_name" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="profileForm.phone" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="profileForm.email" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="profileVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveProfile">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="passwordVisible" title="修改密码" width="420px">
      <el-form :model="passwordForm" label-position="top">
        <el-form-item label="原密码"><el-input v-model="passwordForm.old_password" type="password" show-password /></el-form-item>
        <el-form-item label="新密码"><el-input v-model="passwordForm.new_password" type="password" show-password /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" @click="changePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { ElMessage, ElMessageBox } from 'element-plus'
import { authApi, notificationApi } from '@/api'
import { useApprovalStore } from '@/stores/approval'
import { useAuthStore } from '@/stores/auth'
import { relativeTime, ROLE_LABELS } from '@/utils/format'
import type { NotificationItem } from '@/types'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const approval = useApprovalStore()
const collapsed = ref(false)
const notifications = ref<NotificationItem[]>([])
const unreadCount = ref(0)
const profileVisible = ref(false)
const passwordVisible = ref(false)
const saving = ref(false)
const profileForm = reactive({ real_name: '', phone: '', email: '' })
const passwordForm = reactive({ old_password: '', new_password: '' })

const mainMenus = [
  { path: '/dashboard', title: '工作台', icon: 'Odometer' },
  { path: '/equipment', title: '设备共享', icon: 'Cpu' },
  { path: '/bookings', title: '我的预约', icon: 'Tickets' },
  { path: '/calendar', title: '预约日历', icon: 'Calendar' },
  { path: '/assistant', title: '智能问答', icon: 'ChatDotRound' },
  { path: '/statistics', title: '统计分析', icon: 'TrendCharts' },
]

const adminMenus = [
  { path: '/approvals', title: '预约审批', icon: 'Checked' },
  { path: '/equipment-admin', title: '设备管理', icon: 'Setting' },
  { path: '/base-data', title: '实验室与分类', icon: 'OfficeBuilding' },
  { path: '/knowledge', title: '知识库管理', icon: 'Collection' },
  { path: '/users', title: '用户管理', icon: 'User' },
]

const activePath = computed(() => {
  if (route.path.startsWith('/equipment/')) return '/equipment'
  return route.path
})
const currentTitle = computed(() => (route.meta.title as string) || '工作台')
const roleLabel = computed(() => ROLE_LABELS[auth.user?.role || 'student'] || '用户')
const today = dayjs().format('YYYY年MM月DD日 dddd')

async function loadNotifications() {
  const [list, count] = await Promise.all([
    notificationApi.list(false),
    notificationApi.unreadCount(),
  ])
  notifications.value = list.data
  unreadCount.value = count.data.count
}

async function loadPending() {
  if (!auth.isAdmin) return
  await approval.refresh()
}

async function openNotification(item: NotificationItem) {
  if (!item.is_read) {
    await notificationApi.read(item.id)
    item.is_read = true
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }
  if (item.notify_type === 'approval' && auth.isAdmin) router.push('/approvals')
  else if (item.notify_type === 'booking' || item.notify_type === 'waitlist') router.push('/bookings')
}

async function readAll() {
  await notificationApi.readAll()
  notifications.value.forEach((item) => (item.is_read = true))
  unreadCount.value = 0
}

function handleCommand(command: string) {
  if (command === 'profile') {
    profileForm.real_name = auth.user?.real_name || ''
    profileForm.phone = auth.user?.phone || ''
    profileForm.email = auth.user?.email || ''
    profileVisible.value = true
  } else if (command === 'password') {
    passwordForm.old_password = ''
    passwordForm.new_password = ''
    passwordVisible.value = true
  } else if (command === 'logout') {
    ElMessageBox.confirm('确定要退出当前账号吗？', '退出登录', { type: 'warning' }).then(async () => {
      await auth.logout()
      router.replace('/login')
    })
  }
}

async function saveProfile() {
  saving.value = true
  try {
    const { data } = await authApi.updateProfile(profileForm)
    auth.user = data
    localStorage.setItem('lab_user', JSON.stringify(data))
    ElMessage.success('资料已更新')
    profileVisible.value = false
  } finally {
    saving.value = false
  }
}

async function changePassword() {
  if (passwordForm.new_password.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  const { data } = await authApi.changePassword(passwordForm)
  if (data.access_token) auth.updateToken(data.access_token)
  ElMessage.success('密码修改成功')
  passwordVisible.value = false
}

onMounted(() => {
  loadNotifications()
  loadPending()
})
</script>

<style scoped>
.layout {
  display: flex;
  min-height: 100vh;
  background: var(--bg);
}

.sidebar {
  width: 248px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  padding: 22px 14px 18px;
  color: #cbd5e1;
  background: #0f172a;
  border-right: 1px solid #1e293b;
  transition: width 0.22s ease;
  position: sticky;
  top: 0;
  height: 100vh;
  overflow: hidden;
}

.sidebar.collapsed {
  width: 82px;
}

.logo {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 4px 8px 24px;
  cursor: pointer;
}

.logo-mark {
  width: 42px;
  height: 42px;
  border-radius: 11px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 21px;
  color: #fff;
  background: #2563eb;
}

.logo-text {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
  white-space: nowrap;
}

.logo-text strong {
  color: #f1f5f9;
  font-size: 15px;
  letter-spacing: 0.5px;
}

.logo-text span {
  color: #64748b;
  font-size: 9px;
  letter-spacing: 1px;
}

.menu-caption {
  padding: 14px 14px 8px;
  font-size: 10px;
  letter-spacing: 1px;
  color: #64748b;
  font-weight: 600;
}

.side-menu {
  border: none;
  background: transparent;
}

.side-menu :deep(.el-menu-item) {
  height: 44px;
  margin: 3px 4px;
  border-radius: 10px;
  color: #94a3b8;
  font-size: 13.5px;
}

.side-menu :deep(.el-menu-item:hover) {
  background: rgba(148, 163, 184, 0.08);
  color: #e2e8f0;
}

.side-menu :deep(.el-menu-item.is-active) {
  color: #f8fafc;
  background: rgba(59, 130, 246, 0.16);
  box-shadow: inset 3px 0 0 #3b82f6;
}

.side-menu :deep(.el-menu-item.is-active) .el-icon {
  color: #60a5fa;
}

.side-menu :deep(.el-icon) {
  font-size: 17px;
}

.menu-title {
  flex: 1;
}

.menu-badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: #ef4444;
  color: #fff;
  font-size: 10px;
  line-height: 18px;
  text-align: center;
}

.sidebar-bottom {
  margin-top: auto;
}

.version {
  padding: 10px 10px 0;
  color: #475569;
  font-size: 10px;
  letter-spacing: 0.5px;
}

.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.topbar {
  height: 68px;
  padding: 0 26px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid var(--line);
  position: sticky;
  top: 0;
  z-index: 20;
}

.topbar-left,
.topbar-right {
  display: flex;
  align-items: center;
  gap: 14px;
}

.icon-btn {
  width: 38px;
  height: 38px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  color: #475569;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  transition: all 0.18s ease;
}

.icon-btn:hover {
  background: #eff6ff;
  border-color: #dbeafe;
  color: #2563eb;
}

.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #94a3b8;
  font-size: 12.5px;
}

.crumb strong {
  color: #0f172a;
  font-size: 14px;
}

.crumb .el-icon {
  font-size: 11px;
}

.today {
  color: #94a3b8;
  font-size: 12px;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 5px 10px 5px 6px;
  border: 1px solid var(--line);
  border-radius: 12px;
  cursor: pointer;
  background: #fff;
  transition: all 0.18s ease;
}

.user-chip:hover {
  border-color: #bfdbfe;
  box-shadow: 0 6px 18px -14px rgba(37, 99, 235, 0.8);
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: linear-gradient(135deg, #2563eb, #0ea5e9);
  color: #fff;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
}

.user-meta {
  display: flex;
  flex-direction: column;
  line-height: 1.35;
}

.user-meta strong {
  font-size: 12.5px;
  color: #0f172a;
}

.user-meta span {
  font-size: 10.5px;
  color: #94a3b8;
}

.chev {
  color: #94a3b8;
  font-size: 12px;
}

.content {
  flex: 1;
  min-width: 0;
}

.notice-panel {
  padding: 4px;
}

.notice-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 8px 12px;
  border-bottom: 1px solid #eef2f7;
}

.notice-list {
  max-height: 380px;
  overflow-y: auto;
  padding-top: 6px;
}

.notice-item {
  display: flex;
  gap: 9px;
  padding: 10px 8px;
  border-radius: 9px;
  cursor: pointer;
}

.notice-item:hover {
  background: #f8fafc;
}

.notice-dot {
  width: 7px;
  height: 7px;
  margin-top: 7px;
  border-radius: 50%;
  background: #cbd5e1;
  flex-shrink: 0;
}

.notice-item.unread .notice-dot {
  background: #2563eb;
  box-shadow: 0 0 0 4px rgba(37, 99, 235, 0.1);
}

.notice-body {
  min-width: 0;
}

.notice-title {
  font-size: 12.5px;
  font-weight: 700;
  color: #0f172a;
}

.notice-text {
  font-size: 11.5px;
  color: #64748b;
  line-height: 1.6;
  margin-top: 2px;
}

.notice-time {
  font-size: 10.5px;
  color: #cbd5e1;
  margin-top: 4px;
}

.notice-empty {
  padding: 30px;
  text-align: center;
  color: #94a3b8;
  font-size: 12px;
}

@media (max-width: 900px) {
  .sidebar {
    display: none;
  }
  .today {
    display: none;
  }
  .user-meta {
    display: none;
  }
}
</style>
