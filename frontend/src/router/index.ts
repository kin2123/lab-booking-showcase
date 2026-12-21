import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/Login.vue'), meta: { public: true } },
    { path: '/register', name: 'register', component: () => import('@/views/Register.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layouts/MainLayout.vue'),
      redirect: '/dashboard',
      children: [
        { path: 'dashboard', name: 'dashboard', component: () => import('@/views/Dashboard.vue'), meta: { title: '工作台', icon: 'Odometer' } },
        { path: 'equipment', name: 'equipment', component: () => import('@/views/EquipmentList.vue'), meta: { title: '设备共享', icon: 'Cpu' } },
        { path: 'equipment/:id', name: 'equipment-detail', component: () => import('@/views/EquipmentDetail.vue'), meta: { title: '设备详情', hidden: true } },
        { path: 'bookings', name: 'bookings', component: () => import('@/views/MyBookings.vue'), meta: { title: '我的预约', icon: 'Tickets' } },
        { path: 'calendar', name: 'calendar', component: () => import('@/views/BookingCalendar.vue'), meta: { title: '预约日历', icon: 'Calendar' } },
        { path: 'assistant', name: 'assistant', component: () => import('@/views/Assistant.vue'), meta: { title: '智能问答', icon: 'ChatDotRound' } },
        { path: 'statistics', name: 'statistics', component: () => import('@/views/Statistics.vue'), meta: { title: '统计分析', icon: 'TrendCharts' } },
        { path: 'approvals', name: 'approvals', component: () => import('@/views/Approvals.vue'), meta: { title: '预约审批', icon: 'Checked', roles: ['admin'] } },
        { path: 'equipment-admin', name: 'equipment-admin', component: () => import('@/views/EquipmentAdmin.vue'), meta: { title: '设备管理', icon: 'Setting', roles: ['admin'] } },
        { path: 'base-data', name: 'base-data', component: () => import('@/views/BaseData.vue'), meta: { title: '实验室与分类', icon: 'OfficeBuilding', roles: ['admin'] } },
        { path: 'knowledge', name: 'knowledge', component: () => import('@/views/Knowledge.vue'), meta: { title: '知识库管理', icon: 'Collection', roles: ['admin'] } },
        { path: 'users', name: 'users', component: () => import('@/views/Users.vue'), meta: { title: '用户管理', icon: 'User', roles: ['admin'] } },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (auth.isLoggedIn && to.name === 'login') return '/dashboard'
    return true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      // 令牌已失效，只清本地会话；不再调后端注销接口，否则会重复触发 401 处理。
      auth.clearSession()
      return '/login'
    }
  }
  const roles = to.meta.roles as string[] | undefined
  if (roles && auth.user && !roles.includes(auth.user.role)) {
    return '/dashboard'
  }
  return true
})

export default router
