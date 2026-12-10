<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import AdminRepositoryList from '../components/AdminRepositoryList.vue'
import LogoutButton from '../components/LogoutButton.vue'
import { me } from '../services/auth'

// The session is checked here, not in a navigation guard, which could only
// accept, cancel or redirect: an unreachable backend needs a state of its own.
// This only decides what is displayed, the backend protects the data.
const state = ref<'checking' | 'error' | 'open'>('checking')
const router = useRouter()
let left = false

// replace: with the admin page kept in the history, back would return to it
// and be sent to the login page again.
function openLogin() {
  return router.replace('/admin/login')
}

async function checkSession(): Promise<void> {
  state.value = 'checking'
  try {
    const admin = await me()
    // A late answer must not move a visitor who is already on another page.
    if (left) {
      return
    }
    if (admin === null) {
      await openLogin()
      return
    }
    state.value = 'open'
  } catch {
    // The error is never read: the page shows a constant message.
    state.value = 'error'
  }
}

onMounted(checkSession)
onBeforeUnmount(() => {
  left = true
})
</script>

<template>
  <p v-if="state === 'checking'" role="status">Vérification de la session…</p>
  <template v-else-if="state === 'error'">
    <p role="alert">Impossible de vérifier la session pour le moment.</p>
    <button type="button" @click="checkSession">Réessayer</button>
  </template>
  <template v-else>
    <h1>Administration</h1>
    <nav aria-label="Administration">
      <RouterLink to="/admin">Projets</RouterLink>
    </nav>
    <!-- An action for the whole administration: neither a link nor part of a tab. -->
    <LogoutButton @logged-out="openLogin" />
    <section>
      <h2>Projets</h2>
      <AdminRepositoryList @session-expired="openLogin" />
    </section>
  </template>
</template>
