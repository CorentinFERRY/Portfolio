<script setup lang="ts">
import { onMounted, ref } from 'vue'

import { getAdminRepositories } from '../services/adminRepositories'
import type { AdminRepository } from '../types/adminRepository'
import AdminRepositoryRow from './AdminRepositoryRow.vue'

// One discriminated state so two states can never be rendered at once.
type ListState =
  | { kind: 'loading' }
  | { kind: 'error' }
  | { kind: 'empty' }
  | { kind: 'success'; repositories: AdminRepository[] }

const state = ref<ListState>({ kind: 'loading' })
// Apart from the state, which is already 'loading' before the first request.
let requestPending = false

async function load(): Promise<void> {
  // aria-disabled only informs: the button can still be clicked.
  if (requestPending) {
    return
  }
  requestPending = true
  state.value = { kind: 'loading' }
  try {
    const repositories = await getAdminRepositories()
    state.value = repositories.length === 0 ? { kind: 'empty' } : { kind: 'success', repositories }
  } catch {
    // The error is never read: the page shows a constant message.
    state.value = { kind: 'error' }
  } finally {
    requestPending = false
  }
}

onMounted(load)
</script>

<template>
  <!-- Always rendered, and never disabled, so that it keeps the keyboard focus. -->
  <button type="button" :aria-disabled="state.kind === 'loading'" @click="load">Recharger la liste</button>
  <p v-if="state.kind === 'loading'" role="status">Chargement des dépôts…</p>
  <p v-else-if="state.kind === 'error'" role="alert">Impossible de charger les dépôts pour le moment.</p>
  <p v-else-if="state.kind === 'empty'" role="status">Aucun dépôt public sur GitHub pour le moment.</p>
  <template v-else>
    <p>Les dépôts cochés sont publiés sur le site.</p>
    <ul>
      <AdminRepositoryRow
        v-for="repository in state.repositories"
        :key="repository.id"
        :repository="repository"
      />
    </ul>
  </template>
</template>
