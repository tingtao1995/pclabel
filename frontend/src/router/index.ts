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
    {
      path: '/',
      component: () => import('@/layouts/AppLayout.vue'),
      children: [
        { path: '', redirect: '/projects' },
        { path: 'projects', name: 'projects', component: () => import('@/views/ProjectListView.vue') },
        {
          path: 'projects/:id',
          name: 'project',
          component: () => import('@/views/ProjectDetailView.vue'),
          props: true
        },
        { path: 'tasks', name: 'tasks', component: () => import('@/views/TasksView.vue') },
        {
          path: 'workspace/file/:fileId',
          name: 'file-workspace',
          component: () => import('@/views/WorkspaceView.vue'),
          props: true
        },
        {
          path: 'workspace/sequence/:sequenceId',
          name: 'sequence-workspace',
          component: () => import('@/views/WorkspaceView.vue'),
          props: true
        },
        {
          path: 'review/:taskId',
          name: 'review',
          component: () => import('@/views/ReviewView.vue'),
          props: true
        },
        {
          path: 'admin/users',
          name: 'admin-users',
          component: () => import('@/views/AdminUsersView.vue'),
          meta: { admin: true }
        },
        { path: 'settings', name: 'settings', component: () => import('@/views/SettingsView.vue') }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/projects' }
  ]
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  await auth.bootstrap()
  if (to.meta.public) {
    if (auth.isLoggedIn) return { path: auth.isAdmin ? '/projects' : '/tasks' }
    return true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.isAdmin && to.path.startsWith('/projects')) {
    return { path: '/tasks' }
  }
  if (to.meta.admin && !auth.isAdmin) {
    return { path: '/tasks' }
  }
  return true
})

export default router
