<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import LoginForm from '../components/LoginForm.vue'
import { me } from '../services/auth'

const checking = ref(true)
const router = useRouter()
let left = false

// Always this fixed path: a target read from the url would be an open
// redirect. replace keeps the login page out of the history, where back would
// lead to it and be sent to the admin page again.
function openAdmin() {
  return router.replace('/admin')
}

async function isSignedIn(): Promise<boolean> {
  try {
    return (await me()) !== null
  } catch {
    // Unknown session: the form is shown, and a login gives its own error.
    return false
  }
}

onMounted(async () => {
  const signedIn = await isSignedIn()
  // A late answer must not move a visitor who is already on another page.
  if (left) {
    return
  }
  if (signedIn) {
    await openAdmin()
    return
  }
  checking.value = false
})
onBeforeUnmount(() => {
  left = true
})
</script>

<template>
  <p v-if="checking" role="status">Vérification de la session…</p>
  <LoginForm v-else @authenticated="openAdmin" />
</template>
