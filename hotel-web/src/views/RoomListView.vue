<script setup lang="ts">
import { ElDatePicker } from 'element-plus'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { dateAt, dateError, disableOutsideWindow } from '@/utils/stay'
import { getRoomTypes } from '@/api/room'
import type { RoomTypeVO } from '@/types'
import RoomCard from '../components/RoomCard.vue'

const route = useRoute()
const router = useRouter()
const rooms = ref<RoomTypeVO[]>([])
const loading = ref(false)
const sort = ref('price_asc')
const hotel = ref('')
const hotels = computed(() => [...new Set(rooms.value.map(room => room.hotelName))])
const results = computed(() => rooms.value.filter(room => !hotel.value || hotel.value === room.hotelName))
const dateRange = ref<[string, string]>([
  String(route.query.checkIn || dateAt(1)), String(route.query.checkOut || dateAt(2))
])
const error = ref('')
let latest = 0

async function loadRooms() {
  const id = ++latest
  const [checkIn, checkOut] = dateRange.value
  error.value = dateError(checkIn, checkOut)
  loading.value = false
  rooms.value = []
  if (error.value) return
  loading.value = true
  try {
    const list = await getRoomTypes({ sort: sort.value, checkIn, checkOut })
    if (id === latest) rooms.value = list
  } catch {
    if (id === latest) error.value = '查房失败，请重试'
  } finally {
    if (id === latest) loading.value = false
  }
}

watch(dateRange, ([checkIn, checkOut]) => router.replace({ query: { checkIn, checkOut } }))
watch([sort, dateRange], loadRooms, { immediate: true })

function openDetail(room: RoomTypeVO) {
  const [checkIn, checkOut] = dateRange.value
  router.push({ name: 'room-detail', params: { id: room.id }, query: { checkIn, checkOut } })
}
</script>

<template>
  <section>
    <div class="heading">
      <div>
        <small>QICHENG &nbsp; / &nbsp; STAYS</small>
        <h1>选择客房</h1>
      </div>
      <span class="muted">可预订未来 90 天内的客房，每次最多 30 晚</span>
    </div>
    <div class="toolbar">
      <label>入住与退房
        <el-date-picker v-model="dateRange" type="daterange" range-separator="至"
          start-placeholder="入住" end-placeholder="退房" value-format="YYYY-MM-DD"
          :disabled-date="disableOutsideWindow" :clearable="false" style="width: 100%" />
      </label>
      <label>入住酒店
        <el-select v-model="hotel" placeholder="全部酒店" clearable>
          <el-option label="全部酒店" value="" />
          <el-option v-for="name in hotels" :key="name" :label="name" :value="name" />
        </el-select>
      </label>
      <label>排序方式
        <el-select v-model="sort">
          <el-option label="价格从低到高" value="price_asc" />
          <el-option label="价格从高到低" value="price_desc" />
        </el-select>
      </label>
      <el-button type="primary" :loading="loading" @click="loadRooms">查询余房</el-button>
    </div>
    <div class="results"><strong>房型列表</strong> · {{ results.length }} 种</div>
    <div v-loading="loading" class="room-grid-wrap">
      <div v-if="results.length" class="room-grid">
        <RoomCard v-for="room in results" :key="room.id" :room="room" @select="openDetail(room)" />
      </div>
      <el-empty v-else-if="!loading" :description="error || '暂无可预订房型'" />
    </div>
  </section>
</template>

<style scoped>
.heading { display: flex; justify-content: space-between; align-items: end; margin: 18px 0 24px; }
.heading small { color: #886333; font: 600 11px Georgia, serif; letter-spacing: 3px; }
h1 { color: var(--brand); font: bold 36px var(--display); margin: 8px 0 0; }
.muted, .results { font-size: 14px; }
.toolbar {
  display: grid;
  grid-template-columns: minmax(270px, 1.6fr) 1fr 1fr 128px;
  align-items: end;
  gap: 20px;
  background: white;
  padding: 22px;
  border: 1px solid #e2e6db;
  border-radius: 14px;
}
label { display: grid; gap: 9px; font-size: 13px; font-weight: 600; }
.toolbar :deep(.el-input__wrapper), .toolbar :deep(.el-select__wrapper), .toolbar .el-button { height: 42px; }
.results { margin: 32px 0 16px; color: var(--muted); }
.results strong { font-size: 18px; color: var(--brand); }
.room-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 22px; }
@media (max-width: 960px) {
  .room-grid, .toolbar { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 650px) {
  .room-grid, .toolbar { grid-template-columns: 1fr; gap: 14px; }
  .heading { display: grid; gap: 10px; }
  .toolbar { padding: 14px; }
}
</style>
