<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElInputNumber, ElMessage, ElPagination } from 'element-plus'
import { useRoute } from 'vue-router'
import { api } from '@/api/http'
import { formatMoney } from '@/utils/format'
import type { PageResult } from '@/types'

type Item = { id?:number, name?:string, typeName?:string, hotelName?:string, price?:number,
  hotelId?:number, roomTypeId?:number, roomNum?:string, floor?:number, status:number, area?:number,
  bedNum?:number, address?:string, phone?:string, stock?:number, type?:string, intro?:string }
const config = {
  rooms: ['房间','/admin/room','/admin/operations/rooms','typeOptions'],
  types: ['房型','/admin/roomType','/admin/roomType/page','hotelOptions'],
  products: ['餐品','/food/product','/food/product/page',''],
  hotels: ['酒店','/admin/hotel','/admin/operations/hotels','']
}
const kind = useRoute().path.slice(1) as keyof typeof config
const [label, base, list, choices] = config[kind]
const rows = ref<Item[]>([])
const options = ref<{id:number,label:string}[]>([])
const page = ref(1)
const total = ref(0)
const term = ref('')
const draft = ref<Item>({status:1})
const visible = ref(false)
const busy = ref(false)
const states = ['', '空闲', '在住', '清扫中', '维修中']
const hotel = (r:Item) => r.hotelName || options.value.find(o => o.id === r.hotelId)?.label
const filtered = computed(() => rows.value.filter(r =>
  [hotel(r),r.name,r.roomNum,r.typeName].join(' ').includes(term.value.trim())))
async function load() {
  if (choices) options.value = await api.get('/admin/operations/' + choices)
  if (list.endsWith('/page')) {
    const data = await api.get<PageResult<Item>>(list,{ pageNum:page.value, pageSize:30 })
    rows.value = data.records
    total.value = data.total
  } else rows.value = await api.get(list)
}
onMounted(load)
function edit(row?:Item) {
  draft.value = row ? { ...row } : {status:1}
  visible.value = true
}
async function save() {
  const d = draft.value
  const invalid = {
    rooms:!d.roomNum?.trim() || !d.roomTypeId || !d.floor,
    hotels:!d.name?.trim() || !d.address?.trim() || !d.phone?.trim(),
    types:!d.hotelId || !d.typeName?.trim() || !d.price,
    products:!d.name?.trim() || !d.type?.trim() || !d.price || d.stock == null
  }
  if (invalid[kind]) { ElMessage.warning('请完整填写必填项'); return }
  busy.value = true
  try {
    if (!d.id) await api.post(base + (kind === 'products' ? '/add' : '/save'), undefined, d)
    else if (kind === 'hotels') await api.post(base + '/update', undefined, d)
    else await api.put(base + '/update', d)
    visible.value = false
    await load()
    ElMessage.success('已保存')
  } finally { busy.value = false }
}
</script>

<template>
  <div class="actions">
    <el-input v-model="term" style="width:230px" placeholder="在当前页搜索" clearable />
    <el-button type="primary" @click="edit()">新增{{ label }}</el-button>
    <el-button @click="load">刷新</el-button>
  </div>
  <div class="tiles">
    <article v-for="r in filtered" :key="r.id" class="panel">
      <small>{{ hotel(r) || r.type || r.phone }}</small>
      <h3>{{ r.roomNum || r.typeName || r.name }}</h3>
      <p v-if="kind==='rooms'">{{ r.floor }} 层 · {{ r.typeName }}</p>
      <p v-else-if="kind==='hotels'">{{ r.address }}</p>
      <p v-else>{{ formatMoney(r.price) }}　{{ kind==='products' ? '库存 '+r.stock : (r.area || '—')+' ㎡' }}</p>
      <footer>
        <el-tag v-if="kind==='rooms'" :type="(['info','success','primary','warning','danger'] as const)[r.status]">{{ states[r.status] }}</el-tag>
        <el-tag v-else :type="r.status ? 'success':'info'">{{ r.status ? '已启用':'已停用' }}</el-tag>
        <el-button link type="primary" :disabled="kind==='rooms' && [2,3].includes(r.status)" @click="edit(r)">编辑{{ label }}</el-button>
      </footer>
    </article>
  </div>
  <el-empty v-if="!filtered.length" description="暂无匹配记录" />
  <el-pagination v-if="total>30" v-model:current-page="page" :page-size="30" :total="total" layout="prev,pager,next" @current-change="load" />
  <el-dialog v-model="visible" width="min(460px,94vw)" :title="(draft.id ? '编辑':'新增') + label">
    <el-form label-width="76px">
      <template v-if="kind==='rooms'">
        <el-form-item label="所属房型"><el-select v-model="draft.roomTypeId"><el-option v-for="o in options" :key="o.id" :value="o.id" :label="o.label"/></el-select></el-form-item>
        <el-form-item label="房号"><el-input v-model="draft.roomNum" maxlength="20"/></el-form-item>
        <el-form-item label="楼层"><el-input-number v-model="draft.floor" :min="1" :precision="0"/></el-form-item>
      </template>
      <template v-if="kind==='types'">
        <el-form-item label="酒店"><el-select v-model="draft.hotelId" :disabled="!!draft.id"><el-option v-for="o in options" :key="o.id" :value="o.id" :label="o.label"/></el-select></el-form-item>
        <el-form-item label="房型名称"><el-input v-model="draft.typeName" maxlength="50"/></el-form-item>
        <el-form-item label="面积 ㎡"><el-input-number v-model="draft.area" :min="1" :precision="0"/></el-form-item>
        <el-form-item label="床位"><el-input-number v-model="draft.bedNum" :min="1" :precision="0"/></el-form-item>
      </template>
      <el-form-item v-if="['hotels','products'].includes(kind)" label="名称"><el-input v-model="draft.name" maxlength="50"/></el-form-item>
      <template v-if="kind==='hotels'">
        <el-form-item label="地址"><el-input v-model="draft.address"/></el-form-item>
        <el-form-item label="电话"><el-input v-model="draft.phone" maxlength="20"/></el-form-item>
      </template>
      <template v-if="kind==='products'">
        <el-form-item label="分类"><el-input v-model="draft.type"/></el-form-item>
        <el-form-item label="库存"><el-input-number v-model="draft.stock" :min="0" :precision="0"/></el-form-item>
      </template>
      <el-form-item v-if="['products','types'].includes(kind)" label="价格"><el-input-number v-model="draft.price" :min="0.01" :precision="2"/></el-form-item>
      <el-form-item v-if="['hotels','types'].includes(kind)" label="简介"><el-input v-model="draft.intro" type="textarea"/></el-form-item>
      <el-form-item label="状态">
        <el-select v-model="draft.status">
          <el-option :value="1" :label="kind==='rooms' ? '空闲':'启用'"/>
          <el-option :value="kind==='rooms' ? 4:0" :label="kind==='rooms' ? '维修中':'停用'"/>
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer><el-button type="primary" :loading="busy" @click="save">保存</el-button></template>
  </el-dialog>
</template>

<style scoped>
.tiles { display:grid; grid-template-columns:repeat(auto-fill,minmax(246px,1fr)); gap:16px }
.tiles small,.tiles p { color:var(--muted) }
.tiles h3 { font-size:23px; margin:12px 0 }
.tiles footer { display:flex; justify-content:space-between; border-top:1px solid #eee; padding-top:12px }
</style>
