<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'

const props = defineProps<{ title?: string, permissions?: string[] }>()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const form = reactive({ phone: '', code: '' })
const loading = ref(false)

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
    if (props.permissions && !props.permissions.some(p => result.user.permissions?.includes(p))) {
      ElMessage.warning('该账号没有此工作台的访问权限，请联系管理员')
      return
    }
    auth.setLogin(result)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(/^\/[a-z]+(\/|\?|$)/.test(redirect) ? redirect : '/')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-brand">栖程酒店</div>
      <p class="login-subtitle">{{ title || '登录后继续预订或查看订单' }}</p>

      <el-form label-position="top" @submit.prevent="handleSubmit">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="请输入 11 位手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="验证码">
          <el-input v-model="form.code" placeholder="请输入 6 位验证码" maxlength="6" />
        </el-form-item>
        <el-button
          type="primary"
          class="login-btn"
          :loading="loading"
          native-type="submit"
        >
          {{ title ? '登录工作台' : '登录 / 自动注册' }}
        </el-button>
      </el-form>

      <p class="login-hint">{{ title ? '请使用已授权的员工账号。' : '首次登录将自动注册。' }}演示环境请使用本地配置的验证码。</p>
      <router-link v-if="!title" class="quick-links" to="/rooms">返回查房</router-link>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: calc(100vh - 96px);
  border-radius: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: linear-gradient(125deg, #e0ebe3, #faf1dc);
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
