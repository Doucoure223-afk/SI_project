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
  CONFIRMEE: 'Confirmée',
  INSCRIT: 'Inscrit',
  LUE: 'Lue',
  TERMINEE: 'Terminée',
  BROUILLON: 'Brouillon',
  PROVISOIRE: 'Provisoire',
  EN_ATTENTE: 'En attente',
  EN_COURS: 'En cours',
  EN_VERIFICATION: 'En vérification',
  DEPOSEE: 'Déposée',
  SOUMISE: 'Soumise',
  SOUMIS: 'Soumis',
  PLANIFIEE: 'Planifiée',
  COMPLEMENT_DEMANDE: 'Complément demandé',
  NON_LUE: 'Non lue',
  JUSTIFIEE: 'Justifiée',
  NON_JUSTIFIEE: 'Non justifiée',
  REJETEE: 'Rejetée',
  REJETE: 'Rejeté',
  NON_VALIDE: 'Non validé',
  NON_VALIDEE: 'Non validée',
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
  if (
    ['VALIDEE', 'VALIDE', 'PUBLIE', 'PUBLIEE', 'ACTIF', 'ACTIVE', 'ACCEPTEE', 'OUVERTE', 'TRAITEE', 'CONFIRMEE', 'INSCRIT', 'LUE', 'TERMINEE'].includes(
      normalized,
    )
  ) {
    return 'eni-badge eni-badge-success'
  }
  if (
    ['BROUILLON', 'PROVISOIRE', 'EN_ATTENTE', 'EN_COURS', 'EN_VERIFICATION', 'DEPOSEE', 'SOUMISE', 'SOUMIS', 'PLANIFIEE', 'COMPLEMENT_DEMANDE', 'NON_LUE', 'JUSTIFIEE'].includes(
      normalized,
    )
  ) {
    return 'eni-badge eni-badge-warn'
  }
  if (['REJETEE', 'REJETE', 'NON_VALIDE', 'NON_VALIDEE', 'CLOTUREE', 'CLOTURE', 'FERMEE', 'INACTIF', 'ANNULEE', 'NON_JUSTIFIEE'].includes(normalized)) {
    return 'eni-badge eni-badge-danger'
  }
  return 'eni-badge eni-badge-info'
})
</script>

<template>
  <span :class="toneClass" :data-status="status">{{ displayLabel }}</span>
</template>
