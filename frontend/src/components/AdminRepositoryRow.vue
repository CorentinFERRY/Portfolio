<script setup lang="ts">
import type { AdminRepository } from '../types/adminRepository'

defineProps<{ repository: AdminRepository; pending: boolean; message?: string }>()
defineEmits<{ toggle: [] }>()
</script>

<template>
  <li>
    <!-- prevent: the browser would move the box before the backend has answered.
         aria-disabled: a disabled box would lose the keyboard focus. -->
    <input
      :id="`repository-${repository.id}`"
      type="checkbox"
      :checked="repository.selected"
      :aria-disabled="pending"
      :aria-describedby="message === undefined ? undefined : `repository-${repository.id}-message`"
      @click.prevent="$emit('toggle')"
    />
    <label :for="`repository-${repository.id}`">{{ repository.name }}</label>
    <p v-if="pending" role="status">Enregistrement…</p>
    <p v-if="message !== undefined" :id="`repository-${repository.id}-message`" role="alert">{{ message }}</p>
    <p v-if="repository.description !== null" data-test="description">{{ repository.description }}</p>
    <span v-if="repository.language !== null" data-test="language">{{ repository.language }}</span>
    <time v-if="repository.pushedAt !== null" data-test="pushed-at" :datetime="repository.pushedAt">{{ repository.pushedAt }}</time>
  </li>
</template>
