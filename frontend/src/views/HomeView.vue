<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppIcon from '../components/AppIcon.vue'
import { getDashboard, type AgendaItem } from '../services/api'

const sidebarOpen = ref(false)
const searchQuery = ref('')
const formattedDate = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
}).format(new Date())

const navigation = [
  { label: "Vue d'ensemble", icon: 'grid', href: '#overview', active: true },
  { label: 'Scolarité', icon: 'users', href: '#scolarite' },
  { label: 'Formations', icon: 'book', href: '#formations' },
  { label: 'Emploi du temps', icon: 'calendar', href: '#agenda' },
  { label: 'Évaluations', icon: 'clipboard', href: '#evaluations' },
  { label: 'Pilotage', icon: 'chart', href: '#pilotage' },
] as const

type Metric = { label: string; value: string; change: string; icon: 'users' | 'book' | 'grid' | 'calendar'; tone: string }
type DisplayAgendaItem = { day: string; month: string; time: string; title: string; subtitle: string; location: string; type: string; tone: string }

const metrics = ref<Metric[]>([
  { label: 'Apprenants inscrits', value: '1 284', change: '+ 8,2 %', icon: 'users', tone: 'blue' },
  { label: 'Enseignants', value: '86', change: '+ 3 cette année', icon: 'book', tone: 'green' },
  { label: 'Programmes actifs', value: '12', change: '3 départements', icon: 'grid', tone: 'amber' },
  { label: 'Cours planifiés', value: '42', change: 'Cette semaine', icon: 'calendar', tone: 'violet' },
])

const agendaItems = ref<DisplayAgendaItem[]>([
  {
    day: '18',
    month: 'JUIN',
    time: '08:30 — 10:30',
    title: 'Systèmes de bases de données',
    subtitle: 'Licence Informatique · L2',
    location: 'Salle B-204',
    type: 'Cours',
    tone: 'blue',
  },
  {
    day: '18',
    month: 'JUIN',
    time: '11:00 — 13:00',
    title: 'Réseaux et télécommunications',
    subtitle: 'Licence Informatique · L3',
    location: 'Laboratoire réseau',
    type: 'Travaux pratiques',
    tone: 'green',
  },
  {
    day: '19',
    month: 'JUIN',
    time: '09:00 — 11:00',
    title: 'Gestion de projet',
    subtitle: 'Master Systèmes d’information · M1',
    location: 'Amphithéâtre 1',
    type: 'Cours',
    tone: 'amber',
  },
  {
    day: '20',
    month: 'JUIN',
    time: '14:00 — 16:00',
    title: 'Évaluation — Algorithmique',
    subtitle: 'Licence Informatique · L1',
    location: 'Salle A-102',
    type: 'Évaluation',
    tone: 'violet',
  },
])

const academicYear = ref('Année universitaire')
const apiStatus = ref<'loading' | 'ready' | 'offline'>('loading')

function toAgendaItem(item: AgendaItem) {
  const date = new Date(`${item.date}T12:00:00`)
  return {
    day: new Intl.DateTimeFormat('fr-FR', { day: '2-digit' }).format(date),
    month: new Intl.DateTimeFormat('fr-FR', { month: 'short' }).format(date).replace('.', '').toUpperCase(),
    time: `${item.start_time.slice(0, 5)} — ${item.end_time.slice(0, 5)}`,
    title: item.title,
    subtitle: item.promotion,
    location: item.room,
    type: item.type,
    tone: item.type === 'EVALUATION' ? 'violet' : 'blue',
  }
}

onMounted(async () => {
  try {
    const dashboard = await getDashboard()
    academicYear.value = `Année universitaire ${dashboard.academicYear}`
    metrics.value = [
      { label: 'Apprenants inscrits', value: dashboard.students.toLocaleString('fr-FR'), change: 'Effectif actif', icon: 'users', tone: 'blue' },
      { label: 'Enseignants', value: dashboard.teachers.toLocaleString('fr-FR'), change: 'Personnel actif', icon: 'book', tone: 'green' },
      { label: 'Programmes actifs', value: dashboard.programmes.toLocaleString('fr-FR'), change: 'Offre en cours', icon: 'grid', tone: 'amber' },
      { label: 'Cours planifiés', value: dashboard.plannedCourses.toLocaleString('fr-FR'), change: 'À venir', icon: 'calendar', tone: 'violet' },
    ]
    agendaItems.value = dashboard.agenda.map(toAgendaItem)
    apiStatus.value = 'ready'
  } catch {
    apiStatus.value = 'offline'
  }
})

