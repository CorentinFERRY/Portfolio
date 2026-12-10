<script setup lang="ts">
import { onMounted, ref } from 'vue'

import {
  AdminUnavailableError,
  deselectRepository,
  getAdminRepositories,
  RepositoryNotFoundError,
  RequestForbiddenError,
  selectRepository,
  SessionExpiredError,
} from '../services/adminRepositories'
import type { AdminRepository } from '../types/adminRepository'
import AdminRepositoryRow from './AdminRepositoryRow.vue'

const emit = defineEmits<{ sessionExpired: [] }>()

// One discriminated state so two states can never be rendered at once.
type ListState =
  | { kind: 'loading' }
  | { kind: 'error' }
  | { kind: 'empty' }
  | { kind: 'success'; repositories: AdminRepository[] }

const state = ref<ListState>({ kind: 'loading' })
// Apart from the state, which is already 'loading' before the first request.
let requestPending = false
// The repositories being changed: several rows can change at the same time.
const changingIds = ref(new Set<number>())
// The message of each row whose last change failed, by repository id.
const messages = ref(new Map<number, string>())

// Only the type of the error is read: the page shows one of these constants.
function changeMessageOf(error: unknown): string {
  if (error instanceof RequestForbiddenError) {
    return 'Modification refusée, réessayez'
  }
  if (error instanceof RepositoryNotFoundError) {
    return 'Dépôt introuvable sur GitHub, rechargez la liste'
  }
  if (error instanceof AdminUnavailableError) {
    return 'Modification non enregistrée, réessayez'
  }
  // UnknownOutcomeError, and any other error: nothing proves a refusal.
  return "Résultat inconnu : la case n'est peut-être pas à jour, réessayez ou rechargez la liste"
}

async function load(): Promise<void> {
  // aria-disabled only informs: the button can still be clicked. A reload
  // replaces every row, and the answer of a pending change would be lost.
  if (requestPending || changingIds.value.size > 0) {
    return
  }
  requestPending = true
  messages.value.clear()
  state.value = { kind: 'loading' }
  try {
    const repositories = await getAdminRepositories()
    state.value = repositories.length === 0 ? { kind: 'empty' } : { kind: 'success', repositories }
  } catch (error) {
    if (error instanceof SessionExpiredError) {
      emit('sessionExpired')
      return
    }
    state.value = { kind: 'error' }
  } finally {
    requestPending = false
  }
}

async function toggle(repository: AdminRepository): Promise<void> {
  // The service does not prevent two changes of the same repository. During a
  // reload, the row can still be clicked until the next render.
  if (requestPending || changingIds.value.has(repository.id)) {
    return
  }
  changingIds.value.add(repository.id)
  messages.value.delete(repository.id)
  const change = repository.selected ? deselectRepository : selectRepository
  try {
    await change(repository.id)
    // A success is enough to know the new state: the list is not read again.
    repository.selected = !repository.selected
  } catch (error) {
    if (error instanceof SessionExpiredError) {
      emit('sessionExpired')
      return
    }
    messages.value.set(repository.id, changeMessageOf(error))
  } finally {
    changingIds.value.delete(repository.id)
  }
}

onMounted(load)
</script>

<template>
  <!-- Always rendered, and never disabled, so that it keeps the keyboard focus. -->
  <button
    type="button"
    :aria-disabled="state.kind === 'loading' || changingIds.size > 0"
    @click="load"
  >Recharger la liste</button>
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
        :pending="changingIds.has(repository.id)"
        :message="messages.get(repository.id)"
        @toggle="toggle(repository)"
      />
    </ul>
  </template>
</template>
