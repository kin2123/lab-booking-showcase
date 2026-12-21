<template>
  <div class="auth-page">
    <section class="side">
      <div class="brand-mark">
        <el-icon><DataAnalysis /></el-icon><span>智约实验室</span>
      </div>
      <h1>创建账号，<br />开启共享实验空间</h1>
      <p>完成注册后即可浏览设备、提交预约，并使用带来源引用的实验室知识问答助手。</p>
      <div class="steps">
        <div class="step"><b>01</b><span>填写基本信息</span></div>
        <div class="step"><b>02</b><span>选择学生或教师身份</span></div>
        <div class="step"><b>03</b><span>登录后预约设备</span></div>
      </div>
    </section>

    <section class="form-panel">
      <div class="form-card">
        <div class="form-head">
          <span class="eyebrow">CREATE ACCOUNT</span>
          <h2>注册新用户</h2>
          <p>请使用真实姓名，便于实验室审核与设备使用记录管理</p>
        </div>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
          <div class="row">
            <el-form-item label="用户名" prop="username">
              <el-input v-model="form.username" size="large" placeholder="字母、数字或下划线" />
            </el-form-item>
            <el-form-item label="身份" prop="role">
              <el-select v-model="form.role" size="large" class="w-full">
                <el-option label="学生" value="student" />
                <el-option label="教师" value="teacher" />
              </el-select>
            </el-form-item>
          </div>
          <div class="row">
            <el-form-item label="真实姓名" prop="real_name">
              <el-input v-model="form.real_name" size="large" placeholder="请输入真实姓名" />
            </el-form-item>
            <el-form-item label="学号 / 工号">
              <el-input v-model="form.student_no" size="large" placeholder="选填" />
            </el-form-item>
          </div>
          <el-form-item label="联系电话">
            <el-input v-model="form.phone" size="large" placeholder="选填" />
          </el-form-item>
          <div class="row">
            <el-form-item label="密码" prop="password">
              <el-input v-model="form.password" size="large" type="password" show-password placeholder="至少 6 位" />
            </el-form-item>
            <el-form-item label="确认密码" prop="confirm">
              <el-input v-model="form.confirm" size="large" type="password" show-password placeholder="再次输入密码" />
            </el-form-item>
          </div>
          <el-button type="primary" size="large" class="submit-btn" :loading="loading" @click="submit">完成注册</el-button>
        </el-form>

        <div class="form-foot">已有账号？<router-link to="/login">返回登录</router-link></div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({
  username: '',
  real_name: '',
  role: 'student',
  student_no: '',
  phone: '',
  password: '',
  confirm: '',
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 32, message: '用户名长度为 3-32 位', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' },
  ],
  real_name: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  password: [{ required: true, min: 6, message: '密码至少 6 位', trigger: 'blur' }],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.password) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const { confirm, ...payload } = form
    await auth.register(payload)
    ElMessage.success('注册成功，已自动登录')
    router.replace('/dashboard')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 0.9fr 1.1fr;
  background: #f6f9ff;
}
.side {
  position: relative;
  padding: 70px 64px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  color: #e2e8f0;
  background: radial-gradient(circle at 25% 20%, #1e3a8a, #0b1220 60%, #070b14);
  overflow: hidden;
}
.side::after {
  content: "";
  position: absolute;
  width: 520px;
  height: 520px;
  right: -220px;
  bottom: -220px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(56, 189, 248, 0.28), transparent 70%);
}
.brand-mark {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 18px;
  font-weight: 700;
  position: relative;
  z-index: 1;
}
.brand-mark .el-icon {
  width: 42px;
  height: 42px;
  border-radius: 13px;
  background: linear-gradient(135deg, #38bdf8, #2563eb);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
}
.side h1 {
  font-size: 38px;
  line-height: 1.45;
  margin: 50px 0 20px;
  position: relative;
  z-index: 1;
}
.side p {
  color: #9fb2d0;
  line-height: 2;
  max-width: 460px;
  position: relative;
  z-index: 1;
}
.steps {
  margin-top: 44px;
  display: grid;
  gap: 16px;
  position: relative;
  z-index: 1;
}
.step {
  display: flex;
  align-items: center;
  gap: 14px;
  color: #cbd5e1;
  font-size: 14px;
}
.step b {
  font-family: Consolas, monospace;
  color: #38bdf8;
  font-size: 13px;
  letter-spacing: 1px;
}
.form-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
}
.form-card {
  width: 100%;
  max-width: 540px;
  padding: 38px 42px 30px;
  background: #fff;
  border: 1px solid #e8eef7;
  border-radius: 26px;
  box-shadow: 0 30px 70px -40px rgba(15, 23, 42, 0.35);
}
.eyebrow {
  font-size: 11px;
  letter-spacing: 3px;
  color: #2563eb;
  font-weight: 700;
}
.form-head h2 {
  margin: 12px 0 8px;
  font-size: 26px;
}
.form-head p {
  margin: 0 0 24px;
  color: #94a3b8;
  font-size: 13px;
}
.row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
.submit-btn {
  width: 100%;
  height: 46px;
  margin-top: 8px;
  border-radius: 12px;
  letter-spacing: 2px;
}
.form-foot {
  margin-top: 22px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}
@media (max-width: 980px) {
  .auth-page {
    grid-template-columns: 1fr;
  }
  .side {
    display: none;
  }
  .row {
    grid-template-columns: 1fr;
  }
}
</style>
