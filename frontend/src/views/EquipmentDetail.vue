<template>
  <div v-loading="loading" class="page detail-page">
    <div class="back-line" @click="router.back()">
      <el-icon><ArrowLeft /></el-icon>返回设备列表
    </div>

    <template v-if="equipment">
      <section class="detail-hero">
        <div class="hero-left">
          <CategoryIcon :name="equipment.category_name" :size="72" />
          <div class="hero-text">
            <div class="hero-tags">
              <span class="code">{{ equipment.code }}</span>
              <StatusPill :label="equipmentStatus(equipment.status).label" :color="equipmentStatus(equipment.status).color" />
              <span class="tag-soft" style="color:#1d4ed8;background:#eff6ff">累计 {{ equipment.booking_count }} 次预约</span>
            </div>
            <h1>{{ equipment.name }}</h1>
            <p>{{ equipment.brand }} {{ equipment.model }} · {{ equipment.category_name }}</p>
            <div class="hero-meta">
              <span><el-icon><OfficeBuilding /></el-icon>{{ equipment.lab_name }}</span>
              <span><el-icon><Location /></el-icon>{{ equipment.lab_room }}</span>
              <span><el-icon><User /></el-icon>保管人：{{ equipment.custodian || '实验室管理员' }}</span>
            </div>
          </div>
        </div>
        <div class="hero-actions">
          <el-button size="large" @click="askAssistant">
            <el-icon><ChatDotRound /></el-icon>查询操作规程
          </el-button>
          <el-button type="primary" size="large" :disabled="equipment.status !== 'available'" @click="scrollToBooking">
            <el-icon><Calendar /></el-icon>预约设备
          </el-button>
        </div>
      </section>

      <div class="detail-grid">
        <div class="detail-main">
          <section class="panel info-panel">
            <div class="panel-head"><div class="panel-title">设备简介</div></div>
            <p class="description">{{ equipment.description || '暂无设备简介。' }}</p>
            <div class="rule-chips">
              <div class="rule-chip"><el-icon><Timer /></el-icon><div><strong>{{ equipment.max_hours }} 小时</strong><span>单次最长时长</span></div></div>
              <div class="rule-chip"><el-icon><Calendar /></el-icon><div><strong>{{ equipment.advance_days }} 天</strong><span>最大提前预约</span></div></div>
              <div class="rule-chip"><el-icon><Checked /></el-icon><div><strong>{{ equipment.requires_approval ? '需要审批' : '自动通过' }}</strong><span>预约审核方式</span></div></div>
            </div>
          </section>

          <section class="panel info-panel">
            <div class="panel-head"><div class="panel-title">技术参数</div><div class="panel-sub">来自设备台账</div></div>
            <div v-if="specEntries.length" class="spec-grid">
              <div v-for="[key, value] in specEntries" :key="key" class="spec-item">
                <span>{{ key }}</span><strong>{{ value }}</strong>
              </div>
            </div>
            <div v-else class="empty-state">暂无技术参数</div>
          </section>

          <section v-if="relatedDocs.length" class="panel info-panel">
            <div class="panel-head">
              <div class="panel-title">相关操作规范</div>
              <div class="panel-sub">来自知识库，预约前建议先阅读</div>
            </div>
            <div class="related-list">
              <div v-for="doc in relatedDocs" :key="doc.chunk_id" class="related-item">
                <div class="related-head">
                  <strong>{{ doc.document_title }}</strong>
                  <span>{{ doc.section }}</span>
                </div>
                <p>{{ doc.content.slice(0, 140) }}{{ doc.content.length > 140 ? '…' : '' }}</p>
              </div>
            </div>
            <el-button text type="primary" @click="askAssistant">向知识助手继续提问</el-button>
          </section>

          <section class="panel info-panel">
            <div class="panel-head">
              <div class="panel-title">维护记录</div>
              <div class="panel-sub">最近维护与校准情况</div>
            </div>
            <div v-if="maintenance.length" class="maintenance-list">
              <div v-for="item in maintenance" :key="item.id" class="maintenance-item">
                <div class="maintenance-dot"></div>
                <div class="maintenance-body">
                  <div class="maintenance-title">
                    {{ item.title }}
                    <el-tag size="small" effect="plain">{{ typeLabel(item.record_type) }}</el-tag>
                  </div>
                  <div class="maintenance-desc">{{ item.description }}</div>
                  <div class="maintenance-meta">
                    <span>{{ formatDate(item.start_time) }}</span>
                    <span>操作人：{{ item.operator || '-' }}</span>
                    <span v-if="item.cost">费用：{{ item.cost }} 元</span>
                  </div>
                </div>
              </div>
            </div>
            <div v-else class="empty-state">暂无维护记录</div>
          </section>

          <section class="panel info-panel notice-panel">
            <div class="notice-icon"><el-icon><WarningFilled /></el-icon></div>
            <div>
              <div class="panel-title">使用提示</div>
              <p>使用前请阅读设备操作规程并完成安全准入培训；使用中如发现异常，请立即停止操作并联系管理员。具体操作规范可在智能问答中查询。</p>
            </div>
          </section>
        </div>

        <aside ref="bookingRef" class="booking-panel panel">
          <div class="booking-head">
            <div>
              <div class="panel-title">选择预约时段</div>
              <div class="panel-sub">开放时间 {{ availability.open_time?.slice(0, 5) || '08:00' }} - {{ availability.close_time?.slice(0, 5) || '20:00' }}</div>
            </div>
            <el-date-picker
              v-model="selectedDate"
              type="date"
              value-format="YYYY-MM-DD"
              :disabled-date="disabledDate"
              :clearable="false"
              class="date-picker"
              @change="loadAvailability"
            />
          </div>

          <div class="slot-legend">
            <span><i class="dot available"></i>可预约</span>
            <span><i class="dot booked"></i>已占用（可候补）</span>
            <span><i class="dot past"></i>不可选</span>
          </div>

          <div v-loading="slotLoading" class="slot-grid">
            <button
              v-for="(slot, index) in availability.slots"
              :key="index"
              class="slot"
              :class="{
                disabled: !slot.available && slot.reason !== '已被预约',
                waitlistable: !slot.available && slot.reason === '已被预约',
                selected: index >= selectedStart && index <= selectedEnd && selectedStart >= 0,
                start: index === selectedStart,
                end: index === selectedEnd,
              }"
              :disabled="!slot.available && slot.reason !== '已被预约'"
              @click="handleSlotClick(index)"
            >
              <span>{{ formatTime(slot.start) }}</span>
              <small>{{ slot.available ? '可约' : slot.reason === '已被预约' ? '可候补' : slot.reason }}</small>
            </button>
          </div>

          <div v-if="!availability.slots?.length" class="empty-state">当日无可预约时段</div>

          <div class="selection-box">
            <div class="selection-label">已选时间段</div>
            <div class="selection-value">
              {{ selectedStart >= 0 ? `${formatTime(availability.slots[selectedStart]?.start)} - ${formatTime(availability.slots[selectedEnd]?.end)}` : '请点击上方时段选择' }}
            </div>
            <div v-if="selectedStart >= 0" class="selection-meta">
              <span>已选 {{ selectedCount }} 个时段，共 {{ selectedHours }} 小时</span>
              <span v-if="overLimit" class="limit-warning">超过单次上限 {{ equipment.max_hours }} 小时</span>
              <el-button text size="small" @click="clearSelection">清空</el-button>
            </div>
            <div class="selection-tip">点击第一个时段，再点击结束时段即可连续多选；点击已选两端可缩短。</div>
          </div>

          <el-button
            type="primary"
            size="large"
            class="booking-btn"
            :disabled="selectedStart < 0 || overLimit || equipment.status !== 'available'"
            @click="openBookingDialog"
          >
            提交预约申请
          </el-button>
          <el-button
            v-if="hasOccupied"
            text
            class="waitlist-link"
            :disabled="equipment.status !== 'available'"
            @click="openWaitlistDialog()"
          >
            时段已满？加入候补队列
          </el-button>
        </aside>
      </div>
    </template>

    <el-dialog v-model="dialogVisible" title="提交设备预约" width="520px">
      <div class="dialog-summary">
        <div><span>设备</span><strong>{{ equipment?.name }}</strong></div>
        <div><span>时间</span><strong>{{ bookingRange }}</strong></div>
        <div><span>实验室</span><strong>{{ equipment?.lab_name }}</strong></div>
      </div>
      <el-form :model="form" label-position="top">
        <el-form-item label="使用事由" required>
          <el-input v-model="form.purpose" type="textarea" :rows="3" maxlength="255" show-word-limit placeholder="请简要说明实验内容或用途" />
        </el-form-item>
        <el-form-item label="使用人数">
          <el-input-number v-model="form.attendees" :min="1" :max="50" />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          :title="equipment?.requires_approval ? '提交后需管理员审批，审批结果将通过站内通知发送。' : '该设备预约将自动通过。'"
        />
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitBooking">确认提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="waitlistVisible" title="加入候补队列" width="520px">
      <div class="dialog-summary">
        <div><span>设备</span><strong>{{ equipment?.name }}</strong></div>
        <div><span>实验室</span><strong>{{ equipment?.lab_name }}</strong></div>
      </div>
      <el-form label-position="top">
        <el-form-item label="候补日期" required>
          <el-date-picker
            v-model="waitlistForm.date"
            type="date"
            value-format="YYYY-MM-DD"
            :disabled-date="disabledDate"
            :clearable="false"
            class="w-full"
          />
        </el-form-item>
        <el-form-item label="候补时段" required>
          <div class="time-range">
            <el-time-select
              v-model="waitlistForm.start"
              :start="timeStart"
              step="00:30"
              :end="timeEnd"
              placeholder="开始时间"
              class="time-select"
            />
            <span class="time-sep">至</span>
            <el-time-select
              v-model="waitlistForm.end"
              :start="timeStart"
              step="00:30"
              :end="timeEnd"
              placeholder="结束时间"
              class="time-select"
            />
          </div>
        </el-form-item>
        <el-form-item label="使用事由" required>
          <el-input
            v-model="waitlistForm.purpose"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请简要说明实验内容或用途"
          />
        </el-form-item>
        <el-form-item label="使用人数">
          <el-input-number v-model="waitlistForm.attendees" :min="1" :max="50" />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="空位释放后，系统会按候补顺序自动为您创建预约并发送站内通知。"
        />
      </el-form>
      <template #footer>
        <el-button @click="waitlistVisible = false">取消</el-button>
        <el-button type="primary" :loading="waitlistSubmitting" @click="submitWaitlist">确认加入候补</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { ElMessage } from 'element-plus'
