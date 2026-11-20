<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { logout } from '@/api/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const showNav = computed(() => auth.isLoggedIn && route.name !== 'login')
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
  <el-container class="app-shell">
    <el-header v-if="showNav" class="app-header">
      <div class="brand">IntelliHotel</div>
      <el-menu :default-active="activeNav" mode="horizontal" :ellipsis="false" router class="nav">
        <el-menu-item index="/rooms">房型预订</el-menu-item>
        <el-menu-item index="/orders">我的订单</el-menu-item>
        <el-menu-item index="/admin/orders">管理端订单</el-menu-item>
      </el-menu>
      <div class="user-box">
        <span class="username">{{ auth.user?.username || auth.user?.phone }}</span>
        <el-button link type="primary" @click="handleLogout">退出</el-button>
      </div>
    </el-header>
    <el-main class="app-main">
      <router-view />
    </el-main>
  </el-container>
</template>
