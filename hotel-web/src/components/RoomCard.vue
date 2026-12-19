<script setup lang="ts">
import type { RoomTypeVO } from '@/types'
import { formatMoney } from '@/utils/format'
import ImageFallback from './ImageFallback.vue'

defineProps<{ room: RoomTypeVO }>()
defineEmits<{ (e: 'select'): void }>()
</script>

<template>
  <el-card class="room-card" shadow="hover" @click="$emit('select')">
    <ImageFallback :src="room.coverImage" :text="room.typeName" height="214px" />
    <div class="room-body">
      <div class="room-title-row">
        <span class="room-name">{{ room.typeName }}</span>
        <el-tag size="small" type="info">{{ room.rentType || '日租' }}</el-tag>
      </div>
      <div class="room-hotel">{{ room.hotelName }}</div>
      <div class="room-meta">
        <span v-if="room.area">{{ room.area }}㎡</span>
        <span v-if="room.bedNum">{{ room.bedNum }} 床</span>
        <span :class="{ 'full-text': (room.availableCount ?? 0) <= 0 }">
          {{ (room.availableCount ?? 0) > 0 ? `可订 ${room.availableCount} 间` : '所选日期已满' }}
        </span>
      </div>
      <div class="room-footer">
        <span class="price">{{ formatMoney(room.price) }}</span>
        <span class="muted">/晚</span>
        <el-button type="primary" link class="detail-link">查看详情</el-button>
      </div>
    </div>
  </el-card>
</template>

<style scoped>
.room-card {
  cursor: pointer;
  border-radius: 12px;
  overflow: hidden;
  padding: 0;
}

.room-card :deep(.el-card__body) {
  padding: 0;
}

.room-body {
  padding: 20px;
}

.room-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.room-name {
  font-family: var(--display);
  color: var(--brand);
  font-size: 21px;
  font-weight: 600;
}

.room-hotel {
  margin-top: 6px;
  color: var(--muted);
  font-size: 13px;
}

.room-meta {
  display: flex;
  gap: 12px;
  margin-top: 10px;
  font-size: 13px;
  color: #4b5563;
}

.full-text {
  color: #dc2626;
  font-weight: 600;
}

.room-footer {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin-top: 14px;
}

.price { font: 600 25px Georgia, serif; }
.detail-link {
  margin-left: auto;
}
</style>
