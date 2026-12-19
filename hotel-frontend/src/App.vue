<script setup lang="ts">
import { computed } from 'vue'
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { logout } from '@/api/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const showNav = computed(() => route.name !== 'login')
const activeNav = computed(() => {
  if (route.path.startsWith('/admin')) return '/admin/orders'
  if (route.path.startsWith('/orders')) return '/orders'
  return '/rooms'
})

async function handleLogout() {
  try {
    await logout()
  } catch {
    // 后端不可用时也允许本地退出
  }
  auth.clear()
  ElMessage.success('已退出登录')
  router.push({ name: 'login' })
}
</script>

<template>
  <el-config-provider :locale="zhCn">
  <el-container class="app-shell">
    <el-header v-if="showNav" class="app-header">
      <router-link class="brand" to="/rooms">
        <svg viewBox="0 0 40 40" width="37" height="37" aria-hidden="true">
          <rect width="40" height="40" fill="currentColor" rx="12"/>
          <path d="M7 22 20 9l13 13M11 21v9h18v-9M16 30V20h8v10" stroke="#fff4db" fill="none" stroke-width="2"/>
          <circle cx="29" cy="11" r="3" fill="#f7b363"/>
        </svg>
        栖程酒店
      </router-link>
      <el-menu :default-active="activeNav" mode="horizontal" :ellipsis="false" router class="nav">
        <el-menu-item index="/rooms">房型预订</el-menu-item>
        <el-menu-item index="/orders">我的订单</el-menu-item>
        <el-menu-item v-if="auth.canManage" index="/admin/orders">前台管理</el-menu-item>
      </el-menu>
      <div v-if="auth.isLoggedIn" class="user-box">
        <span class="username">{{ auth.user?.username || auth.user?.phone }}</span>
        <el-button link type="primary" @click="handleLogout">退出</el-button>
      </div>
      <el-button v-else type="primary" @click="router.push({ name: 'login', query: { redirect: route.fullPath } })">登录</el-button>
    </el-header>
    <el-main class="app-main">
      <router-view :key="route.path" />
    </el-main>
  </el-container>
  </el-config-provider>
</template>