import { bookingApi, equipmentApi, knowledgeApi, waitlistApi } from '@/api'
import { equipmentStatus, formatDate, formatTime } from '@/utils/format'
import CategoryIcon from '@/components/CategoryIcon.vue'
import StatusPill from '@/components/StatusPill.vue'
import type { Equipment } from '@/types'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const slotLoading = ref(false)
const equipment = ref<Equipment | null>(null)
const maintenance = ref<any[]>([])
const relatedDocs = ref<any[]>([])
const selectedDate = ref(dayjs().add(1, 'day').format('YYYY-MM-DD'))
const selectedStart = ref(-1)
const selectedEnd = ref(-1)
const availability = reactive<{ slots: any[]; open_time?: string; close_time?: string }>({ slots: [] })
const bookingRef = ref<HTMLElement>()
const dialogVisible = ref(false)
const submitting = ref(false)
const form = reactive({ purpose: '', attendees: 1 })
const waitlistVisible = ref(false)
const waitlistSubmitting = ref(false)
const waitlistForm = reactive({
  date: selectedDate.value,
  start: '08:00',
  end: '09:00',
  purpose: '',
  attendees: 1,
})

const specEntries = computed<[string, string][]>(() => {
  if (!equipment.value?.specs) return []
  try {
    const parsed = JSON.parse(equipment.value.specs)
    return Object.entries(parsed).map(([key, value]) => [key, String(value)])
  } catch {
    return equipment.value.specs.split(/[;；\n]/).filter(Boolean).map((line, index) => [`参数 ${index + 1}`, line])
  }
})

