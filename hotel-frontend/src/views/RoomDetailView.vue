<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import { getRoomTypeDetail } from '@/api/room'
import { createOrder } from '@/api/order'
import type { RoomTypeDetailVO } from '@/types'
import ImageFallback from '@/components/ImageFallback.vue'
import { formatMoney } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const detail = ref<RoomTypeDetailVO | null>(null)
const loading = ref(false)
const submitting = ref(false)
const checkIn = ref('')
const checkOut = ref('')

const nights = computed(() => {
  if (!checkIn.value || !checkOut.value) return 0
  const diff = dayjs(checkOut.value).diff(dayjs(checkIn.value), 'day')
  return diff > 0 ? diff : 0
})

const totalPrice = computed(() => {
  if (!detail.value || nights.value <= 0) return 0
  return Number(detail.value.price) * nights.value
})

function disablePast(date: Date) {
  return dayjs(date).isBefore(dayjs().startOf('day'))
}

function pickNights(count: number) {
  const start = dayjs().add(1, 'day')
  checkIn.value = start.format('YYYY-MM-DD')
  checkOut.value = start.add(count, 'day').format('YYYY-MM-DD')
}

async function loadDetail() {
  loading.value = true
  try {
    detail.value = await getRoomTypeDetail(Number(route.params.id))
  } finally {
    loading.value = false
  }
}

async function handleBook() {
  if (!detail.value) return
  if (!checkIn.value || !checkOut.value) {
    ElMessage.warning('请选择入住和退房日期')
    return
  }
  if (nights.value <= 0) {
    ElMessage.warning('退房日期必须晚于入住日期')
    return
  }
  if (nights.value > 30) {
    ElMessage.warning('单次最多预订 30 晚')
    return
  }
  if ((detail.value.availableCount ?? 0) <= 0) {
    ElMessage.warning('该房型暂无可订房间')
    return
  }

  submitting.value = true
  try {
    const orderNo = await createOrder({
      roomTypeId: detail.value.id,
      checkIn: checkIn.value,
      checkOut: checkOut.value,
      rentType: detail.value.rentType || undefined
    })
    ElMessage.success(`下单成功：${orderNo}`)
    router.push({ name: 'orders' })
  } finally {
    submitting.value = false
  }
}

onMounted(loadDetail)
</script>

<template>
  <div v-loading="loading">
    <el-page-header class="detail-header" @back="router.back()">
      <template #content>
        <span class="detail-header-title">房型详情</span>
      </template>
    </el-page-header>

    <div v-if="detail" class="detail-layout">
      <div class="detail-main">
        <ImageFallback :src="detail.coverImage" :text="detail.typeName" height="320px" />
        <div class="info-card">
          <div class="title-row">
            <h2 class="room-name">{{ detail.typeName }}</h2>
            <el-tag size="small" type="info">{{ detail.rentType || '日租' }}</el-tag>
          </div>
          <div class="muted hotel">{{ detail.hotelName }}</div>
          <div class="meta-row">
            <span v-if="detail.area">面积 {{ detail.area }}㎡</span>
            <span v-if="detail.bedNum">{{ detail.bedNum }} 床</span>
            <span>可订 {{ detail.availableCount ?? 0 }} 间</span>
          </div>
          <p v-if="detail.intro" class="intro">{{ detail.intro }}</p>
          <div v-if="detail.roomNums?.length" class="room-nums">
            <span class="muted">空闲房间：</span>
            <el-tag v-for="num in detail.roomNums" :key="num" size="small" class="room-tag">
              {{ num }}
            </el-tag>
          </div>
          <el-alert
            class="stock-note"
            type="info"
            :closable="false"
            show-icon
            title="演示说明：可售数量来自现有库存模型，仅用于演示下单流程。"
          />
        </div>
      </div>

      <div class="booking-card">
        <div class="booking-price">
          <span class="price">{{ formatMoney(detail.price) }}</span>
          <span class="muted">/晚</span>
        </div>

        <div class="quick-row">
          <span class="muted">快捷选择：</span>
          <el-button size="small" @click="pickNights(1)">明天 1 晚</el-button>
          <el-button size="small" @click="pickNights(2)">明天 2 晚</el-button>
        </div>

        <el-form label-position="top" class="booking-form">
          <el-form-item label="入住日期">
            <el-date-picker
              v-model="checkIn"
              type="date"
              placeholder="入住日期"
              value-format="YYYY-MM-DD"
              :disabled-date="disablePast"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="退房日期">
            <el-date-picker
              v-model="checkOut"
              type="date"
              placeholder="退房日期"
              value-format="YYYY-MM-DD"
              :disabled-date="disablePast"
              style="width: 100%"
            />
          </el-form-item>
        </el-form>

        <div class="summary">
          <div>
            <span class="muted">间夜</span>
            <span class="summary-value">{{ nights }}</span>
          </div>
          <div>
            <span class="muted">合计</span>
            <span class="price summary-value">{{ formatMoney(totalPrice) }}</span>
          </div>
        </div>

        <el-button
          type="primary"
          class="book-btn"
          :loading="submitting"
          @click="handleBook"
        >
          立即预订
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.detail-header {
  margin-bottom: 16px;
}

.detail-header-title {
  font-size: 18px;
  font-weight: 600;
  color: var(--brand);
}

.detail-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 20px;
  align-items: start;
}

.detail-main :deep(.image-fallback) {
  border-radius: 14px;
  overflow: hidden;
}

.info-card {
  background: #fff;
  border-radius: 14px;
  padding: 20px;
  margin-top: 16px;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.room-name {
  margin: 0;
  font-size: 22px;
  color: var(--brand);
}

.hotel {
  margin-top: 6px;
}

.meta-row {
  display: flex;
  gap: 16px;
  margin-top: 12px;
  color: #4b5563;
  font-size: 14px;
}

.intro {
  margin: 16px 0 0;
  line-height: 1.8;
  color: #374151;
}

.room-nums {
  margin-top: 16px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.stock-note {
  margin-top: 16px;
}

.booking-card {
  position: sticky;
  top: 84px;
  background: #fff;
  border-radius: 14px;
  padding: 20px;
  box-shadow: 0 10px 24px rgba(31, 58, 95, 0.08);
}

.booking-price {
  margin-bottom: 14px;
}

.booking-price .price {
  font-size: 26px;
}

.quick-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-size: 13px;
}

.booking-form :deep(.el-form-item) {
  margin-bottom: 12px;
}

.summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 12px 0 16px;
  font-size: 14px;
}

.summary-value {
  margin-left: 8px;
  font-size: 18px;
  font-weight: 600;
}

.book-btn {
  width: 100%;
  height: 42px;
}

@media (max-width: 960px) {
  .detail-layout {
    grid-template-columns: 1fr;
  }
  .booking-card {
    position: static;
  }
}
</style>
