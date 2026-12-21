<template>
  <div class="page dashboard">
    <section class="hero">
      <div class="hero-copy">
        <span class="hero-eyebrow">{{ greeting }}，{{ auth.displayName }}</span>
        <h1>今天也要安全、高效地<br />完成实验任务</h1>
        <p>
          当前有 <b>{{ overview.available_equipment }}</b> 台设备可预约，
          <b>{{ overview.pending_bookings }}</b> 条预约等待处理。
          遇到操作规程或制度问题，可以直接向知识库助手提问。
        </p>
        <div class="hero-actions">
          <el-button type="primary" size="large" @click="router.push('/equipment')">
            <el-icon><Search /></el-icon>浏览设备
          </el-button>
          <el-button size="large" class="ghost-btn" @click="router.push('/assistant')">
            <el-icon><ChatDotRound /></el-icon>询问知识助手
          </el-button>
        </div>
      </div>
      <div class="hero-visual">
        <div class="ring ring-1"></div>
        <div class="ring ring-2"></div>
        <div class="floating-card card-a">
          <el-icon><Cpu /></el-icon>
          <div><strong>{{ overview.total_equipment }}</strong><span>台设备在库</span></div>
        </div>
        <div class="floating-card card-b">
          <el-icon><Collection /></el-icon>
          <div><strong>{{ knowledge.chunks || 0 }}</strong><span>条知识片段</span></div>
        </div>
        <div class="hero-core"><el-icon><DataAnalysis /></el-icon></div>
      </div>
    </section>

    <div class="stat-grid">
      <div v-for="card in statCards" :key="card.label" class="stat-card">
        <div class="stat-label"><el-icon><component :is="card.icon" /></el-icon>{{ card.label }}</div>
        <div class="stat-value">{{ card.value }}</div>
        <div class="stat-foot">{{ card.foot }}</div>
      </div>
    </div>

    <div class="dashboard-grid">
      <section class="panel trend-panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">预约趋势</div>
            <div class="panel-sub">最近 14 天预约提交量</div>
          </div>
          <el-tag size="small" effect="plain" round>按日统计</el-tag>
        </div>
        <BaseChart :option="trendOption" height="286px" />
      </section>

      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">设备分类构成</div>
            <div class="panel-sub">在库设备按类别分布</div>
          </div>
        </div>
        <BaseChart :option="categoryOption" height="286px" />
      </section>
    </div>

    <div class="bottom-grid">
      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">近期预约</div>
            <div class="panel-sub">已批准或正在使用的设备安排</div>
          </div>
          <el-button text type="primary" @click="router.push('/bookings')">查看全部</el-button>
        </div>
        <div v-if="upcoming.length" class="upcoming-list">
          <div v-for="item in upcoming" :key="item.id" class="upcoming-item" @click="router.push('/bookings')">
            <div class="date-chip">
              <strong>{{ dayjs(item.start_time).format('DD') }}</strong>
              <span>{{ dayjs(item.start_time).format('MM月') }}</span>
            </div>
            <div class="upcoming-main">
              <div class="upcoming-title">{{ item.equipment_name }}</div>
              <div class="upcoming-meta">
                <span>{{ item.lab_name }}</span>
                <span>{{ dayjs(item.start_time).format('HH:mm') }} - {{ dayjs(item.end_time).format('HH:mm') }}</span>
                <span>{{ item.user_name }}</span>
              </div>
            </div>
            <StatusPill :label="bookingStatus(item.status).label" :color="bookingStatus(item.status).color" />
          </div>
        </div>
        <div v-else class="empty-state">
          <el-icon><Calendar /></el-icon>
          <div>暂无近期预约</div>
        </div>
      </section>

      <section class="panel rag-panel">
        <div class="rag-top">
          <div class="rag-icon"><el-icon><MagicStick /></el-icon></div>
          <div>
            <div class="panel-title">RAG 知识助手</div>
            <div class="panel-sub">向量检索 + BM25 混合召回</div>
          </div>
        </div>
        <p class="rag-desc">
          已索引 {{ knowledge.documents || 0 }} 篇制度与设备手册，共 {{ knowledge.chunks || 0 }} 个知识片段。
          回答会标注引用来源，便于核对原文。
        </p>
        <div class="rag-stats">
          <div><strong>{{ knowledge.ready_documents || 0 }}</strong><span>可用文档</span></div>
          <div><strong>{{ knowledge.dimensions || 1024 }}</strong><span>向量维度</span></div>
          <div><strong>2</strong><span>召回通道</span></div>
        </div>
        <el-button type="primary" class="rag-btn" @click="router.push('/assistant')">
          开始提问 <el-icon><Right /></el-icon>
        </el-button>
      </section>
    </div>

    <div class="quick-grid">
      <div v-for="item in quickActions" :key="item.title" class="quick-card" @click="router.push(item.path)">
        <div class="quick-icon" :style="{ background: item.bg }"><el-icon><component :is="item.icon" /></el-icon></div>
        <div>
          <strong>{{ item.title }}</strong>
          <span>{{ item.desc }}</span>
        </div>
        <el-icon class="quick-arrow"><ArrowRight /></el-icon>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { bookingApi, knowledgeApi, statsApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { bookingStatus } from '@/utils/format'
import BaseChart from '@/components/BaseChart.vue'
import StatusPill from '@/components/StatusPill.vue'
import type { Booking } from '@/types'

const router = useRouter()
const auth = useAuthStore()
const overview = reactive({
  total_equipment: 0,
  available_equipment: 0,
  maintenance_equipment: 0,
  total_labs: 0,
  total_users: 0,
  total_documents: 0,
  total_bookings: 0,
  today_bookings: 0,
  pending_bookings: 0,
})
const trend = ref<{ label: string; count: number }[]>([])
const category = ref<{ name: string; count: number }[]>([])
const upcoming = ref<Booking[]>([])
const knowledge = reactive<Record<string, any>>({})

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 11) return '早上好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const statCards = computed(() => [
  {
    label: '可预约设备',
    value: overview.available_equipment,
    foot: `设备总数 ${overview.total_equipment} 台 · 维护中 ${overview.maintenance_equipment} 台`,
    icon: 'Cpu',
  },
  {
    label: '今日预约',
    value: overview.today_bookings,
    foot: `累计预约 ${overview.total_bookings} 次`,
    icon: 'Calendar',
  },
  {
    label: auth.isAdmin ? '待审批预约' : '我的待审批',
    value: overview.pending_bookings,
    foot: auth.isAdmin ? '需要及时处理的申请' : '等待管理员审批的申请',
    icon: 'Timer',
  },
  {
    label: '知识库文档',
    value: overview.total_documents,
    foot: `${overview.total_labs} 间实验室 · ${overview.total_users} 位用户`,
    icon: 'Collection',
  },
])