const bookingRange = computed(() => {
  if (selectedStart.value < 0) return '-'
  const start = availability.slots[selectedStart.value]
  const end = availability.slots[selectedEnd.value]
  if (!start || !end) return '-'
  return `${dayjs(start.start).format('YYYY-MM-DD HH:mm')} - ${dayjs(end.end).format('HH:mm')}`
})

const selectedCount = computed(() =>
  selectedStart.value < 0 ? 0 : selectedEnd.value - selectedStart.value + 1,
)

const selectedHours = computed(() => {
  if (selectedStart.value < 0) return 0
  const start = availability.slots[selectedStart.value]
  const end = availability.slots[selectedEnd.value]
  if (!start || !end) return 0
  return Math.round((dayjs(end.end).diff(dayjs(start.start), 'minute') / 60) * 10) / 10
})

const overLimit = computed(() =>
  selectedStart.value >= 0 && !!equipment.value && selectedHours.value > equipment.value.max_hours,
)

const timeStart = computed(() => availability.open_time?.slice(0, 5) || '08:00')
const timeEnd = computed(() => availability.close_time?.slice(0, 5) || '20:00')
const hasOccupied = computed(() =>
  (availability.slots || []).some((slot: any) => slot.reason === '已被预约'),
)

function disabledDate(date: Date) {
  const today = dayjs().startOf('day')
  const maxDate = today.add(equipment.value?.advance_days || 7, 'day')
  return dayjs(date).isBefore(today) || dayjs(date).isAfter(maxDate)
}

