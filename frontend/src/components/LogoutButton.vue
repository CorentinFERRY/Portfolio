<script setup lang="ts">
import { ref } from 'vue'

import { logout } from '../services/auth'

const emit = defineEmits<{ loggedOut: [] }>()

const pending = ref(false)
const failed = ref(false)

async function signOut(): Promise<void> {
  // The disabled attribute only comes with the next render.
  if (pending.value) {
    return
  }
  pending.value = true
  failed.value = false
  try {
    await logout()
    emit('loggedOut')
  } catch {
    // The error is never read: the page shows a constant message.
    failed.value = true
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <button type="button" :disabled="pending" @click="signOut">Se déconnecter</button>
  <p v-if="failed" role="alert">La déconnexion a échoué, réessayez</p>
</template>
