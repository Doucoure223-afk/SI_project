<script setup lang="ts">
const currentPath = typeof window !== 'undefined' ? window.location.pathname : ''

const portals = [
  { to: '/', label: 'Chef de département', icon: 'fas fa-building' },
  { to: '/enseignant', label: 'Enseignant', icon: 'fas fa-chalkboard-teacher' },
  { to: '/etudiant/demandes', label: 'Étudiant', icon: 'fas fa-user-graduate' },
  { to: '/administration', label: 'Administration', icon: 'fas fa-user-shield' },
] as const
</script>

<template>
  <nav class="eni-portal-switcher" aria-label="Changer de portail SI ENI-ABT">
    <RouterLink
      v-for="portal in portals"
      :key="portal.to"
      :to="portal.to"
      :class="{ 'fw-semibold border-primary': currentPath === portal.to }"
    >
      <i :class="portal.icon" class="me-1" aria-hidden="true" />{{ portal.label }}
    </RouterLink>
  </nav>
</template>
