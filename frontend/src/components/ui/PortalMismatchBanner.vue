<script setup lang="ts">
import { useRouter } from 'vue-router'
import type { PortalDefinition, PortalMismatchInfo } from '../../utils/portalAuth'

defineProps<{
  mismatch: PortalMismatchInfo
}>()

const emit = defineEmits<{
  reset: []
}>()

let router: ReturnType<typeof useRouter> | null = null
try {
  router = useRouter()
} catch {
  router = null
}

function openPortal(portal: PortalDefinition) {
  if (router) {
    void router.push(portal.route)
    return
  }
  if (typeof window !== 'undefined') {
    window.location.assign(portal.route)
  }
}
</script>

<template>
  <div class="alert alert-warning py-3 small" role="alert">
    <p class="fw-semibold mb-1">
      <i class="fas fa-exchange-alt me-1" aria-hidden="true" />
      Compte reconnu : {{ mismatch.userLabel }}
    </p>
    <p class="mb-2">{{ mismatch.message }}</p>
    <div class="d-flex flex-wrap gap-2">
      <button
        v-for="portal in mismatch.authorizedPortals"
        :key="portal.key"
        type="button"
        class="btn btn-primary btn-sm"
        @click="openPortal(portal)"
      >
        <i :class="portal.icon" class="me-1" aria-hidden="true" />
        {{ mismatch.authorizedPortals.length === 1 ? 'Ouvrir mon espace' : `Ouvrir ${portal.label}` }}
      </button>
      <button
        type="button"
        class="btn btn-outline-secondary btn-sm"
        @click="emit('reset')"
      >
        Revenir au choix de connexion
      </button>
    </div>
  </div>
</template>
