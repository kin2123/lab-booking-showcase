<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">统计分析</h1>
        <p class="page-sub">{{ auth.isAdmin ? '全平台设备预约与使用情况概览' : '个人预约与设备使用情况概览' }}</p>
      </div>
      <el-radio-group v-model="days" @change="loadTrend">
        <el-radio-button :value="14">近 14 天</el-radio-button>
        <el-radio-button :value="30">近 30 天</el-radio-button>
      </el-radio-group>
    </div>

    <div class="stat-grid">
      <div v-for="card in cards" :key="card.label" class="stat-card">
        <div class="stat-label"><el-icon><component :is="card.icon" /></el-icon>{{ card.label }}</div>
        <div class="stat-value">{{ card.value }}</div>
        <div class="stat-foot">{{ card.foot }}</div>
      </div>
    </div>

    <div class="chart-grid">
      <section class="panel chart-panel wide">
        <div class="panel-head">
          <div>
            <div class="panel-title">预约量趋势</div>
            <div class="panel-sub">按预约创建日期统计</div>
          </div>
          <span class="legend-note"><i></i>预约提交量</span>
        </div>
        <BaseChart :option="trendOption" height="320px" />
      </section>

      <section class="panel chart-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">预约状态分布</div>
            <div class="panel-sub">全部预约记录</div>
          </div>
        </div>
        <BaseChart :option="statusOption" height="320px" />
      </section>
    </div>

    <div class="chart-grid">
      <section class="panel chart-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">设备实际使用时长排行</div>
            <div class="panel-sub">近 30 天按签到、签退时间统计</div>
          </div>
        </div>
        <BaseChart :option="usageOption" height="340px" />
      </section>

      <section class="panel chart-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">设备分类构成</div>
            <div class="panel-sub">在库设备按分类统计</div>
          </div>
        </div>
        <BaseChart :option="categoryOption" height="340px" />
      </section>
    </div>

    <section class="insight-panel">
      <div class="insight-icon"><el-icon><Opportunity /></el-icon></div>
      <div>
        <strong>数据洞察</strong>
        <p v-if="usage.length">
          近 30 天实际使用时长最高的是「{{ usage[0].name }}」，累计 {{ usage[0].hours }} 小时；
          当前待审批预约 {{ overview.pending_bookings }} 条，建议管理员及时处理以释放设备时段。
        </p>
        <p v-else>暂无足够的签到签退数据生成洞察，完成几次设备使用并签退后即可查看。</p>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { statsApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import BaseChart from '@/components/BaseChart.vue'

const auth = useAuthStore()
const days = ref(30)
const overview = reactive<Record<string, any>>({})
const trend = ref<any[]>([])
const usage = ref<any[]>([])
const statusData = ref<any[]>([])
const category = ref<any[]>([])

const cards = computed(() => [
  { label: '设备总数', value: overview.total_equipment || 0, foot: `可预约 ${overview.available_equipment || 0} 台`, icon: 'Cpu' },
  { label: '累计预约', value: overview.total_bookings || 0, foot: `今日 ${overview.today_bookings || 0} 次`, icon: 'Calendar' },
  { label: '待审批', value: overview.pending_bookings || 0, foot: '需要及时处理', icon: 'Timer' },
  { label: '实验室 / 用户', value: `${overview.total_labs || 0} / ${overview.total_users || 0}`, foot: `知识文档 ${overview.total_documents || 0} 篇`, icon: 'OfficeBuilding' },
])

const trendOption = computed(() => ({
  grid: { left: 20, right: 24, top: 30, bottom: 26, containLabel: true },
  tooltip: { trigger: 'axis', borderWidth: 0, backgroundColor: '#0f172a', textStyle: { color: '#e2e8f0', fontSize: 12 } },
  xAxis: {
    type: 'category',
    data: trend.value.map((item) => item.label),
    axisLine: { lineStyle: { color: '#e2e8f0' } },
    axisTick: { show: false },
    axisLabel: { color: '#94a3b8', fontSize: 11 },
  },
  yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f1f5f9' } }, axisLabel: { color: '#94a3b8', fontSize: 11 } },
  series: [
    {
      type: 'bar',
      barWidth: '38%',
      data: trend.value.map((item) => item.count),
      itemStyle: {
        borderRadius: [6, 6, 0, 0],
        color: {
          type: 'linear',
          x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [
            { offset: 0, color: '#3b82f6' },
            { offset: 1, color: '#bfdbfe' },
          ],
        },
      },
    },
  ],
}))

const statusOption = computed(() => ({
  tooltip: { trigger: 'item', borderWidth: 0, backgroundColor: '#0f172a', textStyle: { color: '#e2e8f0', fontSize: 12 } },
  legend: { bottom: 6, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: '#64748b', fontSize: 11 } },
  color: ['#f59e0b', '#2563eb', '#ef4444', '#94a3b8', '#10b981', '#0f766e'],
  series: [
    {
      type: 'pie',
      radius: ['46%', '68%'],
      center: ['50%', '43%'],
      itemStyle: { borderColor: '#fff', borderWidth: 4, borderRadius: 6 },
      label: { show: false },
      emphasis: { label: { show: true, formatter: '{b}\n{c} 条', fontSize: 12, fontWeight: 600 } },
      data: statusData.value.map((item) => ({ name: item.label, value: item.count })),
    },
  ],
}))

