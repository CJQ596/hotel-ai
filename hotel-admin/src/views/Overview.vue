<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '@/api/http'
import { formatMoney } from '@/utils/format'
import { dateAt } from '@/utils/stay'
type Summary = { arrivals:number, staying:number, departures:number, revenue:number, trend:{day:string, amount:number}[] }
const data = ref<Summary>()
const week = computed(() => Array.from({length:7}, (_,i) => {
  const day = dateAt(i)
  return { day: day.slice(5), amount: data.value?.trend.find(d => d.day === day)?.amount || 0 }
}))
const max = computed(() => Math.max(1,...week.value.map(d => d.amount)))
async function load() { data.value = await api.get('/admin/operations/overview') }
onMounted(load)
</script>

<template>
  <section class="actions">
    <b>全部门店</b><span class="muted">今日前台工作</span><el-button size="small" @click="load">刷新</el-button>
  </section>
  <section v-if="data" class="metrics">
    <article v-for="(value,name) in {'今日待入住':data.arrivals,'当前在住':data.staying,'今日待退房':data.departures,'今日有效房费':formatMoney(data.revenue)}" :key="name" class="panel">
      {{ name }}<strong>{{ value }}</strong>
    </article>
  </section>
  <section class="panel">
    <h3>未来七天待入住订单</h3>
    <div class="chart">
      <div v-for="d in week" :key="d.day">
        <b>{{ d.amount }}</b><i :style="{height: (4 + 152*d.amount/max)+'px'}"></i>{{ d.day }}
      </div>
    </div>
  </section>
  <p class="muted">房费按今日支付且未退款的客房订单汇总，单位为元。餐单另计。</p>
  <el-button type="primary" @click="$router.push('/orders')">前往前台办理入住 →</el-button>
</template>

<style scoped>
.metrics { display:grid; grid-template-columns:repeat(auto-fit,minmax(180px,1fr)); gap:16px; margin-bottom:20px; color:#516b61 }
.metrics article:first-child { background:#1c554b; color:#fff }
strong { display:block; font-size:30px; margin-top:22px; overflow-wrap:anywhere }
.chart { display:flex; align-items:end; justify-content:space-around; height:224px; background:repeating-linear-gradient(#fff,#fff 54px,#edf3ee 55px); min-width:440px }
.chart div { text-align:center; font-size:14px; color:var(--muted) }
.chart b { color:var(--brand) }
.chart i { display:block; width:clamp(34px,4vw,80px); background:#45806f; border-radius:6px 6px 0 0; margin:10px auto }
.chart div:first-child i { background:#cb8947 }
</style>
