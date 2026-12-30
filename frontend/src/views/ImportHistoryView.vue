<script setup lang="ts">
import { computed } from 'vue'
import SkyLearnLayout from '../components/SkyLearnLayout.vue'
import PageHeader from '../components/ui/PageHeader.vue'
import StateNotice from '../components/ui/StateNotice.vue'
import { restorePortalCredentials } from '../services/api'

const adminLogin = computed(() => restorePortalCredentials() ?? 'AD')
</script>

<template>
  <SkyLearnLayout
    role-label="Administration"
    :roles="['ADMIN']"
    :user-label="adminLogin"
    user-subtitle="Préparation des imports historiques"
    :show-search="false"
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

    <PageHeader title="Imports historiques" subtitle="Espace préparatoire réservé au lot CSV/XLSX">
      <template #actions>
        <RouterLink class="btn btn-outline-secondary btn-sm" to="/administration">← Administration</RouterLink>
      </template>
    </PageHeader>

    <StateNotice
      kind="empty"
      title="Menu préparatoire"
      message="L’écran d’import est réservé à une prochaine étape de développement. Aucune donnée n’est prévisualisée ou importée depuis cette page."
    />
  </SkyLearnLayout>
</template>