const visibleAgenda = computed(() => {
  const query = searchQuery.value.trim().toLocaleLowerCase('fr')
  if (!query) return agendaItems.value
  return agendaItems.value.filter((item) =>
    [item.title, item.subtitle, item.location, item.type]
      .join(' ')
      .toLocaleLowerCase('fr')
      .includes(query),
  )
})

function closeSidebar() {
  sidebarOpen.value = false
}
</script>

<template>
  <div class="app-shell">
    <button
      v-if="sidebarOpen"
      class="sidebar-backdrop"
      type="button"
      aria-label="Fermer le menu"
      @click="closeSidebar"
    />

    <aside class="sidebar" :class="{ 'sidebar-open': sidebarOpen }" aria-label="Navigation principale">
      <a class="brand" href="#overview" aria-label="Accueil du SI ENI-ABT" @click="closeSidebar">
        <span class="brand-mark">ENI</span>
        <span class="brand-copy">
          <strong>ENI-ABT</strong>
          <small>Système d’information</small>
        </span>
      </a>

      <div class="sidebar-section-label">ESPACE ACADÉMIQUE</div>
      <nav class="primary-nav">
        <a
          v-for="item in navigation"
          :key="item.label"
          :href="item.href"
          :class="{ 'nav-link-active': 'active' in item && item.active }"
          @click="closeSidebar"
        >
          <AppIcon :name="item.icon" :size="19" />
          <span>{{ item.label }}</span>
          <span v-if="'active' in item && item.active" class="active-indicator" />
        </a>
      </nav>

      <div class="sidebar-section-label sidebar-section-spaced">GESTION</div>
      <nav class="primary-nav">
        <RouterLink to="/operations" @click="closeSidebar">
          <AppIcon name="file-text" :size="19" />
          <span>Opérations</span>
        </RouterLink>
        <RouterLink to="/administration" @click="closeSidebar">
          <AppIcon name="settings" :size="19" />
          <span>Paramètres</span>
        </RouterLink>
      </nav>

      <div class="sidebar-spacer" />

      <div class="support-card">
        <div class="support-icon"><AppIcon name="sparkles" :size="18" /></div>
        <strong>Votre espace évolue</strong>
        <p>Les services de l’ENI-ABT réunis dans un seul portail.</p>
        <a href="#annonces">Découvrir <AppIcon name="arrow-right" :size="15" /></a>
      </div>

      <div class="sidebar-footer">
        <span class="status-dot" />
        Portail académique
        <span class="footer-version">Version initiale</span>
      </div>
    </aside>

    <div class="main-panel">
      <header class="topbar">
        <div class="topbar-leading">
          <button
            class="icon-button mobile-menu-button"
            type="button"
            aria-label="Ouvrir le menu"
            @click="sidebarOpen = true"
          >
            <AppIcon name="menu" />
          </button>
          <div class="breadcrumbs">
            <span>Portail de gestion</span>
            <span class="breadcrumb-divider">/</span>
            <strong>Tableau de bord</strong>
          </div>
        </div>

        <div class="topbar-actions">
          <div class="academic-year"><span class="year-dot" /> {{ academicYear }}</div>
          <button class="icon-button notification-button" type="button" aria-label="Notifications">
            <AppIcon name="bell" :size="19" />
            <span class="notification-dot" />
          </button>
          <button class="profile-button" type="button" aria-label="Profil de l’administration">
            <span class="avatar">AD</span>
            <span class="profile-copy"><strong>Administration</strong><small>Gestionnaire</small></span>
            <AppIcon name="chevron-down" :size="16" />
          </button>
        </div>
      </header>

      <main id="overview" class="dashboard-content">
        <div class="welcome-row">
          <div>
            <p class="eyebrow">{{ formattedDate }}</p>
            <h1>Bonjour, administration <span class="greeting-mark">.</span></h1>
            <p class="welcome-description">
              Voici ce qui se passe sur votre campus aujourd’hui.
            </p>
          </div>
          <a class="button button-primary" href="#agenda">
            <AppIcon name="calendar-check" :size="18" />
            Consulter l’agenda
          </a>
        </div>

        <div v-if="apiStatus !== 'ready'" class="demo-notice" role="note">
          <span class="demo-notice-icon"><AppIcon name="sparkles" :size="17" /></span>
          <span><strong>{{ apiStatus === 'loading' ? 'Connexion au SI…' : 'Mode hors ligne' }}</strong> — affichage temporaire des données de démonstration.</span>
        </div>

        <section id="scolarite" class="metrics-grid" aria-label="Indicateurs de démonstration">
          <article v-for="metric in metrics" :key="metric.label" class="metric-card">
            <div class="metric-topline">
              <span class="metric-label">{{ metric.label }}</span>
              <span class="metric-icon" :class="`tone-${metric.tone}`">
                <AppIcon :name="metric.icon" :size="19" />
              </span>
            </div>
            <div class="metric-value">{{ metric.value }}</div>
            <div class="metric-foot">
              <span class="metric-change"><AppIcon name="arrow-up-right" :size="14" /> {{ metric.change }}</span>
              <span class="metric-period">vs. période précédente</span>
            </div>
          </article>
        </section>

        <section class="primary-panels" aria-label="Aperçu académique">
          <article id="pilotage" class="panel enrollment-panel">
            <div class="panel-heading">
              <div>
                <p class="panel-kicker">SUIVI ACADÉMIQUE</p>
                <h2>Évolution des inscriptions</h2>
              </div>
              <button class="select-button" type="button">
                Cette année <AppIcon name="chevron-down" :size="15" />
              </button>
            </div>
            <div class="chart-summary">
              <strong>1 284</strong>
              <span class="chart-positive"><AppIcon name="arrow-up-right" :size="14" /> 8,2 %</span>
              <span class="chart-comparison">par rapport à l’année précédente</span>
            </div>
            <div class="chart-wrap">
              <div class="chart-axis" aria-hidden="true">
                <span>1 400</span><span>1 000</span><span>600</span><span>200</span>
              </div>
              <svg
                class="enrollment-chart"
                viewBox="0 0 640 190"
                role="img"
                aria-label="Graphique illustratif : évolution des inscriptions de janvier à juin"
                preserveAspectRatio="none"
              >
                <line x1="0" y1="18" x2="640" y2="18" class="chart-gridline" />
                <line x1="0" y1="68" x2="640" y2="68" class="chart-gridline" />
                <line x1="0" y1="118" x2="640" y2="118" class="chart-gridline" />
                <line x1="0" y1="168" x2="640" y2="168" class="chart-gridline" />
                <polyline
                  points="10,142 135,118 260,126 385,86 510,66 630,34"
                  class="chart-line"
                />
                <circle cx="10" cy="142" r="4" class="chart-point" />
                <circle cx="135" cy="118" r="4" class="chart-point" />
                <circle cx="260" cy="126" r="4" class="chart-point" />
                <circle cx="385" cy="86" r="4" class="chart-point" />
                <circle cx="510" cy="66" r="4" class="chart-point" />
                <circle cx="630" cy="34" r="4" class="chart-point" />
              </svg>
              <div class="chart-months" aria-hidden="true">
                <span>Janv.</span><span>Févr.</span><span>Mars</span><span>Avr.</span><span>Mai</span><span>Juin</span>
              </div>
            </div>
            <p class="chart-footnote">Données de démonstration · effectif fictif</p>
          </article>

          <article id="formations" class="panel programmes-panel">
            <div class="panel-heading">
              <div>
                <p class="panel-kicker">OFFRE DE FORMATION</p>
                <h2>Programmes par cycle</h2>
              </div>
              <a class="text-link" href="#agenda" aria-label="Voir les activités">
                <AppIcon name="arrow-up-right" :size="18" />
              </a>
            </div>
            <div class="programmes-total"><strong>12</strong><span>programmes actifs</span></div>
            <div class="program-list">
              <div class="program-row">
                <div class="program-label"><span class="program-bullet program-blue" />Licence</div>
                <strong>7</strong>
                <div class="program-track"><span class="program-fill fill-blue" style="width: 78%" /></div>
              </div>
              <div class="program-row">
                <div class="program-label"><span class="program-bullet program-green" />Master</div>
                <strong>4</strong>
                <div class="program-track"><span class="program-fill fill-green" style="width: 52%" /></div>
              </div>
              <div class="program-row">
                <div class="program-label"><span class="program-bullet program-amber" />Cycle ingénieur</div>
                <strong>1</strong>
                <div class="program-track"><span class="program-fill fill-amber" style="width: 24%" /></div>
              </div>
            </div>
            <a class="panel-bottom-link" href="#agenda">
              Explorer l’offre de formation <AppIcon name="arrow-right" :size="16" />
            </a>
          </article>
        </section>

        <section class="secondary-panels" aria-label="Agenda et actualités">
          <article id="agenda" class="panel agenda-panel">
            <div class="panel-heading agenda-heading">
              <div>
                <p class="panel-kicker">À VENIR SUR LE CAMPUS</p>
                <h2>Agenda académique</h2>
              </div>
              <label class="search-field">
                <AppIcon name="search" :size="17" />
                <input
                  v-model="searchQuery"
                  type="search"
                  aria-label="Recherche rapide"
                  placeholder="Rechercher une activité"
                />
              </label>
            </div>
            <div class="agenda-list">
              <div
                v-for="item in visibleAgenda"
                :id="item.type === 'Évaluation' ? 'evaluations' : undefined"
                :key="`${item.day}-${item.title}`"
                class="agenda-item"
              >
                <div class="agenda-date">
                  <strong>{{ item.day }}</strong>
                  <span>{{ item.month }}</span>
                </div>
                <div class="agenda-details">
                  <strong>{{ item.title }}</strong>
                  <span>{{ item.subtitle }}</span>
                </div>
                <div class="agenda-time"><AppIcon name="clock" :size="15" /> {{ item.time }}</div>
                <div class="agenda-location"><AppIcon name="pin" :size="15" /> {{ item.location }}</div>
                <span class="agenda-type" :class="`agenda-${item.tone}`">{{ item.type }}</span>
              </div>
              <p v-if="visibleAgenda.length === 0" class="empty-search">
                Aucune activité ne correspond à « {{ searchQuery }} ».
              </p>
            </div>
            <a class="panel-bottom-link" href="#evaluations">
              Voir tout l’agenda <AppIcon name="arrow-right" :size="16" />
            </a>
          </article>

          <article id="annonces" class="panel updates-panel">
            <div class="panel-heading">
              <div>
                <p class="panel-kicker">LA VIE DE L’ÉCOLE</p>
                <h2>À retenir</h2>
              </div>
              <button class="icon-button subtle-button" type="button" aria-label="Autres actualités">
                <AppIcon name="dots" :size="19" />
              </button>
            </div>
            <div class="update-card update-featured">
              <span class="update-category">INFORMATION</span>
              <h3>Préparation de la rentrée académique</h3>
              <p>Les équipes préparent l’accueil et l’organisation de la prochaine année universitaire.</p>
              <span class="update-date">Publication de démonstration · 12 juin</span>
            </div>
            <div class="update-card update-secondary">
              <span class="update-category">VIE DU CAMPUS</span>
              <h3>Rencontre des départements</h3>
              <p>Un temps d’échange entre les équipes pédagogiques de l’établissement.</p>
              <span class="update-date">Publication de démonstration · 10 juin</span>
            </div>
            <a class="panel-bottom-link" href="#annonces">
              Toutes les actualités <AppIcon name="arrow-right" :size="16" />
            </a>
          </article>
        </section>

        <footer id="reglages" class="dashboard-footer">
          <span>© {{ new Date().getFullYear() }} ENI-ABT · Portail institutionnel</span>
          <span>Maquette fonctionnelle — données de démonstration</span>
        </footer>
      </main>
    </div>
  </div>
</template>
