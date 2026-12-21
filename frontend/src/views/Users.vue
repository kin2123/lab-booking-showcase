<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h1 class="page-title">用户管理</h1>
        <p class="page-sub">管理平台用户、角色与账号状态；被禁用的账号将无法登录和提交预约。</p>
      </div>
      <el-button type="primary" @click="openCreate"><el-icon><Plus /></el-icon>新增用户</el-button>
    </div>

    <div class="toolbar">
      <el-input v-model="keyword" placeholder="用户名 / 姓名 / 学号" clearable class="search" :prefix-icon="Search" @keyup.enter="load(1)" @clear="load(1)" />
      <el-select v-model="role" placeholder="全部角色" clearable class="filter" @change="load(1)">
        <el-option label="学生" value="student" />
        <el-option label="教师" value="teacher" />
        <el-option label="管理员" value="admin" />
      </el-select>
      <el-select v-model="status" placeholder="全部状态" clearable class="filter" @change="load(1)">
        <el-option label="正常" value="active" />
        <el-option label="已禁用" value="disabled" />
      </el-select>
      <div class="spacer"></div>
      <el-button type="primary" plain @click="load(1)">查询</el-button>
    </div>

    <div class="panel">
      <el-table v-loading="loading" :data="items">
        <el-table-column label="用户" min-width="220">
          <template #default="{ row }">
            <div class="user-cell">
              <div class="avatar" :class="row.role">{{ row.real_name.slice(0, 1) }}</div>
              <div>
                <strong>{{ row.real_name }}</strong>
                <span>@{{ row.username }}<template v-if="row.student_no"> · {{ row.student_no }}</template></span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="110">
          <template #default="{ row }">
            <el-tag :type="row.role === 'admin' ? 'danger' : row.role === 'teacher' ? 'warning' : 'primary'" effect="light" round size="small">
              {{ ROLE_LABELS[row.role] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="联系方式" width="180">
          <template #default="{ row }">
            <div class="contact"><span>{{ row.phone || '-' }}</span><span>{{ row.email || '-' }}</span></div>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="150">
          <template #default="{ row }">{{ formatDate(row.created_at) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <StatusPill :label="row.status === 'active' ? '正常' : '已禁用'" :color="row.status === 'active' ? '#10b981' : '#94a3b8'" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="310" fixed="right">
          <template #default="{ row }">
            <el-dropdown trigger="click" @command="(value: string) => changeRole(row, value)">
              <el-button size="small" text type="primary">角色<el-icon><ArrowDown /></el-icon></el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="student">设为学生</el-dropdown-item>
                  <el-dropdown-item command="teacher">设为教师</el-dropdown-item>
                  <el-dropdown-item command="admin">设为管理员</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <el-button size="small" text @click="resetPassword(row)">重置密码</el-button>
            <el-button size="small" text :type="row.status === 'active' ? 'danger' : 'success'" @click="toggleStatus(row)">
              {{ row.status === 'active' ? '禁用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-state"><el-icon><User /></el-icon><div>暂无用户</div></div>
        </template>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next, total" background @current-change="load" />
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="新增用户" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="form-grid">
          <el-form-item label="用户名" prop="username"><el-input v-model="form.username" /></el-form-item>
          <el-form-item label="真实姓名" prop="real_name"><el-input v-model="form.real_name" /></el-form-item>
          <el-form-item label="角色" prop="role">
            <el-select v-model="form.role" class="w-full">
              <el-option label="学生" value="student" />
              <el-option label="教师" value="teacher" />
              <el-option label="管理员" value="admin" />
            </el-select>
          </el-form-item>
          <el-form-item label="学号 / 工号"><el-input v-model="form.student_no" /></el-form-item>
          <el-form-item label="联系电话"><el-input v-model="form.phone" /></el-form-item>
          <el-form-item label="初始密码" prop="password"><el-input v-model="form.password" type="password" show-password /></el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">创建用户</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { userApi } from '@/api'
import { formatDate, ROLE_LABELS } from '@/utils/format'
import StatusPill from '@/components/StatusPill.vue'
import type { UserInfo } from '@/types'

const items = ref<UserInfo[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const keyword = ref('')
const role = ref('')
const status = ref('')
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<any>({ username: '', real_name: '', role: 'student', student_no: '', phone: '', password: '' })

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  real_name: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  password: [{ required: true, min: 6, message: '密码至少 6 位', trigger: 'blur' }],
}

async function load(targetPage = 1) {
  loading.value = true
  page.value = targetPage
  try {
    const { data } = await userApi.list({
      keyword: keyword.value || undefined,
      role: role.value || undefined,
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
  Object.assign(form, { username: '', real_name: '', role: 'student', student_no: '', phone: '', password: '' })
  dialogVisible.value = true
}

async function save() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await userApi.create({ ...form })
    ElMessage.success('用户已创建')
    dialogVisible.value = false
    load(1)
  } finally {
    saving.value = false
  }
}

async function changeRole(row: UserInfo, value: string) {
  await ElMessageBox.confirm(`确定将「${row.real_name}」的角色改为${ROLE_LABELS[value]}吗？`, '修改角色', { type: 'warning' })
  await userApi.setRole(row.id, value)
  ElMessage.success('角色已更新')
  load(page.value)
}

async function resetPassword(row: UserInfo) {
  const { value } = await ElMessageBox.prompt(`为「${row.real_name}」设置新密码`, '重置密码', {
    inputType: 'password',
    inputPattern: /^.{6,64}$/,
    inputErrorMessage: '密码需为 6-64 位',
    confirmButtonText: '确认重置',
  })
  await userApi.resetPassword(row.id, value)
  ElMessage.success('密码已重置，该用户需要重新登录')
}

async function toggleStatus(row: UserInfo) {
  const next = row.status === 'active' ? 'disabled' : 'active'
  await ElMessageBox.confirm(`确定${next === 'disabled' ? '禁用' : '启用'}账号「${row.username}」吗？`, '修改状态', { type: 'warning' })
  await userApi.setStatus(row.id, next)
  ElMessage.success('状态已更新')
  load(page.value)
}

onMounted(() => load(1))
</script>

<style scoped>
.search {
  width: 260px;
}
.filter {
  width: 140px;
}
.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}
.avatar {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 13px;
  background: #eff6ff;
  color: #1d4ed8;
}
.avatar.teacher {
  background: #fffbeb;
  color: #b45309;
}
.avatar.admin {
  background: #fef2f2;
  color: #b91c1c;
}
.user-cell div:last-child {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.user-cell strong {
  font-size: 13px;
  color: #0f172a;
}
.user-cell span {
  font-size: 10.5px;
  color: #94a3b8;
}
.contact {
  display: flex;
  flex-direction: column;
  gap: 2px;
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
