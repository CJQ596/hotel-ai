<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useAuthStore } from '@/stores/auth'
import { signOut } from '@/staff'
const auth = useAuthStore()
</script>

<template>
  <el-config-provider :locale="zhCn">
    <router-view v-if="$route.name === 'login'"/>
    <main v-else class="work">
      <header>
        <div><strong>栖程 · 保洁</strong><span>{{ auth.user?.username || auth.user?.phone }}</span></div>
        <el-button link @click="signOut">退出</el-button>
      </header>
      <router-view :key="$route.path"/>
      <nav>
        <router-link to="/tasks">
          <svg viewBox="0 0 24 24"><path d="M5 5h14v16H5zM8 3h8v4H8zM8 13l3 3 5-6"/></svg>我的工作
        </router-link>
        <router-link to="/history">
          <svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 6v6l4 3"/></svg>完成记录
        </router-link>
      </nav>
    </main>
  </el-config-provider>
</template>

<style scoped>
.work { max-width:580px; margin:auto; padding:0 16px calc(100px + env(safe-area-inset-bottom)) }
header,nav,a,header div { display:flex; align-items:center; gap:14px }
header { padding:16px 2px; justify-content:space-between; color:var(--brand) }
span { font-size:13px; color:var(--muted); overflow-wrap:anywhere }
nav { position:fixed; width:min(580px,100vw); left:50%; transform:translateX(-50%); bottom:0; padding:12px 0 calc(12px + env(safe-area-inset-bottom)); background:white; box-shadow:0 -4px 20px #153a3210; z-index:10 }
a { flex:1; text-decoration:none; flex-direction:column; gap:4px; font-size:13px; color:#637673 }
a.router-link-active { color:#176052; font-weight:bold }
svg { width:24px; stroke:currentColor; stroke-width:1.8; stroke-linejoin:round; fill:none }
</style>
