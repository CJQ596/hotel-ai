import { staffRouter } from '@/staff'
const component = () => import('./Tasks.vue')
const permission = 'clean:task:my'
export default staffRouter('保洁工作台', [
  { path:'/tasks', label:'我的工作', permission, component },
  { path:'/history', label:'已完成', permission, component }
])
