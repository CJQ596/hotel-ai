<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { signOut } from '@/staff'
import { pages } from './router'
import { dateAt } from '@/utils/stay'

const auth = useAuthStore()
const links = computed(() => pages.filter(p => auth.user?.permissions?.includes(p.permission)))
</script>

<template>
  <el-config-provider :locale="zhCn">
    <router-view v-if="$route.name === 'login'" />
    <div v-else class="desk">
      <aside>
        <div class="wordmark">栖程 <small>酒店运营</small></div>
        <nav>
          <router-link v-for="(p,i) in links" :key="p.path" :to="p.path">
            <small>{{ String(i+1).padStart(2,'0') }}</small> {{ p.label }}
          </router-link>
        </nav>
      </aside>
      <main>
        <header>
          <h1>{{ $route.meta.label }}</h1>
          <span>{{ dateAt(0) }}　/　{{ auth.user?.username || auth.user?.phone }}</span>
          <el-button @click="signOut">退出</el-button>
        </header>
        <router-view :key="$route.path" />
      </main>
    </div>
  </el-config-provider>
</template>

<style>
body { background:#f2f5f3 }
.desk { display:grid; grid-template-columns:200px minmax(0,1fr); min-height:100vh }
.desk aside { background:#143e37; color:#fff; padding:22px 14px; position:sticky; top:0; height:100vh; overflow:auto }
.wordmark { font:bold 26px var(--display); padding:6px 14px 26px; letter-spacing:2px }
.wordmark small { color:#eace9a; font:12px sans-serif }
.desk nav a { display:block; padding:12px 16px; border-radius:9px; color:#d4e4de; text-decoration:none; font-size:14px; margin-bottom:3px }
.desk nav small { opacity:.65; font:12px monospace; margin-right:14px }
.desk nav a:hover { background:#28554d }
.desk nav a.router-link-active { color:#163f35; background:#f4dfb4; font-weight:bold }
.desk main { padding:0 clamp(14px,2.4vw,40px) 44px; min-width:0 }
.desk header,.actions { display:flex; align-items:center; gap:14px; flex-wrap:wrap; margin-bottom:18px }
.desk header { padding:22px 0; border-bottom:1px solid #dbe4df }
.desk h1 { color:var(--brand); margin:0 auto 0 0; font-size:24px }
.desk header span { color:var(--muted); font-size:14px }
.panel { background:white; border:1px solid #e1e9e4; border-radius:16px; padding:22px; overflow:auto }
.panel h3 { margin:0 0 20px; color:var(--brand); font-size:17px }
.desk .el-table { border-radius:12px; --el-table-header-bg-color:#e5eee9; --el-table-header-text-color:#41645a }
.desk .el-table .el-table__cell { padding:14px 0 }
.desk .el-pagination { margin-top:16px }
@media(max-width:850px){.desk{display:block}.desk aside{position:static;height:auto;padding:8px}.wordmark{display:none}.desk nav{display:flex;overflow:auto;white-space:nowrap}.desk nav small{display:none}.desk header span{display:none}}
</style>
