import { staffRouter, type StaffPage } from '@/staff'

const catalog = () => import('./views/Catalog.vue')
const operations = () => import('./views/Operations.vue')
export const pages: StaffPage[] = [
  { path:'/overview', label:'经营概览', permission:'order:manage', component:() => import('./views/Overview.vue') },
  { path:'/orders', label:'前台订单', permission:'order:manage', component:() => import('./views/AdminOrdersView.vue') },
  { path:'/rooms', label:'实时房态', permission:'room:manage', component:catalog },
  { path:'/inventory', label:'房量日历', permission:'room:type:manage', component:() => import('./views/Inventory.vue') },
  { path:'/cleaning', label:'保洁调度', permission:'clean:task:manage', component:() => import('./views/Dispatch.vue') },
  { path:'/hotels', label:'酒店管理', permission:'hotel:manage', component:catalog },
  { path:'/types', label:'房型管理', permission:'room:type:manage', component:catalog },
  { path:'/products', label:'餐品管理', permission:'food:manage', component:catalog },
  { path:'/meals', label:'送餐订单', permission:'order:manage', component:operations },
  { path:'/reviews', label:'住客评价', permission:'comment:manage', component:operations },
  { path:'/members', label:'会员积分', permission:'system:points:manage', component:operations },
  { path:'/accounts', label:'账号管理', permission:'system:user:manage', component:operations },
  { path:'/roles', label:'角色权限', permission:'system:role:manage', component:() => import('./views/Roles.vue') },
  { path:'/logs', label:'操作日志', permission:'system:log:manage', component:operations }
]
export default staffRouter('酒店运营工作台', pages)
