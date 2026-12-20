import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true, title: '登录' }
    },
    {
      path: '/',
      component: () => import('@/layouts/MainLayout.vue'),
      redirect: '/chat',
      children: [
        {
          path: 'chat',
          name: 'Chat',
          component: () => import('@/views/ChatView.vue'),
          meta: { title: '智能问答' }
        },
        {
          path: 'docs',
          name: 'DocsCenter',
          component: () => import('@/views/DocsCenterView.vue'),
          meta: { title: '文档中心' }
        },
        {
          path: 'profile',
          name: 'Profile',
          component: () => import('@/views/ProfileView.vue'),
          meta: { title: '个人中心' }
        },
        {
          path: 'knowledge',
          name: 'Knowledge',
          component: () => import('@/views/KnowledgeView.vue'),
          meta: { title: '知识库管理', requiresAdmin: true }
        },
        {
          path: 'admin/users',
          name: 'AdminUsers',
          component: () => import('@/views/AdminUsersView.vue'),
          meta: { title: '用户管理', requiresAdmin: true }
        },
        {
          path: 'dashboard',
          name: 'Dashboard',
          component: () => import('@/views/DashboardView.vue'),
          meta: { title: '数据看板', requiresAdmin: true }
        },
        {
          path: 'admin/audit',
          name: 'AdminAudit',
          component: () => import('@/views/AdminAuditView.vue'),
          meta: { title: '操作审计', requiresAdmin: true }
        }
      ]
    }
  ]
})

router.beforeEach(async (to) => {
  const userStore = useUserStore()
  if (to.meta.public) {
    if (userStore.isLoggedIn && to.path === '/login') {
      return '/chat'
    }
    return true
  }
  if (!userStore.isLoggedIn) {
    return '/login'
  }
  if (!userStore.userInfo) {
    try {
      await userStore.refreshProfile()
    } catch {
      await userStore.logout(false)
      return '/login'
    }
  }
  if (to.meta.requiresAdmin && !userStore.isAdmin) {
    return '/chat'
  }
  return true
})

export default router
