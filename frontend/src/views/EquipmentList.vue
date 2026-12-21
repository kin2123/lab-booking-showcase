<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">设备共享</h1>
        <p class="page-sub">浏览实验室开放设备，查看技术参数与空闲时段，在线提交预约申请。</p>
      </div>
      <el-button v-if="auth.isAdmin" type="primary" @click="router.push('/equipment-admin')">
        <el-icon><Plus /></el-icon>新增设备
      </el-button>
    </div>

    <div class="toolbar">
      <el-input
        v-model="filters.keyword"
        placeholder="搜索设备名称、编号、品牌或型号"
        clearable
        class="search-input"
        :prefix-icon="Search"
        @keyup.enter="load(1)"
        @clear="load(1)"
      />
      <el-select v-model="filters.category_id" placeholder="全部分类" clearable class="filter-select" @change="load(1)">
        <el-option v-for="item in categories" :key="item.id" :label="`${item.name}（${item.equipment_count}）`" :value="item.id" />
      </el-select>
      <el-select v-model="filters.lab_id" placeholder="全部实验室" clearable class="filter-select" @change="load(1)">
        <el-option v-for="item in labs" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-select v-model="filters.status" placeholder="全部状态" clearable class="filter-select" @change="load(1)">
        <el-option label="可预约" value="available" />
        <el-option label="维护中" value="maintenance" />
        <el-option label="已停用" value="disabled" />
      </el-select>
      <div class="spacer"></div>
      <el-button :icon="Refresh" circle @click="load(page)" />
      <el-button type="primary" plain @click="load(1)">查询</el-button>
    </div>

    <div class="result-line">
      <span>共找到 <b>{{ total }}</b> 台设备</span>
      <span class="soft">数据来自实验室设备台账</span>
    </div>

    <div v-loading="loading" class="equipment-grid">
      <article v-for="item in items" :key="item.id" class="equipment-card" @click="openDetail(item.id)">
        <div class="card-top">
          <CategoryIcon :name="item.category_name" :size="52" />
          <StatusPill :label="equipmentStatus(item.status).label" :color="equipmentStatus(item.status).color" />
        </div>
        <div class="card-body">
          <div class="eq-name">{{ item.name }}</div>
          <div class="eq-code">{{ item.code }} · {{ item.brand }} {{ item.model }}</div>
          <p class="eq-desc">{{ item.description }}</p>
          <div class="eq-tags">
            <span class="tag"><el-icon><OfficeBuilding /></el-icon>{{ item.lab_name }}</span>
            <span class="tag"><el-icon><Location /></el-icon>{{ item.lab_room }}</span>
            <span class="tag"><el-icon><Clock /></el-icon>最长 {{ item.max_hours }} 小时</span>
          </div>
        </div>
        <div class="card-foot">
          <span class="booking-count"><el-icon><Calendar /></el-icon>累计 {{ item.booking_count }} 次预约</span>
          <div class="card-actions">
            <el-button size="small" text type="primary" @click.stop="openDetail(item.id)">详情</el-button>
            <el-button
              size="small"
              type="primary"
              :disabled="item.status !== 'available'"
              @click.stop="openDetail(item.id, true)"
            >立即预约</el-button>
          </div>
        </div>
      </article>
    </div>

    <div v-if="!loading && !items.length" class="empty-state panel">
      <el-icon><Search /></el-icon>
      <div>没有找到匹配的设备，请调整筛选条件</div>
    </div>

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
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Search, Refresh } from '@element-plus/icons-vue'
import { categoryApi, equipmentApi, labApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { equipmentStatus } from '@/utils/format'
import CategoryIcon from '@/components/CategoryIcon.vue'
import StatusPill from '@/components/StatusPill.vue'
import type { Category, Equipment, Lab } from '@/types'

const router = useRouter()
const auth = useAuthStore()
const items = ref<Equipment[]>([])
const categories = ref<Category[]>([])
const labs = ref<Lab[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(false)
const filters = reactive({ keyword: '', category_id: undefined as number | undefined, lab_id: undefined as number | undefined, status: '' })

async function load(targetPage = 1) {
  loading.value = true
  page.value = targetPage
  try {
    const { data } = await equipmentApi.list({
      keyword: filters.keyword || undefined,
      category_id: filters.category_id,
      lab_id: filters.lab_id,
      status: filters.status || undefined,
      page: targetPage,
      page_size: pageSize,
    })
    items.value = data.items
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function openDetail(id: number, book = false) {
  router.push({ path: `/equipment/${id}`, query: book ? { book: '1' } : {} })
}

onMounted(async () => {
  const [cat, lab] = await Promise.all([categoryApi.list(), labApi.list()])
  categories.value = cat.data
  labs.value = lab.data
  load(1)
})
</script>

<style scoped>
.search-input {
  width: 320px;
}

.filter-select {
  width: 160px;
}

.result-line {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 0 4px 14px;
  color: #64748b;
  font-size: 12.5px;
}

.result-line b {
  color: #1d4ed8;
  font-size: 15px;
}

.equipment-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(330px, 1fr));
  gap: 16px;
  min-height: 200px;
}

.equipment-card {
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 18px;
  cursor: pointer;
  transition: all 0.22s ease;
  overflow: hidden;
}

.equipment-card:hover {
  transform: translateY(-3px);
  border-color: #bfdbfe;
  box-shadow: 0 20px 40px -24px rgba(37, 99, 235, 0.45);
}

.card-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  padding: 20px 20px 0;
}

.card-body {
  padding: 14px 20px 4px;
  flex: 1;
}

.eq-name {
  font-size: 16px;
  font-weight: 700;
  color: #0f172a;
  letter-spacing: 0.2px;
}

.eq-code {
  margin-top: 4px;
  font-size: 11.5px;
  color: #94a3b8;
  font-family: Consolas, monospace;
}

.eq-desc {
  margin: 10px 0 12px;
  min-height: 40px;
  color: #64748b;
  font-size: 12px;
  line-height: 1.75;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.eq-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border-radius: 7px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  color: #64748b;
  font-size: 10.5px;
}

.tag .el-icon {
  font-size: 11px;
  color: #94a3b8;
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  margin-top: 12px;
  border-top: 1px solid #f1f5f9;
  background: #fcfdff;
}

.booking-count {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 10.5px;
  color: #94a3b8;
}

.card-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 22px;
}

@media (max-width: 760px) {
  .search-input,
  .filter-select {
    width: 100%;
  }
}
</style>