function typeLabel(type: string) {
  return { maintenance: '保养', repair: '维修', calibration: '校准' }[type] || type
}

async function loadDetail() {
  loading.value = true
  try {
    const { data } = await equipmentApi.get(Number(route.params.id))
    equipment.value = data
    const m = await equipmentApi.maintenance(data.id)
    maintenance.value = m.data
    await loadAvailability()
    void loadRelatedDocs(data)
    if (route.query.book === '1') {
      await nextTick()
      scrollToBooking()
    }
  } finally {
    loading.value = false
  }
}

async function loadRelatedDocs(data: Equipment) {
  const query = [data.name, data.brand, data.model].filter(Boolean).join(' ')
  if (!query) return
  try {
    const { data: hits } = await knowledgeApi.search(query, 6)
    const seen = new Set<number>()
    relatedDocs.value = (hits || [])
      .filter((item: any) => {
        if (item.vector_score < 0.35 || seen.has(item.document_id)) return false
        seen.add(item.document_id)
        return true
      })
      .slice(0, 3)
  } catch {
    relatedDocs.value = []
  }
}

function askAssistant() {
  const name = equipment.value?.name || '该设备'
  router.push({ path: '/assistant', query: { q: `${name}的操作规范和安全注意事项是什么？` } })
}

async function loadAvailability() {
  if (!equipment.value) return
  slotLoading.value = true
  selectedStart.value = -1
  selectedEnd.value = -1
  availability.slots = []
  try {
    const { data } = await equipmentApi.availability(equipment.value.id, selectedDate.value)
    Object.assign(availability, data)
  } finally {
    slotLoading.value = false
  }
}

function clearSelection() {
  selectedStart.value = -1
  selectedEnd.value = -1
}

function selectSlot(index: number) {
  if (selectedStart.value < 0) {
    selectedStart.value = index
    selectedEnd.value = index
    return
  }
  if (index >= selectedStart.value && index <= selectedEnd.value) {
    if (selectedStart.value === selectedEnd.value) {
      clearSelection()
      return
    }
    if (index === selectedStart.value) {
      selectedStart.value += 1
    } else if (index === selectedEnd.value) {
      selectedEnd.value -= 1
    }
    return
  }
  const newStart = Math.min(index, selectedStart.value)
  const newEnd = Math.max(index, selectedEnd.value)
  const range = availability.slots.slice(newStart, newEnd + 1)
  if (range.some((item: any) => !item.available)) {
    ElMessage.warning('所选区间包含不可预约时段，请重新选择')
    return
  }
  selectedStart.value = newStart
  selectedEnd.value = newEnd
}

function handleSlotClick(index: number) {
  const slot = availability.slots[index]
  if (!slot) return
  if (slot.available) selectSlot(index)
  else if (slot.reason === '已被预约') openWaitlistDialog(slot)
}

function openWaitlistDialog(slot?: any) {
  waitlistForm.purpose = ''
  waitlistForm.attendees = 1
  if (slot) {
    waitlistForm.date = dayjs(slot.start).format('YYYY-MM-DD')
    waitlistForm.start = dayjs(slot.start).format('HH:mm')
    waitlistForm.end = dayjs(slot.end).format('HH:mm')
  } else {
    const open = timeStart.value
    const close = timeEnd.value
    const end = dayjs(`${selectedDate.value} ${open}`).add(1, 'hour').format('HH:mm')
    waitlistForm.date = selectedDate.value
    waitlistForm.start = open
    waitlistForm.end = end > close ? close : end
  }
  waitlistVisible.value = true
}

async function submitWaitlist() {
  if (!waitlistForm.purpose.trim()) {
    ElMessage.warning('请填写使用事由')
    return
  }
  const start = `${waitlistForm.date}T${waitlistForm.start}:00`
  const end = `${waitlistForm.date}T${waitlistForm.end}:00`
  if (end <= start) {
    ElMessage.warning('结束时间必须晚于开始时间')
    return
  }
  waitlistSubmitting.value = true
  try {
    await waitlistApi.create({
      equipment_id: equipment.value!.id,
      start_time: start,
      end_time: end,
      purpose: waitlistForm.purpose,
      attendees: waitlistForm.attendees,
    })
    ElMessage.success('已加入候补队列，空位释放后将自动转正并通知')
    waitlistVisible.value = false
  } finally {
    waitlistSubmitting.value = false
  }
}

