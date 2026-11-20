<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminCancel, adminCheckIn, adminFinish, getAdminOrders } from '@/api/admin'
import { getRoomTypes } from '@/api/room'
import type { AdminOrderVO } from '@/types'
import { formatMoney, orderStatusLabel, orderStatusType } from '@/utils/format'

const rows = ref<AdminOrderVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const forbidden = ref(false)
const actingId = ref<number | null>(null)
const orderNo = ref('')
const status = ref<number | undefined>(undefined)
const typeNameMap = ref<Record<number, string>>({})

const statusOptions = [
  { label: '待支付', value: 1 },
  { label: '已支付待确认', value: 2 },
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
      status: status.value,
      orderNo: orderNo.value || undefined
    })
    rows.value = page.records
    total.value = page.total
  } catch {
    forbidden.value = true
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function loadTypeNames() {
  try {
    const list = await getRoomTypes({ sort: 'price_asc' })
    const map: Record<number, string> = {}
    list.forEach((item) => {
      map[item.id] = item.typeName
    })
    typeNameMap.value = map
  } catch {
    typeNameMap.value = {}
  }
}

function search() {
  pageNum.value = 1
  load()
}

function reset() {
  orderNo.value = ''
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
  } finally {
    actingId.value = null
  }
}

function checkIn(order: AdminOrderVO) {
  confirmAction(order, '办理入住', `确认为订单 ${order.orderNo} 办理入住？`, adminCheckIn)
}

function finish(order: AdminOrderVO) {
  confirmAction(order, '办理退房', `确认为订单 ${order.orderNo} 办理退房？`, adminFinish)
}

function cancel(order: AdminOrderVO) {
  confirmAction(order, '取消订单', `确认取消订单 ${order.orderNo}？`, adminCancel)
}

onMounted(() => {
  loadTypeNames()
  load()
})
</script>

<template>
  <div>
    <h2 class="page-title">管理端订单</h2>

    <el-result
      v-if="forbidden"
      icon="warning"
      title="无管理员权限"
      sub-title="请使用管理员演示账号 13800001111 登录，或为当前账号分配管理员角色。"
    />

    <template v-else>
      <div class="filter-bar">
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

      <el-table v-loading="loading" :data="rows" stripe class="order-table" empty-text="暂无订单">
        <el-table-column prop="orderNo" label="订单号" min-width="185" />
        <el-table-column label="用户ID" width="90" align="center">
          <template #default="{ row }">{{ row.userId }}</template>
        </el-table-column>
        <el-table-column label="房型" min-width="120">
          <template #default="{ row }">
            {{ typeNameMap[row.roomTypeId] || `房型 ${row.roomTypeId}` }}
          </template>
        </el-table-column>
        <el-table-column label="日期" min-width="180">
          <template #default="{ row }">{{ row.checkIn }} ~ {{ row.checkOut }}</template>
        </el-table-column>
        <el-table-column prop="days" label="间夜" width="70" align="center" />
        <el-table-column label="金额" width="110">
          <template #default="{ row }">
            <span class="price">{{ formatMoney(row.payPrice ?? row.totalPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <el-tag :type="orderStatusType(row.orderStatus)" size="small">
              {{ orderStatusLabel(row.orderStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" min-width="165" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.orderStatus === 2 || row.orderStatus === 3"
              link
              type="success"
              :loading="actingId === row.id"
              @click="checkIn(row)"
            >
              办理入住
            </el-button>
            <el-button
              v-if="row.orderStatus === 4"
              link
              type="primary"
              :loading="actingId === row.id"
              @click="finish(row)"
            >
              办理退房
            </el-button>
            <el-button
              v-if="[1, 2, 3, 4].includes(row.orderStatus)"
              link
              type="danger"
              :loading="actingId === row.id"
              @click="cancel(row)"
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
  </div>
</template>

<style scoped>
.filter-bar {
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
