<script setup lang="ts">
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
</script>

<template>
  <SkyLearnLayout
    role-label="À propos"
    user-label="SI"
    user-subtitle="ENI-ABT"
    :show-search="false"
    :show-navigation="false"
  >
    <section class="sky-panel mx-auto my-3" style="max-width: 720px">
      <h1 class="title-1 mb-2">Système d’Information Académique — ENI-ABT</h1>
      <p class="text-muted mb-3">
        Plateforme de gestion académique de l’École Nationale d’Ingénieurs Abderhamane Baba Touré (ENI-ABT).
      </p>
      <div class="d-flex flex-wrap gap-2">
        <RouterLink class="btn btn-primary btn-sm" to="/">Espace départemental</RouterLink>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/enseignant">Espace enseignant</RouterLink>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/etudiant/demandes">Espace étudiant</RouterLink>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/administration">Administration</RouterLink>
      </div>
    </section>
  </SkyLearnLayout>
</template>