function scrollToBooking() {
  bookingRef.value?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}

function openBookingDialog() {
  if (selectedStart.value < 0) {
    ElMessage.warning('请先选择预约时段')
    return
  }
  if (overLimit.value) {
    ElMessage.warning(`单次预约不能超过 ${equipment.value?.max_hours} 小时`)
    return
  }
  dialogVisible.value = true
}

async function submitBooking() {
  if (!form.purpose.trim()) {
    ElMessage.warning('请填写使用事由')
    return
  }
  submitting.value = true
  try {
    const start = availability.slots[selectedStart.value].start
    const end = availability.slots[selectedEnd.value].end
    await bookingApi.create({
      equipment_id: equipment.value!.id,
      start_time: start,
      end_time: end,
      purpose: form.purpose,
      attendees: form.attendees,
    })
    ElMessage.success(
      equipment.value?.requires_approval ? '预约申请已提交，请留意审批通知' : '预约成功，请按时使用设备',
    )
    dialogVisible.value = false
    router.push('/bookings')
  } finally {
    submitting.value = false
  }
}

onMounted(loadDetail)
</script>

<style scoped>
.detail-page {
  max-width: 1440px;
}

.back-line {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-bottom: 16px;
  color: #64748b;
  font-size: 12.5px;
  cursor: pointer;
}

.back-line:hover {
  color: #2563eb;
}

.detail-hero {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  padding: 26px 30px;
  margin-bottom: 18px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 22px;
  box-shadow: var(--shadow-sm);
}

.hero-left {
  display: flex;
  gap: 20px;
  min-width: 0;
}

.hero-text {
  min-width: 0;
}

.hero-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 9px;
}

.code {
  font-family: Consolas, monospace;
  font-size: 11px;
  color: #64748b;
  background: #f1f5f9;
  padding: 3px 8px;
  border-radius: 6px;
}

.hero-text h1 {
  margin: 0 0 6px;
  font-size: 26px;
  letter-spacing: 0.5px;
  color: #0f172a;
}

.hero-text p {
  margin: 0;
  color: #94a3b8;
  font-size: 13px;
}

.hero-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 14px;
  color: #64748b;
  font-size: 12px;
}

.hero-meta span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.hero-meta .el-icon {
  color: #94a3b8;
}

.hero-actions {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  flex-shrink: 0;
}

.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(340px, 0.85fr);
  gap: 18px;
  align-items: start;
}

.detail-main {
  display: grid;
  gap: 18px;
}

.info-panel {
  padding-bottom: 20px;
}

.description {
  margin: 12px 22px 18px;
  color: #475569;
  font-size: 13px;
  line-height: 2;
}

.rule-chips {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  padding: 4px 22px 0;
}

.rule-chip {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
}

.rule-chip > .el-icon {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}

.rule-chip div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.rule-chip strong {
  font-size: 13px;
  color: #0f172a;
}

.rule-chip span {
  font-size: 10.5px;
  color: #94a3b8;
}

.spec-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
  padding: 16px 22px 0;
}

.spec-item {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 13px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  font-size: 12px;
}

.spec-item span {
  color: #94a3b8;
}

.spec-item strong {
  color: #334155;
  text-align: right;
}

.related-list {
  padding: 8px 22px 0;
  display: grid;
  gap: 12px;
}

.related-item {
  padding: 10px 0;
  border-bottom: 1px solid #f1f5f9;
}

.related-item:last-child {
  border-bottom: none;
}

.related-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}

.related-head strong {
  font-size: 13px;
  color: #0f172a;
}

.related-head span {
  color: #94a3b8;
  font-size: 11px;
}

.related-item p {
  margin: 6px 0 0;
  color: #64748b;
  font-size: 12px;
  line-height: 1.7;
}

.maintenance-list {
  padding: 14px 22px 0;
  display: grid;
  gap: 4px;
}

.maintenance-item {
  display: flex;
  gap: 12px;
  padding: 10px 0;
}

.maintenance-dot {
  width: 9px;
  height: 9px;
  margin-top: 6px;
  border-radius: 50%;
  background: #93c5fd;
  box-shadow: 0 0 0 4px #eff6ff;
  flex-shrink: 0;
}

