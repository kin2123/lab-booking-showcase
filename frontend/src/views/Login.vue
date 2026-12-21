<template>
  <div class="auth-page">
    <section class="brand-panel">
      <div class="brand-inner">
        <div class="brand-mark">
          <el-icon><DataAnalysis /></el-icon>
          <span>智约实验室</span>
        </div>
        <h1>让每一次实验<br /><em>都有据可依</em></h1>
        <p class="brand-desc">
          面向高校实验室的设备预约与知识问答平台。统一管理设备档案、预约审批与使用记录，
          并以检索增强生成技术让制度与操作规程随问随答。
        </p>
        <div class="brand-points">
          <div class="point"><el-icon><Calendar /></el-icon><span>时段冲突自动检测</span></div>
          <div class="point"><el-icon><Checked /></el-icon><span>预约审批全程留痕</span></div>
          <div class="point"><el-icon><ChatDotRound /></el-icon><span>RAG 知识库带引用回答</span></div>
        </div>
        <div class="brand-meta">
          <span>实验室管理中心</span>
          <span class="dot"></span>
          <span>设备共享 · 安全规范 · 智能问答</span>
        </div>
      </div>
      <div class="orb orb-a"></div>
      <div class="orb orb-b"></div>
      <div class="grid-mask"></div>
    </section>

    <section class="form-panel">
      <div class="form-card">
        <div class="form-head">
          <span class="eyebrow">WELCOME BACK</span>
          <h2>登录系统</h2>
          <p>使用校园账号进入设备共享与知识问答空间</p>
        </div>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" size="large" placeholder="请输入用户名" :prefix-icon="User" />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              size="large"
              type="password"
              show-password
              placeholder="请输入密码"
              :prefix-icon="Lock"
            />
          </el-form-item>
          <el-button type="primary" size="large" class="submit-btn" :loading="loading" @click="submit">
            进入系统
          </el-button>
        </el-form>

        <div class="form-foot">
          还没有账号？<router-link to="/register">注册新用户</router-link>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const formRef = ref<FormInstance>()
const loading = ref(false)
// 不要在源码里预填任何真实账号口令：仓库一旦公开，等同于把管理员密码公开。
const form = reactive({ username: '', password: '' })

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const user = await auth.login(form.username, form.password)
    ElMessage.success(`欢迎回来，${user.real_name}`)
    const redirect = (route.query.redirect as string) || '/dashboard'
    router.replace(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page {
  display: grid;
  grid-template-columns: 1.1fr 1fr;
  min-height: 100vh;
  background: #f6f9ff;
}

.brand-panel {
  position: relative;
  overflow: hidden;
  padding: 64px 72px;
  display: flex;
  align-items: center;
  color: #fff;
  background: radial-gradient(circle at 20% 20%, #1e3a8a 0%, #0b1220 55%, #070b14 100%);
}

.brand-inner {
  position: relative;
  z-index: 2;
  max-width: 560px;
}

.brand-mark {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 1px;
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
  box-shadow: 0 12px 30px -12px rgba(56, 189, 248, 0.9);
}

h1 {
  margin: 54px 0 22px;
  font-size: 46px;
  line-height: 1.32;
  letter-spacing: 1px;
  font-weight: 800;
}

h1 em {
  font-style: normal;
  background: linear-gradient(100deg, #7dd3fc, #60a5fa 45%, #a5b4fc);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.brand-desc {
  margin: 0;
  color: #b6c6e3;
  font-size: 15px;
  line-height: 2;
  max-width: 520px;
}

.brand-points {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 36px;
}

.point {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 14px;
  border: 1px solid rgba(148, 163, 184, 0.24);
  background: rgba(15, 23, 42, 0.45);
  border-radius: 999px;
  font-size: 13px;
  color: #dbeafe;
  backdrop-filter: blur(8px);
}

.point .el-icon {
  color: #38bdf8;
}

.brand-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 70px;
  color: #64748b;
  font-size: 12px;
  letter-spacing: 0.5px;
}

.dot {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: #334155;
}

.orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(6px);
  opacity: 0.8;
}

.orb-a {
  width: 420px;
  height: 420px;
  right: -120px;
  top: -120px;
  background: radial-gradient(circle, rgba(37, 99, 235, 0.55), transparent 66%);
}

.orb-b {
  width: 520px;
  height: 520px;
  left: -160px;
  bottom: -220px;
  background: radial-gradient(circle, rgba(14, 165, 233, 0.32), transparent 68%);
}

.grid-mask {
  position: absolute;
  inset: 0;
  background-image: linear-gradient(rgba(148, 163, 184, 0.08) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.08) 1px, transparent 1px);
  background-size: 46px 46px;
  mask-image: radial-gradient(circle at 60% 40%, #000, transparent 72%);
}

.form-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
}

.form-card {
  width: 100%;
  max-width: 430px;
  padding: 40px 42px 34px;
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
  font-size: 28px;
  letter-spacing: 0.5px;
}

.form-head p {
  margin: 0 0 26px;
  color: #94a3b8;
  font-size: 13px;
}

.submit-btn {
  width: 100%;
  height: 46px;
  margin-top: 6px;
  font-size: 15px;
  letter-spacing: 2px;
  border-radius: 12px;
}

.form-foot {
  margin-top: 24px;
  text-align: center;
  color: #94a3b8;
  font-size: 13px;
}

@media (max-width: 980px) {
  .auth-page {
    grid-template-columns: 1fr;
  }
  .brand-panel {
    display: none;
  }
}
</style>
