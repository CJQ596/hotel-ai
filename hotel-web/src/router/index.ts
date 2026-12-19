import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true }
    },
    { path: '/', redirect: '/rooms' },
    { path: '/rooms', name: 'rooms', meta: { public: true }, component: () => import('../views/RoomListView.vue') },
    {
      path: '/rooms/:id',
      name: 'room-detail',
      meta: { public: true },
      component: () => import('../views/RoomDetailView.vue')
    },
    { path: '/me', name: 'me', component: () => import('../views/MemberView.vue') },
    { path: '/dining/:id', name: 'dining', component: () => import('../views/DiningView.vue') },
    { path: '/orders', name: 'orders', component: () => import('../views/OrdersView.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/rooms' }
  ]
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (!to.meta.public && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && auth.isLoggedIn) {
    return { name: 'rooms' }
  }
  return true
})

export default router
