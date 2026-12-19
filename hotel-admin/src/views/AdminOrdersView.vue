<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElTable, ElTableColumn, ElPagination, ElDrawer, ElDatePicker, ElResult, ElMessage, ElMessageBox } from 'element-plus'
import { adminCancel, adminCheckIn, adminFinish, getAdminOrders } from '../api/admin'
import { ApiError } from '@/api/http'
import { dateAt } from '@/utils/stay'
import type { Guest } from '../api/admin'
import type { AdminOrderVO } from '@/types'
import { formatMoney, orderStatusLabel, orderStatusType } from '@/utils/format'

const rows = ref<AdminOrderVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const forbidden = ref(false)
const actingId = ref<number | null>(null)
const dates = ref<[string, string] | null>(null)
const orderNo = ref('')
const status = ref<number | undefined>(undefined)

const statusOptions = [
  { label: '待支付', value: 1 },
  { label: '待入住', value: 2 },
  { label: '已确认', value: 3 },
  { label: '入住中', value: 4 },
  { label: '已完成', value: 5 },
  { label: '已取消', value: 6 }
]

async function load() {
  loading.value = true
  forbidden.value = false
  try {
    const page = await getAdminOrders({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      checkInStart: dates.value?.[0],
      checkInEnd: dates.value?.[1],
      status: status.value,
      orderNo: orderNo.value || undefined
    })
    rows.value = page.records
    total.value = page.total
  } catch (error) {
    forbidden.value = error instanceof ApiError && error.code === 403
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function reset() {
  orderNo.value = ''
  dates.value = null
  status.value = undefined
  pageNum.value = 1
  load()
}

async function confirmAction(
  order: AdminOrderVO,
  title: string,
  content: string,
  action: (id: number) => Promise<void>
) {
  try {
    await ElMessageBox.confirm(content, title, {
      type: 'warning',
      confirmButtonText: '确认',
      cancelButtonText: '返回'
    })
  } catch {
    return
  }
  actingId.value = order.id
  try {
    await action(order.id)
    ElMessage.success('操作成功')
    await load()
  } catch {
    await load()
  } finally {
    actingId.value = null
  }
}

const checkInVisible = ref(false)
const selected = ref<AdminOrderVO>()
const guests = ref<Guest[]>([])
const newGuest = (): Guest => ({ name: '', phone: '', idCard: '' })

function checkIn(order: AdminOrderVO) {
  selected.value = order
  guests.value = [newGuest()]
  checkInVisible.value = true
}

async function submitGuests() {
  if (!selected.value || actingId.value) return
  if (guests.value.some(g => !g.name.trim() || !/^1[3-9]\d{9}$/.test(g.phone) || !/^[1-9]\d{16}[0-9X]$/.test(g.idCard))) {
    ElMessage.warning('请填写姓名、11 位手机号和 18 位证件号码')
    return
  }
  actingId.value = selected.value.id
  try {
    await adminCheckIn(selected.value.id, guests.value)
    checkInVisible.value = false
    ElMessage.success('已完成入住登记')
    await load()
  } catch {
    // 保留表单，方便更正错误。
  } finally {
    actingId.value = null
  }
}

function finish(order: AdminOrderVO) {
  confirmAction(order, '办理退房', `确认为订单 ${order.orderNo} 办理退房？`, adminFinish)
}

function cancel(order: AdminOrderVO) {
  confirmAction(order, '取消订单', `确认取消订单 ${order.orderNo}？`, adminCancel)
}

onMounted(load)
</script>

<template>
  <div>
    <h2 class="page-title">前台管理</h2>

    <el-result
      v-if="forbidden"
      icon="warning"
      title="无管理员权限"
      sub-title="当前账号没有订单管理权限。"
    />

    <template v-else>
      <div class="filter-bar">
        <el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD"
          start-placeholder="最早入住日" end-placeholder="最晚入住日" style="max-width: 280px" />
        <el-input
          v-model="orderNo"
          placeholder="订单号"
          clearable
          style="width: 220px"
          @keyup.enter="search"
        />
        <el-select v-model="status" placeholder="订单状态" clearable style="width: 160px">
          <el-option
            v-for="option in statusOptions"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <span class="muted">共 {{ total }} 条</span>
      </div>

      <el-table row-key="id" v-loading="loading" :data="rows" stripe class="order-table" empty-text="暂无订单">
        <el-table-column prop="orderNo" label="订单号" min-width="185" />
        <el-table-column label="酒店与房型" min-width="150">
          <template #default="{ row }">
            {{ row.typeName || '房型已下架' }}
            <div class="muted">{{ row.hotelName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="房号" width="78">
          <template #default="{ row }">{{ row.roomNum || '—' }}</template>
        </el-table-column>
        <el-table-column label="入住 / 退房" min-width="195">
          <template #default="{ row }">{{ row.checkIn }} ~ {{ row.checkOut }}</template>
        </el-table-column>
        <el-table-column prop="days" label="间夜" width="70" align="center" />
        <el-table-column label="金额" width="110">
          <template #default="{ row }">
            <span class="price">{{ formatMoney(row.payPrice ?? row.totalPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="98">
          <template #default="{ row }">
            <el-tag :type="orderStatusType(row.orderStatus)" size="small">
              {{ orderStatusLabel(row.orderStatus) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.orderStatus === 2 || row.orderStatus === 3"
              link
              type="success"
              :loading="actingId === row.id"
              :disabled="row.checkIn > dateAt(0) || row.checkOut <= dateAt(0)"
              @click="checkIn(row as AdminOrderVO)"
            >
              办理入住
            </el-button>
            <el-button
              v-if="row.orderStatus === 4"
              link
              type="primary"
              :loading="actingId === row.id"
              @click="finish(row as AdminOrderVO)"
            >
              办理退房
            </el-button>
            <el-button
              v-if="row.orderStatus === 1"
              link
              type="danger"
              :loading="actingId === row.id"
              @click="cancel(row as AdminOrderVO)"
            >
              取消
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="pageNum"
          :page-size="pageSize"
          :total="total"
          layout="total, prev, pager, next"
          background
          @current-change="load"
        />
      </div>
    </template>
    <el-drawer v-model="checkInVisible" title="入住登记" size="min(440px, 100vw)" @closed="guests = []">
      <p class="muted">{{ selected?.orderNo }} · 系统将自动分配空房</p>
      <el-form label-position="top">
        <section v-for="(guest, i) in guests" :key="i">
          <h3>住客 {{ i + 1 }}
            <el-button v-if="guests.length > 1" link type="danger" @click="guests.splice(i, 1)">移除</el-button>
          </h3>
          <el-form-item label="姓名"><el-input v-model.trim="guest.name" maxlength="30" autocomplete="off" /></el-form-item>
          <el-form-item label="手机号"><el-input v-model.trim="guest.phone" maxlength="11" autocomplete="off" /></el-form-item>
          <el-form-item label="证件号码"><el-input v-model.trim="guest.idCard" maxlength="18" autocomplete="off" /></el-form-item>
        </section>
        <el-button :disabled="guests.length >= 10" @click="guests.push(newGuest())">添加同行住客</el-button>
      </el-form>
      <template #footer>
        <el-button @click="checkInVisible = false">返回</el-button>
        <el-button type="primary" :loading="!!actingId" @click="submitGuests">确认入住</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.filter-bar {
  flex-wrap: wrap;
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.order-table {
  background: #fff;
  border-radius: 12px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
