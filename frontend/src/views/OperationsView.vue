<script setup lang="ts">
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
</script>

<template>
  <SkyLearnLayout role-label="Opérations" user-label="OP" user-subtitle="Workflows métier" :show-search="false">
    <nav style="--bs-breadcrumb-divider: '>'" aria-label="breadcrumb">
      <ol class="breadcrumb">
        <li class="breadcrumb-item"><RouterLink to="/">Accueil</RouterLink></li>
        <li class="breadcrumb-item active" aria-current="page">Opérations</li>
      </ol>
    </nav>

    <div class="d-flex justify-content-between align-items-center mb-3">
      <h1 class="title-1 mb-0">Workflows métier</h1>
      <RouterLink class="btn btn-outline-secondary btn-sm" to="/">← Tableau de bord</RouterLink>
    </div>

    <div class="sky-panel">
      <h2 class="h5">Opérations académiques sécurisées</h2>
      <p class="mb-0">
        Gérez les campagnes et soumettez les notes depuis l’espace départemental. Les résultats officiels sont calculés après validation des règles pédagogiques.
        <RouterLink to="/"> Ouvrir l’espace départemental</RouterLink>
      </p>
    </div>
  </SkyLearnLayout>
</template>
