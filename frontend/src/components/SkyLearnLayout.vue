<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { clearApiCredentials } from '../services/api'
import eniLogo from '../assets/eni-abt-logo.png'
import dottedJpg from '../assets/skylearn/dotted.jpg'

defineProps<{
  roleLabel?: string
  userLabel?: string
  userSubtitle?: string
  searchPlaceholder?: string
  searchModel?: string
  showNavigation?: boolean
  logoutTo?: string
}>()

const emit = defineEmits<{
  'update:searchModel': [value: string]
  search: [value: string]
  logout: []
}>()

const route = useRoute()
const sidebarOpen = ref(false)
const profileOpen = ref(false)

const otherLinks = [
  { label: 'Paramètres du compte', icon: 'fas fa-cogs', to: '/administration' },
] as const

const activePath = computed(() => route.name?.toString() ?? '')

function isActive(match: readonly string[]) {
  return match.includes(activePath.value)
}

function toggleSidebar() {
  sidebarOpen.value = !sidebarOpen.value
}

function closeSidebar() {
  sidebarOpen.value = false
}

function logout() {
  profileOpen.value = false
  clearApiCredentials()
  emit('logout')
}

function onSearchSubmit(event: Event) {
  event.preventDefault()
  const form = event.target as HTMLFormElement
  const input = form.querySelector('input') as HTMLInputElement | null
  emit('search', input?.value ?? '')
}

function onDocumentClick(event: MouseEvent) {
  const target = event.target as HTMLElement
  if (!target.closest('.sky-profile-dropdown')) profileOpen.value = false
}

onMounted(() => document.addEventListener('click', onDocumentClick))
onUnmounted(() => document.removeEventListener('click', onDocumentClick))
</script>

<template>
  <div v-if="showNavigation !== false" class="sky-shell">
    <a class="skip-link" href="#main-content">Aller au contenu principal</a>
    <div id="side-nav" :class="{ 'toggle-active': sidebarOpen }">
      <div class="main-menu">
        <div
          class="top-side text-center py-4"
          :style="{ backgroundImage: `url(${dottedJpg})` }"
        >
          <div class="desktop-hide">
            <button
              type="button"
              class="toggle-btn btn btn-link p-1"
              aria-label="Fermer le menu"
              @click="closeSidebar"
            >
              <i class="fas fa-times" aria-hidden="true" />
            </button>
          </div>
          <RouterLink class="brand-link" to="/" @click="closeSidebar">
            <img :src="eniLogo" width="210" alt="ENI-ABT" />
          </RouterLink>
          <p class="mt-2 small mb-0">
            <mark class="role-badge">{{ roleLabel ?? 'Utilisateur' }}</mark>
          </p>
        </div>

        <ul>
          <slot name="navigation" :close-sidebar="closeSidebar">
            <li :class="{ active: isActive(['home']) }">
              <RouterLink to="/" @click="closeSidebar"><i class="fas fa-tachometer-alt" />Tableau de bord</RouterLink>
            </li>
            <li :class="{ active: isActive(['operations']) }">
              <RouterLink to="/operations" @click="closeSidebar"><i class="fas fa-tasks" />Opérations</RouterLink>
            </li>
            <li :class="{ active: isActive(['student-requests']) }">
              <RouterLink to="/etudiant/demandes" @click="closeSidebar"><i class="fas fa-envelope-open-text" />Espace étudiant</RouterLink>
            </li>
            <li :class="{ active: isActive(['administration']) }">
              <RouterLink to="/administration" @click="closeSidebar"><i class="fas fa-user-tie" />Administration</RouterLink>
            </li>
            <p class="others-label">&rarr; Autres</p>
            <li v-for="link in otherLinks" :key="link.label">
              <RouterLink :to="link.to" @click="closeSidebar"><i :class="link.icon" />{{ link.label }}</RouterLink>
            </li>
          </slot>
        </ul>
      </div>

      <footer class="card-footer">
        <div class="col-12">
          <p class="small m-0 text-muted">
            ENI-ABT — Système d’Information Académique &copy; {{ new Date().getFullYear() }}
          </p>
        </div>
      </footer>
    </div>

    <div id="main" :class="{ 'toggle-active': sidebarOpen }">
      <div id="top-navbar" class="py-1" :class="{ 'toggle-active': sidebarOpen }">
        <div class="container-fluid px-3">
          <div class="nav-wrapper">
            <button
              type="button"
              class="toggle-btn btn btn-link p-1"
              aria-label="Ouvrir ou fermer le menu"
              @click="toggleSidebar"
            >
              <i class="fas fa-bars" aria-hidden="true" />
            </button>

            <form class="form-header" @submit="onSearchSubmit">
              <input
                id="primary-search"
                class="form-control rounded-end-0"
                type="search"
                :value="searchModel"
                :placeholder="searchPlaceholder ?? 'Rechercher… #programme, #cours, #étudiant'"
                aria-label="Recherche globale"
                @input="emit('update:searchModel', ($event.target as HTMLInputElement).value)"
              />
              <button class="btn btn-dark rounded-start-0" type="submit" aria-label="Lancer la recherche">
                <i class="fas fa-search" />
              </button>
            </form>

            <div class="dropdown sky-profile-dropdown">
              <div
                class="avatar border border-2"
                role="button"
                tabindex="0"
                :aria-expanded="profileOpen"
                @click.stop="profileOpen = !profileOpen"
                @keydown.enter.stop="profileOpen = !profileOpen"
              >
                <span>{{ (userLabel ?? 'AD').slice(0, 2).toUpperCase() }}</span>
              </div>
              <div v-show="profileOpen" class="dropdown-menu dropdown-menu-end show" style="position: absolute; right: 0; top: 110%">
                <div class="d-flex flex-column align-items-center px-3">
                  <div class="avatar avatar-md border mb-2">
                    <span>{{ (userLabel ?? 'AD').slice(0, 2).toUpperCase() }}</span>
                  </div>
                  <p class="small text-muted text-center mb-0">{{ userSubtitle ?? 'Session locale' }}</p>
                </div>
                <hr />
                <RouterLink class="dropdown-item" to="/administration" @click="profileOpen = false">
                  <i class="fas fa-user-tie me-2" />Administration
                </RouterLink>
                <RouterLink class="dropdown-item" to="/" @click="profileOpen = false">
                  <i class="fas fa-user me-2" />Tableau de bord
                </RouterLink>
                <hr />
                <div class="d-flex justify-content-center pb-2">
                  <RouterLink class="btn btn-secondary btn-sm" :to="logoutTo ?? '/'" @click="logout">
                    <i class="fas fa-sign-out-alt" /> Déconnexion
                  </RouterLink>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <main class="container-fluid" id="main-content" tabindex="-1">
        <slot />
      </main>
    </div>
  </div>
  <main v-else class="sky-auth-shell">
    <slot />
  </main>
</template>
