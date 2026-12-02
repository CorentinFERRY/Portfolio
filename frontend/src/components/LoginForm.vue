<script setup lang="ts">
import { ref } from 'vue'

import { InvalidCredentialsError, login } from '../services/auth'

const emit = defineEmits<{ authenticated: [] }>()

// Fixed table: the page shows one of these constants, never a text that came
// from the server or from an error, and never says which field was wrong.
const MESSAGES = {
  invalid_credentials: 'Identifiants incorrects',
  unavailable: 'Une erreur est survenue, réessayez',
} as const

type ErrorCode = keyof typeof MESSAGES

const username = ref('')
const password = ref('')
const pending = ref(false)
const errorCode = ref<ErrorCode | null>(null)

// Submitted by script only (no action attribute), so the document CSP
// form-action 'none' blocks nothing.
async function submit(): Promise<void> {
  if (pending.value) {
    return
  }
  pending.value = true
  errorCode.value = null
  try {
    await login({ username: username.value, password: password.value })
    emit('authenticated')
  } catch (error) {
    errorCode.value = error instanceof InvalidCredentialsError ? 'invalid_credentials' : 'unavailable'
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <form @submit.prevent="submit">
    <label for="login-username">Nom d'utilisateur</label>
    <input
      id="login-username"
      v-model="username"
      name="username"
      type="text"
      autocomplete="username"
    />
    <label for="login-password">Mot de passe</label>
    <input
      id="login-password"
      v-model="password"
      name="password"
      type="password"
      autocomplete="current-password"
    />
    <button type="submit" :disabled="pending">Se connecter</button>
    <p v-if="errorCode" role="alert">{{ MESSAGES[errorCode] }}</p>
  </form>
</template>
