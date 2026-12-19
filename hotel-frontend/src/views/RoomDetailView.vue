<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import dayjs from 'dayjs'
import { getAvailability, getRoomTypeDetail } from '@/api/room'
import { createOrder } from '@/api/order'
import type { RoomAvailability, RoomTypeDetailVO } from '@/types'
import ImageFallback from '@/components/ImageFallback.vue'
import { formatMoney } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const detail = ref<RoomTypeDetailVO | null>(null)
const availability = ref<RoomAvailability | null>(null)
const loading = ref(false)
const stockLoading = ref(false)
const submitting = ref(false)

// 从列表页带过来的日期优先，否则默认明天 1 晚
const checkIn = ref<string>((route.query.checkIn as string) || dayjs().add(1, 'day').format('YYYY-MM-DD'))
const checkOut = ref<string>((route.query.checkOut as string) || dayjs().add(2, 'day').format('YYYY-MM-DD'))

const nights = computed(() => {
  if (!checkIn.value || !checkOut.value) return 0
  const diff = dayjs(checkOut.value).diff(dayjs(checkIn.value), 'day')
  return diff > 0 ? diff : 0
})

const totalPrice = computed(() => {
  if (!detail.value || nights.value <= 0) return 0
  return Number(detail.value.price) * nights.value
})

const minAvailable = computed(
  () => availability.value?.minAvailable ?? detail.value?.availableCount ?? 0
)

// 逐日条优先用最新一次可用性查询的结果，切日期后立刻刷新
const dayStocks = computed(() => availability.value?.days ?? detail.value?.days ?? [])

const soldOutDates = computed(
  () => (availability.value?.days || []).filter((d) => d.available <= 0).map((d) => d.date)
)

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

async function loadAvailability() {
  if (!detail.value || nights.value <= 0) {
    availability.value = null
    return
  }
  stockLoading.value = true
  try {
    availability.value = await getAvailability(detail.value.id, checkIn.value, checkOut.value)
  } catch {
    availability.value = null
  } finally {
    stockLoading.value = false
  }
}

function shortDate(date: string) {
  return dayjs(date).format('MM-DD')
}

function weekday(date: string) {
  return ['日', '一', '二', '三', '四', '五', '六'][dayjs(date).day()]
}

watch([checkIn, checkOut], () => {
  if (!detail.value) return
  if (nights.value <= 0 || nights.value > 30) {
    // 区间非法时清空余房视图，避免展示上一段日期的数字
    availability.value = null
    return
  }
  loadAvailability()
})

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
  if (minAvailable.value <= 0) {
    ElMessage.warning(
      soldOutDates.value.length
        ? `${soldOutDates.value.join('、')} 已满房，请调整日期`
        : '该房型在所选日期已无可订房间'
    )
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

onMounted(async () => {
  await loadDetail()
  await loadAvailability()
})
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
            <span :class="{ 'sold-out-text': minAvailable <= 0 }">
              {{ nights > 0 ? `所选日期可订 ${minAvailable} 间` : `共 ${minAvailable} 间` }}
            </span>
          </div>
          <p v-if="detail.intro" class="intro">{{ detail.intro }}</p>

          <div v-if="dayStocks.length" class="stock-strip" v-loading="stockLoading">
            <div class="stock-strip-title">
              <span class="muted">逐日余房</span>
              <span v-if="soldOutDates.length" class="sold-out-text">
                含满房日期，无法整段预订
              </span>
            </div>
            <div class="stock-days">
              <div
                v-for="day in dayStocks"
                :key="day.date"
                class="stock-day"
                :class="{ 'is-full': day.available <= 0 }"
              >
                <div class="stock-day-date">{{ shortDate(day.date) }}</div>
                <div class="stock-day-week">周{{ weekday(day.date) }}</div>
                <div class="stock-day-left">
                  {{ day.available > 0 ? `余 ${day.available}` : '满房' }}
                </div>
              </div>
            </div>
          </div>

          <div v-if="detail.roomNums?.length" class="room-nums">
            <span class="muted">房号（容量参考，支付后分配）：</span>
            <el-tag v-for="num in detail.roomNums" :key="num" size="small" class="room-tag">
              {{ num }}
            </el-tag>
          </div>
          <el-alert
            class="stock-note"
            type="info"
            :closable="false"
            show-icon
            title="库存按天独立占用：任一天满房，整段预订都会被拒绝。"
            description="下单只占用房型的按日库存，不锁定具体房号；支付成功后才分配房间。"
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

        <div class="remain-row">
          <span class="muted">所选日期可订</span>
          <span class="remain-value" :class="{ 'sold-out-text': minAvailable <= 0 }">
            {{ minAvailable }} 间
          </span>
        </div>

        <el-button
          type="primary"
          class="book-btn"
          :loading="submitting"
          :disabled="minAvailable <= 0"
          @click="handleBook"
        >
          {{ minAvailable <= 0 ? '所选日期已满房' : '立即预订' }}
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

.stock-strip {
  margin-top: 18px;
  border-top: 1px dashed #e5e7eb;
  padding-top: 14px;
}

.stock-strip-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 10px;
}

.stock-days {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.stock-day {
  flex: 0 0 66px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 8px 4px;
  text-align: center;
  background: #f9fafb;
}

.stock-day.is-full {
  border-color: #fecaca;
  background: #fef2f2;
}

.stock-day-date {
  font-size: 13px;
  font-weight: 600;
  color: #1f3a5f;
}

.stock-day-week {
  font-size: 11px;
  color: #9ca3af;
  margin-top: 2px;
}

.stock-day-left {
  margin-top: 6px;
  font-size: 12px;
  color: #059669;
}

.stock-day.is-full .stock-day-left {
  color: #dc2626;
}

.sold-out-text {
  color: #dc2626;
}

.remain-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  margin-bottom: 12px;
}

.remain-value {
  font-weight: 600;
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
