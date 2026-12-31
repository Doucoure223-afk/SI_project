<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { clearApiCredentials } from '../services/api'
import { navigationForRoles, type RoleCode } from '../config/navigation'
import { initialsFromLabel } from '../utils/formatters'
import eniLogo from '../assets/eni-abt-logo.png'
import dottedJpg from '../assets/skylearn/dotted.jpg'

const props = withDefaults(defineProps<{
  roleLabel?: string
  roles?: readonly RoleCode[]
  userLabel?: string
  userSubtitle?: string
  searchPlaceholder?: string
  searchModel?: string
  showSearch?: boolean
  showNavigation?: boolean
  logoutTo?: string
}>(), {
  showSearch: true,
  showNavigation: true,
})

const emit = defineEmits<{
  'update:searchModel': [value: string]
  search: [value: string]
  logout: []
}>()

const SIDEBAR_STORAGE_KEY = 'eniabt.sidebar.collapsed'
const route = useRoute()
const sidebarOpen = ref(
  typeof window !== 'undefined' && typeof window.localStorage !== 'undefined'
    ? window.localStorage.getItem(SIDEBAR_STORAGE_KEY) === 'true'
    : false,
)
const profileOpen = ref(false)

const roleNavItems = computed(() => navigationForRoles(props.roles ?? []))
const avatarInitials = computed(() => initialsFromLabel(props.userLabel, 'AD'))
const navigationVisible = computed<boolean>(() => Boolean(props.showNavigation))

const activePath = computed(() => route.name?.toString() ?? '')

function isActive(match: readonly string[]) {
  return match.includes(activePath.value)
}

function toggleSidebar() {
  sidebarOpen.value = !sidebarOpen.value
  if (typeof window !== 'undefined' && typeof window.localStorage !== 'undefined') {
    window.localStorage.setItem(SIDEBAR_STORAGE_KEY, String(sidebarOpen.value))
  }
}

function closeSidebar() {
  if (typeof window !== 'undefined' && window.innerWidth <= 1150) {
    sidebarOpen.value = false
  }
}

function collapseSidebar() {
  sidebarOpen.value = true
  if (typeof window !== 'undefined' && typeof window.localStorage !== 'undefined') {
    window.localStorage.setItem(SIDEBAR_STORAGE_KEY, 'true')
  }
}

function handleSidebarCloseClick() {
  if (typeof window !== 'undefined' && window.innerWidth <= 1150) {
    closeSidebar()
  } else {
    collapseSidebar()
  }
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

function onDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    profileOpen.value = false
    sidebarOpen.value = false
  }
}

onMounted(() => {
  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onDocumentKeydown)
})
onUnmounted(() => {
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onDocumentKeydown)
})
</script>

<template>
  <div class="sky-shell" :class="{ 'sky-shell-no-navigation': !navigationVisible }">
    <a class="skip-link" href="#main-content">Aller au contenu principal</a>
    <div v-if="navigationVisible" id="side-nav" :class="{ 'toggle-active': sidebarOpen }">
      <div class="main-menu">
        <div
          class="top-side text-center py-4"
          :style="{ backgroundImage: `url(${dottedJpg})` }"
        >
          <div class="sidebar-collapse-wrap">
            <button
              type="button"
              class="toggle-btn btn btn-link p-1"
              aria-label="Replier le menu"
              title="Replier le menu"
              @click="handleSidebarCloseClick"
            >
              <i class="fas fa-chevron-left" aria-hidden="true" />
            </button>
          </div>
          <RouterLink class="brand-link" to="/" @click="closeSidebar">
            <img :src="eniLogo" width="210" alt="ENI-ABT" />
          </RouterLink>
          <p class="mt-2 small mb-0">
            <mark class="role-badge">{{ roleLabel ?? 'Utilisateur' }}</mark>
          </p>
        </div>

        <ul v-if="navigationVisible">
          <slot name="navigation" :close-sidebar="closeSidebar">
            <li v-for="item in roleNavItems" :key="item.id" :class="{ active: route.path === item.to }">
              <RouterLink :to="item.to" @click="closeSidebar"><i :class="item.icon" aria-hidden="true" />{{ item.label }}</RouterLink>
            </li>
            <li v-if="!roleNavItems.length" :class="{ active: isActive(['home']) }">
              <RouterLink to="/" @click="closeSidebar"><i class="fas fa-tachometer-alt" aria-hidden="true" />Espace départemental</RouterLink>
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
      <div v-if="navigationVisible" id="top-navbar" class="py-1" :class="{ 'toggle-active': sidebarOpen }">
        <div class="container-fluid px-3">
          <div class="nav-wrapper">
            <button
              type="button"
              class="toggle-btn btn btn-link p-1"
              :aria-label="sidebarOpen ? 'Déplier le menu' : 'Replier le menu'"
              :title="sidebarOpen ? 'Déplier le menu' : 'Replier le menu'"
              aria-controls="side-nav"
              :aria-expanded="!sidebarOpen"
              @click="toggleSidebar"
            >
              <i class="fas fa-bars" aria-hidden="true" />
            </button>

            <form v-if="showSearch !== false" class="form-header" @submit="onSearchSubmit">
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

            <div v-if="navigationVisible" class="dropdown sky-profile-dropdown ms-auto">
              <button
                type="button"
                class="avatar border border-2"
                aria-label="Menu utilisateur"
                :aria-expanded="profileOpen"
                @click.stop="profileOpen = !profileOpen"
              >
                <span>{{ avatarInitials }}</span>
              </button>
              <div v-show="profileOpen" class="dropdown-menu dropdown-menu-end show" style="position: absolute; right: 0; left: auto; top: 100%; margin-top: 0.35rem">
                <div class="d-flex flex-column align-items-center px-3">
                  <div class="avatar avatar-md border mb-2">
                    <span>{{ avatarInitials }}</span>
                  </div>
                  <p class="small text-muted text-center mb-0">{{ userSubtitle ?? 'Session locale' }}</p>
                </div>
                <hr v-if="roleNavItems.length" />
                <RouterLink
                  v-for="item in roleNavItems"
                  :key="`dd-${item.id}`"
                  class="dropdown-item"
                  :to="item.to"
                  @click="profileOpen = false"
                >
                  <i :class="`${item.icon} me-2`" aria-hidden="true" />{{ item.label }}
                </RouterLink>
                <hr />
                <div class="d-flex justify-content-center pb-2">
                  <RouterLink class="btn btn-secondary btn-sm" :to="logoutTo ?? '/'" @click="logout">
                    <i class="fas fa-sign-out-alt" /> Déconnexion
                  </RouterLink>
                </div>
              </div>
            </div>
            <div v-else class="avatar border border-2 ms-auto" aria-label="Session non connectée">
              <span>{{ avatarInitials }}</span>
            </div>
          </div>
        </div>
      </div>

      <main class="container-fluid" id="main-content" tabindex="-1">
        <slot />
      </main>
    </div>
  </div>
</template>
