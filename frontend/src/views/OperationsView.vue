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
      <p>
        Les anciens outils d’importation et de calcul non rattachés à un département ont été désactivés.
        Ils pouvaient contourner les campagnes, l’historique des notes et les contrôles de validation.
      </p>
      <p class="mb-0">
        Utilisez l’espace départemental pour ouvrir une campagne, importer un fichier et faire valider la soumission.
        Le calcul officiel des résultats attend la validation du règlement pédagogique et des règles de jury.
        <RouterLink to="/">Ouvrir l’espace départemental</RouterLink>
      </p>
    </div>
  </SkyLearnLayout>
</template>
