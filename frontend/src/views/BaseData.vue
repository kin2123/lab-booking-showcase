<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">实验室与分类</h1>
        <p class="page-sub">维护实验室开放时间、容量和设备分类，为预约时段校验提供基础数据。</p>
      </div>
    </div>

    <div class="panel">
      <div class="tabs-wrap">
        <el-radio-group v-model="tab">
          <el-radio-button value="labs">实验室</el-radio-button>
          <el-radio-button value="categories">设备分类</el-radio-button>
        </el-radio-group>
        <el-button type="primary" @click="tab === 'labs' ? openLab() : openCategory()">
          <el-icon><Plus /></el-icon>{{ tab === 'labs' ? '新增实验室' : '新增分类' }}
        </el-button>
      </div>

      <el-table v-if="tab === 'labs'" v-loading="loading" :data="labs">
        <el-table-column label="实验室" min-width="190">
          <template #default="{ row }">
            <div class="lab-cell">
              <div class="lab-icon"><el-icon><OfficeBuilding /></el-icon></div>
              <div><strong>{{ row.name }}</strong><span class="mono">{{ row.code }}</span></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="位置" width="130">
          <template #default="{ row }">{{ row.building }} - {{ row.room }}</template>
        </el-table-column>
        <el-table-column label="开放时间" width="150">
          <template #default="{ row }">{{ row.open_time.slice(0, 5) }} - {{ row.close_time.slice(0, 5) }}</template>
        </el-table-column>
        <el-table-column label="容量" width="80" align="center" prop="capacity" />
        <el-table-column label="设备数" width="80" align="center" prop="equipment_count" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'open' ? 'success' : 'info'" effect="light" round>
              {{ row.status === 'open' ? '开放' : '关闭' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="描述" min-width="180" show-overflow-tooltip prop="description" />
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button size="small" text type="primary" @click="openLab(row)">编辑</el-button>
            <el-button size="small" text type="danger" @click="removeLab(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-table v-else v-loading="loading" :data="categories">
        <el-table-column label="分类名称" min-width="200" prop="name" />
        <el-table-column label="说明" min-width="300" prop="description" />
        <el-table-column label="设备数量" width="110" align="center" prop="equipment_count" />
        <el-table-column label="排序" width="90" align="center" prop="sort_order" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button size="small" text type="primary" @click="openCategory(row)">编辑</el-button>
            <el-button size="small" text type="danger" @click="removeCategory(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="labVisible" :title="editingLab ? '编辑实验室' : '新增实验室'" width="560px">
      <el-form :model="labForm" label-position="top">
        <div class="form-grid">
          <el-form-item label="名称"><el-input v-model="labForm.name" /></el-form-item>
          <el-form-item label="编号"><el-input v-model="labForm.code" placeholder="如 LAB-D402" /></el-form-item>
          <el-form-item label="楼栋"><el-input v-model="labForm.building" placeholder="如 F2" /></el-form-item>
          <el-form-item label="房间"><el-input v-model="labForm.room" placeholder="如 A201" /></el-form-item>
          <el-form-item label="容量"><el-input-number v-model="labForm.capacity" :min="1" :max="200" class="w-full" /></el-form-item>
          <el-form-item label="状态">
            <el-select v-model="labForm.status" class="w-full">
              <el-option label="开放" value="open" />
              <el-option label="关闭" value="closed" />
            </el-select>
          </el-form-item>
          <el-form-item label="开放时间">
            <el-time-picker v-model="labForm.open_time" value-format="HH:mm:ss" format="HH:mm" class="w-full" />
          </el-form-item>
          <el-form-item label="关闭时间">
            <el-time-picker v-model="labForm.close_time" value-format="HH:mm:ss" format="HH:mm" class="w-full" />
          </el-form-item>
        </div>
        <el-form-item label="描述"><el-input v-model="labForm.description" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="labVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveLab">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="categoryVisible" :title="editingCategory ? '编辑分类' : '新增分类'" width="440px">
      <el-form :model="categoryForm" label-position="top">
        <el-form-item label="分类名称"><el-input v-model="categoryForm.name" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="categoryForm.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="categoryForm.sort_order" :min="0" :max="99" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveCategory">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { categoryApi, labApi } from '@/api'
import type { Category, Lab } from '@/types'

const tab = ref('labs')
const labs = ref<Lab[]>([])
const categories = ref<Category[]>([])
const loading = ref(false)
const labVisible = ref(false)
const categoryVisible = ref(false)
const saving = ref(false)
const editingLab = ref<Lab | null>(null)
const editingCategory = ref<Category | null>(null)

const labForm = reactive<any>({
  name: '', code: '', building: '', room: '', capacity: 30,
  open_time: '08:00:00', close_time: '20:00:00', description: '', status: 'open',
})
const categoryForm = reactive<any>({ name: '', description: '', sort_order: 0 })

async function load() {
  loading.value = true
  try {
    const [lab, cat] = await Promise.all([labApi.list(), categoryApi.list()])
    labs.value = lab.data
    categories.value = cat.data
  } finally {
    loading.value = false
  }
}

function openLab(row?: Lab) {
  editingLab.value = row || null
  Object.assign(labForm, row ? { ...row } : {
    name: '', code: '', building: '', room: '', capacity: 30,
    open_time: '08:00:00', close_time: '20:00:00', description: '', status: 'open',
  })
  labVisible.value = true
}

async function saveLab() {
  saving.value = true
  try {
    if (editingLab.value) await labApi.update(editingLab.value.id, { ...labForm })
    else await labApi.create({ ...labForm })
    ElMessage.success('实验室信息已保存')
    labVisible.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function removeLab(row: Lab) {
  await ElMessageBox.confirm(`确定删除实验室「${row.name}」吗？`, '删除实验室', { type: 'warning' })
  await labApi.remove(row.id)
  ElMessage.success('实验室已删除')
  load()
}

function openCategory(row?: Category) {
  editingCategory.value = row || null
  Object.assign(categoryForm, row ? { ...row } : { name: '', description: '', sort_order: 0 })
  categoryVisible.value = true
}

async function saveCategory() {
  saving.value = true
  try {
    if (editingCategory.value) await categoryApi.update(editingCategory.value.id, { ...categoryForm })
    else await categoryApi.create({ ...categoryForm })
    ElMessage.success('分类信息已保存')
    categoryVisible.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function removeCategory(row: Category) {
  await ElMessageBox.confirm(`确定删除分类「${row.name}」吗？`, '删除分类', { type: 'warning' })
  await categoryApi.remove(row.id)
  ElMessage.success('分类已删除')
  load()
}

onMounted(load)
</script>

<style scoped>
.tabs-wrap {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
}
.lab-cell {
  display: flex;
  align-items: center;
  gap: 11px;
}
.lab-icon {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}
.lab-cell div:last-child {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.lab-cell strong {
  font-size: 13px;
  color: #0f172a;
}
.lab-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 14px;
}
</style>
