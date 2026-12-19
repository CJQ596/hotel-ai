<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { dateAt } from '@/utils/stay'
import { getRoomTypes, getAvailability } from '@/api/room'
import type { DayStock } from '@/types'

const start = ref(0)
const rows = ref<{name:string, days:DayStock[]}[]>([])
const week = computed(() => Array.from({length:7}, (_,i) => dateAt(start.value+i)))
const loading = ref(false)
async function load(offset:number) {
  loading.value = true
  try {
    const types = await getRoomTypes()
    const result = await Promise.all(types.map(async t => ({
      name:t.hotelName + ' · ' + t.typeName,
      days:(await getAvailability(t.id,dateAt(offset),dateAt(offset+7))).days
    })))
    rows.value = result
    start.value = offset
  } finally { loading.value = false }
}
onMounted(() => load(0))
</script>

<template>
  <div class="actions">
    <el-button :disabled="!start || loading" @click="load(start-7)">上一周</el-button>
    <el-button :disabled="loading" @click="load(0)">今天</el-button>
    <el-button :disabled="start+14>90 || loading" @click="load(start+7)">下一周</el-button>
    <span class="muted">在售房型 · 剩余 / 总数</span>
  </div>
  <div v-loading="loading" class="panel">
    <table><thead><tr><th>门店与房型</th><th v-for="date in week" :key="date">{{ date.slice(5) }}</th></tr></thead>
      <tbody><tr v-for="row in rows" :key="row.name"><th>{{ row.name }}</th>
        <td v-for="d in row.days" :key="d.date" :class="{full:!d.available}">{{ d.available }} / {{ d.total }}</td>
      </tr></tbody>
    </table>
  </div>
</template>

<style scoped>
table { width:100%; min-width:760px; border-spacing:6px; font-size:14px }
th,td { padding:18px 8px; color:var(--brand) }
td { background:#e6f2e9; text-align:center; border-radius:8px }
.full { background:#fbe8d9; color:#99442e }
</style>
