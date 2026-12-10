import { createRouter, createWebHistory } from 'vue-router'
import DepartmentView from '../views/DepartmentView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      name: 'home',
      component: DepartmentView,
    },
    {
      path: '/about',
      name: 'about',
      // route level code-splitting
      // this generates a separate chunk (About.[hash].js) for this route
      // which is lazy-loaded when the route is visited.
      component: () => import('../views/AboutView.vue'),
    },
    {
      path: '/administration',
      name: 'administration',
      component: () => import('../views/AdministrationView.vue'),
    },
    {
      path: '/administration/imports-historiques',
      name: 'admin-imports',
      component: () => import('../views/ImportHistoryView.vue'),
    },
    {
      path: '/operations',
      name: 'operations',
      component: () => import('../views/OperationsView.vue'),
    },
    {
      path: '/etudiant/demandes',
      name: 'student-requests',
      component: () => import('../views/StudentRequestsView.vue'),
    },
    {
      path: '/enseignant',
      name: 'teacher',
      component: () => import('../views/TeacherView.vue'),
    },
  ],
})

export default router
