<script setup lang="ts">
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
</script>

<template>
  <SkyLearnLayout
    role-label="Administration"
    user-label="AD"
    user-subtitle="Préparation des imports historiques"
  >
    <template #navigation="{ closeSidebar }">
      <li><RouterLink to="/" @click="closeSidebar"><i class="fas fa-tachometer-alt" />Tableau de bord</RouterLink></li>
      <li><RouterLink to="/administration" @click="closeSidebar"><i class="fas fa-user-tie" />Administration</RouterLink></li>
      <li class="active"><RouterLink to="/administration/imports-historiques" @click="closeSidebar"><i class="fas fa-file-import" />Imports historiques</RouterLink></li>
    </template>

    <nav style="--bs-breadcrumb-divider: '>'" aria-label="breadcrumb">
      <ol class="breadcrumb">
        <li class="breadcrumb-item"><RouterLink to="/">Accueil</RouterLink></li>
        <li class="breadcrumb-item"><RouterLink to="/administration">Administration</RouterLink></li>
        <li class="breadcrumb-item active" aria-current="page">Imports historiques</li>
      </ol>
    </nav>

    <div class="d-flex justify-content-between align-items-center mb-3">
      <h1 class="title-1 mb-0">Imports historiques</h1>
      <RouterLink class="btn btn-outline-secondary btn-sm" to="/administration">← Administration</RouterLink>
    </div>

    <section class="sky-panel" aria-live="polite">
      <h2 class="h5">Menu préparatoire</h2>
      <p class="mb-2">L’écran d’import est réservé à la prochaine étape de développement. Aucune donnée n’est actuellement prévisualisée ou intégrée depuis cette page.</p>
      <p class="small text-muted mb-0">
        Le périmètre prévu comprend les dossiers étudiants, inscriptions et groupes, notes et résultats,
        référentiels et maquettes, ainsi que les emplois du temps. Le flux CSV/XLSX, le mapping des colonnes,
        le contrôle des doublons et la validation finale seront ajoutés après cadrage des fichiers sources
        et des permissions.
      </p>
    </section>
  </SkyLearnLayout>
</template>
