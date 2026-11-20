<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const form = reactive({ phone: '', code: '123456' })
const loading = ref(false)

function fillAdmin() {
  form.phone = '13800001111'
  form.code = '123456'
}

function fillRandom() {
  form.phone = '139' + String(Math.floor(100000000 + Math.random() * 900000000))
  form.code = '123456'
}

async function handleSubmit() {
  if (!/^1\d{10}$/.test(form.phone)) {
    ElMessage.warning('请输入 11 位手机号')
    return
  }
  if (!form.code) {
    ElMessage.warning('请输入验证码')
    return
  }
  loading.value = true
  try {
    const result = await login(form.phone, form.code)
    auth.setLogin(result)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/rooms'
    router.push(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-brand">IntelliHotel</div>
      <p class="login-subtitle">智能酒店预订系统 · 演示版</p>

      <el-form label-position="top" @submit.prevent="handleSubmit">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入 11 位手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="验证码">
          <el-input v-model="form.code" placeholder="演示验证码 123456" maxlength="6" />
        </el-form-item>
        <el-button
          type="primary"
          class="login-btn"
          :loading="loading"
          @click="handleSubmit"
        >
          登录 / 自动注册
        </el-button>
      </el-form>

      <div class="quick-links">
        <el-button link type="primary" @click="fillAdmin">管理员演示账号</el-button>
        <el-button link type="primary" @click="fillRandom">随机新用户</el-button>
      </div>
      <p class="login-hint">演示验证码固定为 123456；新手机号将自动注册为普通用户。</p>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: calc(100vh - 96px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: linear-gradient(135deg, #eef2f7 0%, #dbe6f3 100%);
}

.login-card {
  width: 100%;
  max-width: 420px;
  background: #fff;
  border-radius: 14px;
  padding: 32px;
  box-shadow: 0 18px 40px rgba(31, 58, 95, 0.12);
}

.login-brand {
  font-size: 26px;
  font-weight: 700;
  color: var(--brand);
  text-align: center;
}

.login-subtitle {
  margin: 8px 0 24px;
  text-align: center;
  color: var(--muted);
  font-size: 14px;
}

.login-btn {
  width: 100%;
  height: 42px;
  margin-top: 4px;
}

.quick-links {
  display: flex;
  justify-content: center;
  gap: 16px;
  margin-top: 12px;
}

.login-hint {
  margin: 16px 0 0;
  font-size: 12px;
  color: var(--muted);
  text-align: center;
  line-height: 1.6;
}
</style>
