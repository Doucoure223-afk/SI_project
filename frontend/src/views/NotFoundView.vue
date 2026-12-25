<script setup lang="ts">
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
</script>

<template>
  <SkyLearnLayout
    role-label="Navigation"
    user-label="SI"
    user-subtitle="ENI-ABT"
    :show-search="false"
    :show-navigation="false"
  >
    <section class="sky-panel mx-auto my-4 text-center" style="max-width: 600px">
      <p class="text-uppercase small fw-semibold text-muted mb-1">Erreur 404</p>
      <h1 class="title-1 mb-2">Page introuvable</h1>
      <p class="text-muted mb-4">
        L’adresse demandée ne correspond à aucun module du Système d’Information de l’ENI-ABT.
      </p>
      <div class="d-flex flex-wrap justify-content-center gap-2">
        <RouterLink class="btn btn-primary btn-sm" to="/">Espace départemental</RouterLink>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/enseignant">Espace enseignant</RouterLink>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/etudiant/demandes">Espace étudiant</RouterLink>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/administration">Administration</RouterLink>
      </div>
    </section>
  </SkyLearnLayout>
</template>
