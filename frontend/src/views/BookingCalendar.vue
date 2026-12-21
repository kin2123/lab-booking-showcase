<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">预约日历</h1>
        <p class="page-sub">
          {{ auth.isAdmin ? '按日期查看全平台设备预约安排' : '按日期查看我的设备预约安排' }}，点击日期查看当日详情；已取消和已驳回的预约不显示。
        </p>
      </div>
      <div class="header-actions">
        <span class="month-count"><b>{{ monthBookings.length }}</b> 条本月预约</span>
        <el-button :icon="Refresh" circle @click="load" />
      </div>
    </div>

    <div class="calendar-layout">
      <section v-loading="loading" class="panel calendar-panel">
        <el-calendar v-model="selectedDate">
          <template #date-cell="{ data }">
            <div class="cal-cell">
              <div class="cal-head">
                <span class="cal-day">{{ Number(data.day.slice(-2)) }}</span>
                <span v-if="dayBookings(data.day).length" class="cal-count">{{ dayBookings(data.day).length }}</span>
              </div>
              <div class="cal-events">
                <div v-for="item in dayBookings(data.day).slice(0, 2)" :key="item.id" class="cal-event">
                  <i :style="{ background: bookingStatus(item.status).color }"></i>
                  <span>{{ formatTime(item.start_time) }} {{ item.equipment_name }}</span>
                </div>
                <span v-if="dayBookings(data.day).length > 2" class="cal-more">
                  +{{ dayBookings(data.day).length - 2 }} 条
                </span>
              </div>
            </div>
          </template>
        </el-calendar>
      </section>

      <aside class="panel day-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">{{ selectedDayLabel }}</div>
            <div class="panel-sub">共 {{ selectedBookings.length }} 条预约</div>
          </div>
        </div>

        <div v-if="selectedBookings.length" class="day-list">
          <div
            v-for="item in selectedBookings"
            :key="item.id"
            class="day-item"
            @click="router.push(`/equipment/${item.equipment_id}`)"
          >
            <div class="day-time">
              <strong>{{ formatTime(item.start_time) }}</strong>
              <span>{{ formatTime(item.end_time) }}</span>
            </div>
            <div class="day-body">
              <strong>{{ item.equipment_name }}</strong>
              <span>{{ item.lab_name }} · {{ item.purpose }}</span>
              <span v-if="auth.isAdmin" class="day-user">使用人：{{ item.user_name }}</span>
            </div>
            <StatusPill :label="bookingStatus(item.status).label" :color="bookingStatus(item.status).color" />
          </div>
        </div>
        <div v-else class="empty-state">
          <el-icon><Calendar /></el-icon>
          <div>当日暂无预约</div>
        </div>

        <div class="legend">
          <span v-for="status in legendStatuses" :key="status">
            <i :style="{ background: bookingStatus(status).color }"></i>{{ bookingStatus(status).label }}
          </span>
        </div>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { Refresh } from '@element-plus/icons-vue'
import { bookingApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { bookingStatus, formatTime } from '@/utils/format'
import StatusPill from '@/components/StatusPill.vue'
import type { Booking } from '@/types'

const router = useRouter()
const auth = useAuthStore()
const selectedDate = ref(new Date())
const monthBookings = ref<Booking[]>([])
const loading = ref(false)
const legendStatuses = ['pending', 'approved', 'checked_in', 'completed']
const visibleStatuses = new Set(legendStatuses)

const bookingsByDay = computed(() => {
  const grouped = new Map<string, Booking[]>()
  for (const item of monthBookings.value) {
    const key = dayjs(item.start_time).format('YYYY-MM-DD')
    const list = grouped.get(key) || []
    list.push(item)
    grouped.set(key, list)
  }
  for (const list of grouped.values()) {
    list.sort((a, b) => a.start_time.localeCompare(b.start_time))
  }
  return grouped
})

const selectedDay = computed(() => dayjs(selectedDate.value).format('YYYY-MM-DD'))
const selectedDayLabel = computed(() => dayjs(selectedDate.value).format('YYYY年MM月DD日 dddd'))
const selectedBookings = computed(() => bookingsByDay.value.get(selectedDay.value) || [])

function dayBookings(day: string) {
  return bookingsByDay.value.get(day) || []
}

async function load() {
  loading.value = true
  try {
    const { data } = await bookingApi.calendar(dayjs(selectedDate.value).format('YYYY-MM'))
    monthBookings.value = data.filter((item: Booking) => visibleStatuses.has(item.status))
  } finally {
    loading.value = false
  }
}

watch(
  () => [selectedDate.value.getFullYear(), selectedDate.value.getMonth()],
  () => load(),
)

onMounted(load)
</script>

<style scoped>
.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.month-count {
  padding: 8px 14px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: #fff;
  color: #64748b;
  font-size: 12px;
}

.month-count b {
  color: var(--primary);
  font-size: 16px;
  margin-right: 2px;
}

.calendar-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) minmax(320px, 0.8fr);
  gap: 18px;
  align-items: start;
}

.calendar-panel {
  padding: 8px 14px 14px;
  min-width: 0;
}

.calendar-panel :deep(.el-calendar) {
  background: transparent;
}

.calendar-panel :deep(.el-calendar__header) {
  padding: 10px 8px 8px;
}

.calendar-panel :deep(.el-calendar__body) {
  padding: 0 4px 8px;
}

.calendar-panel :deep(.el-calendar-table .el-calendar-day) {
  height: 104px;
  padding: 6px;
}

.calendar-panel :deep(.el-calendar-table td.is-selected) {
  background: #eff6ff;
}

.cal-cell {
  height: 100%;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow: hidden;
}

.cal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.cal-day {
  font-size: 12px;
  font-weight: 700;
  color: #334155;
}

.cal-count {
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 8px;
  background: #eff6ff;
  color: #1d4ed8;
  font-size: 9.5px;
  line-height: 16px;
  text-align: center;
}

.cal-events {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.cal-event {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
  padding: 2px 4px;
  border-radius: 4px;
  background: #f8fafc;
  color: #475569;
  font-size: 9.5px;
  line-height: 1.5;
}

.cal-event i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  flex-shrink: 0;
}

.cal-event span {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.cal-more {
  padding-left: 4px;
  color: #94a3b8;
  font-size: 9px;
}

.day-panel {
  padding-bottom: 16px;
}

.day-list {
  display: grid;
  gap: 8px;
  padding: 14px 16px 4px;
}

.day-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid #eef2f7;
  border-radius: 11px;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}

.day-item:hover {
  border-color: #bfdbfe;
  background: #f8fbff;
}

.day-time {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 52px;
  flex-shrink: 0;
}

.day-time strong {
  color: #1d4ed8;
  font-size: 12.5px;
}

.day-time span {
  color: #94a3b8;
  font-size: 10px;
}

.day-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.day-body strong {
  color: #0f172a;
  font-size: 12.5px;
}

.day-body span {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  color: #94a3b8;
  font-size: 10.5px;
}

.day-user {
  color: #64748b !important;
}

.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin: 14px 18px 0;
  padding-top: 12px;
  border-top: 1px solid #f1f5f9;
  color: #94a3b8;
  font-size: 10px;
}

.legend span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.legend i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

@media (max-width: 1100px) {
  .calendar-layout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 900px) {
  .page-header {
    align-items: flex-start;
  }
  .calendar-panel :deep(.el-calendar-table .el-calendar-day) {
    height: 84px;
  }
}
</style>