const trendOption = computed(() => ({
  grid: { left: 18, right: 26, top: 30, bottom: 24, containLabel: true },
  tooltip: { trigger: 'axis', borderWidth: 0, backgroundColor: '#0f172a', textStyle: { color: '#e2e8f0', fontSize: 12 } },
  xAxis: {
    type: 'category',
    data: trend.value.map((item) => item.label),
    boundaryGap: false,
    axisLine: { lineStyle: { color: '#e2e8f0' } },
    axisTick: { show: false },
    axisLabel: { color: '#94a3b8', fontSize: 11 },
  },
  yAxis: {
    type: 'value',
    splitLine: { lineStyle: { color: '#f1f5f9' } },
    axisLabel: { color: '#94a3b8', fontSize: 11 },
  },
  series: [
    {
      name: '预约量',
      type: 'line',
      smooth: true,
      symbol: 'circle',
      symbolSize: 6,
      data: trend.value.map((item) => item.count),
      lineStyle: { width: 3, color: '#2563eb' },
      itemStyle: { color: '#2563eb', borderColor: '#fff', borderWidth: 2 },
      areaStyle: {
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: 'rgba(37,99,235,0.26)' },
            { offset: 1, color: 'rgba(37,99,235,0.01)' },
          ],
        },
      },
    },
  ],
}))

