<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElInputNumber, ElMessage } from 'element-plus'
import { api } from '@/api/http'
import { formatMoney } from '@/utils/format'
import { getOrderDetail } from '@/api/order'
import type { OrderDetailVO } from '@/types'

type Dish = { id:number, name:string, stock:number, price:number, count:number }
type Meal = { id:number, roomOrderId:number, orderNo:string, orderStatus:number, payPrice:number }
const id = Number(useRoute().params.id)
const stay = ref<OrderDetailVO>()
const menu = ref<Dish[]>([])
const orders = ref<Meal[]>([])
const busy = ref(false)
const total = computed(() => menu.value.reduce((sum, d) => sum + d.price * (d.count || 0), 0))
async function reload() {
  menu.value = (await api.get<Dish[]>('/user/foodOrder/menu')).map(d => ({ ...d, count:0 }))
  orders.value = (await api.get<Meal[]>('/user/foodOrder/mine')).filter(o => o.roomOrderId === id)
}
onMounted(async () => {
  stay.value = await getOrderDetail(id)
  await reload()
})
async function act(action: string) {
  if (busy.value) return
  busy.value = true
  try {
    const items = menu.value.filter(d => d.count).map(d => ({productId:d.id, count:d.count}))
    await api.post('/user/foodOrder/' + action, undefined, action === 'create' ? {roomOrderId:id, items} : undefined)
    ElMessage.success(action === 'create' ? '下单成功，请在餐单中支付' : '餐单已更新')
    await reload()
  } finally { busy.value = false }
}
</script>

<template>
  <router-link to="/orders">← 我的订单</router-link>
  <h2>客房送餐 · {{ stay?.hotelName }} {{ stay?.roomNum }}</h2>
  <el-card v-if="stay?.orderStatus === 4" shadow="never">
    <div v-for="dish in menu" :key="dish.id" class="row">
      <span>{{ dish.name }}　<b class="price">{{ formatMoney(dish.price) }}</b></span>
      <el-input-number v-model="dish.count" :min="0" :max="Math.min(99,dish.stock)" :precision="0" size="small" />
    </div>
    <p v-if="!menu.length" class="muted">暂时没有在售餐品</p>
    <el-button type="primary" :disabled="!total" :loading="busy" @click="act('create')">提交餐单 · {{ formatMoney(total) }}</el-button>
  </el-card>
  <h3>本次入住餐单</h3>
  <div v-for="order in orders" :key="order.id" class="row">
    <span>{{ order.orderNo }}　{{ formatMoney(order.payPrice) }}</span>
    <b>{{ ['待支付','待接单','配送中','已送达','已取消'][order.orderStatus] }}</b>
    <div v-if="order.orderStatus === 0">
      <el-button v-if="stay?.orderStatus === 4" :disabled="busy" type="primary" @click="act('pay/' + order.id)">模拟支付</el-button>
      <el-button :disabled="busy" @click="act('cancel/' + order.id)">取消餐单</el-button>
    </div>
  </div>
  <p v-if="!orders.length" class="muted">暂无餐单</p>
</template>

<style scoped>
.row { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:10px; padding:16px 0; border-top:1px solid #e1e7e1 }
</style>
