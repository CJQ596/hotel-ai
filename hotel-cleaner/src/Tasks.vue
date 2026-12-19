<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox, ElPagination } from 'element-plus'
import { api } from '@/api/http'
import { dateAt } from '@/utils/stay'
import type { PageResult } from '@/types'
import type { Task } from '@/types/clean'

const history = useRoute().path === '/history'
const states = [{ id:2, label:'待开始' },{ id:3, label:'进行中' },{ id:5, label:'异常' }]
const status = ref(history ? 4 : 2)
const active = computed(() => states.find(s => s.id === status.value)?.label || '已完成')
const page = ref(1)
const result = ref<PageResult<Task>>()
const busy = ref(false)
const failed = ref(false)
let version = 0
async function load() {
  const id = ++version
  failed.value = false
  try {
    const data = await api.get<PageResult<Task>>('/cleaner/task/my', { status:status.value, pageNum:page.value })
    if (id === version) result.value = data
  } catch {
    if (id === version) failed.value = true
  }
}
function select(id:number) {
  status.value = id
  page.value = 1
  result.value = undefined
  load()
}
onMounted(() => {
  load()
  window.addEventListener('focus', load)
})
onUnmounted(() => window.removeEventListener('focus', load))

async function act(task:Task, action:'accept'|'finish'|'error') {
  if (busy.value) return
  let body
  if (action === 'error') {
    const answer = await ElMessageBox.prompt('请描述现场情况，便于前台处理。','上报异常',{
      inputType:'textarea', inputPattern:/^(?=[\s\S]{1,255}$)[\s\S]*\S[\s\S]*$/, inputErrorMessage:'请填写 1 至 255 字说明',
      confirmButtonText:'确认上报', cancelButtonText:'返回'
    }).catch(() => null)
    if (!answer) return
    body = { taskId:task.id, errorDesc:answer.value.trim() }
  }
  if (action === 'finish' && !await ElMessageBox.confirm(task.hotelName + ' ' + task.roomNum + ' 已清扫并检查完毕？确认后前台可以再次分房。','完成清扫',{
    confirmButtonText:'确认完成',cancelButtonText:'继续清扫'
  }).catch(() => false)) return
  busy.value = true
  try {
    await api.post('/cleaner/task/' + action + (body ? '' : '/' + task.id), undefined, body)
    ElMessage.success({accept:'已开始清扫',finish:'已完成，房间恢复空闲',error:'异常已交前台处理'}[action])
    status.value = action === 'accept' ? 3 : action === 'error' ? 5 : 2
    page.value = 1
    result.value = undefined
  } finally {
    busy.value = false
    await load()
  }
}
</script>

<template>
  <section class="summary">
    <div>{{ dateAt(0) }}　/　{{ history ? '完成记录':'我的工作' }}</div>
    <h1>{{ active }}　{{ result?.total ?? '—' }} <small>间</small></h1>
    <button type="button" aria-label="刷新任务" @click="load">↻ 刷新</button>
  </section>
  <div v-if="!history" class="tabs">
    <button v-for="s in states" :key="s.id" type="button" :disabled="busy" :class="{active:s.id===status}" @click="select(s.id)">{{ s.label }}</button>
  </div>
  <p v-if="failed" role="alert">未能加载任务，请点刷新重试。</p>
  <el-empty v-else-if="result?.total===0" :description="history ? '暂无完成记录':'暂无'+active+'任务'"/>
  <article v-for="task in result?.records" :key="task.id">
    <strong>{{ task.hotelName }}</strong>
    <h2>{{ task.roomNum }} <small>房　·　{{ task.floor }} 层</small></h2>
    <p>{{ history ? '完成' : task.startTime ? '开始':'分配' }}时间　{{ (task.finishTime || task.startTime || task.assignTime || task.createTime).replace('T',' ') }}</p>
    <p v-if="task.errorDesc" class="reason">异常记录　{{ task.errorDesc }}</p>
    <div v-if="task.status===2 || task.status===3" class="buttons">
      <el-button v-if="task.status===2" type="primary" :disabled="busy" @click="act(task,'accept')">开始清扫</el-button>
      <template v-else>
        <el-button :disabled="busy" @click="act(task,'error')">上报异常</el-button>
        <el-button type="primary" :disabled="busy" @click="act(task,'finish')">完成清扫</el-button>
      </template>
    </div>
  </article>
  <el-pagination v-if="(result?.total || 0)>10" v-model:current-page="page" :total="result?.total" layout="prev,pager,next" @current-change="load"/>
</template>

<style scoped>
.summary { position:relative; padding:22px; border-radius:20px; background:linear-gradient(105deg,#123f37,#256351); color:#f3e7c8; font-size:14px }
.summary h1 { font-size:26px; margin:14px 0 0; color:white }
.summary button { position:absolute; right:16px; top:16px; color:#fff; padding:10px }
.summary button,.tabs button { border:none; cursor:pointer; font:inherit; background:none; min-height:44px }
.tabs,.buttons { display:flex; margin:16px 0 }
.tabs { padding:4px; background:#e6ece6; border-radius:14px }
.tabs button { flex:1; color:var(--muted) }
.tabs .active { background:white; border-radius:10px; color:var(--brand); font-weight:bold; box-shadow:0 2px 6px #1c553410 }
article { padding:20px; border:1px solid #e2e8e2; background:white; border-radius:18px; margin:14px 0; color:var(--brand) }
h2 { font-size:32px; margin:12px 0; overflow-wrap:anywhere }
p,small { font-size:14px; font-weight:400 }
p { color:var(--muted) }
.reason { background:#fff3df; color:#804415; border-radius:10px; padding:14px; overflow-wrap:anywhere }
.buttons { margin-bottom:0 }
.buttons .el-button { flex:1; height:48px; font-size:16px; border-radius:12px }
</style>
