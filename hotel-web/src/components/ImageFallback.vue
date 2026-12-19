<script setup lang="ts">
import { computed, ref, useId } from 'vue'

const props = defineProps<{ src?: string | null; text?: string | null; height?: string }>()
const failed = ref('')
const uid = useId()
const twin = computed(() => props.text?.includes('双床'))
const lake = computed(() => props.text?.includes('湖'))
const accent = computed(() => twin.value ? '#7b5543' : lake.value ? '#42665c' : '#a1623e')
const source = computed(() => props.src?.startsWith('/api/file/')
  ? (import.meta.env.VITE_API_BASE_URL || '/gateway') + props.src : props.src)
</script>

<template>
  <div class="image-fallback" :style="{ height }">
    <img v-if="source && failed !== source" :src="source" :alt="text ?? ''" @error="failed = source || ''" />
    <svg v-else viewBox="0 0 520 300" preserveAspectRatio="xMidYMid slice" role="img" :aria-label="text + '示意图'">
      <defs>
        <linearGradient :id="uid + 'sky'" x2="0" y2="1">
          <stop :stop-color="lake ? '#86b3b2' : '#d9aa87'"/><stop offset="1" stop-color="#fff4d4"/>
        </linearGradient>
        <linearGradient :id="uid + 'wall'">
          <stop stop-color="#fff3d6"/><stop offset="1" :stop-color="twin ? '#b38e73' : '#dbc3a7'"/>
        </linearGradient>
        <linearGradient :id="uid + 'bed'" x2="0.2" y2="1">
          <stop stop-color="#fffef6"/><stop offset="1" stop-color="#e5d9c6"/>
        </linearGradient>
      </defs>
      <rect width="520" height="300" :fill="'url(#' + uid + 'wall)'"/>
      <path d="M0 0h520v26H185L0 56Z" fill="#f5e5cd"/>
      <path d="M0 237l185-32h335v95H0Z" fill="#a77e59"/>
      <path d="M0 246l224-29h224L345 300H0Z" fill="#dec09b"/>
      <rect x="0" width="180" height="229" :fill="'url(#' + uid + 'sky)'"/>
      <circle cx="68" cy="88" r="28" fill="#fff1c5"/>
      <g v-if="lake">
      <path d="M0 142Q55 120 93 101T188 77v130H0Z" fill="#8aa59b"/>
      <path d="M0 112Q50 118 97 144T180 129v103H0Z" fill="#4f766c"/>
      <path d="M0 164h176v69H0Z" fill="#acc5b9"/>
      <path d="M0 178h98l-55 3 72 6-115 6Z" fill="#f3ddac"/>
      </g>
      <g v-else>
        <path d="M0 96H25V110H45V70H57V41H63V77H72V118H118V92H174V235H0Z" fill="#b68974"/>
        <path d="M0 122H44V150H76V93H104V144H161V235H0Z" fill="#785e56"/>
        <g v-for="row in 7" :key="row" fill="#ffe0ab" opacity=".83">
          <rect v-for="col in 3" :key="col" :x="68+col*9" :y="94+row*9" width="4" height="5"/>
          <rect x="18" :y="121+row*10" width="7" height="4"/>
        </g>
      </g>
      <path d="M32 0v233M132 0v233M0 157h174" stroke="#504638" stroke-width="5"/>
      <path d="M103 0h94v212l-69 12q28-95-25-224" fill="#af8b68"/>
      <path d="M107 0h55l6 217-62 13q41-95 1-230" fill="#fff6dd" opacity=".88"/>
      <path d="M150 0l1 222M177 0l3 214" stroke="#76553b" stroke-width="5" opacity=".25"/>
      <rect x="205" y="111" width="315" height="103" rx="6" :fill="accent"/>
      <path v-for="i in 30" :key="i" :d="'M'+(205+i*11)+' 112v92'" stroke="#332920" opacity=".14"/>
      <g transform="translate(320 41)">
        <rect width="94" height="61" fill="#735037"/>
        <rect x="3" y="3" width="88" height="55" fill="#fdf0d9"/>
        <circle cx="60" cy="24" r="13" fill="#d69264"/>
        <path d="M9 44q21-26 50-8l26 7v9H9Z" :fill="accent"/>
      </g>
      <g v-for="x in [226,485]" :key="x" :transform="'translate('+x+' 0)'">
        <path d="M0 20v86" stroke="#4e4439" stroke-width="2"/>
        <circle cy="113" r="27" fill="#fff4b7" opacity=".24"/>
        <circle cy="113" r="12" fill="#ffefb7"/>
        <path d="M-13 111a13 13 0 0 1 26 0" fill="#bd8540"/>
        <rect x="-30" y="179" width="60" height="45" fill="#634431"/>
        <rect x="-32" y="176" width="64" height="7" fill="#bb8959"/>
      </g>
      <g v-for="x in twin ? [228,390] : [255]" :key="x"
         :transform="'translate('+x+' 0) scale('+(twin ? 0.45 : 1)+' 1)'">
        <path d="M-87 274H224l45 26H-124Z" fill="#543a30" opacity=".3"/>
        <path d="M0 183h209l27 96H-84Z" fill="#4a382c"/>
        <path d="M1 164h210l29 75v31H-86v-36Z" :fill="'url(#' + uid + 'bed)'"/>
        <path v-for="a in [8,108]" :key="a" :transform="'translate('+a+' 0)'"
              d="M0 132q42-6 91 0l9 38q-54 11-115 1Z" fill="#fff9ea" stroke="#dfd4c0"/>
        <path d="M-14 175q87-6 228 0l6 18H-35Z" fill="#d3c5b2"/>
        <path d="M-36 190Q80 183 222 191l17 48-325-1Z" fill="#fff9ed"/>
        <path d="M-65 218l298 1 7 20v23l-326-1v-23Z" :fill="accent"/>
        <path d="M-86 239h326v17H-86Z" opacity=".12"/>
        <path d="M-86 252h326" stroke="#e4c688" stroke-width="2"/>
      </g>
      <path d="M48 264Q30 222 48 177M48 245q17-41 50-60" stroke="#355540" stroke-width="3" fill="none"/>
      <path d="M48 215Q2 193 9 153q43 18 39 62M45 216q-8-58 40-78-6 54-40 78M56 232q14-54 64-47-22 39-64 47M41 242Q4 241 0 201q32 1 41 41" fill="#355747"/>
      <path d="M17 237h60l-9 48H26Z" fill="#c77c50"/>
      <path d="M17 237h18l6 48H26Z" fill="#e9aa78"/>
    </svg>
  </div>
</template>

<style scoped>
.image-fallback { overflow: hidden; background: #eee6d6; }
img, svg { width: 100%; height: 100%; display: block; object-fit: cover; }
</style>