const categoryOption = computed(() => ({
  tooltip: { trigger: 'item', borderWidth: 0, backgroundColor: '#0f172a', textStyle: { color: '#e2e8f0', fontSize: 12 } },
  legend: { bottom: 6, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: '#64748b', fontSize: 11 } },
  color: ['#2563eb', '#0ea5e9', '#8b5cf6', '#10b981', '#f59e0b', '#94a3b8'],
  series: [
    {
      type: 'pie',
      radius: ['48%', '70%'],
      center: ['50%', '44%'],
      avoidLabelOverlap: true,
      itemStyle: { borderColor: '#fff', borderWidth: 4, borderRadius: 6 },
      label: { show: false },
      emphasis: { label: { show: true, fontSize: 13, fontWeight: 700, formatter: '{b}\n{c} 台' } },
      data: category.value.map((item) => ({ name: item.name, value: item.count })),
    },
  ],
}))

const quickActions = computed(() => {
  const actions = [
    { title: '设备共享', desc: '查看可预约设备与空闲时段', path: '/equipment', icon: 'Cpu', bg: 'linear-gradient(135deg,#2563eb,#38bdf8)' },
    { title: '我的预约', desc: '签到、签退与取消预约', path: '/bookings', icon: 'Calendar', bg: 'linear-gradient(135deg,#0891b2,#22d3ee)' },
    { title: '智能问答', desc: '查询制度、手册与安全规范', path: '/assistant', icon: 'ChatDotRound', bg: 'linear-gradient(135deg,#7c3aed,#a78bfa)' },
    { title: '统计分析', desc: '设备利用率和预约趋势', path: '/statistics', icon: 'TrendCharts', bg: 'linear-gradient(135deg,#059669,#34d399)' },
  ]
  if (auth.isAdmin) {
    actions.splice(2, 0, { title: '预约审批', desc: '处理待审批的设备申请', path: '/approvals', icon: 'Checked', bg: 'linear-gradient(135deg,#d97706,#fbbf24)' })
  }
  return actions
})

onMounted(async () => {
  const [ov, tr, cat, up, ks] = await Promise.all([
    statsApi.overview(),
    statsApi.trend(14),
    statsApi.category(),
    bookingApi.upcoming(),
    knowledgeApi.stats(),
  ])
  Object.assign(overview, ov.data)
  trend.value = tr.data
  category.value = cat.data
  upcoming.value = up.data
  Object.assign(knowledge, ks.data)
})
</script>

