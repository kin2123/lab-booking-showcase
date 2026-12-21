<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">我的预约</h1>
        <p class="page-sub">查看预约进度，完成签到与签退；已满时段可在设备详情页加入候补，空位释放后自动转正。</p>
      </div>
      <el-button type="primary" @click="router.push('/equipment')">
        <el-icon><Plus /></el-icon>新建预约
      </el-button>
    </div>

    <div class="summary-row">
      <div v-for="item in summaries" :key="item.label" class="summary-card">
        <div class="summary-icon" :style="{ background: item.bg }"><el-icon><component :is="item.icon" /></el-icon></div>
        <div><strong>{{ item.value }}</strong><span>{{ item.label }}</span></div>
      </div>
    </div>

    <div class="panel">
      <div class="tabs-wrap">
        <el-radio-group v-model="status" @change="load(1)">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="pending">待审批</el-radio-button>
          <el-radio-button value="approved">已批准</el-radio-button>
          <el-radio-button value="checked_in">使用中</el-radio-button>
          <el-radio-button value="completed">已完成</el-radio-button>
          <el-radio-button value="expired">已过期</el-radio-button>
          <el-radio-button value="cancelled">已取消</el-radio-button>
        </el-radio-group>
        <el-button :icon="Refresh" circle @click="load(page)" />
      </div>

      <el-table v-loading="loading" :data="items" class="booking-table">
        <el-table-column label="预约单号" width="170">
          <template #default="{ row }">
            <span class="mono booking-no">{{ row.booking_no }}</span>
          </template>
        </el-table-column>
        <el-table-column label="设备 / 实验室" min-width="210">
          <template #default="{ row }">
            <div class="eq-cell">
              <strong>{{ row.equipment_name }}</strong>
              <span>{{ row.equipment_code }} · {{ row.lab_name }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="使用时段" width="190">
          <template #default="{ row }">
            <div class="time-cell">
              <strong>{{ formatDate(row.start_time) }}</strong>
              <span>{{ formatTime(row.start_time) }} - {{ formatTime(row.end_time) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="事由" min-width="170" show-overflow-tooltip prop="purpose" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <StatusPill :label="bookingStatus(row.status).label" :color="bookingStatus(row.status).color" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button size="small" text type="primary" @click="router.push(`/equipment/${row.equipment_id}`)">设备</el-button>
            <el-button v-if="canCheckin(row)" size="small" text type="success" @click="checkin(row)">签到</el-button>
            <el-button v-if="row.status === 'checked_in'" size="small" text type="success" @click="checkout(row)">签退</el-button>
            <el-button v-if="['pending', 'approved'].includes(row.status)" size="small" text type="danger" @click="cancel(row)">取消</el-button>
            <el-button size="small" text @click="showDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-state">
            <el-icon><Calendar /></el-icon>
            <div>暂无预约记录</div>
          </div>
        </template>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          :page-size="pageSize"
          :total="total"
          layout="prev, pager, next, total"
          background
          @current-change="load"
        />
      </div>
    </div>

    <div class="panel waitlist-panel">
      <div class="tabs-wrap">
        <div>
          <div class="panel-title">我的候补</div>
          <div class="panel-sub">空位释放后，系统会按候补顺序自动创建预约并发送通知</div>
        </div>
        <el-button :icon="Refresh" circle @click="loadWaitlists" />
      </div>

      <el-table v-loading="waitlistLoading" :data="waitlists">
        <el-table-column label="设备 / 实验室" min-width="210">
          <template #default="{ row }">
            <div class="eq-cell">
              <strong>{{ row.equipment_name }}</strong>
              <span>{{ row.equipment_code }} · {{ row.lab_name }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="候补时段" width="190">
          <template #default="{ row }">
            <div class="time-cell">
              <strong>{{ formatDate(row.start_time) }}</strong>
              <span>{{ formatTime(row.start_time) }} - {{ formatTime(row.end_time) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="事由" min-width="160" show-overflow-tooltip prop="purpose" />
        <el-table-column label="状态" width="150">
          <template #default="{ row }">
            <StatusPill :label="waitlistStatus(row.status).label" :color="waitlistStatus(row.status).color" />
            <div v-if="row.promoted_booking_no" class="promoted-no mono">{{ row.promoted_booking_no }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'waiting'" size="small" text type="danger" @click="cancelWaitlist(row)">
              取消候补
            </el-button>
            <el-button
              v-else-if="row.status === 'converted'"
              size="small"
              text
              type="primary"
              @click="router.push('/bookings')"
            >
              查看预约
            </el-button>
            <span v-else class="soft">-</span>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-state">
            <el-icon><Timer /></el-icon>
            <div>暂无候补记录</div>
          </div>
        </template>
      </el-table>
    </div>

    <el-drawer v-model="drawerVisible" title="预约详情" size="420px">
      <template v-if="current">
        <div class="drawer-status">
          <StatusPill :label="bookingStatus(current.status).label" :color="bookingStatus(current.status).color" />
          <span class="mono">{{ current.booking_no }}</span>
        </div>
        <el-descriptions :column="1" border class="drawer-desc">
          <el-descriptions-item label="设备">{{ current.equipment_name }}</el-descriptions-item>
          <el-descriptions-item label="实验室">{{ current.lab_name }}</el-descriptions-item>
          <el-descriptions-item label="使用时间">{{ formatDateTime(current.start_time) }} - {{ formatTime(current.end_time) }}</el-descriptions-item>
          <el-descriptions-item label="使用人">{{ current.user_name }}</el-descriptions-item>
          <el-descriptions-item label="使用人数">{{ current.attendees }} 人</el-descriptions-item>
          <el-descriptions-item label="使用事由">{{ current.purpose }}</el-descriptions-item>
          <el-descriptions-item label="审批人">{{ current.approver_name || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审批意见">{{ current.approve_remark || current.reject_reason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="签到时间">{{ current.checkin_at ? formatDateTime(current.checkin_at) : '-' }}</el-descriptions-item>
          <el-descriptions-item label="签退时间">{{ current.checkout_at ? formatDateTime(current.checkout_at) : '-' }}</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ formatDateTime(current.created_at) }}</el-descriptions-item>
        </el-descriptions>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { bookingApi, waitlistApi } from '@/api'
import { bookingStatus, formatDate, formatDateTime, formatTime } from '@/utils/format'
import StatusPill from '@/components/StatusPill.vue'
import type { Booking, WaitlistItem } from '@/types'

const router = useRouter()
const items = ref<Booking[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 8
const status = ref('')
const loading = ref(false)
const drawerVisible = ref(false)
const current = ref<Booking | null>(null)
const waitlists = ref<WaitlistItem[]>([])
const waitlistLoading = ref(false)

const WAITLIST_STATUS: Record<string, { label: string; color: string }> = {
  waiting: { label: '候补中', color: '#f59e0b' },
  converted: { label: '已转正', color: '#10b981' },
  cancelled: { label: '已取消', color: '#94a3b8' },
  expired: { label: '已过期', color: '#94a3b8' },
}

function waitlistStatus(status: string) {
  return WAITLIST_STATUS[status] || { label: status, color: '#94a3b8' }
}

const summaries = computed(() => {
  const all = items.value.length
  const pending = items.value.filter((item) => item.status === 'pending').length
  const active = items.value.filter((item) => ['approved', 'checked_in'].includes(item.status)).length
  const completed = items.value.filter((item) => item.status === 'completed').length
  return [
    { label: '本页预约', value: all, icon: 'Calendar', bg: 'linear-gradient(135deg,#2563eb,#38bdf8)' },
    { label: '本页待审批', value: pending, icon: 'Timer', bg: 'linear-gradient(135deg,#d97706,#fbbf24)' },
    { label: '本页待使用 / 使用中', value: active, icon: 'Clock', bg: 'linear-gradient(135deg,#0891b2,#22d3ee)' },
    { label: '本页已完成', value: completed, icon: 'CircleCheck', bg: 'linear-gradient(135deg,#059669,#34d399)' },
  ]
})

function canCheckin(row: Booking) {
  const now = dayjs()
  return row.status === 'approved' && now.isAfter(dayjs(row.start_time).subtract(30, 'minute')) && now.isBefore(dayjs(row.end_time))
}

async function load(targetPage = 1) {
  loading.value = true
  page.value = targetPage
  try {
    const { data } = await bookingApi.my({ status: status.value || undefined, page: targetPage, page_size: pageSize })
    items.value = data.items
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadWaitlists() {
  waitlistLoading.value = true
  try {
    const { data } = await waitlistApi.my()
    waitlists.value = data
  } finally {
    waitlistLoading.value = false
  }
}

async function cancelWaitlist(row: WaitlistItem) {
  await ElMessageBox.confirm(`确定取消「${row.equipment_name}」的候补申请吗？`, '取消候补', { type: 'warning' })
  await waitlistApi.cancel(row.id)
  ElMessage.success('候补已取消')
  loadWaitlists()
}

async function cancel(row: Booking) {
  await ElMessageBox.confirm(`确定取消预约「${row.equipment_name}」吗？`, '取消预约', { type: 'warning' })
  await bookingApi.cancel(row.id)
  ElMessage.success('预约已取消')
  load(page.value)
}

async function checkin(row: Booking) {
  await bookingApi.checkin(row.id)
  ElMessage.success('签到成功，请规范使用设备')
  load(page.value)
}

async function checkout(row: Booking) {
  await ElMessageBox.confirm('确认设备已关闭、台面已清理并完成签退？', '签退确认', { type: 'info' })
  await bookingApi.checkout(row.id)
  ElMessage.success('签退成功')
  load(page.value)
}

function showDetail(row: Booking) {
  current.value = row
  drawerVisible.value = true
}

onMounted(() => {
  load(1)
  loadWaitlists()
})
</script>

<style scoped>
.summary-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 18px;
}

.summary-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 18px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 15px;
}

.summary-icon {
  width: 40px;
  height: 40px;
  border-radius: 11px;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}

.summary-card div:last-child {
  display: flex;
  flex-direction: column;
}

.summary-card strong {
  font-size: 20px;
  color: #0f172a;
  line-height: 1.2;
}

.summary-card span {
  font-size: 11px;
  color: #94a3b8;
}

.tabs-wrap {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
}

.booking-table {
  width: 100%;
}

.waitlist-panel {
  margin-top: 18px;
}

.waitlist-panel .panel-title {
  font-size: 14px;
}

.promoted-no {
  margin-top: 3px;
  font-size: 9.5px;
  color: #94a3b8;
}

.booking-no {
  font-size: 11.5px;
  color: #475569;
}

.eq-cell,
.time-cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.eq-cell strong,
.time-cell strong {
  font-size: 12.5px;
  color: #0f172a;
}

.eq-cell span,
.time-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 16px 20px;
}

.drawer-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  padding: 12px 14px;
  border-radius: 12px;
  background: #f8fafc;
  font-size: 12px;
  color: #64748b;
}

.drawer-desc :deep(.el-descriptions__label) {
  width: 100px;
  font-size: 12px;
}

.drawer-desc :deep(.el-descriptions__content) {
  font-size: 12px;
}

@media (max-width: 900px) {
  .summary-row {
    grid-template-columns: repeat(2, 1fr);
  }
  .tabs-wrap {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }
}
</style>
