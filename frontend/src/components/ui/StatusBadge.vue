<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  status: string
}>()

const toneClass = computed(() => {
  const normalized = props.status.trim().toUpperCase()
  if (['VALIDEE', 'VALIDE', 'PUBLIE', 'PUBLIEE', 'ACTIF', 'ACTIVE', 'ACCEPTEE', 'OUVERTE', 'TRAITEE'].includes(normalized)) {
    return 'eni-badge eni-badge-success'
  }
  if (['BROUILLON', 'EN_ATTENTE', 'SOUMISE', 'SOUMIS', 'PLANIFIEE', 'COMPLEMENT_DEMANDE'].includes(normalized)) {
    return 'eni-badge eni-badge-warn'
  }
  if (['REJETEE', 'REJETE', 'CLOTUREE', 'CLOTURE', 'FERMEE', 'INACTIF', 'ANNULEE'].includes(normalized)) {
    return 'eni-badge eni-badge-danger'
  }
  return 'eni-badge eni-badge-info'
})
</script>

<template>
  <span :class="toneClass">{{ status }}</span>
</template>
