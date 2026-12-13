import { createRouter, createWebHistory, type Router, type RouterHistory } from 'vue-router'

import AdminView from '../views/AdminView.vue'
import HomeView from '../views/HomeView.vue'
import LoginView from '../views/LoginView.vue'
import NotFoundView from '../views/NotFoundView.vue'

/** The history is a parameter so that tests can keep it in memory. */
export function createAppRouter(history: RouterHistory = createWebHistory()): Router {
  return createRouter({
    history,
    routes: [
      { path: '/', component: HomeView },
      { path: '/admin', component: AdminView },
      { path: '/admin/login', component: LoginView },
      // Rendered in place, without a redirect: the wrong url stays visible.
      { path: '/:pathMatch(.*)*', component: NotFoundView },
    ],
  })
}
