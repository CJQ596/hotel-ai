import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from './stores/auth'
import { logout } from './api/auth'

export type StaffPage = {
  path: string
  label: string
  permission: string
  component: NonNullable<RouteRecordRaw['component']>
}

export function staffRouter(title: string, pages: StaffPage[]) {
  const router = createRouter({
    history: createWebHistory(),
    routes: [
      { path:'/login', name:'login', component:() => import('./views/LoginView.vue'),
        props:{ title, permissions:pages.map(p => p.permission) } },
      ...pages.map(p => ({ path:p.path, component:p.component, meta:{ label:p.label, permission:p.permission } })),
      { path:'/:pathMatch(.*)*', redirect:pages[0].path }
    ]
  })
  router.beforeEach(to => {
    const auth = useAuthStore()
    const allowed = pages.filter(p => auth.user?.permissions?.includes(p.permission))
    if (!auth.isLoggedIn || !allowed.length) {
      if (auth.isLoggedIn) auth.clear()
      return to.name === 'login' || { name:'login', query:{ redirect:to.fullPath } }
    }
    if (!allowed.some(p => p.path === to.path)) return allowed[0].path
    return true
  })
  return router
}

export async function signOut() {
  const auth = useAuthStore()
  try { await logout() } finally {
    auth.clear()
    location.replace('/login')
  }
}