const usageOption = computed(() => ({
  grid: { left: 12, right: 30, top: 14, bottom: 12, containLabel: true },
  tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, borderWidth: 0, backgroundColor: '#0f172a', textStyle: { color: '#e2e8f0', fontSize: 12 } },
  xAxis: { type: 'value', splitLine: { lineStyle: { color: '#f1f5f9' } }, axisLabel: { color: '#94a3b8', fontSize: 10.5 } },
  yAxis: {
    type: 'category',
    inverse: true,
    data: usage.value.map((item) => item.name),
    axisLine: { show: false },
    axisTick: { show: false },
    axisLabel: { color: '#475569', fontSize: 11 },
  },
  series: [
    {
      type: 'bar',
      barWidth: 14,
      data: usage.value.map((item) => item.hours),
      itemStyle: {
        borderRadius: 7,
        color: {
          type: 'linear', x: 0, y: 0, x2: 1, y2: 0,
          colorStops: [
            { offset: 0, color: '#93c5fd' },
            { offset: 1, color: '#2563eb' },
          ],
        },
      },
      label: { show: true, position: 'right', formatter: '{c} h', color: '#64748b', fontSize: 10 },
    },
  ],
}))

const categoryOption = computed(() => ({
  tooltip: { trigger: 'item', borderWidth: 0, backgroundColor: '#0f172a', textStyle: { color: '#e2e8f0', fontSize: 12 } },
  legend: { bottom: 6, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: '#64748b', fontSize: 10.5 } },
  color: ['#2563eb', '#0ea5e9', '#8b5cf6', '#10b981', '#f59e0b'],
  series: [
    {
      type: 'pie',
      roseType: 'radius',
      radius: ['28%', '68%'],
      center: ['50%', '44%'],
      itemStyle: { borderColor: '#fff', borderWidth: 3, borderRadius: 5 },
      label: { fontSize: 10, color: '#64748b', formatter: '{b}\n{c}' },
      data: category.value.map((item) => ({ name: item.name, value: item.count })),
    },
  ],
}))

async function loadTrend() {
  const { data } = await statsApi.trend(days.value)
  trend.value = data
}

async function loadAll() {
  const [ov, us, st, cat] = await Promise.all([
    statsApi.overview(),
    statsApi.usage(),
    statsApi.status(),
    statsApi.category(),
  ])
  Object.assign(overview, ov.data)
  usage.value = us.data
  statusData.value = st.data
  category.value = cat.data
  loadTrend()
}

onMounted(loadAll)
</script>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 18px;
  margin-bottom: 18px;
}
.chart-panel {
  min-width: 0;
}
.legend-note {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 10.5px;
  color: #94a3b8;
}
.legend-note i {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  background: linear-gradient(180deg, #3b82f6, #bfdbfe);
}
.insight-panel {
  display: flex;
  gap: 14px;
  padding: 20px 22px;
  border-radius: 16px;
  background: linear-gradient(120deg, #eff6ff, #f8fbff);
  border: 1px solid #dbeafe;
}
.insight-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: #dbeafe;
  color: #1d4ed8;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}
.insight-panel strong {
  font-size: 13px;
  color: #0f172a;
}
.insight-panel p {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.8;
  color: #64748b;
}
@media (max-width: 1100px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