<style scoped>
.hero {
  position: relative;
  display: flex;
  justify-content: space-between;
  gap: 30px;
  min-height: 230px;
  margin-bottom: 20px;
  padding: 34px 38px;
  overflow: hidden;
  color: #e2e8f0;
  border-radius: 24px;
  background: radial-gradient(circle at 15% 10%, #1e3a8a 0%, #0b1220 52%, #070b14 100%);
}

.hero::after {
  content: "";
  position: absolute;
  inset: 0;
  background-image: linear-gradient(rgba(148, 163, 184, 0.06) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.06) 1px, transparent 1px);
  background-size: 44px 44px;
  mask-image: radial-gradient(circle at 80% 40%, #000, transparent 68%);
}

.hero-copy {
  position: relative;
  z-index: 2;
  max-width: 640px;
}

.hero-eyebrow {
  font-size: 12px;
  letter-spacing: 2px;
  color: #7dd3fc;
  font-weight: 700;
}

.hero h1 {
  margin: 12px 0 14px;
  font-size: 30px;
  line-height: 1.45;
  letter-spacing: 0.5px;
}

.hero p {
  margin: 0;
  color: #9fb2d0;
  font-size: 13.5px;
  line-height: 1.9;
}

.hero p b {
  color: #7dd3fc;
  font-size: 15px;
  padding: 0 2px;
}

.hero-actions {
  display: flex;
  gap: 12px;
  margin-top: 24px;
}

.ghost-btn {
  color: #dbeafe !important;
  background: rgba(148, 163, 184, 0.12) !important;
  border-color: rgba(148, 163, 184, 0.25) !important;
}

.hero-visual {
  position: relative;
  z-index: 2;
  width: 340px;
  flex-shrink: 0;
}

.hero-core {
  position: absolute;
  right: 92px;
  top: 54px;
  width: 118px;
  height: 118px;
  border-radius: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 52px;
  color: #e0f2fe;
  background: linear-gradient(145deg, rgba(56, 189, 248, 0.32), rgba(37, 99, 235, 0.16));
  border: 1px solid rgba(125, 211, 252, 0.35);
  box-shadow: 0 26px 60px -30px rgba(56, 189, 248, 0.8);
  backdrop-filter: blur(10px);
}

.ring {
  position: absolute;
  border: 1px solid rgba(125, 211, 252, 0.18);
  border-radius: 50%;
}

.ring-1 {
  width: 250px;
  height: 250px;
  right: 26px;
  top: -10px;
}

.ring-2 {
  width: 330px;
  height: 330px;
  right: 6px;
  top: -50px;
  border-style: dashed;
  opacity: 0.5;
}

.floating-card {
  position: absolute;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 13px;
  border-radius: 12px;
  border: 1px solid rgba(148, 163, 184, 0.18);
  background: rgba(15, 23, 42, 0.62);
  backdrop-filter: blur(10px);
  font-size: 11px;
  color: #94a3b8;
  box-shadow: 0 18px 30px -22px rgba(0, 0, 0, 0.8);
}

.floating-card .el-icon {
  color: #38bdf8;
  font-size: 18px;
}

.floating-card div {
  display: flex;
  flex-direction: column;
}

.floating-card strong {
  color: #f8fafc;
  font-size: 15px;
  line-height: 1.2;
}

.card-a {
  left: 0;
  top: 22px;
}

.card-b {
  right: 0;
  bottom: 12px;
}

.dashboard-grid {
  display: grid;
  grid-template-columns: 1.65fr 1fr;
  gap: 18px;
  margin-bottom: 18px;
}

.trend-panel {
  min-width: 0;
}

.bottom-grid {
  display: grid;
  grid-template-columns: 1.65fr 1fr;
  gap: 18px;
  margin-bottom: 18px;
}

.upcoming-list {
  padding: 10px 14px 14px;
}

.upcoming-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 11px 10px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.18s ease;
}

.upcoming-item:hover {
  background: #f8fbff;
}

.date-chip {
  width: 48px;
  height: 50px;
  border-radius: 12px;
  background: #eff6ff;
  border: 1px solid #dbeafe;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.date-chip strong {
  font-size: 17px;
  color: #1d4ed8;
  line-height: 1.1;
}

.date-chip span {
  font-size: 10px;
  color: #60a5fa;
}

.upcoming-main {
  flex: 1;
  min-width: 0;
}

.upcoming-title {
  font-size: 13.5px;
  font-weight: 700;
  color: #0f172a;
}

.upcoming-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 4px;
  font-size: 11.5px;
  color: #94a3b8;
}

.rag-panel {
  padding: 22px;
  background: linear-gradient(150deg, #ffffff 0%, #f3f8ff 100%);
}

.rag-top {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rag-icon {
  width: 44px;
  height: 44px;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  color: #fff;
  background: linear-gradient(135deg, #7c3aed, #2563eb);
  box-shadow: 0 12px 24px -14px rgba(124, 58, 237, 0.8);
}

.rag-desc {
  margin: 16px 0;
  color: #64748b;
  font-size: 12.5px;
  line-height: 1.9;
}

.rag-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  padding: 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid #e8eef7;
}

.rag-stats div {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
}

.rag-stats strong {
  font-size: 17px;
  color: #1d4ed8;
}

.rag-stats span {
  font-size: 10.5px;
  color: #94a3b8;
}

.rag-btn {
  width: 100%;
  margin-top: 16px;
  border-radius: 10px;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 14px;
}

.quick-card {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 16px 18px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 16px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.quick-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
  border-color: #dbeafe;
}

.quick-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}

.quick-card div:nth-child(2) {
  display: flex;
  flex-direction: column;
  gap: 3px;
  flex: 1;
}

.quick-card strong {
  font-size: 13.5px;
  color: #0f172a;
}

.quick-card span {
  font-size: 11px;
  color: #94a3b8;
}

.quick-arrow {
  color: #cbd5e1;
}

@media (max-width: 1100px) {
  .hero-visual {
    display: none;
  }
  .dashboard-grid,
  .bottom-grid {
    grid-template-columns: 1fr;
  }
}
</style>
