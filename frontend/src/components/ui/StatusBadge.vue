<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  status: string
}>()

const STATUS_LABELS: Record<string, string> = {
  VALIDEE: 'Validée',
  VALIDE: 'Validé',
  PUBLIE: 'Publié',
  PUBLIEE: 'Publiée',
  ACTIF: 'Actif',
  ACTIVE: 'Active',
  ACCEPTEE: 'Acceptée',
  OUVERTE: 'Ouverte',
  TRAITEE: 'Traitée',
  BROUILLON: 'Brouillon',
  EN_ATTENTE: 'En attente',
  SOUMISE: 'Soumise',
  SOUMIS: 'Soumis',
  PLANIFIEE: 'Planifiée',
  COMPLEMENT_DEMANDE: 'Complément demandé',
  REJETEE: 'Rejetée',
  REJETE: 'Rejeté',
  CLOTUREE: 'Clôturée',
  CLOTURE: 'Clôturé',
  FERMEE: 'Fermée',
  INACTIF: 'Inactif',
  ANNULEE: 'Annulée',
}

const displayLabel = computed(() => {
  const normalized = props.status.trim().toUpperCase()
  return STATUS_LABELS[normalized] ?? props.status
})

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
  <span :class="toneClass" :data-status="status">{{ displayLabel }}</span>
</template>
