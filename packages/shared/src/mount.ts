import { createApp } from 'vue'
import { createPinia } from 'pinia'
import {
  ElButton,
  ElCard,
  ElContainer,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElHeader,
  ElInput,
  ElMain,
  ElMenu,
  ElMenuItem,
  ElOption,
  ElPageHeader,
  ElSelect,
  ElTag,
  ElLoading
} from 'element-plus'
import 'element-plus/dist/index.css'
import type { Component } from 'vue'
import type { Router } from 'vue-router'
import './styles/global.css'

export function mount(App: Component, router: Router) {
  const app = createApp(App)
    .use(createPinia())
    .use(router)

  for (const component of [
    ElButton,
    ElCard,
    ElContainer,
    ElEmpty,
    ElForm,
    ElFormItem,
    ElHeader,
    ElInput,
    ElMain,
    ElMenu,
    ElMenuItem,
    ElOption,
    ElPageHeader,
    ElSelect,
    ElTag,
    ElLoading
  ]) app.use(component)

  app.mount('#app')
}
