<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">预约审批</h1>
        <p class="page-sub">审核设备预约申请，查看申请事由与时间冲突情况，审批结果将自动通知申请人。</p>
      </div>
      <div class="pending-pill">
        <el-icon><Timer /></el-icon>
        待审批 <strong>{{ approval.pendingCount }}</strong> 条
      </div>
    </div>

    <div class="toolbar">
      <el-radio-group v-model="status" @change="load(1)">
        <el-radio-button value="pending">待审批</el-radio-button>
        <el-radio-button value="approved">已批准</el-radio-button>
        <el-radio-button value="rejected">已驳回</el-radio-button>
        <el-radio-button value="">全部</el-radio-button>
      </el-radio-group>
      <div class="spacer"></div>
      <el-input v-model="keyword" placeholder="预约单号 / 申请人 / 事由" clearable class="search" :prefix-icon="Search" @keyup.enter="load(1)" />
      <el-button :icon="Refresh" circle @click="load(page)" />
    </div>

    <div class="panel">
      <el-table v-loading="loading" :data="items">
        <el-table-column label="预约信息" min-width="230">
          <template #default="{ row }">
            <div class="primary-cell">
              <strong>{{ row.equipment_name }}</strong>
              <span class="mono">{{ row.booking_no }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="申请人" width="140">
          <template #default="{ row }">
            <div class="applicant">
              <div class="mini-avatar">{{ row.user_name.slice(0, 1) }}</div>
              <div><strong>{{ row.user_name }}</strong><span>{{ ROLE_LABELS[row.user_role] }}</span></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="使用时段" width="180">
          <template #default="{ row }">
            <div class="time-cell">
              <strong>{{ formatDate(row.start_time) }}</strong>
              <span>{{ formatTime(row.start_time) }} - {{ formatTime(row.end_time) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="事由" min-width="180" show-overflow-tooltip prop="purpose" />
        <el-table-column label="人数" width="72" align="center" prop="attendees" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <StatusPill :label="bookingStatus(row.status).label" :color="bookingStatus(row.status).color" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'pending'">
              <el-button size="small" type="success" plain @click="openApprove(row)">通过</el-button>
              <el-button size="small" type="danger" plain @click="openReject(row)">驳回</el-button>
            </template>
            <el-button size="small" text type="primary" @click="showDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-state">
            <el-icon><Checked /></el-icon>
            <div>当前没有需要处理的预约</div>
          </div>
        </template>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next, total" background @current-change="load" />
      </div>
    </div>

    <el-dialog v-model="approveVisible" title="通过预约申请" width="480px">
      <div v-if="current" class="confirm-box">
        <div><span>设备</span><strong>{{ current.equipment_name }}</strong></div>
        <div><span>申请人</span><strong>{{ current.user_name }}</strong></div>
        <div><span>时间</span><strong>{{ formatDateTime(current.start_time) }} - {{ formatTime(current.end_time) }}</strong></div>
        <div><span>事由</span><strong>{{ current.purpose }}</strong></div>
      </div>
      <el-form label-position="top">
        <el-form-item label="审批意见（选填）">
          <el-input v-model="remark" type="textarea" :rows="2" maxlength="255" placeholder="例如：请按操作规程使用，注意安全" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="success" :loading="acting" @click="approve">确认通过</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rejectVisible" title="驳回预约申请" width="460px">
      <el-form label-position="top">
        <el-form-item label="驳回原因" required>
          <el-input v-model="reason" type="textarea" :rows="3" maxlength="255" placeholder="请说明驳回原因，便于申请人调整" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="acting" @click="reject">确认驳回</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawerVisible" title="预约申请详情" size="430px">
      <template v-if="current">
        <div class="drawer-status">
          <StatusPill :label="bookingStatus(current.status).label" :color="bookingStatus(current.status).color" />
          <span class="mono">{{ current.booking_no }}</span>
        </div>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="设备">{{ current.equipment_name }}（{{ current.equipment_code }}）</el-descriptions-item>
          <el-descriptions-item label="实验室">{{ current.lab_name }}</el-descriptions-item>
          <el-descriptions-item label="申请人">{{ current.user_name }} · {{ ROLE_LABELS[current.user_role] }}</el-descriptions-item>
          <el-descriptions-item label="使用时间">{{ formatDateTime(current.start_time) }} - {{ formatTime(current.end_time) }}</el-descriptions-item>
          <el-descriptions-item label="使用人数">{{ current.attendees }} 人</el-descriptions-item>
          <el-descriptions-item label="使用事由">{{ current.purpose }}</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ formatDateTime(current.created_at) }}</el-descriptions-item>
          <el-descriptions-item label="审批人">{{ current.approver_name || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审批意见">{{ current.approve_remark || current.reject_reason || '-' }}</el-descriptions-item>
        </el-descriptions>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { bookingApi } from '@/api'
import { useApprovalStore } from '@/stores/approval'
import { bookingStatus, formatDate, formatDateTime, formatTime, ROLE_LABELS } from '@/utils/format'
import StatusPill from '@/components/StatusPill.vue'
import type { Booking } from '@/types'

const items = ref<Booking[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('pending')
const keyword = ref('')
const loading = ref(false)
const approval = useApprovalStore()
const approveVisible = ref(false)
const rejectVisible = ref(false)
const drawerVisible = ref(false)
const acting = ref(false)
const current = ref<Booking | null>(null)
const remark = ref('')
const reason = ref('')

async function load(targetPage = 1) {
  loading.value = true
  page.value = targetPage
  try {
    const { data } = await bookingApi.list({
      status: status.value || undefined,
      keyword: keyword.value || undefined,
      page: targetPage,
      page_size: pageSize,
    })
    items.value = data.items
    total.value = data.total
    await approval.refresh()
  } finally {
    loading.value = false
  }
}

function openApprove(row: Booking) {
  current.value = row
  remark.value = '请按操作规程使用，注意实验室安全'
  approveVisible.value = true
}

function openReject(row: Booking) {
  current.value = row
  reason.value = ''
  rejectVisible.value = true
}

async function approve() {
  if (!current.value) return
  acting.value = true
  try {
    await bookingApi.approve(current.value.id, remark.value)
    approval.decrease()
    ElMessage.success('已通过该预约')
    approveVisible.value = false
    load(page.value)
  } finally {
    acting.value = false
  }
}

async function reject() {
  if (!current.value) return
  if (reason.value.trim().length < 2) {
    ElMessage.warning('请填写至少 2 个字符的驳回原因')
    return
  }
  acting.value = true
  try {
    await bookingApi.reject(current.value.id, reason.value)
    approval.decrease()
    ElMessage.success('已驳回该预约')
    rejectVisible.value = false
    load(page.value)
  } finally {
    acting.value = false
  }
}

function showDetail(row: Booking) {
  current.value = row
  drawerVisible.value = true
}

onMounted(() => load(1))
</script>

<style scoped>
.pending-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 16px;
  border-radius: 999px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #b45309;
  font-size: 12.5px;
}

.pending-pill strong {
  font-size: 18px;
}

.search {
  width: 280px;
}

.primary-cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.primary-cell strong {
  font-size: 13px;
  color: #0f172a;
}

.primary-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}

.applicant {
  display: flex;
  align-items: center;
  gap: 9px;
}

.mini-avatar {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  background: linear-gradient(135deg, #dbeafe, #bfdbfe);
  color: #1d4ed8;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
}

.applicant div:last-child {
  display: flex;
  flex-direction: column;
}

.applicant strong {
  font-size: 12.5px;
  color: #0f172a;
}

.applicant span {
  font-size: 10px;
  color: #94a3b8;
}

.time-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.time-cell strong {
  font-size: 12px;
  color: #0f172a;
}

.time-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 16px 20px;
}

.confirm-box {
  display: grid;
  gap: 8px;
  margin-bottom: 16px;
  padding: 14px;
  border-radius: 12px;
  background: #f8fafc;
}

.confirm-box div {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  font-size: 12px;
}

.confirm-box span {
  color: #94a3b8;
  white-space: nowrap;
}

.confirm-box strong {
  color: #0f172a;
  text-align: right;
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
</style>
