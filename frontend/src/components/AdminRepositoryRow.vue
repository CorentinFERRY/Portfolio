<script setup lang="ts">
import type { AdminRepository } from '../types/adminRepository'

defineProps<{ repository: AdminRepository }>()
</script>

<template>
  <li>
    <input :id="`repository-${repository.id}`" type="checkbox" :checked="repository.selected" />
    <label :for="`repository-${repository.id}`">{{ repository.name }}</label>
    <p v-if="repository.description !== null" data-test="description">{{ repository.description }}</p>
    <span v-if="repository.language !== null" data-test="language">{{ repository.language }}</span>
    <time v-if="repository.pushedAt !== null" data-test="pushed-at" :datetime="repository.pushedAt">{{ repository.pushedAt }}</time>
  </li>
</template>
