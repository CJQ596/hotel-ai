<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { formatMoney } from '@/utils/format'
import type { PageResult } from '@/types'

type Member = { levelName:string, points:number, totalPoints:number, nextLevelName?:string, nextLevelPoints?:number }
type Favorite = { roomTypeId:number, roomTypeName:string, price:number }
type Entry = { id:number, points:number, remark:string, createTime:string }
type Coupon = { id:number, couponTypeDesc:string, amount:number, statusDesc:string, expireTime:string }

const auth = useAuthStore()
const member = ref<Member>()
const favorites = ref<Favorite[]>([])
const entries = ref<Entry[]>([])
const coupons = ref<Coupon[]>([])
const busy = ref(false)

async function refresh() {
  member.value = await api.get('/user/member/info')
  entries.value = (await api.get<PageResult<Entry>>('/user/member/points/records')).records
  coupons.value = await api.get('/user/member/coupons')
}
onMounted(async () => {
  await refresh()
  favorites.value = (await api.get<PageResult<Favorite>>('/user/collect/page', { pageSize: 100 })).records
})
async function rename() {
  const answer = await ElMessageBox.prompt('设置 1 至 20 字的昵称', '个人资料', {
    inputValue: auth.user?.username || '', inputPattern: /^(?=.{1,20}$).*\S.*/, inputErrorMessage: '请检查昵称'
  }).catch(() => null)
  if (!answer) return
  const username = answer.value.trim()
  await api.put('/user/member/profile', { username })
  auth.rename(username)
  ElMessage.success('昵称已保存')
}
async function exchange() {
  if (!await ElMessageBox.confirm('使用 100 积分兑换 1 元代金券？有效期 30 天，仅供演示，暂不支持订单核销。', '积分兑换').catch(() => false)) return
  busy.value = true
  try {
    await api.post('/user/member/exchange', undefined, { points:100, couponType:1 })
    await refresh()
  } finally { busy.value = false }
}
</script>

<template>
  <section class="membership">
    <div>
      <small>栖程会　/　{{ member?.levelName }}</small>
      <h1>{{ auth.user?.username || '栖程旅客' }}</h1>
      <span>{{ auth.user?.phone }}</span>　<el-button round size="small" @click="rename">编辑昵称</el-button>
    </div>
    <div>
      <small>可用积分</small>
      <h1>{{ member?.points ?? '—' }}</h1>
      <span v-if="member?.nextLevelPoints">再积 {{ member.nextLevelPoints - member.totalPoints }} 分升至{{ member.nextLevelName }}</span>
    </div>
  </section>
  <div class="columns">
    <div>
      <el-card shadow="never">
        <h3>我的收藏</h3>
        <router-link v-for="item in favorites" :key="item.roomTypeId" class="line" :to="'/rooms/' + item.roomTypeId">
          {{ item.roomTypeName }} <b>{{ formatMoney(item.price) }} / 晚 →</b>
        </router-link>
        <p v-if="!favorites.length" class="muted">在房型详情收藏喜欢的房间，<router-link to="/rooms">去查房</router-link></p>
      </el-card>
      <el-card shadow="never">
        <h3>我的券 <el-button size="small" :loading="busy" :disabled="!member || member.points < 100" @click="exchange">100 积分兑换</el-button></h3>
        <div v-for="coupon in coupons" :key="coupon.id" class="line">
          {{ formatMoney(coupon.amount) }} {{ coupon.couponTypeDesc }}
          <span>{{ coupon.statusDesc }} · {{ coupon.expireTime.slice(0,10) }} 到期</span>
        </div>
        <p v-if="!coupons.length" class="muted">暂无优惠券</p>
      </el-card>
    </div>
    <el-card shadow="never">
      <h3>近期积分明细</h3>
      <p v-if="!entries.length" class="muted">完成支付即可获得积分，每满 1 元积 1 分。</p>
      <div v-for="entry in entries" :key="entry.id" class="line">
        <div>{{ entry.remark }}<br><small class="muted">{{ entry.createTime.replace('T',' ') }}</small></div>
        <b>{{ entry.points > 0 ? '+' : '' }}{{ entry.points }}</b>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.membership { background: radial-gradient(circle at 75% 180%, #b29856, transparent 45%), linear-gradient(110deg,#123c34,#326c5e); color: white; padding: clamp(18px,4vw,48px); border-radius: 22px; display:flex; gap:24px; justify-content:space-between; flex-wrap:wrap }
.membership small { color:#f8dba5; letter-spacing:2px }
h1 { font: bold 32px var(--display); margin:12px 0 }
.columns { display:grid; grid-template-columns: 1fr 1.25fr; gap:18px; align-items:start }
.el-card { margin-top:18px; border-radius:18px }
.line,h3 { display:flex; justify-content:space-between; gap:14px; margin:0; color:var(--brand); text-decoration:none }
.line { margin-top:16px; font-size:14px; line-height:1.6; border-top:1px solid #eee; padding-top:12px; overflow-wrap:anywhere }
.line b { flex:none }
@media(max-width:700px){.columns{display:block}}
</style>
