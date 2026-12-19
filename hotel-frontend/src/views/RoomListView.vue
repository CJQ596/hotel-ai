<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { getHotel, getRoomTypes } from '@/api/room'
import type { HotelInfo, RoomTypeVO } from '@/types'
import RoomCard from '@/components/RoomCard.vue'
import ImageFallback from '@/components/ImageFallback.vue'

const router = useRouter()
const hotel = ref<HotelInfo | null>(null)
const rooms = ref<RoomTypeVO[]>([])
const loading = ref(false)
const rentType = ref('')
const sort = ref('price_asc')
const rentTypes = ref<string[]>([])

// 默认查「明天 1 晚」，与详情页快捷选择一致；有日期才能算出真实余房
const dateRange = ref<[string, string] | null>([
  dayjs().add(1, 'day').format('YYYY-MM-DD'),
  dayjs().add(2, 'day').format('YYYY-MM-DD')
])

function disablePast(date: Date) {
  return dayjs(date).isBefore(dayjs().startOf('day'))
}

async function loadHotel() {
  try {
    hotel.value = await getHotel()
  } catch {
    hotel.value = null
  }
}

async function loadRooms() {
  loading.value = true
  try {
    rooms.value = await getRoomTypes({
      rentType: rentType.value || undefined,
      sort: sort.value,
      checkIn: dateRange.value?.[0],
      checkOut: dateRange.value?.[1]
    })
    if (!rentType.value) {
      rentTypes.value = Array.from(new Set(rooms.value.map((r) => r.rentType || '日租')))
    }
  } finally {
    loading.value = false
  }
}

function openDetail(room: RoomTypeVO) {
  router.push({
    path: `/rooms/${room.id}`,
    query: {
      checkIn: dateRange.value?.[0],
      checkOut: dateRange.value?.[1]
    }
  })
}

watch([rentType, sort, dateRange], loadRooms)

onMounted(() => {
  loadHotel()
  loadRooms()
})
</script>

<template>
  <div>
    <div v-if="hotel" class="hotel-banner">
      <ImageFallback :src="hotel.coverImage" :text="hotel.name" height="128px" class="hotel-cover" />
      <div class="hotel-info">
        <h1 class="hotel-name">{{ hotel.name }}</h1>
        <div class="muted">{{ hotel.address || '地址待补充' }}</div>
        <div class="hotel-meta">
          <el-tag v-if="hotel.star" size="small" type="warning">{{ hotel.star }} 星</el-tag>
          <span v-if="hotel.phone" class="muted">电话：{{ hotel.phone }}</span>
        </div>
        <p v-if="hotel.intro" class="hotel-intro muted">{{ hotel.intro }}</p>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="入住"
          end-placeholder="退房"
          value-format="YYYY-MM-DD"
          :disabled-date="disablePast"
          :clearable="false"
          style="width: 260px"
        />
        <el-select v-model="rentType" placeholder="出租类型" style="width: 150px">
          <el-option label="全部类型" value="" />
          <el-option v-for="t in rentTypes" :key="t" :label="t" :value="t" />
        </el-select>
        <el-select v-model="sort" style="width: 170px">
          <el-option label="价格从低到高" value="price_asc" />
          <el-option label="价格从高到低" value="price_desc" />
        </el-select>
      </div>
      <span class="muted">共 {{ rooms.length }} 个房型，可订量为所选日期区间的真实余房</span>
    </div>

    <div v-loading="loading" class="room-grid-wrap">
      <div v-if="rooms.length" class="room-grid">
        <RoomCard
          v-for="room in rooms"
          :key="room.id"
          :room="room"
          @select="openDetail(room)"
        />
      </div>
      <el-empty v-else-if="!loading" description="暂无可预订房型" />
    </div>
  </div>
</template>

<style scoped>
.hotel-banner {
  display: flex;
  gap: 20px;
  background: #fff;
  border-radius: 14px;
  padding: 16px;
  margin-bottom: 20px;
  box-shadow: 0 6px 18px rgba(31, 58, 95, 0.06);
}

.hotel-cover {
  width: 220px;
  flex: 0 0 220px;
  border-radius: 10px;
  overflow: hidden;
}

.hotel-info {
  flex: 1;
  min-width: 0;
}

.hotel-name {
  margin: 4px 0 8px;
  font-size: 22px;
  color: var(--brand);
}

.hotel-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 10px;
  font-size: 14px;
}

.hotel-intro {
  margin: 12px 0 0;
  font-size: 13px;
  line-height: 1.7;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.filters {
  display: flex;
  gap: 12px;
}

.room-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
}

@media (max-width: 960px) {
  .room-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .hotel-banner {
    flex-direction: column;
  }
  .hotel-cover {
    width: 100%;
    flex: none;
  }
}

@media (max-width: 640px) {
  .room-grid {
    grid-template-columns: 1fr;
  }
}
</style>
