<script setup lang="ts">
import { computed, ref } from 'vue'

const props = withDefaults(
  defineProps<{
    src?: string | null
    text?: string | null
    height?: string
  }>(),
  { src: null, text: '房', height: '180px' }
)

const failed = ref(false)

const showImage = computed(() => Boolean(props.src) && !failed.value)
const initial = computed(() => (props.text || '房').trim().charAt(0))
</script>

<template>
  <div class="image-fallback" :style="{ height }">
    <img v-if="showImage" :src="src ?? ''" :alt="text ?? ''" @error="failed = true" />
    <div v-else class="placeholder">
      <span>{{ initial }}</span>
    </div>
  </div>
</template>

<style scoped>
.image-fallback {
  width: 100%;
  overflow: hidden;
  background: #e8eef6;
}

.image-fallback img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #dfe9f5 0%, #c7d8ea 100%);
  color: #5b7391;
  font-size: 44px;
  font-weight: 700;
}
</style>
