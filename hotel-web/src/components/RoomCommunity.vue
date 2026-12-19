<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '@/api/http'
import type { PageResult } from '@/types'

const props = defineProps<{ id: number }>()
type Review = { id:number, score:number, content:string, replies:{content:string}[] }
const saved = ref(false)
const busy = ref(false)
const reviews = ref<Review[]>([])
onMounted(async () => {
  saved.value = (await api.get<{collected:boolean}>('/user/collect/check/' + props.id)).collected
  reviews.value = (await api.get<PageResult<Review>>('/user/comment/page/' + props.id, { pageSize: 3 })).records
})
async function toggle() {
  busy.value = true
  try {
    saved.value = (await api.post<{collected:boolean}>('/user/collect/toggle/' + props.id)).collected
  } finally { busy.value = false }
}
</script>

<template>
  <el-button round :loading="busy" @click="toggle">{{ saved ? '♥ 已收藏' : '♡ 收藏房型' }}</el-button>
  <details v-if="reviews.length">
    <summary>近期住客评价</summary>
    <article v-for="review in reviews" :key="review.id">
      <strong>{{ review.score }} / 5</strong>　{{ review.content }}
      <p v-for="(reply, i) in review.replies" :key="i" class="muted">回复　{{ reply.content }}</p>
    </article>
  </details>
</template>

<style scoped>
details { margin-top: 16px; color: var(--brand); overflow-wrap: anywhere }
summary { cursor: pointer }
article { padding: 12px 0; border-bottom: 1px solid #eee }
</style>
