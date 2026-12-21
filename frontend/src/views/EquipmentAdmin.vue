<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">设备管理</h1>
        <p class="page-sub">维护设备台账、技术参数、预约规则与运行状态，所有变更实时同步到共享页面。</p>
      </div>
      <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon>新增设备</el-button>
    </div>

    <div class="toolbar">
      <el-input v-model="keyword" placeholder="设备名称 / 编号 / 品牌" clearable class="search" :prefix-icon="Search" @keyup.enter="load(1)" @clear="load(1)" />
      <el-select v-model="categoryId" placeholder="全部分类" clearable class="filter" @change="load(1)">
        <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
      </el-select>
      <el-select v-model="status" placeholder="全部状态" clearable class="filter" @change="load(1)">
        <el-option label="可预约" value="available" />
        <el-option label="维护中" value="maintenance" />
        <el-option label="已停用" value="disabled" />
      </el-select>
      <div class="spacer"></div>
      <el-button type="primary" plain @click="load(1)">查询</el-button>
    </div>

    <div class="panel">
      <el-table v-loading="loading" :data="items">
        <el-table-column label="设备" min-width="240">
          <template #default="{ row }">
            <div class="eq-cell">
              <CategoryIcon :name="row.category_name" :size="38" />
              <div>
                <strong>{{ row.name }}</strong>
                <span>{{ row.code }} · {{ row.brand }} {{ row.model }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="category_name" label="分类" width="110" />
        <el-table-column label="实验室" min-width="150">
          <template #default="{ row }">{{ row.lab_name }}<div class="sub">{{ row.lab_room }}</div></template>
        </el-table-column>
        <el-table-column label="预约规则" width="140">
          <template #default="{ row }">
            <div class="sub">最长 {{ row.max_hours }} 小时</div>
            <div class="sub">提前 {{ row.advance_days }} 天</div>
          </template>
        </el-table-column>
        <el-table-column label="预约次数" width="90" align="center" prop="booking_count" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <StatusPill :label="equipmentStatus(row.status).label" :color="equipmentStatus(row.status).color" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button size="small" text type="primary" @click="openEdit(row)">编辑</el-button>
            <el-dropdown trigger="click" @command="(value: string) => changeStatus(row, value)">
              <el-button size="small" text>状态<el-icon><ArrowDown /></el-icon></el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="available">设为可预约</el-dropdown-item>
                  <el-dropdown-item command="maintenance">设为维护中</el-dropdown-item>
                  <el-dropdown-item command="disabled">设为停用</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <el-button size="small" text type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-state"><el-icon><Cpu /></el-icon><div>暂无设备数据</div></div>
        </template>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next, total" background @current-change="load" />
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑设备' : '新增设备'" width="680px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="form-grid">
          <el-form-item label="设备编号" prop="code"><el-input v-model="form.code" placeholder="如 EQ-1022" /></el-form-item>
          <el-form-item label="设备名称" prop="name"><el-input v-model="form.name" /></el-form-item>
          <el-form-item label="所属分类" prop="category_id">
            <el-select v-model="form.category_id" class="w-full">
              <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="所属实验室" prop="lab_id">
            <el-select v-model="form.lab_id" class="w-full">
              <el-option v-for="item in labs" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="品牌"><el-input v-model="form.brand" /></el-form-item>
          <el-form-item label="型号"><el-input v-model="form.model" /></el-form-item>
          <el-form-item label="单次最长时长（小时）"><el-input-number v-model="form.max_hours" :min="1" :max="24" class="w-full" /></el-form-item>
          <el-form-item label="最大提前预约（天）"><el-input-number v-model="form.advance_days" :min="1" :max="60" class="w-full" /></el-form-item>
          <el-form-item label="设备状态">
            <el-select v-model="form.status" class="w-full">
              <el-option label="可预约" value="available" />
              <el-option label="维护中" value="maintenance" />
              <el-option label="已停用" value="disabled" />
            </el-select>
          </el-form-item>
          <el-form-item label="保管人"><el-input v-model="form.custodian" /></el-form-item>
        </div>
        <el-form-item label="设备简介"><el-input v-model="form.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="技术参数（每行一个“名称: 值”）">
          <el-input v-model="specsText" type="textarea" :rows="4" placeholder="最高转速: 15000 r/min&#10;温控范围: -10~40 ℃" />
        </el-form-item>
        <el-form-item label="预约审核">
          <el-switch v-model="form.requires_approval" active-text="需要管理员审批" inactive-text="自动通过" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { categoryApi, equipmentApi, labApi } from '@/api'
import { equipmentStatus } from '@/utils/format'
import CategoryIcon from '@/components/CategoryIcon.vue'
import StatusPill from '@/components/StatusPill.vue'
import type { Category, Equipment, Lab } from '@/types'

const items = ref<Equipment[]>([])
const categories = ref<Category[]>([])
const labs = ref<Lab[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const keyword = ref('')
const categoryId = ref<number>()
const status = ref('')
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const editing = ref<Equipment | null>(null)
const formRef = ref<FormInstance>()
const specsText = ref('')

const emptyForm = () => ({
  code: '',
  name: '',
  category_id: undefined as number | undefined,
  lab_id: undefined as number | undefined,
  brand: '',
  model: '',
  description: '',
  status: 'available',
  max_hours: 4,
  advance_days: 7,
  requires_approval: true,
  custodian: '实验室管理员',
})
const form = reactive<any>(emptyForm())

const rules: FormRules = {
  code: [{ required: true, message: '请输入设备编号', trigger: 'blur' }],
  name: [{ required: true, message: '请输入设备名称', trigger: 'blur' }],
  category_id: [{ required: true, message: '请选择分类', trigger: 'change' }],
  lab_id: [{ required: true, message: '请选择实验室', trigger: 'change' }],
}

async function load(targetPage = 1) {
  loading.value = true
  page.value = targetPage
  try {
    const { data } = await equipmentApi.list({
      keyword: keyword.value || undefined,
      category_id: categoryId.value,
      status: status.value || undefined,
      page: targetPage,
      page_size: pageSize,
    })
    items.value = data.items
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editing.value = null
  Object.assign(form, emptyForm())
  specsText.value = ''
  dialogVisible.value = true
}

function openEdit(row: Equipment) {
  editing.value = row
  Object.assign(form, {
    code: row.code,
    name: row.name,
    category_id: row.category_id,
    lab_id: row.lab_id,
    brand: row.brand,
    model: row.model,
    description: row.description,
    status: row.status,
    max_hours: row.max_hours,
    advance_days: row.advance_days,
    requires_approval: row.requires_approval,
    custodian: row.custodian,
  })
  try {
    const parsed = JSON.parse(row.specs || '{}')
    specsText.value = Object.entries(parsed).map(([key, value]) => `${key}: ${value}`).join('\n')
  } catch {
    specsText.value = row.specs || ''
  }
  dialogVisible.value = true
}

function buildSpecs() {
  const result: Record<string, string> = {}
  specsText.value.split('\n').forEach((line) => {
    const index = line.indexOf(':')
    if (index > 0) {
      result[line.slice(0, index).trim()] = line.slice(index + 1).trim()
    }
  })
  return JSON.stringify(result)
}

async function save() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = { ...form, specs: buildSpecs() }
    if (editing.value) {
      await equipmentApi.update(editing.value.id, payload)
      ElMessage.success('设备信息已更新')
    } else {
      await equipmentApi.create(payload)
      ElMessage.success('设备已新增')
    }
    dialogVisible.value = false
    load(page.value)
  } finally {
    saving.value = false
  }
}

async function changeStatus(row: Equipment, value: string) {
  await equipmentApi.setStatus(row.id, value)
  ElMessage.success('设备状态已更新')
  load(page.value)
}

async function remove(row: Equipment) {
  await ElMessageBox.confirm(`确定删除设备「${row.name}」吗？已有预约的设备无法删除。`, '删除设备', { type: 'warning' })
  await equipmentApi.remove(row.id)
  ElMessage.success('设备已删除')
  load(page.value)
}

onMounted(async () => {
  const [cat, lab] = await Promise.all([categoryApi.list(), labApi.list()])
  categories.value = cat.data
  labs.value = lab.data
  load(1)
})
</script>

<style scoped>
.search {
  width: 260px;
}
.filter {
  width: 150px;
}
.eq-cell {
  display: flex;
  align-items: center;
  gap: 11px;
}
.eq-cell div:last-child {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.eq-cell strong {
  font-size: 13px;
  color: #0f172a;
}
.eq-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}
.sub {
  font-size: 10.5px;
  color: #94a3b8;
}
.pager {
  display: flex;
  justify-content: flex-end;
  padding: 16px 20px;
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 14px;
}
</style>