.maintenance-body {
  flex: 1;
}

.maintenance-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 700;
  color: #0f172a;
}

.maintenance-desc {
  margin-top: 4px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.7;
}

.maintenance-meta {
  display: flex;
  gap: 16px;
  margin-top: 5px;
  color: #94a3b8;
  font-size: 10.5px;
}

.notice-panel {
  display: flex;
  gap: 14px;
  padding: 20px 22px;
  background: linear-gradient(120deg, #fffbeb, #fff);
  border-color: #fde68a;
}

.notice-icon {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  background: #fef3c7;
  color: #d97706;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}

.notice-panel p {
  margin: 7px 0 0;
  color: #78716c;
  font-size: 12px;
  line-height: 1.8;
}

.booking-panel {
  position: sticky;
  top: 86px;
  padding: 22px;
}

.booking-head {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  align-items: flex-start;
}

.date-picker {
  width: 140px;
}

.slot-legend {
  display: flex;
  gap: 14px;
  margin: 18px 0 12px;
  color: #94a3b8;
  font-size: 10.5px;
}

.slot-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 3px;
  display: inline-block;
}

.dot.available {
  background: #bfdbfe;
}

.dot.booked {
  background: #fee2e2;
}

.dot.past {
  background: #e2e8f0;
}

.slot-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  min-height: 120px;
}

.slot {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 8px 10px;
  border: 1px solid #dbeafe;
  border-radius: 9px;
  background: #f8fbff;
  color: #1d4ed8;
  cursor: pointer;
  font-family: inherit;
  transition: all 0.15s ease;
}

.slot span {
  font-size: 12px;
  font-weight: 700;
}

.slot small {
  font-size: 9.5px;
  color: #60a5fa;
}

.slot:hover:not(.disabled):not(.selected) {
  border-color: #93c5fd;
  background: #eff6ff;
}

.slot.selected {
  background: linear-gradient(135deg, #2563eb, #1d4ed8);
  border-color: #1d4ed8;
  color: #fff;
  box-shadow: 0 8px 16px -10px rgba(37, 99, 235, 0.8);
}

.slot.selected small {
  color: #dbeafe;
}

.slot.disabled {
  background: #f8fafc;
  border-color: #eef2f7;
  color: #cbd5e1;
  cursor: not-allowed;
}

.slot.disabled small {
  color: #cbd5e1;
}

.slot.waitlistable {
  border-style: dashed;
  border-color: #fcd34d;
  background: #fffbeb;
  color: #b45309;
}

.slot.waitlistable small {
  color: #d97706;
}

.slot.waitlistable:hover {
  border-color: #f59e0b;
  background: #fef3c7;
}

.selection-box {
  margin-top: 16px;
  padding: 13px 14px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px dashed #dbe4f0;
}

.selection-label {
  font-size: 10.5px;
  color: #94a3b8;
}

.selection-value {
  margin-top: 4px;
  font-size: 14px;
  font-weight: 700;
  color: #1d4ed8;
}

.selection-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 5px;
  font-size: 10.5px;
  color: #64748b;
}

.selection-meta .limit-warning {
  color: #dc2626;
}

.selection-meta .el-button {
  margin-left: auto;
  padding: 0;
  height: auto;
  font-size: 10.5px;
}

.selection-tip {
  margin-top: 5px;
  font-size: 10px;
  color: #cbd5e1;
}

.booking-btn {
  width: 100%;
  margin-top: 16px;
  height: 44px;
  border-radius: 11px;
}

.waitlist-link {
  width: 100%;
  margin-top: 6px;
  color: #64748b;
}

.time-range {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.time-select {
  flex: 1;
}

.time-sep {
  color: #94a3b8;
  font-size: 12px;
}

.dialog-summary {
  display: grid;
  gap: 8px;
  margin-bottom: 18px;
  padding: 14px;
  border-radius: 12px;
  background: #f8fafc;
}

.dialog-summary div {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
}

.dialog-summary span {
  color: #94a3b8;
}

.dialog-summary strong {
  color: #0f172a;
}

@media (max-width: 1100px) {
  .detail-grid {
    grid-template-columns: 1fr;
  }
  .booking-panel {
    position: static;
  }
  .detail-hero {
    flex-direction: column;
  }
  .hero-actions {
    width: 100%;
  }
  .hero-actions .el-button {
    flex: 1;
  }
}
</style>
