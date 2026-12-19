<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElPagination, ElTable, ElTableColumn } from 'element-plus'
import { api } from '@/api/http'
import type { PageResult } from '@/types'
import { statuses, type Task } from '@/types/clean'

type Option = { id:number, label:string }
const options = ref<{rooms:Option[], staff:Option[]}>({rooms:[],staff:[]})
const room = ref<number>()
const selected = ref<Record<number,number>>({})
const data = ref<PageResult<Task>>()
const status = ref(0)
const page = ref(1)
const busy = ref(false)
async function load() {
  options.value = await api.get('/admin/operations/dispatch')
  data.value = await api.get('/admin/clean/task/page',{ status:status.value || undefined,pageNum:page.value })
}
onMounted(load)
async function submit(task?:Task) {
  busy.value = true
  try {
    const action = task ? task.status === 5 ? 'reassign' : 'assign' : 'create'
    const body = task ? {taskId:task.id, cleanerId:selected.value[task.id]} : {roomId:room.value}
    await api.post('/admin/clean/task/' + action, undefined, body)
    room.value = undefined
    selected.value = {}
    page.value = 1
    status.value = 0
    await load()
    ElMessage.success(task ? '派工成功' : '已创建任务')
  } finally { busy.value = false }
}
</script>

<template>
  <div class="actions">
    <el-select v-model="status" style="width:136px" @change="page=1; load()">
      <el-option v-for="(label,i) in statuses" :key="i" :value="i" :label="label"/>
    </el-select>
    <el-button @click="load">刷新</el-button>
    <el-select v-model="room" filterable style="width:260px" placeholder="手动补单 · 选择房间">
      <el-option v-for="r in options.rooms" :key="r.id" :value="r.id" :label="r.label"/>
    </el-select>
    <el-button type="primary" :disabled="!room || busy" @click="submit()">新增任务</el-button>
  </div>
  <p class="muted">退房自动生成任务。异常任务核实后可重新派工，完成清扫后房间恢复空闲。</p>
  <el-table :data="data?.records || []" empty-text="暂无保洁任务">
    <el-table-column prop="hotelName" label="酒店" min-width="145"/>
    <el-table-column prop="roomNum" label="房号" width="86"/>
    <el-table-column prop="statusDesc" label="状态" width="94"/>
    <el-table-column prop="cleanerName" label="负责人" min-width="110"/>
    <el-table-column prop="errorDesc" label="异常记录" min-width="132"/>
    <el-table-column prop="createTime" label="创建时间" width="178"/>
    <el-table-column label="调度" width="275" fixed="right">
      <template #default="{row}">
        <template v-if="[1,5].includes(row.status)">
          <el-select v-model="selected[row.id]" filterable style="width:160px" placeholder="选择保洁员">
            <el-option v-for="s in options.staff" :key="s.id" :value="s.id" :label="s.label"/>
          </el-select>
          <el-button type="primary" link :disabled="!selected[row.id] || busy" @click="submit(row as Task)">{{ row.status===5 ? '重新派工':'派工' }}</el-button>
        </template>
        <span v-else>{{ row.finishTime || row.assignTime }}</span>
      </template>
    </el-table-column>
  </el-table>
  <el-pagination v-model:current-page="page" :total="data?.total || 0" layout="total,prev,pager,next" @current-change="load"/>
</template>
